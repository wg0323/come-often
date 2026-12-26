package com.comeoften.balance.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.comeoften.common.BizException;
import com.comeoften.common.ErrorCode;
import com.comeoften.common.PageResult;
import com.comeoften.framework.config.BalanceProperties;
import com.comeoften.balance.constant.BalanceBizType;
import com.comeoften.balance.constant.BalanceChangeType;
import com.comeoften.balance.util.BalanceAssembler;
import com.comeoften.balance.dto.BalanceRechargeDTO;
import com.comeoften.balance.entity.BalanceRecord;
import com.comeoften.balance.entity.MemberBalance;
import com.comeoften.balance.entity.RechargeOrder;
import com.comeoften.balance.mapper.BalanceRecordMapper;
import com.comeoften.balance.mapper.MemberBalanceMapper;
import com.comeoften.balance.mapper.RechargeOrderMapper;
import com.comeoften.balance.service.BalanceService;
import com.comeoften.balance.constant.BalanceBizConstant;
import com.comeoften.balance.util.BalanceGiftCalculator;
import com.comeoften.balance.vo.BalanceAccountVO;
import com.comeoften.balance.vo.BalanceRechargeVO;
import com.comeoften.balance.vo.BalanceRecordVO;
import com.comeoften.framework.integration.pay.PayChannel;
import com.comeoften.framework.integration.pay.PayGateway;
import com.comeoften.framework.integration.pay.SimControlClient;
import com.comeoften.framework.integration.pay.model.CloseOrderOutcome;
import com.comeoften.framework.integration.pay.model.OrderQueryResult;
import com.comeoften.framework.integration.pay.model.PayNotifyResult;
import com.comeoften.framework.integration.pay.model.PayOrder;
import com.comeoften.framework.integration.pay.model.PrepayResult;
import com.comeoften.member.entity.Member;
import com.comeoften.member.mapper.MemberMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 会员储值实现。
 *
 * <p>三个不变量：① 余额只能通过带条件的 UPDATE 变动；② 每次变动在同一事务写一条流水；
 * ③ 同一 {@code biz_id} 只入账一次（唯一索引兜底）。扣减发生在下单事务内而不是支付成功时：
 * 余额是支付手段，不是优惠，下单未付时已经把「这笔钱」从可用余额里划走了；取消 / 超时写
 * {@code #ROLLBACK}、整单退款写 {@code #REFUND} 冲销。</p>
 *
 * <p>充值走微信支付预下单 + 异步回调入账：先创建 {@code recharge_order(0-待支付)}，回调校验金额后
 * CAS 置已支付并写本金 / 赠送两条幂等流水；重复回调不会重复加钱。渠道调用在数据库事务外，
 * 回调丢失或取消/超时由支付补偿任务查单、关单兜底。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BalanceServiceImpl implements BalanceService {

    private static final int AMOUNT_SCALE = 2;

    private static final int MAX_FRACTION_SCALE = 2;

    private static final long PAGE_MAX_SIZE = 50L;

    private static final int RECHARGE_PENDING = 0;

    private static final int RECHARGE_PAID = 1;

    private static final int RECHARGE_CLOSED = 2;

    private static final long COMPENSATE_MIN_AGE_SECONDS = 30L;

    private static final int COMPENSATE_BATCH_SIZE = 200;

    private static final DateTimeFormatter RECHARGE_NO_FORMATTER =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final MemberBalanceMapper memberBalanceMapper;

    private final BalanceRecordMapper balanceRecordMapper;

    private final RechargeOrderMapper rechargeOrderMapper;

    private final MemberMapper memberMapper;

    private final BalanceProperties balanceProperties;

    private final PayGateway payGateway;

    private final SimControlClient simControlClient;

    private final PlatformTransactionManager transactionManager;

    @Value("${comeoften.order.pay-timeout-seconds:900}")
    private long payTimeoutSeconds;

    @Override
    public BalanceAccountVO account(Long memberId) {
        return BalanceAssembler.toAccountVO(memberBalanceMapper.selectByMemberId(memberId),
                balanceProperties);
    }

    @Override
    public BalanceRechargeVO recharge(Long memberId, BalanceRechargeDTO dto) {
        BigDecimal amount = validateAmount(dto == null ? null : dto.getAmount());
        BigDecimal gift = BalanceGiftCalculator.giftOf(amount, balanceProperties.giftTiers());
        String openid = requireMemberOpenid(memberId);
        LocalDateTime now = LocalDateTime.now();
        RechargeOrder order = new RechargeOrder();
        order.setRechargeNo(generateRechargeNo());
        order.setMemberId(memberId);
        order.setAmount(amount);
        order.setGiftAmount(gift);
        order.setStatus(RECHARGE_PENDING);
        order.setPayChannel(PayChannel.WXPAY_V3);
        order.setTradeNo("");
        order.setExpireTime(now.plusSeconds(payTimeoutSeconds));
        rechargeOrderMapper.insert(order);
        try {
            PrepayResult prepay = payGateway.prepay(buildRechargePayOrder(order, openid));
            BalanceRechargeVO vo = toRechargeVO(order, prepay.getPayParams());
            log.info("储值充值预下单成功: memberId={}, rechargeNo={}, amount={}, gift={}",
                    memberId, order.getRechargeNo(), amount, gift);
            return vo;
        } catch (RuntimeException e) {
            markRechargeClosed(order.getRechargeNo(), null, "预下单失败");
            throw e;
        }
    }

    @Override
    public BalanceRechargeVO rechargeStatus(Long memberId, String rechargeNo) {
        RechargeOrder order = requireRechargeOrder(rechargeNo);
        if (!memberId.equals(order.getMemberId())) {
            throw new BizException(ErrorCode.ORDER_ACCESS_DENIED);
        }
        return toRechargeVO(order, null);
    }

    @Override
    public boolean isRechargeOrder(String rechargeNo) {
        return rechargeOrderMapper.selectByRechargeNo(rechargeNo) != null;
    }

    @Override
    public void applyRechargeNotify(PayNotifyResult notify) {
        if (notify == null || !StringUtils.hasText(notify.getOutTradeNo())) {
            throw new BizException(ErrorCode.PAY_NOTIFY_INVALID, "充值回调缺少充值单号");
        }
        RechargeOrder order = requireRechargeOrder(notify.getOutTradeNo());
        if (Integer.valueOf(RECHARGE_PAID).equals(order.getStatus())) {
            log.info("充值回调重复，已入账过: rechargeNo={}", order.getRechargeNo());
            return;
        }
        if (!Integer.valueOf(RECHARGE_PENDING).equals(order.getStatus())) {
            log.error("充值单已关闭但收到支付成功回调，请人工核对: rechargeNo={}", order.getRechargeNo());
            return;
        }
        if (!Boolean.TRUE.equals(notify.getSuccess())
                || notify.getPayAmount() == null
                || notify.getPayAmount().compareTo(order.getAmount()) != 0) {
            throw new BizException(ErrorCode.ORDER_PAY_AMOUNT_INVALID, "充值回调金额与服务端不一致");
        }
        creditRecharge(order, notify.getTradeNo(), notify.getPaidAt());
    }

    @Override
    public Object simulateRechargeSuccess(String rechargeNo) {
        RechargeOrder order = requireRechargeOrder(rechargeNo);
        if (Integer.valueOf(RECHARGE_PAID).equals(order.getStatus())) {
            return toRechargeVO(order, null);
        }
        int status = simControlClient.payOrder(rechargeNo);
        if (status == 404) {
            String openid = requireMemberOpenid(order.getMemberId());
            payGateway.prepay(buildRechargePayOrder(order, openid));
            status = simControlClient.payOrder(rechargeNo);
        }
        if (status < 200 || status >= 300) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "仿真网关推进充值支付失败，HTTP " + status);
        }
        long deadline = System.currentTimeMillis() + 5000L;
        while (System.currentTimeMillis() < deadline) {
            RechargeOrder latest = requireRechargeOrder(rechargeNo);
            if (Integer.valueOf(RECHARGE_PAID).equals(latest.getStatus())) {
                return toRechargeVO(latest, null);
            }
            try {
                Thread.sleep(100L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        throw new BizException(ErrorCode.SYSTEM_ERROR, "等待仿真网关充值回调超时");
    }

    @Override
    public int compensatePendingRecharges() {
        LocalDateTime cutoff = LocalDateTime.now().minusSeconds(COMPENSATE_MIN_AGE_SECONDS);
        List<RechargeOrder> pending = rechargeOrderMapper.selectList(
                new LambdaQueryWrapper<RechargeOrder>()
                        .eq(RechargeOrder::getStatus, RECHARGE_PENDING)
                        .lt(RechargeOrder::getCreateTime, cutoff)
                        .orderByAsc(RechargeOrder::getCreateTime)
                        .last("LIMIT " + COMPENSATE_BATCH_SIZE));
        int changed = 0;
        LocalDateTime now = LocalDateTime.now();
        for (RechargeOrder order : pending) {
            try {
                OrderQueryResult query = payGateway.queryOrder(order.getRechargeNo());
                String state = query.getTradeState() == null ? "" : query.getTradeState();
                if ("SUCCESS".equals(state)) {
                    if (query.getPayAmount() == null || query.getPayAmount().compareTo(order.getAmount()) != 0) {
                        log.error("充值单查单金额不一致，跳过入账: rechargeNo={}, queried={}",
                                order.getRechargeNo(), query.getPayAmount());
                        continue;
                    }
                    if (creditRecharge(order, query.getTradeNo(), query.getPaidAt())) {
                        changed++;
                    }
                    continue;
                }
                if (!order.getExpireTime().isAfter(now)) {
                    if ("NOTPAY".equals(state)) {
                        CloseOrderOutcome outcome = payGateway.closeOrder(order.getRechargeNo());
                        if (outcome == CloseOrderOutcome.ALREADY_PAID) {
                            OrderQueryResult paid = payGateway.queryOrder(order.getRechargeNo());
                            if ("SUCCESS".equals(paid.getTradeState())
                                    && creditRecharge(order, paid.getTradeNo(), paid.getPaidAt())) {
                                changed++;
                            }
                            continue;
                        }
                    }
                    if (markRechargeClosed(order.getRechargeNo(), order.getTradeNo(), "超时未支付关闭")) {
                        changed++;
                    }
                }
            } catch (RuntimeException e) {
                log.warn("充值单补偿跳过: rechargeNo={}, reason={}", order.getRechargeNo(), e.getMessage());
            }
        }
        return changed;
    }

    private boolean creditRecharge(RechargeOrder order, String tradeNo, LocalDateTime paidAt) {
        Boolean changed = tx().execute(status -> {
            RechargeOrder fresh = requireRechargeOrder(order.getRechargeNo());
            if (Integer.valueOf(RECHARGE_PAID).equals(fresh.getStatus())) {
                return false;
            }
            if (!Integer.valueOf(RECHARGE_PENDING).equals(fresh.getStatus())) {
                log.warn("充值单非待支付状态，跳过入账: rechargeNo={}, status={}",
                        fresh.getRechargeNo(), fresh.getStatus());
                return false;
            }
            LocalDateTime now = LocalDateTime.now();
            LambdaUpdateWrapper<RechargeOrder> update = new LambdaUpdateWrapper<RechargeOrder>()
                    .eq(RechargeOrder::getId, fresh.getId())
                    .eq(RechargeOrder::getStatus, RECHARGE_PENDING)
                    .set(RechargeOrder::getStatus, RECHARGE_PAID)
                    .set(RechargeOrder::getTradeNo, tradeNo == null ? "" : tradeNo)
                    .set(RechargeOrder::getPaidTime, paidAt == null ? now : paidAt)
                    .set(RechargeOrder::getNotifyTime, now);
            if (rechargeOrderMapper.update(null, update) == 0) {
                return false;
            }
            earnRecharge(fresh);
            return true;
        });
        return Boolean.TRUE.equals(changed);
    }

    private void earnRecharge(RechargeOrder order) {
        Long memberId = order.getMemberId();
        BigDecimal principal = BalanceAssembler.amount(order.getAmount());
        ensureAccount(memberId);
        if (memberBalanceMapper.addPrincipal(memberId, principal) == 0) {
            throw new BizException(ErrorCode.BALANCE_ACCOUNT_NOT_FOUND);
        }
        BigDecimal afterPrincipal = balanceOf(memberId);
        insertRecord(memberId, BalanceChangeType.RECHARGE, principal, afterPrincipal,
                BalanceBizType.RECHARGE, BalanceBizConstant.recharge(order.getRechargeNo()),
                "储值充值，单号 " + order.getRechargeNo());
        BigDecimal gift = BalanceAssembler.amount(order.getGiftAmount());
        if (gift.signum() > 0) {
            if (memberBalanceMapper.addGift(memberId, gift) == 0) {
                throw new BizException(ErrorCode.BALANCE_ACCOUNT_NOT_FOUND);
            }
            insertRecord(memberId, BalanceChangeType.GIFT, gift, balanceOf(memberId),
                    BalanceBizType.RECHARGE, BalanceBizConstant.rechargeGift(order.getRechargeNo()),
                    "充值赠送，单号 " + order.getRechargeNo());
        }
        log.info("储值充值入账成功: memberId={}, rechargeNo={}, amount={}, gift={}",
                memberId, order.getRechargeNo(), order.getAmount(), order.getGiftAmount());
    }

    private boolean markRechargeClosed(String rechargeNo, String tradeNo, String reason) {
        Boolean changed = tx().execute(status -> {
            RechargeOrder fresh = requireRechargeOrder(rechargeNo);
            if (!Integer.valueOf(RECHARGE_PENDING).equals(fresh.getStatus())) {
                return false;
            }
            LocalDateTime now = LocalDateTime.now();
            LambdaUpdateWrapper<RechargeOrder> update = new LambdaUpdateWrapper<RechargeOrder>()
                    .eq(RechargeOrder::getId, fresh.getId())
                    .eq(RechargeOrder::getStatus, RECHARGE_PENDING)
                    .set(RechargeOrder::getStatus, RECHARGE_CLOSED)
                    .set(RechargeOrder::getCloseTime, now);
            if (StringUtils.hasText(tradeNo)) {
                update.set(RechargeOrder::getTradeNo, tradeNo);
            }
            if (rechargeOrderMapper.update(null, update) == 0) {
                return false;
            }
            log.info("充值单已关闭: rechargeNo={}, reason={}", rechargeNo, reason);
            return true;
        });
        return Boolean.TRUE.equals(changed);
    }

    private PayOrder buildRechargePayOrder(RechargeOrder order, String openid) {
        PayOrder payOrder = new PayOrder();
        payOrder.setOutTradeNo(order.getRechargeNo());
        payOrder.setPayAmount(order.getAmount());
        payOrder.setSubject("come-often 储值充值");
        payOrder.setOpenid(openid);
        payOrder.setExpireTime(order.getExpireTime());
        return payOrder;
    }

    private BalanceRechargeVO toRechargeVO(RechargeOrder order, Map<String, String> payParams) {
        BalanceRechargeVO vo = new BalanceRechargeVO();
        vo.setRechargeNo(order.getRechargeNo());
        vo.setAmount(order.getAmount());
        vo.setGift(order.getGiftAmount());
        vo.setBalance(balanceOf(order.getMemberId()));
        vo.setPayChannel(order.getPayChannel());
        vo.setStatus(order.getStatus());
        vo.setPayParams(payParams);
        return vo;
    }

    private RechargeOrder requireRechargeOrder(String rechargeNo) {
        RechargeOrder order = rechargeOrderMapper.selectByRechargeNo(rechargeNo);
        if (order == null) {
            throw new BizException(ErrorCode.ORDER_NOT_FOUND, "充值单不存在：" + rechargeNo);
        }
        return order;
    }

    private String requireMemberOpenid(Long memberId) {
        Member member = memberMapper.selectById(memberId);
        if (member == null || !StringUtils.hasText(member.getOpenid())) {
            throw new BizException(ErrorCode.PARAM_INVALID, "会员缺少微信支付标识，请重新登录后再支付");
        }
        return member.getOpenid();
    }

    private TransactionTemplate tx() {
        return new TransactionTemplate(transactionManager);
    }

    @Override
    public PageResult<BalanceRecordVO> recordPage(Long memberId, Long current, Long size) {
        Page<BalanceRecord> page = new Page<>(Math.max(1L, current == null ? 1L : current),
                boundSize(size));
        IPage<BalanceRecord> result = balanceRecordMapper.selectPage(page,
                new LambdaQueryWrapper<BalanceRecord>()
                        .eq(BalanceRecord::getMemberId, memberId)
                        .orderByDesc(BalanceRecord::getCreateTime));
        List<BalanceRecordVO> records = result.getRecords().stream()
                .map(BalanceAssembler::toRecordVO).collect(Collectors.toList());
        return PageResult.of(result.getTotal(), result.getCurrent(), result.getSize(), records);
    }

    @Override
    public BigDecimal availableOf(Long memberId) {
        MemberBalance account = memberBalanceMapper.selectByMemberId(memberId);
        return account == null ? zero() : BalanceAssembler.amount(account.getBalance());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BigDecimal deductForOrder(Long memberId, String orderNo, BigDecimal amount) {
        if (memberId == null || orderNo == null || amount == null || amount.signum() <= 0) {
            return zero();
        }
        BigDecimal value = BalanceAssembler.amount(amount);
        String bizId = BalanceBizConstant.orderDeduct(orderNo);
        if (balanceRecordMapper.countByBiz(memberId, BalanceBizType.ORDER, bizId) > 0) {
            log.info("订单余额抵扣已存在，跳过重复扣减: orderNo={}", orderNo);
            return zero();
        }
        ensureAccount(memberId);
        if (memberBalanceMapper.deduct(memberId, value) == 0) {
            throw new BizException(ErrorCode.BALANCE_NOT_ENOUGH,
                    "储值余额不足 " + value.toPlainString() + " 元，请调整抵扣金额后重试");
        }
        BigDecimal balanceAfter = balanceOf(memberId);
        insertRecord(memberId, BalanceChangeType.CONSUME, value.negate(), balanceAfter,
                BalanceBizType.ORDER, bizId, "订单抵扣储值余额，订单号 " + orderNo);
        log.info("订单已抵扣储值余额: orderNo={}, amount={}, balanceAfter={}",
                orderNo, value, balanceAfter);
        return value;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void rollbackForOrder(Long memberId, String orderNo) {
        if (memberId == null || orderNo == null) {
            return;
        }
        BalanceRecord deduct = balanceRecordMapper.selectByBiz(memberId, BalanceBizType.ORDER,
                BalanceBizConstant.orderDeduct(orderNo));
        if (deduct == null) {
            return;
        }
        String rollbackBizId = BalanceBizConstant.orderRollback(orderNo);
        if (balanceRecordMapper.countByBiz(memberId, BalanceBizType.ORDER, rollbackBizId) > 0) {
            return;
        }
        BigDecimal amount = BalanceAssembler.amount(deduct.getChangeAmount()).abs();
        if (amount.signum() <= 0) {
            return;
        }
        if (memberBalanceMapper.restore(memberId, amount) == 0) {
            throw new BizException(ErrorCode.BALANCE_ACCOUNT_NOT_FOUND);
        }
        insertRecord(memberId, BalanceChangeType.ROLLBACK, amount, balanceOf(memberId),
                BalanceBizType.ORDER, rollbackBizId, "订单取消退回储值余额，订单号 " + orderNo);
        log.info("订单余额抵扣已回滚: orderNo={}, amount={}", orderNo, amount);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void refundForOrder(Long memberId, String orderNo, BigDecimal orderBalanceAmount) {
        if (memberId == null || orderNo == null || orderBalanceAmount == null
                || orderBalanceAmount.signum() <= 0) {
            return;
        }
        String bizId = BalanceBizConstant.orderRefund(orderNo);
        if (balanceRecordMapper.countByBiz(memberId, BalanceBizType.REFUND, bizId) > 0) {
            log.info("订单余额退款已存在，跳过重复退回: orderNo={}", orderNo);
            return;
        }
        BigDecimal amount = BalanceAssembler.amount(orderBalanceAmount);
        ensureAccount(memberId);
        if (memberBalanceMapper.restore(memberId, amount) == 0) {
            throw new BizException(ErrorCode.BALANCE_ACCOUNT_NOT_FOUND);
        }
        insertRecord(memberId, BalanceChangeType.REFUND, amount, balanceOf(memberId),
                BalanceBizType.REFUND, bizId, "订单退款退回储值余额，订单号 " + orderNo);
        log.info("订单退款已退回储值余额: orderNo={}, amount={}", orderNo, amount);
    }

    // ------------------------------------------------------------------ 私有逻辑

    private BigDecimal validateAmount(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new BizException(ErrorCode.BALANCE_RECHARGE_AMOUNT_INVALID);
        }
        BigDecimal value = amount.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        if (amount.stripTrailingZeros().scale() > MAX_FRACTION_SCALE) {
            throw new BizException(ErrorCode.BALANCE_RECHARGE_AMOUNT_INVALID, "充值金额最多两位小数");
        }
        if (value.compareTo(balanceProperties.getMinRecharge()) < 0
                || value.compareTo(balanceProperties.getMaxRecharge()) > 0) {
            throw new BizException(ErrorCode.BALANCE_RECHARGE_AMOUNT_INVALID,
                    "单笔充值金额需在 " + balanceProperties.getMinRecharge().toPlainString() + " ~ "
                            + balanceProperties.getMaxRecharge().toPlainString() + " 元之间");
        }
        return value;
    }

    /**
     * 账户不存在时补建，唯一索引 {@code uk_member_id} 兜住并发插入。
     */
    private void ensureAccount(Long memberId) {
        if (memberBalanceMapper.selectByMemberId(memberId) != null) {
            return;
        }
        MemberBalance created = new MemberBalance();
        created.setMemberId(memberId);
        created.setBalance(zero());
        created.setTotalRecharge(zero());
        created.setTotalGift(zero());
        created.setTotalConsume(zero());
        try {
            memberBalanceMapper.insert(created);
        } catch (DuplicateKeyException e) {
            log.info("储值账户并发创建，按已存在处理: memberId={}", memberId);
        }
    }

    private BigDecimal balanceOf(Long memberId) {
        MemberBalance account = memberBalanceMapper.selectByMemberId(memberId);
        return account == null ? zero() : BalanceAssembler.amount(account.getBalance());
    }

    private void insertRecord(Long memberId, String changeType, BigDecimal changeAmount,
                              BigDecimal balanceAfter, String bizType, String bizId, String remark) {
        BalanceRecord record = new BalanceRecord();
        record.setMemberId(memberId);
        record.setChangeType(changeType);
        record.setChangeAmount(BalanceAssembler.amount(changeAmount));
        record.setBalanceAfter(BalanceAssembler.amount(balanceAfter));
        record.setBizType(bizType);
        record.setBizId(bizId);
        record.setRemark(remark);
        balanceRecordMapper.insert(record);
    }

    private static String generateRechargeNo() {
        return "RC" + LocalDateTime.now().format(RECHARGE_NO_FORMATTER)
                + UUID.randomUUID().toString().replace("-", "")
                .substring(0, 6).toUpperCase(Locale.ROOT);
    }

    private static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(AMOUNT_SCALE);
    }

    private static long boundSize(Long size) {
        long value = size == null ? 10L : size;
        return Math.min(Math.max(1L, value), PAGE_MAX_SIZE);
    }
}
