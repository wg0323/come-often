package com.comeoften.payment.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.comeoften.balance.service.BalanceService;
import com.comeoften.common.BizException;
import com.comeoften.common.ErrorCode;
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
import com.comeoften.message.MessageProducer;
import com.comeoften.message.dto.MqEnvelope;
import com.comeoften.message.dto.OrderEventMessage;
import com.comeoften.order.constant.OrderStatusTransition;
import com.comeoften.order.dto.OrderPayDTO;
import com.comeoften.order.entity.OrderItem;
import com.comeoften.order.entity.OrderStatusLog;
import com.comeoften.order.entity.TradeOrder;
import com.comeoften.order.enums.OperatorTypeEnum;
import com.comeoften.order.enums.OrderStatusEnum;
import com.comeoften.order.mapper.OrderItemMapper;
import com.comeoften.order.mapper.OrderStatusLogMapper;
import com.comeoften.order.mapper.TradeOrderMapper;
import com.comeoften.order.util.OrderAmountCalculator;
import com.comeoften.order.util.OrderAssembler;
import com.comeoften.order.vo.OrderVO;
import com.comeoften.payment.entity.PaymentRecord;
import com.comeoften.payment.mapper.PaymentRecordMapper;
import com.comeoften.payment.service.PaymentService;
import com.comeoften.common.constant.RabbitConstant;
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
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Map;
import java.util.UUID;

