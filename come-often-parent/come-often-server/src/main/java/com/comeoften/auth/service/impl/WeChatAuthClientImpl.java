package com.comeoften.auth.service.impl;

import com.comeoften.framework.config.WxProperties;
import com.comeoften.framework.integration.wechat.MiniAppClient;
import com.comeoften.auth.util.WxMockCodeUtils;
import com.example.auth.core.error.AuthException;
import com.example.auth.core.spi.WeChatAuthClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.regex.Pattern;

/**
 * 把 auth-starter 的微信换号 SPI 转接到项目既有的 {@link MiniAppClient}。
 *
 * <p>保留 dev Mock 的两个验收能力：手输手机号直接成为会员手机号；同一个 Mock key 始终映射到同一个 openid。
 * 微信侧失败统一翻译成 {@link AuthException}，避免 BizException 冒泡成 500。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WeChatAuthClientImpl implements WeChatAuthClient {

    private static final Pattern PHONE_PATTERN = Pattern.compile("^1[3-9]\\d{9}$");

    private final MiniAppClient miniAppClient;

    private final WxProperties wxProperties;

    @Override
    public String getPhoneNumber(String phoneCode, WeChatApp app) {
        String code = WxMockCodeUtils.stripNonce(phoneCode);
        if (wxProperties.isMockEnabled() && StringUtils.hasText(code) && PHONE_PATTERN.matcher(code).matches()) {
            log.debug("dev Mock 直接使用手输手机号: {}", code);
            return code;
        }
        try {
            return miniAppClient.getPhoneNumber(code, null);
        } catch (RuntimeException ex) {
            log.warn("微信手机号换取失败: {}", ex.getMessage());
            throw AuthException.wechatCodeInvalid();
        }
    }

    @Override
    public String getOpenid(String jsCode, WeChatApp app) {
        try {
            return miniAppClient.code2Session(WxMockCodeUtils.stripNonce(jsCode), null).getOpenid();
        } catch (RuntimeException ex) {
            log.warn("微信 openid 换取失败: {}", ex.getMessage());
            throw AuthException.wechatCodeInvalid();
        }
    }
}
