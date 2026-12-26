package com.comeoften.framework.integration.pay.model;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Map;

/**
 * 预下单结果。JSAPI 下单只拿到 prepay_id，同时生成小程序 wx.requestPayment 所需参数，等渠道异步通知入账。
 */
@Data
@Schema(description = "支付网关预下单结果")
public class PrepayResult implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "网关标识：WXPAY_V3")
    private String gateway;

    @Schema(description = "商户订单号")
    private String outTradeNo;

    @Schema(description = "预支付会话标识")
    private String prepayId;

    @Schema(description = "本次应收金额，单位元")
    private BigDecimal payAmount;

    @Schema(description = "小程序 wx.requestPayment 调起参数：timeStamp/nonceStr/package/signType/paySign")
    private Map<String, String> payParams;
}
