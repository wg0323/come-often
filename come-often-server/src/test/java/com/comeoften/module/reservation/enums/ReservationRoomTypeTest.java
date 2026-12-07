package com.comeoften.module.reservation.enums;

import com.comeoften.module.order.enums.OperatorTypeEnum;

import com.comeoften.common.enums.VerifyChannelEnum;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 包间类型与核销渠道映射：三态枚举、桌型对齐、渠道不落到 SYSTEM。
 */
class ReservationRoomTypeTest {

    @Test
    void should_accept_only_known_room_types() {
        assertThat(ReservationRoomTypeEnum.isValid("PRIVATE_SMALL")).isTrue();
        assertThat(ReservationRoomTypeEnum.isValid("PRIVATE_LARGE")).isTrue();
        assertThat(ReservationRoomTypeEnum.isValid("HALL")).isTrue();
        assertThat(ReservationRoomTypeEnum.isValid("")).isFalse();
        assertThat(ReservationRoomTypeEnum.isValid("HALL_CARD")).isFalse();
    }

    @Test
    void should_only_treat_private_rooms_as_bookable() {
        assertThat(ReservationRoomTypeEnum.isPrivate("PRIVATE_SMALL")).isTrue();
        assertThat(ReservationRoomTypeEnum.isPrivate("PRIVATE_LARGE")).isTrue();
        assertThat(ReservationRoomTypeEnum.isPrivate("HALL")).isFalse();
        assertThat(ReservationRoomTypeEnum.describe("PRIVATE_LARGE")).isEqualTo("大包间");
    }

    @Test
    void should_map_operator_to_verify_channel() {
        assertThat(VerifyChannelEnum.of("MERCHANT"))
                .isEqualTo("MERCHANT_SCAN");
        assertThat(VerifyChannelEnum.of("ADMIN"))
                .isEqualTo("ADMIN_INPUT");
        assertThat(VerifyChannelEnum.of("SYSTEM"))
                .isEqualTo("SYSTEM");
        assertThat(VerifyChannelEnum.describe("ADMIN_INPUT")).isEqualTo("PC 后台确认");
    }
}
