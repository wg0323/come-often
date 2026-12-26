package com.comeoften.payment.service.impl;

import com.comeoften.common.BizException;
import com.comeoften.common.ErrorCode;
import com.comeoften.framework.integration.pay.PayGateway;
import com.comeoften.framework.integration.pay.model.PayNotifyResult;
import com.comeoften.payment.service.PaymentNotifyService;
import com.comeoften.payment.service.PaymentService;
import com.comeoften.payment.service.RefundService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.Map;

/**
 * 渠道通知分发：支付成功事件走订单/充值入账，REFUND.* 事件走退款状态机，其余事件仅应答。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentNotifyServiceImpl implements PaymentNotifyService {

    private static final String EVENT_PAY_SUCCESS = "TRANSACTION.SUCCESS";

    private static final String EVENT_REFUND_PREFIX = "REFUND.";

    private final PayGateway payGateway;

    private final PaymentService paymentService;

    private final RefundService refundService;

    @Override
    public void handleNotify(String body, Map<String, String> headers) {
        Map<String, String> safeHeaders = headers == null ? Collections.emptyMap() : headers;
        if (!payGateway.verifySign(body, safeHeaders)) {
            throw new BizException(ErrorCode.PAY_SIGN_INVALID);
        }
        PayNotifyResult notify = payGateway.parseNotify(body, safeHeaders);
        String eventType = notify.getEventType() == null ? "" : notify.getEventType();
        if (EVENT_PAY_SUCCESS.equals(eventType)) {
            paymentService.applyPayNotify(notify);
            return;
        }
        if (eventType.startsWith(EVENT_REFUND_PREFIX)) {
            refundService.handleRefundNotify(notify);
            return;
        }
        log.info("忽略未处理的渠道通知事件: eventType={}", eventType);
    }
}
