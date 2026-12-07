package com.comeoften.module.reservation.enums;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ReservationTableTypeTest {

    @Test
    void should_recommend_hall_card_when_people_within_four() {
        assertThat(ReservationTableTypeEnum.recommend(1)).isEqualTo("HALL_CARD");
        assertThat(ReservationTableTypeEnum.recommend(4)).isEqualTo("HALL_CARD");
    }

    @Test
    void should_recommend_private_small_when_people_between_six_and_ten() {
        assertThat(ReservationTableTypeEnum.recommend(6)).isEqualTo("PRIVATE_SMALL");
        assertThat(ReservationTableTypeEnum.recommend(10)).isEqualTo("PRIVATE_SMALL");
    }

    @Test
    void should_recommend_private_large_when_people_between_twelve_and_twenty() {
        assertThat(ReservationTableTypeEnum.recommend(12)).isEqualTo("PRIVATE_LARGE");
        assertThat(ReservationTableTypeEnum.recommend(20)).isEqualTo("PRIVATE_LARGE");
    }

    @Test
    void should_return_null_when_no_type_matches() {
        assertThat(ReservationTableTypeEnum.recommend(5)).isNull();
        assertThat(ReservationTableTypeEnum.recommend(21)).isNull();
    }

    @Test
    void should_reject_eight_people_in_large_private_room() {
        assertThat(ReservationTableTypeEnum.supports("PRIVATE_LARGE", 8)).isFalse();
        assertThat(ReservationTableTypeEnum.supports("PRIVATE_LARGE", 12)).isTrue();
    }

    @Test
    void should_reject_unknown_table_type() {
        assertThat(ReservationTableTypeEnum.supports("UNKNOWN", 2)).isFalse();
        assertThat(ReservationTableTypeEnum.describe("UNKNOWN")).isEqualTo("UNKNOWN");
    }
}
