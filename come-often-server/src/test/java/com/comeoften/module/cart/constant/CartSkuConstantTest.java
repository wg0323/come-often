package com.comeoften.module.cart.constant;


import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;

class CartSkuConstantTest {

    @Test
    void should_sort_and_deduplicate_when_building_sku_key() {
        assertThat(CartSkuConstant.build(Arrays.asList(3004L, 3001L, 3004L)))
                .isEqualTo("3001,3004");
    }

    @Test
    void should_return_empty_string_when_ids_are_absent() {
        assertThat(CartSkuConstant.build(null)).isEmpty();
        assertThat(CartSkuConstant.build(Collections.emptyList())).isEmpty();
    }

    @Test
    void should_round_trip_when_parsing_key_back_to_ids() {
        String key = CartSkuConstant.build(Arrays.asList(4001L, 3002L));
        assertThat(CartSkuConstant.parse(key)).containsExactly(3002L, 4001L);
        assertThat(CartSkuConstant.parse("")).isEmpty();
        assertThat(CartSkuConstant.parse(null)).isEmpty();
    }

    @Test
    void should_produce_same_key_when_id_order_differs() {
        assertThat(CartSkuConstant.build(Arrays.asList(1L, 2L)))
                .isEqualTo(CartSkuConstant.build(Arrays.asList(2L, 1L)));
    }
}
