package com.comeoften.payment.service;

import java.util.Map;

/**
 * 渠道异步通知总入口：验签解密后按事件类型分发到支付入账或退款状态更新。
 */
public interface PaymentNotifyService {

    /**
     * 处理渠道回调：验签失败抛 30013，报文非法抛 30012，业务异常由调用方返回非 2xx 触发重试。
     */
    void handleNotify(String body, Map<String, String> headers);
}
