package com.comeoften.framework.integration.pay.model;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 渠道退款查单结果。refundStatus 为 NOT_EXIST 表示渠道没有该退款单。
 */
@Data
@Schema(description = "支付渠道退款查单结果")
public class RefundQueryResult implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "商户退款单号")
    private String refundNo;

    @Schema(description = "渠道退款单号")
    private String channelRefundNo;

    @Schema(description = "渠道退款状态：PROCESSING/SUCCESS/ABNORMAL/CLOSED/NOT_EXIST")
    private String refundStatus;

    @Schema(description = "退款金额，单位元")
    private BigDecimal refundAmount;
}
