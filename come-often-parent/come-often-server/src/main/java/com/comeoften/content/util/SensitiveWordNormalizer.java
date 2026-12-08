package com.comeoften.content.util;

import java.text.Normalizer;

/**
 * 匹配前归一化：NFKC 统一全半角与兼容字符，转小写，再只保留字母与数字。
 * 去掉了空白、标点、零宽字符与 emoji，等价于把「色*情」「色 情」压成「色情」。
 * 拼音与同音变体不在这里处理。
 */
public final class SensitiveWordNormalizer {

    private SensitiveWordNormalizer() {
    }

    public static String normalize(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        String compatible = Normalizer.normalize(text, Normalizer.Form.NFKC);
        StringBuilder builder = new StringBuilder(compatible.length());
        compatible.codePoints().forEach(codePoint -> {
            if (Character.isLetterOrDigit(codePoint)) {
                builder.appendCodePoint(Character.toLowerCase(codePoint));
            }
        });
        return builder.toString();
    }
}
