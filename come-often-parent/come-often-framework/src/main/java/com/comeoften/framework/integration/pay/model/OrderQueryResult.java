package com.comeoften.framework.integration.pay.model;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 渠道查单结果。tradeState 取 NOTPAY/SUCCESS/CLOSED/NOT_EXIST 等，渠道无此单为 NOT_EXIST。
 */
@Data
@Schema(description = "支付渠道查单结果")
public class OrderQueryResult implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "商户订单号")
    private String outTradeNo;

    @Schema(description = "渠道订单状态：NOTPAY/SUCCESS/CLOSED/NOT_EXIST")
    private String tradeState;

    @Schema(description = "渠道交易号")
    private String tradeNo;

    @Schema(description = "订单金额，单位元")
    private BigDecimal payAmount;

    @Schema(description = "支付成功时间")
    private LocalDateTime paidAt;
}
