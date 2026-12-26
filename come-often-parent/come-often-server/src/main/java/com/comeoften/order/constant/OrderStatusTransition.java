package com.comeoften.order.constant;

import com.comeoften.order.enums.OrderStatusEnum;

import com.comeoften.common.BizException;
import com.comeoften.common.ErrorCode;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * 订单状态机迁移表。允许的 from→to 集合是唯一真相源，非法迁移抛 ORDER_STATUS_INVALID。
 *
 * <p>计划 3.3：CREATED→PAID→ACCEPTED→READY→COMPLETED 为主链；
 * 待支付超时或用户取消进 CANCELLED；已接单后的退款走商家审核 REFUNDING→REFUNDED。</p>
 */
public final class OrderStatusTransition {

    private static final Map<OrderStatusEnum, Set<OrderStatusEnum>> ALLOWED;

    static {
        Map<OrderStatusEnum, Set<OrderStatusEnum>> table = new EnumMap<>(OrderStatusEnum.class);
        table.put(OrderStatusEnum.CREATED, EnumSet.of(OrderStatusEnum.PAID, OrderStatusEnum.CANCELLED));
        table.put(OrderStatusEnum.PAID,
                EnumSet.of(OrderStatusEnum.ACCEPTED, OrderStatusEnum.CANCELLED, OrderStatusEnum.REFUNDING));
        table.put(OrderStatusEnum.ACCEPTED, EnumSet.of(OrderStatusEnum.READY, OrderStatusEnum.REFUNDING));
        table.put(OrderStatusEnum.READY, EnumSet.of(OrderStatusEnum.COMPLETED, OrderStatusEnum.REFUNDING));
        table.put(OrderStatusEnum.REFUNDING,
                EnumSet.of(OrderStatusEnum.REFUND_PROCESSING, OrderStatusEnum.ACCEPTED));
        table.put(OrderStatusEnum.REFUND_PROCESSING,
                EnumSet.of(OrderStatusEnum.REFUNDED, OrderStatusEnum.REFUND_ABNORMAL));
        table.put(OrderStatusEnum.COMPLETED, EnumSet.noneOf(OrderStatusEnum.class));
        table.put(OrderStatusEnum.CANCELLED, EnumSet.noneOf(OrderStatusEnum.class));
        table.put(OrderStatusEnum.REFUNDED, EnumSet.noneOf(OrderStatusEnum.class));
        table.put(OrderStatusEnum.REFUND_ABNORMAL, EnumSet.noneOf(OrderStatusEnum.class));
        Map<OrderStatusEnum, Set<OrderStatusEnum>> immutable = new EnumMap<>(OrderStatusEnum.class);
        table.forEach((status, targets) ->
                immutable.put(status, Collections.unmodifiableSet(EnumSet.copyOf(targets))));
        ALLOWED = Collections.unmodifiableMap(immutable);
    }

    private OrderStatusTransition() {
    }

    public static boolean canTransition(OrderStatusEnum from, OrderStatusEnum to) {
        if (from == null || to == null) {
            return false;
        }
        Set<OrderStatusEnum> targets = ALLOWED.get(from);
        return targets != null && targets.contains(to);
    }

    /**
     * 断言允许迁移；非法迁移抛 30002，错误文案带 from→to 便于排查。
     */
    public static void assertAllowed(OrderStatusEnum from, OrderStatusEnum to) {
        if (!canTransition(from, to)) {
            throw new BizException(ErrorCode.ORDER_STATUS_INVALID,
                    "订单状态流转非法：" + (from == null ? "null" : from.name())
                            + " → " + (to == null ? "null" : to.name()));
        }
    }

    public static Set<OrderStatusEnum> targetsOf(OrderStatusEnum from) {
        Set<OrderStatusEnum> targets = ALLOWED.get(from);
        return targets == null ? Collections.emptySet() : targets;
    }
}
