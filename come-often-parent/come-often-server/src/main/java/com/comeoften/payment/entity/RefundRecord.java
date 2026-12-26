package com.comeoften.payment.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 退款单。状态 0-待审核、1-已退款、2-已拒绝、3-退款中、4-退款异常；
 * 与订单 REFUNDING / REFUND_PROCESSING / REFUNDED / REFUND_ABNORMAL 配套。
 */
@Data
@TableName("refund_record")
public class RefundRecord implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private String refundNo;

    private Long orderId;

    private Long paymentId;

    private BigDecimal refundAmount;

    private String reason;

    private Integer status;

    private Long auditUserId;

    private LocalDateTime refundTime;

    /** 渠道退款单号。 */
    private String channelRefundNo;

    /** 渠道退款状态：PROCESSING/SUCCESS/ABNORMAL/CLOSED。 */
    private String channelStatus;

    /** 渠道退款结果回调时间。 */
    private LocalDateTime notifyTime;

    private Integer isDeleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
