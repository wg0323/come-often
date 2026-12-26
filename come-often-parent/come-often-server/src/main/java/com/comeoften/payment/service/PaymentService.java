package com.comeoften.payment.service;

import com.comeoften.order.dto.OrderPayDTO;
import com.comeoften.order.vo.OrderVO;

import java.util.Map;

/**
 * 支付编排。订单状态、payment_record 流水与 MQ 消息只在这里落地，渠道实现不碰业务规则。
 */
public interface PaymentService {

    /**
     * 顾客端发起支付。微信支付 V3 预下单后返回小程序调起参数，订单保持 CREATED 等异步通知入账。
     */
    OrderVO prepay(Long memberId, Long storeId, String orderNo, OrderPayDTO dto);

    /**
     * 开发环境推进仿真网关订单支付并等待异步回调入账（/api/dev/pay/success）。
     */
    OrderVO simulateSuccess(String orderNo);

    /**
     * 渠道异步回调（/api/pay/notify）：先验签再解密解析，支付成功事件走统一入账回调。
     */
    OrderVO handleNotify(String body, Map<String, String> headers);
}
