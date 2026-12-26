package com.comeoften.payment.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.comeoften.balance.service.BalanceService;
import com.comeoften.common.BizException;
import com.comeoften.common.ErrorCode;
import com.comeoften.common.PageResult;
import com.comeoften.framework.integration.pay.PayGateway;
import com.comeoften.framework.integration.pay.model.PayNotifyResult;
import com.comeoften.framework.integration.pay.model.RefundOrder;
import com.comeoften.framework.integration.pay.model.RefundQueryResult;
import com.comeoften.framework.integration.pay.model.RefundResult;
import com.comeoften.order.constant.OrderStatusTransition;
import com.comeoften.order.entity.TradeOrder;
import com.comeoften.order.enums.OperatorTypeEnum;
import com.comeoften.order.enums.OrderStatusEnum;
import com.comeoften.order.mapper.TradeOrderMapper;
import com.comeoften.order.service.OrderService;
import com.comeoften.payment.dto.RefundApplyDTO;
import com.comeoften.payment.dto.RefundAuditDTO;
import com.comeoften.payment.entity.PaymentRecord;
import com.comeoften.payment.entity.RefundRecord;
import com.comeoften.payment.mapper.PaymentRecordMapper;
import com.comeoften.payment.mapper.RefundRecordMapper;
import com.comeoften.payment.service.RefundService;
import com.comeoften.payment.util.RefundAmountResolver;
import com.comeoften.payment.util.RefundAssembler;
import com.comeoften.payment.vo.RefundVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 退款编排与渠道异步状态机。
 *
 * <p>本地退款单与订单状态先短事务落库（退款中 / REFUND_PROCESSING），再在事务外调用渠道退款；
 * 渠道超时或回调丢失由补偿任务用同一 {@code out_refund_no} 重试/查单，避免重复退款。
 * 渠道确认 SUCCESS 后才把订单推进 REFUNDED 并退回余额抵扣部分；ABNORMAL/CLOSED 落 REFUND_ABNORMAL。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RefundServiceImpl implements RefundService {

    private static final int STATUS_PENDING = 0;

    private static final int STATUS_REFUNDED = 1;

    private static final int STATUS_REJECTED = 2;

    private static final int STATUS_PROCESSING = 3;

    private static final int STATUS_ABNORMAL = 4;

    private static final int PAY_STATUS_SUCCESS = 1;

    private static final int MAX_REMARK_LENGTH = 250;

    private static final long COMPENSATE_MIN_AGE_SECONDS = 30L;

    private static final int COMPENSATE_BATCH_SIZE = 200;

    private static final DateTimeFormatter REFUND_NO_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final RefundRecordMapper refundRecordMapper;

    private final PaymentRecordMapper paymentRecordMapper;

    private final TradeOrderMapper tradeOrderMapper;

    private final OrderService orderService;

    private final PayGateway payGateway;

    private final BalanceService balanceService;

    private final PlatformTransactionManager transactionManager;

    @Override
    public RefundVO applyByMember(Long memberId, Long storeId, String orderNo, RefundApplyDTO dto) {
        requireOwned(memberId, storeId, orderNo);
        return apply(orderNo, dto, false, OperatorTypeEnum.MEMBER, memberId);
    }

    @Override
    public RefundVO applyByAdmin(Long storeId, String orderNo, RefundApplyDTO dto, Long operatorId) {
        requireByStore(storeId, orderNo);
        return apply(orderNo, dto, true, OperatorTypeEnum.ADMIN, operatorId);
    }

    @Override
    public RefundVO audit(Long storeId, String refundNo, RefundAuditDTO dto, Long operatorId) {
        boolean approved = dto != null && Boolean.TRUE.equals(dto.getApproved());
        RefundRecord record = tx().execute(status -> auditLocal(storeId, refundNo, dto, operatorId, approved));
        if (approved) {
            // 本地已提交为退款中，渠道调用放在事务外；失败由补偿任务用同一退款单号重试
            submitToChannel(refundNo);
            record = requireByRefundNo(refundNo);
        }
        log.info("退款审核完成: refundNo={}, approved={}, status={}, operatorId={}",
                refundNo, approved, record == null ? null : record.getStatus(), operatorId);
        return toVO(record);
    }

    @Override
    public RefundVO detailForMember(Long memberId, Long storeId, String orderNo) {
        TradeOrder order = requireOwned(memberId, storeId, orderNo);
        RefundRecord record = findLatestRefund(order.getId());
        if (record == null) {
            throw new BizException(ErrorCode.REFUND_RECORD_NOT_FOUND);
        }
        return RefundAssembler.toVO(record, order);
    }

    @Override
    public PageResult<RefundVO> pageForAdmin(Long storeId, Long current, Long size, Integer status) {
        IPage<RefundRecord> page = refundRecordMapper.pageByStore(new Page<>(current, size), storeId, status);
        List<Long> orderIds = page.getRecords().stream().map(RefundRecord::getOrderId)
                .distinct().collect(Collectors.toList());
        Map<Long, TradeOrder> orders = orderIds.isEmpty() ? Collections.emptyMap()
                : tradeOrderMapper.selectBatchIds(orderIds).stream()
                .collect(Collectors.toMap(TradeOrder::getId, Function.identity(), (left, right) -> left));
        Map<Long, TradeOrder> finalOrders = orders;
        List<RefundVO> records = page.getRecords().stream()
                .map(record -> RefundAssembler.toVO(record, finalOrders.get(record.getOrderId())))
                .collect(Collectors.toList());
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(), records);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void handleRefundNotify(PayNotifyResult notify) {
        if (notify == null || !StringUtils.hasText(notify.getOutRefundNo())) {
            throw new BizException(ErrorCode.PAY_NOTIFY_INVALID, "退款通知缺少退款单号");
        }
        RefundRecord record = refundRecordMapper.selectOne(new LambdaQueryWrapper<RefundRecord>()
                .eq(RefundRecord::getRefundNo, notify.getOutRefundNo()));
        if (record == null) {
            log.warn("退款通知找不到本地退款单，仅应答: outRefundNo={}", notify.getOutRefundNo());
            return;
        }
        if (notify.getRefundAmount() != null
                && notify.getRefundAmount().compareTo(record.getRefundAmount()) != 0) {
            throw new BizException(ErrorCode.ORDER_PAY_AMOUNT_INVALID,
                    "退款通知金额与本地退款单不一致: " + notify.getOutRefundNo());
        }
        String status = notify.getRefundStatus() == null ? "" : notify.getRefundStatus();
        if ("SUCCESS".equals(status)) {
            completeSuccess(record.getRefundNo(), notify.getChannelRefundNo(), "SUCCESS", true);
        } else if ("ABNORMAL".equals(status) || "CLOSED".equals(status)) {
            markAbnormal(record.getRefundNo(), notify.getChannelRefundNo(), status);
        } else {
            updateChannelInfo(record.getRefundNo(), notify.getChannelRefundNo(), status);
        }
    }

    @Override
    public int compensatePendingRefunds() {
        LocalDateTime cutoff = LocalDateTime.now().minusSeconds(COMPENSATE_MIN_AGE_SECONDS);
        List<RefundRecord> pending = refundRecordMapper.selectList(new LambdaQueryWrapper<RefundRecord>()
                .eq(RefundRecord::getStatus, STATUS_PROCESSING)
                .lt(RefundRecord::getUpdateTime, cutoff)
                .orderByAsc(RefundRecord::getUpdateTime)
                .last("LIMIT " + COMPENSATE_BATCH_SIZE));
        int changed = 0;
        for (RefundRecord record : pending) {
            try {
                RefundQueryResult query = payGateway.queryRefund(record.getRefundNo());
                String status = query.getRefundStatus() == null ? "" : query.getRefundStatus();
                if ("NOT_EXIST".equals(status)) {
                    submitToChannel(record.getRefundNo());
                    changed++;
                } else if ("SUCCESS".equals(status)) {
                    if (completeSuccess(record.getRefundNo(), query.getChannelRefundNo(), "SUCCESS", false)) {
                        changed++;
                    }
                } else if ("ABNORMAL".equals(status) || "CLOSED".equals(status)) {
                    if (markAbnormal(record.getRefundNo(), query.getChannelRefundNo(), status)) {
                        changed++;
                    }
                } else {
                    updateChannelInfo(record.getRefundNo(), query.getChannelRefundNo(), status);
                }
            } catch (RuntimeException e) {
                log.warn("退款补偿跳过: refundNo={}, reason={}", record.getRefundNo(), e.getMessage());
            }
        }
        return changed;
    }

    private RefundVO apply(String orderNo, RefundApplyDTO dto, boolean merchantInitiated,
                           OperatorTypeEnum operatorType, Long operatorId) {
        RefundRecord record = tx().execute(status ->
                applyLocal(orderNo, dto, merchantInitiated, operatorType, operatorId));
        if (record == null) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "退款申请处理失败");
        }
        boolean direct = Integer.valueOf(STATUS_PROCESSING).equals(record.getStatus());
        if (direct) {
            submitToChannel(record.getRefundNo());
            record = requireByRefundNo(record.getRefundNo());
        }
        log.info("退款申请已提交: refundNo={}, orderNo={}, direct={}, status={}",
                record.getRefundNo(), orderNo, direct, record.getStatus());
        return toVO(record);
    }

    private RefundRecord applyLocal(String orderNo, RefundApplyDTO dto, boolean merchantInitiated,
                                    OperatorTypeEnum operatorType, Long operatorId) {
        TradeOrder order = requireByOrderNo(orderNo);
        OrderStatusEnum from = OrderStatusEnum.of(order.getStatus());
        // 迁移表里 PAID 只能进 REFUNDING；制作前直接退款在同一事务内继续推进到 REFUND_PROCESSING，
        // 审核中则停在 REFUNDING 等后台审核，渠道结果由回调/补偿任务确认。
        if (!OrderStatusTransition.canTransition(from, OrderStatusEnum.REFUNDING)) {
            throw new BizException(ErrorCode.REFUND_NOT_ALLOWED,
                    "当前状态不支持退款：" + (from == null ? order.getStatus() : from.getDescription()));
        }
        if (hasDeposit(order) && !merchantInitiated) {
            throw new BizException(ErrorCode.REFUND_DEPOSIT_MERCHANT_ONLY);
        }
        PaymentRecord payment = requireSuccessPayment(order);
        if (findActiveRefund(order.getId()) != null) {
            throw new BizException(ErrorCode.REFUND_ALREADY_APPLIED);
        }
        BigDecimal refundAmount = RefundAmountResolver.refundable(
                payment.getPayAmount(), sumRefunded(order.getId()));
        if (refundAmount.signum() <= 0) {
            throw new BizException(ErrorCode.REFUND_AMOUNT_INVALID, "该订单没有可退金额");
        }
        String reason = dto == null || !StringUtils.hasText(dto.getReason())
                ? (merchantInitiated ? "商家无法履约，主动退还" : "顾客申请退款")
                : trim(dto.getReason());
        RefundRecord record = new RefundRecord();
        record.setRefundNo(generateRefundNo());
        record.setOrderId(order.getId());
        record.setPaymentId(payment.getId());
        record.setRefundAmount(refundAmount);
        record.setReason(reason);
        record.setStatus(STATUS_PENDING);
        record.setChannelRefundNo("");
        record.setChannelStatus("");
        boolean direct = from == OrderStatusEnum.PAID;
        String remark = (merchantInitiated ? "商家主动发起退款" : "顾客申请退款")
                + "，金额 " + refundAmount.toPlainString() + " 元；原因：" + reason;
        // 先用订单状态的 CAS 抢占退款资格：并发重复申请只有一个能成功
        orderService.transition(order.getStoreId(), order.getOrderNo(), OrderStatusEnum.REFUNDING.name(),
                trim(remark), operatorType, operatorId);
        try {
            refundRecordMapper.insert(record);
        } catch (DuplicateKeyException e) {
            throw new BizException(ErrorCode.REFUND_ALREADY_APPLIED, "退款申请并发冲突，请重试", e);
        }
        if (direct) {
            LambdaUpdateWrapper<RefundRecord> update = new LambdaUpdateWrapper<RefundRecord>()
                    .eq(RefundRecord::getId, record.getId())
                    .eq(RefundRecord::getStatus, STATUS_PENDING)
                    .set(RefundRecord::getStatus, STATUS_PROCESSING)
                    .set(RefundRecord::getAuditUserId, operatorId);
            if (refundRecordMapper.update(null, update) != 1) {
                throw new BizException(ErrorCode.REFUND_STATUS_INVALID, "退款单状态已变更，请重试");
            }
            orderService.transition(order.getStoreId(), order.getOrderNo(),
                    OrderStatusEnum.REFUND_PROCESSING.name(),
                    "制作前退款自动受理，金额 " + refundAmount.toPlainString() + " 元",
                    operatorType, operatorId);
            record.setStatus(STATUS_PROCESSING);
            record.setAuditUserId(operatorId);
        }
        return record;
    }

    private RefundRecord auditLocal(Long storeId, String refundNo, RefundAuditDTO dto,
                                    Long operatorId, boolean approved) {
        RefundRecord record = requireByRefundNo(refundNo);
        if (!Integer.valueOf(STATUS_PENDING).equals(record.getStatus())) {
            throw new BizException(ErrorCode.REFUND_STATUS_INVALID, "仅待审核的退款单可审核");
        }
        TradeOrder order = requireByStore(storeId, requireOrder(record).getOrderNo());
        if (!OrderStatusEnum.REFUNDING.name().equals(order.getStatus())) {
            throw new BizException(ErrorCode.REFUND_STATUS_INVALID, "订单当前不在退款审核态");
        }
        int targetStatus = approved ? STATUS_PROCESSING : STATUS_REJECTED;
        LambdaUpdateWrapper<RefundRecord> update = new LambdaUpdateWrapper<RefundRecord>()
                .eq(RefundRecord::getId, record.getId())
                .eq(RefundRecord::getStatus, STATUS_PENDING)
                .set(RefundRecord::getStatus, targetStatus)
                .set(RefundRecord::getAuditUserId, operatorId);
        if (refundRecordMapper.update(null, update) == 0) {
            throw new BizException(ErrorCode.REFUND_STATUS_INVALID, "退款单已被其他审核人处理");
        }
        OrderStatusEnum target = approved ? OrderStatusEnum.REFUND_PROCESSING : OrderStatusEnum.ACCEPTED;
        String remark = dto != null && StringUtils.hasText(dto.getRemark())
                ? dto.getRemark() : (approved ? "退款审核通过，提交渠道退款" : "退款审核驳回");
        // 订单状态 CAS 成功后才继续；渠道调用在事务提交后由调用方执行
        orderService.transition(storeId, order.getOrderNo(), target.name(), trim(remark),
                OperatorTypeEnum.ADMIN, operatorId);
        record.setStatus(targetStatus);
        record.setAuditUserId(operatorId);
        return record;
    }

    /**
     * 用已持久化的退款单号向渠道发起退款；任何异常都留在退款中，由 compensation 任务重试。
     */
    private void submitToChannel(String refundNo) {
        RefundRecord record = requireByRefundNo(refundNo);
        if (!Integer.valueOf(STATUS_PROCESSING).equals(record.getStatus())) {
            return;
        }
        TradeOrder order = tradeOrderMapper.selectById(record.getOrderId());
        PaymentRecord payment = record.getPaymentId() == null
                ? null : paymentRecordMapper.selectById(record.getPaymentId());
        if (order == null || payment == null) {
            log.error("退款缺少订单或支付流水，转异常: refundNo={}, orderId={}", refundNo, record.getOrderId());
            markAbnormal(refundNo, null, "ABNORMAL");
            return;
        }
        RefundOrder refundOrder = new RefundOrder();
        refundOrder.setRefundNo(record.getRefundNo());
        refundOrder.setOutTradeNo(order.getOrderNo());
        refundOrder.setTradeNo(payment.getTradeNo());
        refundOrder.setRefundAmount(record.getRefundAmount());
        refundOrder.setTotalAmount(payment.getPayAmount());
        refundOrder.setReason(record.getReason());
        try {
            RefundResult result = payGateway.refund(refundOrder);
            if (result == null) {
                log.warn("渠道退款未返回结果，留待补偿任务: refundNo={}", refundNo);
                return;
            }
            String channelStatus = StringUtils.hasText(result.getRefundStatus())
                    ? result.getRefundStatus()
                    : (Boolean.TRUE.equals(result.getSuccess()) ? "PROCESSING" : "ABNORMAL");
            if ("SUCCESS".equals(channelStatus)) {
                completeSuccess(refundNo, result.getChannelRefundNo(), channelStatus, false);
            } else if ("ABNORMAL".equals(channelStatus) || "CLOSED".equals(channelStatus)) {
                markAbnormal(refundNo, result.getChannelRefundNo(), channelStatus);
            } else {
                updateChannelInfo(refundNo, result.getChannelRefundNo(), channelStatus);
            }
        } catch (RuntimeException e) {
            // 网络超时/渠道暂时不可用不能本地回滚：本地已是退款中，补偿任务用同一退款单号幂等重试
            log.warn("渠道退款受理未确认，留待补偿任务重试: refundNo={}, reason={}", refundNo, e.getMessage());
        }
    }

    private boolean completeSuccess(String refundNo, String channelRefundNo, String channelStatus,
                                    boolean fromNotify) {
        Boolean changed = tx().execute(status -> {
            RefundRecord record = requireByRefundNo(refundNo);
            if (Integer.valueOf(STATUS_REFUNDED).equals(record.getStatus())) {
                return false;
            }
            if (!Integer.valueOf(STATUS_PROCESSING).equals(record.getStatus())) {
                log.warn("退款单非退款中状态，忽略成功确认: refundNo={}, status={}",
                        refundNo, record.getStatus());
                return false;
            }
            LocalDateTime now = LocalDateTime.now();
            LambdaUpdateWrapper<RefundRecord> update = new LambdaUpdateWrapper<RefundRecord>()
                    .eq(RefundRecord::getId, record.getId())
                    .eq(RefundRecord::getStatus, STATUS_PROCESSING)
                    .set(RefundRecord::getStatus, STATUS_REFUNDED)
                    .set(RefundRecord::getChannelStatus, StringUtils.hasText(channelStatus)
                            ? channelStatus : "SUCCESS")
                    .set(RefundRecord::getRefundTime, now)
                    .set(RefundRecord::getNotifyTime, now);
            if (StringUtils.hasText(channelRefundNo)) {
                update.set(RefundRecord::getChannelRefundNo, channelRefundNo);
            }
            if (refundRecordMapper.update(null, update) == 0) {
                return false;
            }
            record.setStatus(STATUS_REFUNDED);
            record.setRefundTime(now);
            record.setNotifyTime(now);
            TradeOrder order = tradeOrderMapper.selectById(record.getOrderId());
            if (order != null) {
                OrderStatusEnum current = OrderStatusEnum.of(order.getStatus());
                if (current == OrderStatusEnum.REFUND_PROCESSING) {
                    orderService.transition(order.getStoreId(), order.getOrderNo(),
                            OrderStatusEnum.REFUNDED.name(),
                            "渠道退款成功，退款单 " + refundNo, OperatorTypeEnum.SYSTEM, null);
                } else if (current != OrderStatusEnum.REFUNDED) {
                    log.warn("退款成功但订单状态不是退款处理中: orderNo={}, status={}",
                            order.getOrderNo(), order.getStatus());
                }
                balanceService.refundForOrder(order.getMemberId(), order.getOrderNo(),
                        order.getBalanceAmount());
            }
            log.info("退款成功确认: refundNo={}, channelRefundNo={}, notify={}",
                    refundNo, channelRefundNo, fromNotify);
            return true;
        });
        return Boolean.TRUE.equals(changed);
    }

    private boolean markAbnormal(String refundNo, String channelRefundNo, String channelStatus) {
        Boolean changed = tx().execute(status -> {
            RefundRecord record = requireByRefundNo(refundNo);
            if (Integer.valueOf(STATUS_ABNORMAL).equals(record.getStatus())) {
                return false;
            }
            if (!Integer.valueOf(STATUS_PROCESSING).equals(record.getStatus())) {
                return false;
            }
            LocalDateTime now = LocalDateTime.now();
            LambdaUpdateWrapper<RefundRecord> update = new LambdaUpdateWrapper<RefundRecord>()
                    .eq(RefundRecord::getId, record.getId())
                    .eq(RefundRecord::getStatus, STATUS_PROCESSING)
                    .set(RefundRecord::getStatus, STATUS_ABNORMAL)
                    .set(RefundRecord::getChannelStatus, StringUtils.hasText(channelStatus)
                            ? channelStatus : "ABNORMAL")
                    .set(RefundRecord::getNotifyTime, now);
            if (StringUtils.hasText(channelRefundNo)) {
                update.set(RefundRecord::getChannelRefundNo, channelRefundNo);
            }
            if (refundRecordMapper.update(null, update) == 0) {
                return false;
            }
            TradeOrder order = tradeOrderMapper.selectById(record.getOrderId());
            if (order != null && OrderStatusEnum.REFUND_PROCESSING.name().equals(order.getStatus())) {
                orderService.transition(order.getStoreId(), order.getOrderNo(),
                        OrderStatusEnum.REFUND_ABNORMAL.name(),
                        "渠道退款异常(" + channelStatus + ")，退款单 " + refundNo,
                        OperatorTypeEnum.SYSTEM, null);
            }
            log.warn("退款异常确认: refundNo={}, channelRefundNo={}, channelStatus={}",
                    refundNo, channelRefundNo, channelStatus);
            return true;
        });
        return Boolean.TRUE.equals(changed);
    }

    private void updateChannelInfo(String refundNo, String channelRefundNo, String channelStatus) {
        tx().executeWithoutResult(status -> {
            LambdaUpdateWrapper<RefundRecord> update = new LambdaUpdateWrapper<RefundRecord>()
                    .eq(RefundRecord::getRefundNo, refundNo)
                    .eq(RefundRecord::getStatus, STATUS_PROCESSING)
                    .set(RefundRecord::getNotifyTime, LocalDateTime.now());
            if (StringUtils.hasText(channelRefundNo)) {
                update.set(RefundRecord::getChannelRefundNo, channelRefundNo);
            }
            if (StringUtils.hasText(channelStatus)) {
                update.set(RefundRecord::getChannelStatus, channelStatus);
            }
            refundRecordMapper.update(null, update);
        });
    }

    private TransactionTemplate tx() {
        return new TransactionTemplate(transactionManager);
    }

    private PaymentRecord requireSuccessPayment(TradeOrder order) {
        PaymentRecord payment = paymentRecordMapper.selectOne(new LambdaQueryWrapper<PaymentRecord>()
                .eq(PaymentRecord::getOutTradeNo, order.getOrderNo()));
        if (payment == null || !Integer.valueOf(PAY_STATUS_SUCCESS).equals(payment.getStatus())) {
            throw new BizException(ErrorCode.PAYMENT_RECORD_NOT_FOUND, "订单没有已成功的支付流水");
        }
        return payment;
    }

    private RefundRecord findActiveRefund(Long orderId) {
        return refundRecordMapper.selectOne(new LambdaQueryWrapper<RefundRecord>()
                .eq(RefundRecord::getOrderId, orderId)
                .in(RefundRecord::getStatus, Arrays.asList(STATUS_PENDING, STATUS_PROCESSING,
                        STATUS_REFUNDED, STATUS_ABNORMAL))
                .last("LIMIT 1"));
    }

    private RefundRecord findLatestRefund(Long orderId) {
        return refundRecordMapper.selectOne(new LambdaQueryWrapper<RefundRecord>()
                .eq(RefundRecord::getOrderId, orderId)
                .orderByDesc(RefundRecord::getCreateTime)
                .last("LIMIT 1"));
    }

    private BigDecimal sumRefunded(Long orderId) {
        return refundRecordMapper.selectList(new LambdaQueryWrapper<RefundRecord>()
                .eq(RefundRecord::getOrderId, orderId)
                .eq(RefundRecord::getStatus, STATUS_REFUNDED))
                .stream().map(RefundRecord::getRefundAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private RefundRecord requireByRefundNo(String refundNo) {
        RefundRecord record = refundRecordMapper.selectOne(new LambdaQueryWrapper<RefundRecord>()
                .eq(RefundRecord::getRefundNo, refundNo));
        if (record == null) {
            throw new BizException(ErrorCode.REFUND_RECORD_NOT_FOUND);
        }
        return record;
    }

    private TradeOrder requireOrder(RefundRecord record) {
        TradeOrder order = tradeOrderMapper.selectById(record.getOrderId());
        if (order == null) {
            throw new BizException(ErrorCode.ORDER_NOT_FOUND);
        }
        return order;
    }

    private TradeOrder requireByOrderNo(String orderNo) {
        TradeOrder order = tradeOrderMapper.selectOne(new LambdaQueryWrapper<TradeOrder>()
                .eq(TradeOrder::getOrderNo, orderNo));
        if (order == null) {
            throw new BizException(ErrorCode.ORDER_NOT_FOUND);
        }
        return order;
    }

    private TradeOrder requireByStore(Long storeId, String orderNo) {
        TradeOrder order = tradeOrderMapper.selectOne(new LambdaQueryWrapper<TradeOrder>()
                .eq(TradeOrder::getOrderNo, orderNo));
        if (order == null || !storeId.equals(order.getStoreId())) {
            throw new BizException(ErrorCode.ORDER_NOT_FOUND);
        }
        return order;
    }

    private TradeOrder requireOwned(Long memberId, Long storeId, String orderNo) {
        TradeOrder order = requireByStore(storeId, orderNo);
        if (!memberId.equals(order.getMemberId())) {
            throw new BizException(ErrorCode.ORDER_ACCESS_DENIED);
        }
        return order;
    }

    private RefundVO toVO(RefundRecord record) {
        return RefundAssembler.toVO(record, tradeOrderMapper.selectById(record.getOrderId()));
    }

    private static boolean hasDeposit(TradeOrder order) {
        return order.getDepositAmount() != null && order.getDepositAmount().signum() > 0;
    }

    private static String trim(String value) {
        String text = value == null ? "" : value;
        return text.length() > MAX_REMARK_LENGTH ? text.substring(0, MAX_REMARK_LENGTH) : text;
    }

    private static String generateRefundNo() {
        return "RF" + LocalDateTime.now().format(REFUND_NO_FORMATTER)
                + UUID.randomUUID().toString().replace("-", "")
                .substring(0, 6).toUpperCase(Locale.ROOT);
    }
}
