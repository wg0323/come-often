package com.comeoften.order.constant;

import com.comeoften.order.enums.OrderStatusEnum;

import com.comeoften.common.BizException;
import com.comeoften.common.ErrorCode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderStatusTransitionTest {

    @Test
    void should_allow_full_happy_path_when_transitions_are_legal() {
        assertThat(OrderStatusTransition.canTransition(OrderStatusEnum.CREATED, OrderStatusEnum.PAID)).isTrue();
        assertThat(OrderStatusTransition.canTransition(OrderStatusEnum.PAID, OrderStatusEnum.ACCEPTED)).isTrue();
        assertThat(OrderStatusTransition.canTransition(OrderStatusEnum.ACCEPTED, OrderStatusEnum.READY)).isTrue();
        assertThat(OrderStatusTransition.canTransition(OrderStatusEnum.READY, OrderStatusEnum.COMPLETED)).isTrue();
    }

    @Test
    void should_reject_ready_to_created_when_transition_is_illegal() {
        assertThat(OrderStatusTransition.canTransition(OrderStatusEnum.READY, OrderStatusEnum.CREATED)).isFalse();
        assertThatThrownBy(() -> OrderStatusTransition.assertAllowed(OrderStatusEnum.READY, OrderStatusEnum.CREATED))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getErrorCode())
                .isEqualTo(ErrorCode.ORDER_STATUS_INVALID);
    }

    @Test
    void should_reject_transition_from_terminal_status_when_order_is_finished() {
        assertThat(OrderStatusTransition.canTransition(OrderStatusEnum.COMPLETED, OrderStatusEnum.READY)).isFalse();
        assertThat(OrderStatusTransition.canTransition(OrderStatusEnum.CANCELLED, OrderStatusEnum.PAID)).isFalse();
        assertThat(OrderStatusTransition.canTransition(OrderStatusEnum.REFUNDED, OrderStatusEnum.PAID)).isFalse();
    }

    @Test
    void should_allow_timeout_cancel_only_from_created_when_order_is_unpaid() {
        assertThat(OrderStatusTransition.canTransition(OrderStatusEnum.CREATED, OrderStatusEnum.CANCELLED)).isTrue();
        assertThat(OrderStatusTransition.canTransition(OrderStatusEnum.PAID, OrderStatusEnum.CANCELLED)).isTrue();
        assertThat(OrderStatusTransition.canTransition(OrderStatusEnum.READY, OrderStatusEnum.CANCELLED)).isFalse();
    }

    @Test
    void should_route_refunds_through_refunding_when_order_is_being_made() {
        assertThat(OrderStatusTransition.canTransition(OrderStatusEnum.PAID, OrderStatusEnum.REFUNDING)).isTrue();
        assertThat(OrderStatusTransition.canTransition(OrderStatusEnum.ACCEPTED, OrderStatusEnum.REFUNDING)).isTrue();
        assertThat(OrderStatusTransition.canTransition(OrderStatusEnum.READY, OrderStatusEnum.REFUNDING)).isTrue();
        assertThat(OrderStatusTransition.canTransition(OrderStatusEnum.REFUNDING,
                OrderStatusEnum.REFUND_PROCESSING)).isTrue();
        assertThat(OrderStatusTransition.canTransition(OrderStatusEnum.REFUND_PROCESSING,
                OrderStatusEnum.REFUNDED)).isTrue();
        assertThat(OrderStatusTransition.canTransition(OrderStatusEnum.REFUND_PROCESSING,
                OrderStatusEnum.REFUND_ABNORMAL)).isTrue();
        assertThat(OrderStatusTransition.canTransition(OrderStatusEnum.REFUNDING,
                OrderStatusEnum.ACCEPTED)).isTrue();
        assertThat(OrderStatusTransition.canTransition(OrderStatusEnum.REFUNDING,
                OrderStatusEnum.REFUNDED)).isFalse();
        assertThat(OrderStatusTransition.canTransition(OrderStatusEnum.REFUND_ABNORMAL,
                OrderStatusEnum.REFUNDED)).isFalse();
    }

    @Test
    void should_keep_single_refund_path_when_transition_skips_audit() {
        // 制作前退款也必须走 REFUNDING→REFUNDED，不允许新增 PAID→REFUNDED 旁路
        assertThat(OrderStatusTransition.canTransition(OrderStatusEnum.PAID, OrderStatusEnum.REFUNDED)).isFalse();
        assertThat(OrderStatusTransition.canTransition(OrderStatusEnum.ACCEPTED, OrderStatusEnum.REFUNDED)).isFalse();
    }

    @Test
    void should_reject_refund_from_terminal_status_when_order_is_closed() {
        assertThat(OrderStatusTransition.canTransition(OrderStatusEnum.COMPLETED, OrderStatusEnum.REFUNDING)).isFalse();
        assertThat(OrderStatusTransition.canTransition(OrderStatusEnum.CANCELLED, OrderStatusEnum.REFUNDING)).isFalse();
        assertThat(OrderStatusTransition.canTransition(OrderStatusEnum.REFUNDED, OrderStatusEnum.REFUNDING)).isFalse();
    }

    @Test
    void should_return_false_when_from_or_to_is_null() {
        assertThat(OrderStatusTransition.canTransition(null, OrderStatusEnum.PAID)).isFalse();
        assertThat(OrderStatusTransition.canTransition(OrderStatusEnum.CREATED, null)).isFalse();
    }
}
