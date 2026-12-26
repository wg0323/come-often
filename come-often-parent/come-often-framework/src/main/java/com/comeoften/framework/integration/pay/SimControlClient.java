package com.comeoften.framework.integration.pay;

import com.comeoften.common.BizException;
import com.comeoften.common.ErrorCode;
import com.comeoften.framework.config.PayProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

/**
 * 仿真网关控制面客户端：开发环境由小程序支付适配层调用，把仿真订单推进为已支付并触发真实回调。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "comeoften.pay.gateway", havingValue = "wxpay", matchIfMissing = true)
public class SimControlClient {

    private static final MediaType JSON = MediaType.parse("application/json;charset=utf-8");

    private final PayProperties payProperties;

    private final OkHttpClient httpClient = new OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .build();

    /**
     * 调用仿真控制面 POST /__sim/orders/{outTradeNo}/pay，返回 HTTP 状态码（404 表示仿真侧尚无该订单）。
     */
    public int payOrder(String outTradeNo) {
        PayProperties.WxPay config = payProperties.getWxpay();
        if (!StringUtils.hasText(config.getBaseUrl())
                || !StringUtils.hasText(config.getSimProjectKey())
                || !StringUtils.hasText(config.getSimProjectToken())) {
            throw new BizException(ErrorCode.SYSTEM_ERROR,
                    "未配置仿真网关地址或项目令牌，无法推进仿真支付");
        }
        String base = config.getBaseUrl().endsWith("/")
                ? config.getBaseUrl().substring(0, config.getBaseUrl().length() - 1)
                : config.getBaseUrl();
        HttpUrl url = HttpUrl.parse(base + "/__sim/orders/" + outTradeNo + "/pay");
        if (url == null) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "仿真网关地址不合法");
        }
        Request request = new Request.Builder()
                .url(url)
                .post(RequestBody.create(new byte[0], JSON))
                .header("X-Sim-Project", config.getSimProjectKey())
                .header("X-Sim-Token", config.getSimProjectToken())
                .build();
        try (Response response = httpClient.newCall(request).execute()) {
            if (!response.isSuccessful() && response.code() != 404) {
                log.warn("仿真网关推进支付未成功: outTradeNo={}, httpStatus={}", outTradeNo, response.code());
            }
            return response.code();
        } catch (IOException e) {
            log.warn("仿真网关不可达: baseUrl={}, error={}", base, e.getMessage());
            throw new BizException(ErrorCode.SYSTEM_ERROR, "仿真网关不可达，请确认服务已启动");
        }
    }
}