/**
 * 支付编排：预下单返回调起参数、回调/查单统一入账、支付补偿与取消前关单。
 *
 * <p>入账仍只经过 {@link #applySuccess(PayNotifyResult)}：按 out_trade_no 幂等、唯一索引兜底并发插入、
 * 状态迁移带旧状态条件；支付成功消息经本地消息表投递。渠道 HTTP 调用不放在数据库事务内，
 * 查单补偿的写入通过 {@link TransactionTemplate} 开启短事务。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {

    private static final int PAY_STATUS_SUCCESS = 1;

    private static final String EVENT_PAY_SUCCESS = "TRANSACTION.SUCCESS";

    private static final long PAY_CALLBACK_TIMEOUT_MS = 5000L;

    private static final long PAY_CALLBACK_POLL_INTERVAL_MS = 100L;

    private static final long COMPENSATE_MIN_AGE_SECONDS = 30L;

    private static final int COMPENSATE_BATCH_SIZE = 200;

    private final TradeOrderMapper tradeOrderMapper;

    private final PaymentRecordMapper paymentRecordMapper;

    private final OrderItemMapper orderItemMapper;

    private final OrderStatusLogMapper orderStatusLogMapper;

    private final PayGateway payGateway;

    private final SimControlClient simControlClient;

    private final MemberMapper memberMapper;

    private final BalanceService balanceService;

    private final MessageProducer messageProducer;

    private final PlatformTransactionManager transactionManager;

    @Value("${comeoften.order.pay-timeout-seconds:900}")
    private long payTimeoutSeconds;

    @Override
    public OrderVO prepay(Long memberId, Long storeId, String orderNo, OrderPayDTO dto) {
        TradeOrder order = requireOwned(memberId, storeId, orderNo);
        OrderStatusEnum current = OrderStatusEnum.of(order.getStatus());
        if (current == OrderStatusEnum.PAID || current == OrderStatusEnum.ACCEPTED
                || current == OrderStatusEnum.READY || current == OrderStatusEnum.COMPLETED
                || current == OrderStatusEnum.REFUNDING || current == OrderStatusEnum.REFUND_PROCESSING
                || current == OrderStatusEnum.REFUNDED || current == OrderStatusEnum.REFUND_ABNORMAL) {
            return toVO(order);
        }
        OrderStatusTransition.assertAllowed(current, OrderStatusEnum.PAID);
        BigDecimal due = OrderAmountCalculator.firstPayment(order.getPayAmount(), order.getDepositAmount());
        if (dto != null && dto.getPayAmount() != null && dto.getPayAmount().compareTo(due) != 0) {
            throw new BizException(ErrorCode.ORDER_PAY_AMOUNT_INVALID,
                    "本次应付 " + due.toPlainString() + " 元");
        }
        LocalDateTime expireTime = order.getCreateTime() == null
                ? LocalDateTime.now().plusSeconds(payTimeoutSeconds)
                : order.getCreateTime().plusSeconds(payTimeoutSeconds);
        if (!expireTime.isAfter(LocalDateTime.now())) {
            OrderVO paid = trySyncPaid(orderNo);
            if (paid != null) {
                return paid;
            }
            throw new BizException(ErrorCode.ORDER_STATUS_INVALID, "订单已超时，请重新下单");
        }
        PayOrder payOrder = buildPayOrder(order, due);
        payOrder.setExpireTime(expireTime);
        try {
            PrepayResult result = payGateway.prepay(payOrder);
            OrderVO vo = toVO(order);
            vo.setPayParams(result.getPayParams());
            log.info("微信支付预下单完成，等待异步回调入账: orderNo={}, prepayId={}",
                    orderNo, result.getPrepayId());
            return vo;
        } catch (BizException e) {
            // 重复点击或回调丢失时渠道已支付：查单确认后直接幂等入账，而不是报下单失败
            OrderVO paid = trySyncPaid(orderNo);
            if (paid != null) {
                return paid;
            }
            throw e;
        }
    }

    @Override
    public Object simulateSuccess(String orderNo) {
        TradeOrder order = findByOrderNo(orderNo);
        if (order == null) {
            return balanceService.simulateRechargeSuccess(orderNo);
        }
        PaymentRecord existing = findRecord(orderNo);
        if (existing != null && Integer.valueOf(PAY_STATUS_SUCCESS).equals(existing.getStatus())) {
            return toVO(order);
        }
        int status = simControlClient.payOrder(orderNo);
        if (status == 404) {
            BigDecimal due = OrderAmountCalculator.firstPayment(order.getPayAmount(), order.getDepositAmount());
            PayOrder payOrder = buildPayOrder(order, due);
            payOrder.setExpireTime(LocalDateTime.now().plusSeconds(payTimeoutSeconds));
            payGateway.prepay(payOrder);
            status = simControlClient.payOrder(orderNo);
        }
        if (status < 200 || status >= 300) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "仿真网关推进支付失败，HTTP " + status);
        }
        return awaitPaid(orderNo);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public OrderVO applyPayNotify(PayNotifyResult notify) {
        if (notify == null || !StringUtils.hasText(notify.getOutTradeNo())) {
            throw new BizException(ErrorCode.PAY_NOTIFY_INVALID, "支付回调缺少订单号");
        }
        TradeOrder order = findByOrderNo(notify.getOutTradeNo());
        if (order == null) {
            if (balanceService.isRechargeOrder(notify.getOutTradeNo())) {
                balanceService.applyRechargeNotify(notify);
                return null;
            }
            throw new BizException(ErrorCode.ORDER_NOT_FOUND, "订单不存在：" + notify.getOutTradeNo());
        }
        return applySuccess(notify);
    }

    @Override
    public boolean closeChannelForCancel(String orderNo) {
        TradeOrder order = findByOrderNo(orderNo);
        if (order == null || !OrderStatusEnum.CREATED.name().equals(order.getStatus())) {
            return true;
        }
        CloseOrderOutcome outcome = payGateway.closeOrder(orderNo);
        if (outcome != CloseOrderOutcome.ALREADY_PAID) {
            return true;
        }
        OrderQueryResult query = payGateway.queryOrder(orderNo);
        if (!"SUCCESS".equals(query.getTradeState())) {
            log.warn("渠道关单返回已支付但查单未成功，暂不取消: orderNo={}, tradeState={}",
                    orderNo, query.getTradeState());
            return false;
        }
        applySyncedPayment(query);
        return false;
    }

    @Override
    public int compensatePendingOrders() {
        LocalDateTime cutoff = LocalDateTime.now().minusSeconds(COMPENSATE_MIN_AGE_SECONDS);
        java.util.List<TradeOrder> pending = tradeOrderMapper.selectList(new LambdaQueryWrapper<TradeOrder>()
                .eq(TradeOrder::getStatus, OrderStatusEnum.CREATED.name())
                .lt(TradeOrder::getCreateTime, cutoff)
                .orderByAsc(TradeOrder::getCreateTime)
                .last("LIMIT " + COMPENSATE_BATCH_SIZE));
        int changed = 0;
        for (TradeOrder order : pending) {
            try {
                OrderQueryResult query = payGateway.queryOrder(order.getOrderNo());
                if ("SUCCESS".equals(query.getTradeState())) {
                    applySyncedPayment(query);
                    changed++;
                }
            } catch (RuntimeException e) {
                log.warn("支付查单补偿跳过: orderNo={}, reason={}", order.getOrderNo(), e.getMessage());
            }
        }
        return changed;
    }

    private OrderVO trySyncPaid(String orderNo) {
        try {
            OrderQueryResult query = payGateway.queryOrder(orderNo);
            if ("SUCCESS".equals(query.getTradeState())) {
                return applySyncedPayment(query);
            }
        } catch (RuntimeException e) {
            log.warn("查单补偿失败: orderNo={}, reason={}", orderNo, e.getMessage());
        }
        return null;
    }

    private OrderVO applySyncedPayment(OrderQueryResult query) {
        PayNotifyResult notify = new PayNotifyResult();
        notify.setEventType(EVENT_PAY_SUCCESS);
        notify.setOutTradeNo(query.getOutTradeNo());
        notify.setTradeNo(query.getTradeNo());
        notify.setPayAmount(query.getPayAmount());
        notify.setChannel(PayChannel.WXPAY_V3);
        notify.setSuccess(Boolean.TRUE);
        notify.setPaidAt(query.getPaidAt());
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        return template.execute(status -> applySuccess(notify));
    }

    private PayOrder buildPayOrder(TradeOrder order, BigDecimal due) {
        PayOrder payOrder = new PayOrder();
        payOrder.setOutTradeNo(order.getOrderNo());
        payOrder.setPayAmount(due);
        payOrder.setSubject("come-often 订单 " + order.getOrderNo());
        payOrder.setOpenid(requireMemberOpenid(order.getMemberId()));
        return payOrder;
    }

    private String requireMemberOpenid(Long memberId) {
        Member member = memberMapper.selectById(memberId);
        if (member == null || !StringUtils.hasText(member.getOpenid())) {
            throw new BizException(ErrorCode.PARAM_INVALID, "会员缺少微信支付标识，请重新登录后再支付");
        }
        return member.getOpenid();
    }

    private OrderVO awaitPaid(String orderNo) {
        long deadline = System.currentTimeMillis() + PAY_CALLBACK_TIMEOUT_MS;
        while (true) {
            PaymentRecord record = findRecord(orderNo);
            if (record != null && Integer.valueOf(PAY_STATUS_SUCCESS).equals(record.getStatus())) {
                return toVO(requireByOrderNo(orderNo));
            }
            if (System.currentTimeMillis() >= deadline) {
                throw new BizException(ErrorCode.SYSTEM_ERROR,
                        "等待仿真网关回调超时，请检查仿真服务与回调地址配置");
            }
            try {
                Thread.sleep(PAY_CALLBACK_POLL_INTERVAL_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new BizException(ErrorCode.SYSTEM_ERROR, "等待仿真网关回调被中断");
            }
        }
    }

    /**
     * 唯一的入账入口。回调重放、查单补偿都走这里，规则不复制第二份。
     */
    private OrderVO applySuccess(PayNotifyResult notify) {
        if (notify == null || !StringUtils.hasText(notify.getOutTradeNo())
                || !Boolean.TRUE.equals(notify.getSuccess())) {
            throw new BizException(ErrorCode.PAY_NOTIFY_INVALID, "支付回调缺少订单号或支付未成功");
        }
        TradeOrder order = requireByOrderNo(notify.getOutTradeNo());
        PaymentRecord existing = findRecord(notify.getOutTradeNo());
        if (existing != null && Integer.valueOf(PAY_STATUS_SUCCESS).equals(existing.getStatus())) {
            log.info("支付回调重复，已入账过，直接返回成功: outTradeNo={}", notify.getOutTradeNo());
            return toVO(order);
        }
        BigDecimal due = OrderAmountCalculator.firstPayment(order.getPayAmount(), order.getDepositAmount());
        if (notify.getPayAmount() == null || notify.getPayAmount().compareTo(due) != 0) {
            throw new BizException(ErrorCode.ORDER_PAY_AMOUNT_INVALID,
                    "回调金额与服务端应付 " + due.toPlainString() + " 元不一致");
        }
        if (!saveRecord(order, existing, notify, due)) {
            // 撞 uk_out_trade_no：另一个支付回调已经入账，本事务未写任何数据，重查订单后返回
            return toVO(requireByOrderNo(notify.getOutTradeNo()));
        }
        OrderStatusEnum from = OrderStatusEnum.of(order.getStatus());
        if (from == OrderStatusEnum.PAID) {
            return toVO(order);
        }
        OrderStatusTransition.assertAllowed(from, OrderStatusEnum.PAID);
        LocalDateTime paidAt = notify.getPaidAt() == null ? LocalDateTime.now() : notify.getPaidAt();
        if (!compareAndSetPaid(order, from, paidAt)) {
            // 订单被取消 / 超时等非支付迁移抢走：必须回滚，否则留下 SUCCESS 流水 + CANCELLED 订单，
            // 之后所有重放都会被幂等分支短路，资金再也补不回来。
            throw new BizException(ErrorCode.ORDER_STATUS_INVALID, "订单状态已变更，支付入账回滚");
        }
        writeLog(order, from, due, notify.getChannel());
        publishStatusChanged(order, from);
        publishPaySucceeded(order);
        return toVO(order);
    }

    /**
     * 先查后插，唯一索引兜底并发；返回 false 表示并发已入账，调用方不得继续改订单状态。
     */
    private boolean saveRecord(TradeOrder order, PaymentRecord existing,
                               PayNotifyResult notify, BigDecimal due) {
        if (existing != null) {
            existing.setStatus(PAY_STATUS_SUCCESS);
            existing.setPayAmount(due);
            existing.setTradeNo(StringUtils.hasText(notify.getTradeNo())
                    ? notify.getTradeNo() : existing.getTradeNo());
            existing.setNotifyTime(LocalDateTime.now());
            paymentRecordMapper.updateById(existing);
            return true;
        }
        PaymentRecord record = new PaymentRecord();
        record.setOutTradeNo(notify.getOutTradeNo());
        record.setTradeNo(StringUtils.hasText(notify.getTradeNo()) ? notify.getTradeNo() : "");
        record.setOrderId(order.getId());
        record.setPayAmount(due);
        record.setPayChannel(StringUtils.hasText(notify.getChannel()) ? notify.getChannel() : PayChannel.WXPAY_V3);
        record.setStatus(PAY_STATUS_SUCCESS);
        record.setNotifyTime(LocalDateTime.now());
        try {
            paymentRecordMapper.insert(record);
            return true;
        } catch (DuplicateKeyException e) {
            log.info("支付流水并发插入撞唯一索引，按已入账处理: outTradeNo={}", notify.getOutTradeNo());
            return false;
        }
    }

    private boolean compareAndSetPaid(TradeOrder order, OrderStatusEnum from, LocalDateTime paidAt) {
        LambdaUpdateWrapper<TradeOrder> update = new LambdaUpdateWrapper<TradeOrder>()
                .eq(TradeOrder::getId, order.getId())
                .eq(TradeOrder::getStatus, from.name())
                .set(TradeOrder::getStatus, OrderStatusEnum.PAID.name())
                .set(TradeOrder::getPaidTime, paidAt);
        if (tradeOrderMapper.update(null, update) == 0) {
            return false;
        }
        order.setStatus(OrderStatusEnum.PAID.name());
        order.setPaidTime(paidAt);
        return true;
    }

    private void writeLog(TradeOrder order, OrderStatusEnum from, BigDecimal due, String channel) {
        OrderStatusLog record = new OrderStatusLog();
        record.setOrderId(order.getId());
        record.setFromStatus(from == null ? "" : from.name());
        record.setToStatus(OrderStatusEnum.PAID.name());
        record.setOperatorType(OperatorTypeEnum.SYSTEM.name());
        record.setRemark("支付回调成功，渠道=" + channel + "，本次收款 " + due.toPlainString() + " 元");
        orderStatusLogMapper.insert(record);
    }

    private void publishStatusChanged(TradeOrder order, OrderStatusEnum from) {
        OrderEventMessage message = baseMessage(order, OrderEventMessage.TYPE_STATUS_CHANGED);
        message.setFromStatus(from == null ? "" : from.name());
        message.setToStatus(OrderStatusEnum.PAID.name());
        publish(message, RabbitConstant.ORDER_EXCHANGE, RabbitConstant.RK_ORDER_NOTIFY);
    }

    private void publishPaySucceeded(TradeOrder order) {
        OrderEventMessage message = baseMessage(order, OrderEventMessage.TYPE_PAY_SUCCEEDED);
        message.setFromStatus("");
        message.setToStatus(OrderStatusEnum.PAID.name());
        publish(message, RabbitConstant.ORDER_EXCHANGE, RabbitConstant.RK_ORDER_PAID);
    }

    private static OrderEventMessage baseMessage(TradeOrder order, String eventType) {
        OrderEventMessage message = new OrderEventMessage();
        message.setMessageId(newMessageId());
        message.setEventType(eventType);
        message.setOrderNo(order.getOrderNo());
        message.setOrderId(order.getId());
        message.setMemberId(order.getMemberId());
        message.setStoreId(order.getStoreId());
        message.setOccurredAtMillis(System.currentTimeMillis());
        return message;
    }

    private void publish(OrderEventMessage message, String exchange, String routingKey) {
        MqEnvelope envelope = new MqEnvelope();
        envelope.setMessageId(message.getMessageId());
        envelope.setExchangeName(exchange);
        envelope.setRoutingKey(routingKey);
        envelope.setDelayMillis(0L);
        envelope.setBody(message);
        messageProducer.publish(envelope);
    }

    private PaymentRecord findRecord(String outTradeNo) {
        return paymentRecordMapper.selectOne(new LambdaQueryWrapper<PaymentRecord>()
                .eq(PaymentRecord::getOutTradeNo, outTradeNo));
    }

    private TradeOrder findByOrderNo(String orderNo) {
        return tradeOrderMapper.selectOne(new LambdaQueryWrapper<TradeOrder>()
                .eq(TradeOrder::getOrderNo, orderNo));
    }

    private TradeOrder requireByOrderNo(String orderNo) {
        TradeOrder order = findByOrderNo(orderNo);
        if (order == null) {
            throw new BizException(ErrorCode.ORDER_NOT_FOUND);
        }
        return order;
    }

    private TradeOrder requireOwned(Long memberId, Long storeId, String orderNo) {
        TradeOrder order = requireByOrderNo(orderNo);
        if (!memberId.equals(order.getMemberId()) || !storeId.equals(order.getStoreId())) {
            throw new BizException(ErrorCode.ORDER_ACCESS_DENIED);
        }
        return order;
    }

    private OrderVO toVO(TradeOrder order) {
        return OrderAssembler.toVO(order,
                orderItemMapper.selectList(new LambdaQueryWrapper<OrderItem>()
                        .eq(OrderItem::getOrderId, order.getId())
                        .orderByAsc(OrderItem::getCreateTime)),
                orderStatusLogMapper.selectList(new LambdaQueryWrapper<OrderStatusLog>()
                        .eq(OrderStatusLog::getOrderId, order.getId())
                        .orderByAsc(OrderStatusLog::getCreateTime)));
    }

    private static String newMessageId() {
        return UUID.randomUUID().toString().replace("-", "");
    }
}
