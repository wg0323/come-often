package com.comeoften.framework.integration.pay;

import com.comeoften.framework.integration.pay.model.CloseOrderOutcome;
import com.comeoften.framework.integration.pay.model.OrderQueryResult;
import com.comeoften.framework.integration.pay.model.PayNotifyResult;
import com.comeoften.framework.integration.pay.model.PayOrder;
import com.comeoften.framework.integration.pay.model.PrepayResult;
import com.comeoften.framework.integration.pay.model.RefundOrder;
import com.comeoften.framework.integration.pay.model.RefundQueryResult;
import com.comeoften.framework.integration.pay.model.RefundResult;

import java.util.Map;

/**
 * 支付网关抽象。微信支付 V3 公钥模式（dev 指向 wechatpay-v3-sim 仿真网关），下单后等异步回调入账。
 *
 * <p>网关只负责渠道签名、报文解析与退款受理，订单状态、流水与消息一律由 PaymentService 处理，
 * 避免「渠道实现里散落业务规则」。</p>
 */
public interface PayGateway {

    /**
     * JSAPI 预下单，返回小程序 wx.requestPayment 调起参数；入账等渠道异步通知。
     */
    PrepayResult prepay(PayOrder order);

    /**
     * 发起渠道退款。退款单与订单状态由 RefundService 管理，这里只回渠道退款单号。
     */
    RefundResult refund(RefundOrder order);

    /**
     * 解析渠道回调报文（已验签解密），得到事件类型、商户订单号、渠道交易号与实收金额。
     */
    PayNotifyResult parseNotify(String body, Map<String, String> headers);

    /**
     * 校验渠道回调签名（应答头时间戳、随机串、签名与公钥 ID）。
     */
    boolean verifySign(String body, Map<String, String> headers);

    /**
     * 按商户订单号查单，用于回调丢失补偿与重复支付兜底。
     */
    OrderQueryResult queryOrder(String outTradeNo);

    /**
     * 关闭渠道未支付订单；渠道已支付时返回 ALREADY_PAID。
     */
    CloseOrderOutcome closeOrder(String outTradeNo);

    /**
     * 按商户退款单号查退款，用于退款异步终态补偿。
     */
    RefundQueryResult queryRefund(String outRefundNo);
}
