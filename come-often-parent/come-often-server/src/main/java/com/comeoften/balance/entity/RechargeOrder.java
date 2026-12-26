package com.comeoften.balance.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 储值充值订单。充值单号同时作为微信支付商户订单号，状态 0-待支付、1-已支付、2-已关闭。
 */
@Data
@TableName("recharge_order")
public class RechargeOrder implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private String rechargeNo;

    private Long memberId;

    private BigDecimal amount;

    private BigDecimal giftAmount;

    /** 状态：0-待支付，1-已支付，2-已关闭。 */
    private Integer status;

    private String payChannel;

    private String tradeNo;

    private LocalDateTime paidTime;

    private LocalDateTime closeTime;

    private LocalDateTime expireTime;

    private LocalDateTime notifyTime;

    private Integer isDeleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
