package com.comeoften.framework.integration.pay.model;

/**
 * 渠道关单结果。ALREADY_PAID 表示渠道侧已支付，关单方不得再把本地订单置为取消。
 */
public enum CloseOrderOutcome {

    CLOSED,

    ALREADY_PAID,

    NOT_EXIST
}
