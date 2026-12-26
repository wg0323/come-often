package com.comeoften.payment.service;

import com.comeoften.framework.integration.pay.model.PayNotifyResult;
import com.comeoften.order.dto.OrderPayDTO;
import com.comeoften.order.vo.OrderVO;

/**
 * 支付编排。订单状态、payment_record 流水与 MQ 消息只在这里落地，渠道实现不碰业务规则。
 */
public interface PaymentService {

    /**
     * 顾客端发起支付。微信支付 V3 预下单后返回小程序调起参数，订单保持 CREATED 等异步通知入账；
     * 渠道已支付（重复点击 / 回调迟到）时先查单确认并幂等入账。
     */
    OrderVO prepay(Long memberId, Long storeId, String orderNo, OrderPayDTO dto);

    /**
     * 开发环境推进仿真网关订单/充值单支付并等待异步回调入账（/api/dev/pay/success）。
     */
    Object simulateSuccess(String orderNo);

    /**
     * 处理已验签解密的支付成功通知；充值单号路由到储值入账，其余按订单入账。
     */
    OrderVO applyPayNotify(PayNotifyResult notify);

    /**
     * 取消待支付订单前关闭渠道订单：返回 true 表示渠道已关闭或不存在，可取消本地订单；
     * 返回 false 表示渠道已支付并已按查单结果入账，不得取消。
     */
    boolean closeChannelForCancel(String orderNo);

    /**
     * 回调丢失兜底：扫描待支付订单并查单确认，把渠道已支付的订单入账；返回本次入账条数。
     */
    int compensatePendingOrders();
}
