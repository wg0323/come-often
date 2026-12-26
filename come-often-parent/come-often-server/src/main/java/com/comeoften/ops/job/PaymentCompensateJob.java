package com.comeoften.ops.job;

import com.comeoften.balance.service.BalanceService;
import com.comeoften.framework.job.JobLock;
import com.comeoften.framework.job.JobResult;
import com.comeoften.payment.service.PaymentService;
import com.comeoften.payment.service.RefundService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 支付域兜底补偿：待支付订单查单入账、退款中记录查单/重试、待支付充值单查单关单。
 * 只处理本地已落库但尚未确认渠道终态的单据，具体规则在各自 Service 内复用。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentCompensateJob {

    public static final String JOB_NAME = "payment-compensate";

    private static final long LOCK_TTL_SECONDS = 300L;

    private final PaymentService paymentService;

    private final RefundService refundService;

    private final BalanceService balanceService;

    @JobLock(key = JOB_NAME, ttlSeconds = LOCK_TTL_SECONDS)
    public JobResult compensate() {
        int orders = paymentService.compensatePendingOrders();
        int refunds = refundService.compensatePendingRefunds();
        int recharges = balanceService.compensatePendingRecharges();
        int total = orders + refunds + recharges;
        log.info("支付域补偿完成: orders={}, refunds={}, recharges={}", orders, refunds, recharges);
        return JobResult.executed(JOB_NAME, total,
                "orders=" + orders + ",refunds=" + refunds + ",recharges=" + recharges);
    }
}
