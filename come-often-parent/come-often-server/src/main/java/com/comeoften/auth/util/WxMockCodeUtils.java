package com.comeoften.auth.util;

/**
 * 微信 code 的 dev Mock 约定：前端把稳定标识与随机串拼成 {@code <key>#<nonce>}，
 * 既满足 starter 的一次性 code 校验，又让 Mock 客户端按稳定 key 派生出同一个 openid。
 *
 * <p>真实微信 code 只含 {@code [A-Za-z0-9_-]}，不含 {@code #}，因此这里可以无条件剥离。</p>
 */
public final class WxMockCodeUtils {

    private static final char NONCE_SEPARATOR = '#';

    private WxMockCodeUtils() {
    }

    /**
     * 去掉随机后缀，保留稳定标识。
     *
     * @param code 前端上报的 code
     * @return 剥离随机串后的 code
     */
    public static String stripNonce(String code) {
        if (code == null) {
            return null;
        }
        int index = code.lastIndexOf(NONCE_SEPARATOR);
        return index > 0 ? code.substring(0, index) : code;
    }
}
