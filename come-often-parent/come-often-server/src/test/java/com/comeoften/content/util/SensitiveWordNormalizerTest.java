package com.comeoften.content.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** 归一化：全半角、大小写、零宽与符号、emoji。 */
class SensitiveWordNormalizerTest {

    @Test
    void should_unify_full_width_and_case_when_normalizing() {
        assertThat(SensitiveWordNormalizer.normalize("ＳＥＸ")).isEqualTo("sex");
        assertThat(SensitiveWordNormalizer.normalize("AbC１２３")).isEqualTo("abc123");
    }

    @Test
    void should_strip_zero_width_and_separators_when_normalizing() {
        assertThat(SensitiveWordNormalizer.normalize("色\u200B*情")).isEqualTo("色情");
        assertThat(SensitiveWordNormalizer.normalize(" 色 情 ")).isEqualTo("色情");
    }

    @Test
    void should_keep_chinese_and_digits_when_normalizing() {
        assertThat(SensitiveWordNormalizer.normalize("测试🍎123")).isEqualTo("测试123");
    }

    @Test
    void should_return_empty_when_text_is_blank() {
        assertThat(SensitiveWordNormalizer.normalize(null)).isEmpty();
        assertThat(SensitiveWordNormalizer.normalize(" \u3000 ")).isEmpty();
    }
}
