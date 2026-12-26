package com.comeoften.framework.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 支付配置。微信支付 V3 公钥模式，dev 默认指向 wechatpay-v3-sim 仿真网关；
 * 切真实商户时只换环境变量（base-url 留空走官方域名）。
 */
@Data
@Component
@ConfigurationProperties(prefix = "comeoften.pay")
public class PayProperties {

    private static final String DEFAULT_GATEWAY = "wxpay";

    private String gateway = DEFAULT_GATEWAY;

    private WxPay wxpay = new WxPay();

    /**
     * 微信支付 V3 公钥模式凭据与回调配置。
     */
    @Data
    public static class WxPay {

        /** 仿真网关地址，如 http://127.0.0.1:18080；留空时走微信官方域名。 */
        private String baseUrl;

        /** 小程序 AppID，与商户号绑定；仿真网关 demo 商户固定 wx0000000000000001。 */
        private String appId;

        private String mchId;

        /** 商户证书序列号（Authorization 的 serial_no）。 */
        private String certSerialNo;

        private String apiV3Key;

        /** 商户私钥 PEM，支持 classpath: 前缀或文件路径。 */
        private String privateKeyPath;

        /** 微信支付公钥 PEM，支持 classpath: 前缀或文件路径。 */
        private String publicKeyPath;

        /** 微信支付公钥 ID（PUB_KEY_ID_ 开头），用于应答与回调验签。 */
        private String publicKeyId;

        /** 支付结果回调地址，需仿真网关可访问且端口在白名单内。 */
        private String notifyUrl;

        /** 退款结果回调地址，留空时不向渠道传退款 notify_url。 */
        private String refundNotifyUrl;

        /** 仿真网关控制面项目标识，仅 dev 手动推进支付使用。 */
        private String simProjectKey;

        /** 仿真网关控制面项目令牌，仅 dev 手动推进支付使用。 */
        private String simProjectToken;
    }
}
