package com.comeoften.payment.service;

import com.comeoften.common.PageResult;
import com.comeoften.framework.integration.pay.model.PayNotifyResult;
import com.comeoften.payment.dto.RefundApplyDTO;
import com.comeoften.payment.dto.RefundAuditDTO;
import com.comeoften.payment.vo.RefundVO;

/**
 * 退款编排。制作前（PAID）申请即受理，制作中 / 待取餐（ACCEPTED / READY）进 REFUNDING 等审核；
 * 渠道调用在数据库事务外，由渠道回调或补偿任务确认终态（REFUNDED / REFUND_ABNORMAL）。
 */
public interface RefundService {

    RefundVO applyByMember(Long memberId, Long storeId, String orderNo, RefundApplyDTO dto);

    RefundVO applyByAdmin(Long storeId, String orderNo, RefundApplyDTO dto, Long operatorId);

    RefundVO audit(Long storeId, String refundNo, RefundAuditDTO dto, Long operatorId);

    RefundVO detailForMember(Long memberId, Long storeId, String orderNo);

    PageResult<RefundVO> pageForAdmin(Long storeId, Long current, Long size, Integer status);

    /**
     * 处理已验签解密的退款结果通知：SUCCESS 落已退款，ABNORMAL/CLOSED 落退款异常。
     */
    void handleRefundNotify(PayNotifyResult notify);

    /**
     * 退款结果补偿：扫描退款中记录并查渠道终态；返回本次状态推进条数。
     */
    int compensatePendingRefunds();
}
