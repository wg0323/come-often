package com.comeoften.content.util;

import com.comeoften.content.enums.SensitiveWordActionEnum;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** 快照检查：分级、白名单、变体、内置词库隔离。 */
class SensitiveWordSnapshotTest {

    private static SensitiveWordSnapshot snapshot(long version, String... wordsAndActions) {
        Map<String, SensitiveWordActionEnum> terms = new LinkedHashMap<>();
        for (int i = 0; i < wordsAndActions.length; i += 2) {
            terms.put(wordsAndActions[i], SensitiveWordActionEnum.of(wordsAndActions[i + 1]));
        }
        return new SensitiveWordSnapshot(version, LocalDateTime.now(), SensitiveWordEngine.of(terms));
    }

    @Test
    void should_block_when_block_word_is_present() {
        SensitiveWordSnapshot snapshot = snapshot(7L, "测试违禁词", "BLOCK");
        SensitiveWordHit hit = snapshot.check("这段评价包含测试违禁词");

        assertThat(hit.isBlocked()).isTrue();
        assertThat(hit.getWords()).contains("测试违禁词");
        assertThat(hit.getVersion()).isEqualTo(7L);
    }

    @Test
    void should_review_when_review_word_is_present() {
        SensitiveWordSnapshot snapshot = snapshot(1L, "测试审核词", "REVIEW");
        SensitiveWordHit hit = snapshot.check("测试审核词在这里");

        assertThat(hit.isReview()).isTrue();
        assertThat(hit.isBlocked()).isFalse();
    }

    @Test
    void should_pass_when_no_word_matches() {
        SensitiveWordSnapshot snapshot = snapshot(1L, "测试违禁词", "BLOCK");

        assertThat(snapshot.check("这家店的菜很好吃").getAction()).isNull();
    }

    @Test
    void should_not_load_built_in_dictionary_when_custom_words_only() {
        SensitiveWordSnapshot snapshot = snapshot(1L, "测试违禁词", "BLOCK");

        assertThat(snapshot.getWordCount()).isEqualTo(1);
        assertThat(snapshot.check("五星红旗迎风飘扬").getAction()).isNull();
    }

    @Test
    void should_pass_when_allow_word_is_present() {
        SensitiveWordSnapshot snapshot = snapshot(1L, "三级", "BLOCK", "三级厨师", "ALLOW");

        assertThat(snapshot.check("我是三级厨师").getAction()).isNull();
        assertThat(snapshot.check("这是三级内容").isBlocked()).isTrue();
    }

    @Test
    void should_prefer_block_over_review_when_both_hit() {
        SensitiveWordSnapshot snapshot = snapshot(1L, "测试违禁词", "BLOCK", "测试审核词", "REVIEW");
        SensitiveWordHit hit = snapshot.check("测试违禁词与测试审核词");

        assertThat(hit.isBlocked()).isTrue();
        assertThat(hit.getWords()).contains("测试违禁词", "测试审核词");
    }

    @Test
    void should_match_when_separator_or_repeat_is_used() {
        SensitiveWordSnapshot snapshot = snapshot(1L, "色情", "BLOCK");

        assertThat(snapshot.check("色*情").isBlocked()).isTrue();
        assertThat(snapshot.check("色 情").isBlocked()).isTrue();
        assertThat(snapshot.check("色色情").isBlocked()).isTrue();
    }

    @Test
    void should_match_when_full_width_or_case_variant_is_used() {
        SensitiveWordSnapshot snapshot = snapshot(1L, "sex", "BLOCK");

        assertThat(snapshot.check("ＳＥＸ").isBlocked()).isTrue();
        assertThat(snapshot.check("SeX").isBlocked()).isTrue();
    }
}
