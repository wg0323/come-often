package com.comeoften.balance.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Map;

/**
 * 充值结果。创建充值单返回调起参数；支付回调入账后补充支付状态与最新余额。
 */
@Data
@Schema(description = "充值结果")
public class BalanceRechargeVO implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "充值单号")
    private String rechargeNo;

    @Schema(description = "充值本金，单位元")
    private BigDecimal amount;

    @Schema(description = "赠送金额，单位元；无档位命中为 0")
    private BigDecimal gift;

    @Schema(description = "当前可用余额，单位元")
    private BigDecimal balance;

    @Schema(description = "支付渠道：WXPAY_V3")
    private String payChannel;

    @Schema(description = "状态：0-待支付，1-已支付，2-已关闭")
    private Integer status;

    @Schema(description = "小程序 wx.requestPayment 调起参数，仅预下单返回")
    private Map<String, String> payParams;
}
