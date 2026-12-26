package com.comeoften.framework.integration.pay.model;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 渠道回调解析结果。outTradeNo 是回调幂等唯一键，payAmount 必须等于服务端本次应收。
 */
@Data
@Schema(description = "支付回调解析结果")
public class PayNotifyResult implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "渠道通知事件类型，如 TRANSACTION.SUCCESS")
    private String eventType;

    @Schema(description = "商户订单号")
    private String outTradeNo;

    @Schema(description = "渠道交易号")
    private String tradeNo;

    @Schema(description = "渠道实收金额，单位元")
    private BigDecimal payAmount;

    @Schema(description = "渠道标识")
    private String channel;

    @Schema(description = "是否支付成功")
    private Boolean success;

    @Schema(description = "渠道收款时间")
    private LocalDateTime paidAt;

    @Schema(description = "退款单号，仅退款结果通知返回")
    private String outRefundNo;

    @Schema(description = "渠道退款单号，仅退款结果通知返回")
    private String channelRefundNo;

    @Schema(description = "渠道退款状态：SUCCESS/ABNORMAL/CLOSED，仅退款结果通知返回")
    private String refundStatus;

    @Schema(description = "退款金额，单位元，仅退款结果通知返回")
    private BigDecimal refundAmount;
}
