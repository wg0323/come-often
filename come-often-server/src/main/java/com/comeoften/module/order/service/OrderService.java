package com.comeoften.module.order.service;

import com.comeoften.common.PageResult;
import com.comeoften.module.bundle.dto.BundlePurchaseDTO;
import com.comeoften.module.order.enums.OperatorTypeEnum;
import com.comeoften.module.order.dto.OrderCreateDTO;
import com.comeoften.module.order.dto.OrderPayDTO;
import com.comeoften.module.order.vo.OrderPreviewVO;
import com.comeoften.module.order.vo.OrderQrCodeVO;
import com.comeoften.module.order.vo.OrderSummaryVO;
import com.comeoften.module.order.vo.OrderVO;
import com.comeoften.module.points.dto.PointsExchangeDTO;

/**
 * 自提 / 到店订单。金额一律复用 M2 的 DishOrderService.check，页面不参与计算。
 */
public interface OrderService {

    OrderPreviewVO preview(Long memberId, Long storeId, OrderCreateDTO dto);

    OrderVO create(Long memberId, Long storeId, OrderCreateDTO dto);

    /**
     * 积分兑换下单（M14 B3）：不走购物车、不参与券 / 余额 / 在线支付，整单用积分结算，
     * 下单即 PAID（无支付流水）。取消时退回积分，退款不支持（没有已收现金可退）。
     */
    OrderVO exchange(Long memberId, Long storeId, PointsExchangeDTO dto);

    /**
     * 团购套餐下单（M14 B4）：按套餐价生成一张独立订单，不走购物车、不参与券 / 积分 / 会员折扣 /
     * 余额抵扣，明细只写一行汇总快照。取消 / 超时回补套餐库存，完成时核销审计用 #BUNDLE 幂等键。
     */
    OrderVO purchaseBundle(Long memberId, Long storeId, Long bundleId, BundlePurchaseDTO dto);

    OrderVO detailForApp(Long memberId, Long storeId, String orderNo);

    /**
     * 取餐码二维码（M14 B2）。仅本人可查；出图失败时 qrImageBase64 为 null，端上降级显示码串。
     */
    OrderQrCodeVO pickupQrCode(Long memberId, Long storeId, String orderNo);

    OrderVO detailForAdmin(Long storeId, String orderNo);

    /**
     * 顾客端订单分页。needReview 为真时只看「已完成且未评价」的订单，
     * 此时忽略 status 入参（待评价是状态与评价表的组合条件，不是一个状态值）。
     */
    PageResult<OrderSummaryVO> pageForApp(Long memberId, Long storeId, Long current, Long size,
                                          String status, boolean needReview);

    PageResult<OrderSummaryVO> pageForAdmin(Long storeId, Long current, Long size,
                                            String status, String keyword);

    /**
     * 发起支付：委托 PaymentService 走 PayGateway 预下单与回调入账，保持 CREATED→PAID 的返回契约。
     */
    OrderVO pay(Long memberId, Long storeId, String orderNo, OrderPayDTO dto);

    OrderVO cancel(Long memberId, Long storeId, String orderNo);

    /**
     * 后台 / 商家端状态推进。非法迁移由 OrderStatusTransition 抛 30002。
     */
    OrderVO transition(Long storeId, String orderNo, String toStatus,
                       String remark, OperatorTypeEnum operatorType, Long operatorId);

    /**
     * 延迟消息到点触发的待支付超时取消。返回 false 表示订单不存在或已非 CREATED，属正常重复投递。
     */
    boolean cancelOnTimeout(String orderNo, String messageId);

    /**
     * 运维 / 验收补发一条短延迟的超时消息，用于验证延迟链路与库存回补。
     */
    void resendTimeoutMessage(Long storeId, String orderNo, long delaySeconds);
}
