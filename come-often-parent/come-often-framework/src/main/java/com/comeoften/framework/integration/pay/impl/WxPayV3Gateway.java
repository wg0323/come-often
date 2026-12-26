package com.comeoften.framework.integration.pay.impl;

import com.comeoften.common.BizException;
import com.comeoften.common.ErrorCode;
import com.comeoften.framework.config.PayProperties;
import com.comeoften.framework.integration.pay.PayChannel;
import com.comeoften.framework.integration.pay.PayGateway;
import com.comeoften.framework.integration.pay.model.CloseOrderOutcome;
import com.comeoften.framework.integration.pay.model.OrderQueryResult;
import com.comeoften.framework.integration.pay.model.PayNotifyResult;
import com.comeoften.framework.integration.pay.model.PayOrder;
import com.comeoften.framework.integration.pay.model.PrepayResult;
import com.comeoften.framework.integration.pay.model.RefundOrder;
import com.comeoften.framework.integration.pay.model.RefundQueryResult;
import com.comeoften.framework.integration.pay.model.RefundResult;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wechat.pay.java.core.RSAPublicKeyConfig;
import com.wechat.pay.java.core.exception.ServiceException;
import com.wechat.pay.java.core.http.DefaultHttpClientBuilder;
import com.wechat.pay.java.core.http.HttpClient;
import com.wechat.pay.java.service.payments.jsapi.JsapiService;
import com.wechat.pay.java.service.payments.jsapi.model.Amount;
import com.wechat.pay.java.service.payments.jsapi.model.CloseOrderRequest;
import com.wechat.pay.java.service.payments.jsapi.model.Payer;
import com.wechat.pay.java.service.payments.jsapi.model.PrepayRequest;
import com.wechat.pay.java.service.payments.jsapi.model.PrepayResponse;
import com.wechat.pay.java.service.payments.jsapi.model.QueryOrderByOutTradeNoRequest;
import com.wechat.pay.java.service.payments.model.Transaction;
import com.wechat.pay.java.service.refund.RefundService;
import com.wechat.pay.java.service.refund.model.AmountReq;
import com.wechat.pay.java.service.refund.model.CreateRequest;
import com.wechat.pay.java.service.refund.model.QueryByOutRefundNoRequest;
import com.wechat.pay.java.service.refund.model.Refund;
import com.wechat.pay.java.service.refund.model.Status;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 微信支付 APIv3 公钥模式网关：JSAPI 下单与调起签名、回调验签与 AES-256-GCM 解密、退款受理。
 *
 * <p>下单与退款走官方 wechatpay-java SDK；配置 base-url 时用 OkHttp 拦截器把官方域名改写到仿真网关
 * （签名串只含路径与查询串，不受域名改写影响）。回调验签与解密按协议直接实现，便于统一处理支付/退款事件。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "comeoften.pay.gateway", havingValue = "wxpay", matchIfMissing = true)
public class WxPayV3Gateway implements PayGateway {

    private static final String EVENT_PAY_SUCCESS = "TRANSACTION.SUCCESS";
    private static final String HEADER_SIGNATURE = "Wechatpay-Signature";
    private static final String HEADER_TIMESTAMP = "Wechatpay-Timestamp";
    private static final String HEADER_NONCE = "Wechatpay-Nonce";
    private static final String HEADER_SERIAL = "Wechatpay-Serial";
    private static final String SIGN_TYPE_RSA = "RSA";
    private static final String CURRENCY_CNY = "CNY";
    private static final int AES_GCM_TAG_BITS = 128;
    private static final int AES_V3_KEY_BYTES = 32;
    private static final int MAX_DESCRIPTION_LENGTH = 127;
    private static final int MAX_REFUND_REASON_LENGTH = 80;
    private static final String CLASSPATH_PREFIX = "classpath:";

    private final PayProperties payProperties;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private PayProperties.WxPay config;

    private PrivateKey merchantPrivateKey;

    private PublicKey platformPublicKey;

    private JsapiService jsapiService;

    private RefundService refundService;

    @PostConstruct
    void init() {
        config = payProperties.getWxpay();
        requireText(config.getAppId(), "comeoften.pay.wxpay.app-id");
        requireText(config.getMchId(), "comeoften.pay.wxpay.mch-id");
        requireText(config.getCertSerialNo(), "comeoften.pay.wxpay.cert-serial-no");
        requireText(config.getApiV3Key(), "comeoften.pay.wxpay.api-v3-key");
        requireText(config.getPublicKeyId(), "comeoften.pay.wxpay.public-key-id");
        requireText(config.getNotifyUrl(), "comeoften.pay.wxpay.notify-url");
        if (config.getApiV3Key().getBytes(StandardCharsets.UTF_8).length != AES_V3_KEY_BYTES) {
            throw new IllegalStateException("comeoften.pay.wxpay.api-v3-key 必须为 32 字节");
        }
        String privateKeyPem = readKeyText(config.getPrivateKeyPath(), "商户私钥");
        String publicKeyPem = readKeyText(config.getPublicKeyPath(), "微信支付公钥");
        merchantPrivateKey = parsePrivateKey(privateKeyPem);
        platformPublicKey = parsePublicKey(publicKeyPem);

        RSAPublicKeyConfig sdkConfig = new RSAPublicKeyConfig.Builder()
                .merchantId(config.getMchId())
                .privateKey(privateKeyPem)
                .merchantSerialNumber(config.getCertSerialNo())
                .publicKey(publicKeyPem)
                .publicKeyId(config.getPublicKeyId())
                .apiV3Key(config.getApiV3Key())
                .build();
        HttpClient httpClient = buildHttpClient(sdkConfig);
        jsapiService = new JsapiService.Builder().config(sdkConfig).httpClient(httpClient).build();
        refundService = new RefundService.Builder().config(sdkConfig).httpClient(httpClient).build();
        log.info("微信支付 V3 网关初始化完成: mchId={}, appId={}, baseUrl={}, notifyUrl={}",
                config.getMchId(), config.getAppId(),
                StringUtils.hasText(config.getBaseUrl()) ? config.getBaseUrl() : "wechatpay-official",
                config.getNotifyUrl());
    }

    @Override
    public PrepayResult prepay(PayOrder order) {
        if (!StringUtils.hasText(order.getOpenid())) {
            throw new BizException(ErrorCode.PARAM_INVALID, "会员缺少微信支付标识，请重新登录后再支付");
        }
        PrepayRequest request = new PrepayRequest();
        request.setAppid(config.getAppId());
        request.setMchid(config.getMchId());
        request.setDescription(truncate(StringUtils.hasText(order.getSubject())
                ? order.getSubject() : "订单 " + order.getOutTradeNo(), MAX_DESCRIPTION_LENGTH));
        request.setOutTradeNo(order.getOutTradeNo());
        request.setNotifyUrl(config.getNotifyUrl());
        if (order.getExpireTime() != null) {
            request.setTimeExpire(formatRfc3339(order.getExpireTime()));
        }
        Amount amount = new Amount();
        amount.setTotal(toCents(order.getPayAmount()));
        amount.setCurrency(CURRENCY_CNY);
        request.setAmount(amount);
        Payer payer = new Payer();
        payer.setOpenid(order.getOpenid());
        request.setPayer(payer);
        try {
            PrepayResponse response = jsapiService.prepay(request);
            PrepayResult result = new PrepayResult();
            result.setGateway(PayChannel.WXPAY_V3);
            result.setOutTradeNo(order.getOutTradeNo());
            result.setPrepayId(response.getPrepayId());
            result.setPayAmount(order.getPayAmount());
            result.setPayParams(buildJsapiPayParams(response.getPrepayId()));
            log.info("微信支付 JSAPI 预下单成功: outTradeNo={}, payAmount={}",
                    order.getOutTradeNo(), order.getPayAmount());
            return result;
        } catch (RuntimeException e) {
            log.error("微信支付 JSAPI 下单失败: outTradeNo={}, error={}", order.getOutTradeNo(), e.getMessage());
            throw new BizException(ErrorCode.SYSTEM_ERROR, "微信支付下单失败，请稍后重试");
        }
    }

    @Override
    public RefundResult refund(RefundOrder order) {
        CreateRequest request = new CreateRequest();
        request.setOutTradeNo(order.getOutTradeNo());
        request.setOutRefundNo(order.getRefundNo());
        if (StringUtils.hasText(order.getReason())) {
            request.setReason(truncate(order.getReason(), MAX_REFUND_REASON_LENGTH));
        }
        if (StringUtils.hasText(config.getRefundNotifyUrl())) {
            request.setNotifyUrl(config.getRefundNotifyUrl());
        }
        AmountReq amount = new AmountReq();
        amount.setRefund(toCentsLong(order.getRefundAmount()));
        amount.setTotal(toCentsLong(order.getTotalAmount()));
        amount.setCurrency(CURRENCY_CNY);
        request.setAmount(amount);
        try {
            Refund refund = refundService.create(request);
            RefundResult result = new RefundResult();
            result.setRefundNo(order.getRefundNo());
            result.setChannelRefundNo(refund.getRefundId());
            result.setRefundStatus(refund.getStatus() == null ? "" : refund.getStatus().name());
            result.setSuccess(refund.getStatus() == Status.SUCCESS || refund.getStatus() == Status.PROCESSING);
            log.info("微信支付退款已受理: refundNo={}, refundId={}, status={}",
                    order.getRefundNo(), refund.getRefundId(), refund.getStatus());
            return result;
        } catch (RuntimeException e) {
            log.error("微信支付退款申请失败: refundNo={}, error={}", order.getRefundNo(), e.getMessage());
            throw new BizException(ErrorCode.SYSTEM_ERROR, "微信支付退款申请失败，请稍后重试");
        }
    }

    @Override
    public boolean verifySign(String body, Map<String, String> headers) {
        if (body == null || headers == null) {
            return false;
        }
        String timestamp = header(headers, HEADER_TIMESTAMP);
        String nonce = header(headers, HEADER_NONCE);
        String signature = header(headers, HEADER_SIGNATURE);
        String serial = header(headers, HEADER_SERIAL);
        if (!StringUtils.hasText(timestamp) || !StringUtils.hasText(nonce)
                || !StringUtils.hasText(signature) || !StringUtils.hasText(serial)) {
            return false;
        }
        if (!config.getPublicKeyId().equals(serial)) {
            return false;
        }
        String message = timestamp + "\n" + nonce + "\n" + body + "\n";
        try {
            Signature verifier = Signature.getInstance("SHA256withRSA");
            verifier.initVerify(platformPublicKey);
            verifier.update(message.getBytes(StandardCharsets.UTF_8));
            return verifier.verify(Base64.getDecoder().decode(signature));
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public PayNotifyResult parseNotify(String body, Map<String, String> headers) {
        if (!verifySign(body, headers)) {
            throw new BizException(ErrorCode.PAY_SIGN_INVALID);
        }
        try {
            JsonNode root = objectMapper.readTree(body);
            String eventType = root.path("event_type").asText("");
            JsonNode resource = root.path("resource");
            String plaintext = decryptResource(resource);
            JsonNode data = objectMapper.readTree(plaintext);

            PayNotifyResult result = new PayNotifyResult();
            result.setEventType(eventType);
            if (EVENT_PAY_SUCCESS.equals(eventType)) {
                requirePlainText(data, "appid", config.getAppId());
                requirePlainText(data, "mchid", config.getMchId());
                result.setOutTradeNo(data.path("out_trade_no").asText(null));
                result.setTradeNo(data.path("transaction_id").asText(null));
                JsonNode amount = data.path("amount");
                JsonNode amountNode = amount.has("total") ? amount.get("total") : amount.get("payer_total");
                if (amountNode == null || !amountNode.isNumber()) {
                    throw new BizException(ErrorCode.PAY_NOTIFY_INVALID, "微信支付回调缺少金额");
                }
                result.setPayAmount(BigDecimal.valueOf(amountNode.asLong()).movePointLeft(2));
                result.setChannel(PayChannel.WXPAY_V3);
                result.setSuccess("SUCCESS".equals(data.path("trade_state").asText()));
                result.setPaidAt(parseTime(data.path("success_time").asText(null), "success_time"));
                return result;
            }
            if (eventType.startsWith("REFUND.")) {
                requirePlainText(data, "mchid", config.getMchId());
                result.setOutRefundNo(data.path("out_refund_no").asText(null));
                result.setChannelRefundNo(data.path("refund_id").asText(null));
                result.setRefundStatus(data.path("refund_status").asText(eventType.substring("REFUND.".length())));
                JsonNode amountNode = data.path("amount").path("refund");
                if (amountNode.isNumber()) {
                    result.setRefundAmount(BigDecimal.valueOf(amountNode.asLong()).movePointLeft(2));
                }
                result.setChannel(PayChannel.WXPAY_V3);
                result.setSuccess("SUCCESS".equals(result.getRefundStatus()));
                result.setPaidAt(parseTime(data.path("success_time").asText(null), "success_time"));
                return result;
            }
            log.info("收到非支付/退款通知，仅应答不更改业务状态: eventType={}", eventType);
            return result;
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            log.warn("微信支付回调解密或解析失败: {}", e.getMessage());
            throw new BizException(ErrorCode.PAY_NOTIFY_INVALID, "微信支付回调报文解析失败");
        }
    }

    @Override
    public OrderQueryResult queryOrder(String outTradeNo) {
        QueryOrderByOutTradeNoRequest request = new QueryOrderByOutTradeNoRequest();
        request.setOutTradeNo(outTradeNo);
        request.setMchid(config.getMchId());
        try {
            Transaction transaction = jsapiService.queryOrderByOutTradeNo(request);
            OrderQueryResult result = new OrderQueryResult();
            result.setOutTradeNo(outTradeNo);
            result.setTradeState(transaction.getTradeState() == null ? "" : transaction.getTradeState().name());
            result.setTradeNo(transaction.getTransactionId());
            if (transaction.getAmount() != null && transaction.getAmount().getTotal() != null) {
                result.setPayAmount(centsToYuan(transaction.getAmount().getTotal().longValue()));
            }
            result.setPaidAt(parseTime(transaction.getSuccessTime(), "success_time"));
            return result;
        } catch (ServiceException e) {
            if ("ORDER_NOT_EXIST".equals(e.getErrorCode()) || e.getHttpStatusCode() == 404) {
                OrderQueryResult result = new OrderQueryResult();
                result.setOutTradeNo(outTradeNo);
                result.setTradeState("NOT_EXIST");
                return result;
            }
            log.error("微信支付查单失败: outTradeNo={}, error={}", outTradeNo, e.getErrorMessage());
            throw new BizException(ErrorCode.SYSTEM_ERROR, "微信支付查单失败，请稍后重试");
        } catch (RuntimeException e) {
            log.error("微信支付查单异常: outTradeNo={}, error={}", outTradeNo, e.getMessage());
            throw new BizException(ErrorCode.SYSTEM_ERROR, "微信支付查单失败，请稍后重试");
        }
    }

    @Override
    public CloseOrderOutcome closeOrder(String outTradeNo) {
        CloseOrderRequest request = new CloseOrderRequest();
        request.setOutTradeNo(outTradeNo);
        request.setMchid(config.getMchId());
        try {
            jsapiService.closeOrder(request);
            return CloseOrderOutcome.CLOSED;
        } catch (ServiceException e) {
            if ("ORDERPAID".equals(e.getErrorCode())) {
                return CloseOrderOutcome.ALREADY_PAID;
            }
            if ("ORDER_CLOSED".equals(e.getErrorCode())) {
                return CloseOrderOutcome.CLOSED;
            }
            if ("ORDER_NOT_EXIST".equals(e.getErrorCode()) || e.getHttpStatusCode() == 404) {
                return CloseOrderOutcome.NOT_EXIST;
            }
            log.error("微信支付关单失败: outTradeNo={}, error={}", outTradeNo, e.getErrorMessage());
            throw new BizException(ErrorCode.SYSTEM_ERROR, "关闭微信支付订单失败，请稍后重试");
        } catch (RuntimeException e) {
            log.error("微信支付关单异常: outTradeNo={}, error={}", outTradeNo, e.getMessage());
            throw new BizException(ErrorCode.SYSTEM_ERROR, "关闭微信支付订单失败，请稍后重试");
        }
    }

    @Override
    public RefundQueryResult queryRefund(String outRefundNo) {
        QueryByOutRefundNoRequest request = new QueryByOutRefundNoRequest();
        request.setOutRefundNo(outRefundNo);
        try {
            Refund refund = refundService.queryByOutRefundNo(request);
            RefundQueryResult result = new RefundQueryResult();
            result.setRefundNo(outRefundNo);
            result.setChannelRefundNo(refund.getRefundId());
            result.setRefundStatus(refund.getStatus() == null ? "" : refund.getStatus().name());
            if (refund.getAmount() != null && refund.getAmount().getRefund() != null) {
                result.setRefundAmount(centsToYuan(refund.getAmount().getRefund()));
            }
            return result;
        } catch (ServiceException e) {
            if ("RESOURCE_NOT_EXISTS".equals(e.getErrorCode()) || e.getHttpStatusCode() == 404) {
                RefundQueryResult result = new RefundQueryResult();
                result.setRefundNo(outRefundNo);
                result.setRefundStatus("NOT_EXIST");
                return result;
            }
            log.error("微信支付退款查单失败: outRefundNo={}, error={}", outRefundNo, e.getErrorMessage());
            throw new BizException(ErrorCode.SYSTEM_ERROR, "查询微信支付退款失败，请稍后重试");
        } catch (RuntimeException e) {
            log.error("微信支付退款查单异常: outRefundNo={}, error={}", outRefundNo, e.getMessage());
            throw new BizException(ErrorCode.SYSTEM_ERROR, "查询微信支付退款失败，请稍后重试");
        }
    }

    private static void requirePlainText(JsonNode data, String field, String expected) {
        String actual = data.path(field).asText("");
        if (!expected.equals(actual)) {
            throw new BizException(ErrorCode.PAY_NOTIFY_INVALID, "微信支付回调商户信息不匹配");
        }
    }

    private static LocalDateTime parseTime(String value, String field) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return OffsetDateTime.parse(value)
                    .atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
        } catch (DateTimeParseException e) {
            log.warn("微信支付回调 {} 解析失败: {}", field, value);
            return null;
        }
    }

    private static String formatRfc3339(LocalDateTime time) {
        return time.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
    }

    private static BigDecimal centsToYuan(long cents) {
        return BigDecimal.valueOf(cents).movePointLeft(2);
    }

    private Map<String, String> buildJsapiPayParams(String prepayId) {
        String timeStamp = String.valueOf(Instant.now().getEpochSecond());
        String nonceStr = UUID.randomUUID().toString().replace("-", "");
        String packageValue = "prepay_id=" + prepayId;
        String message = config.getAppId() + "\n" + timeStamp + "\n" + nonceStr + "\n" + packageValue + "\n";
        Map<String, String> params = new LinkedHashMap<>();
        params.put("timeStamp", timeStamp);
        params.put("nonceStr", nonceStr);
        params.put("package", packageValue);
        params.put("signType", SIGN_TYPE_RSA);
        params.put("paySign", rsaSign(message));
        return params;
    }

    private HttpClient buildHttpClient(RSAPublicKeyConfig sdkConfig) {
        OkHttpClient.Builder okBuilder = new OkHttpClient.Builder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS);
        if (StringUtils.hasText(config.getBaseUrl())) {
            URI base = URI.create(config.getBaseUrl());
            String scheme = base.getScheme();
            String host = base.getHost();
            int port = base.getPort() > 0 ? base.getPort() : ("https".equalsIgnoreCase(scheme) ? 443 : 80);
            okBuilder.addInterceptor(chain -> {
                HttpUrl original = chain.request().url();
                HttpUrl rewritten = original.newBuilder().scheme(scheme).host(host).port(port).build();
                return chain.proceed(chain.request().newBuilder().url(rewritten).build());
            });
        }
        return new DefaultHttpClientBuilder()
                .config(sdkConfig)
                .okHttpClient(okBuilder.build())
                .build();
    }

    private String decryptResource(JsonNode resource) throws Exception {
        String ciphertext = resource.path("ciphertext").asText("");
        String nonce = resource.path("nonce").asText("");
        String associatedData = resource.path("associated_data").asText("");
        if (!StringUtils.hasText(ciphertext) || !StringUtils.hasText(nonce)) {
            throw new BizException(ErrorCode.PAY_NOTIFY_INVALID, "微信支付回调缺少加密资源");
        }
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        SecretKeySpec key = new SecretKeySpec(config.getApiV3Key().getBytes(StandardCharsets.UTF_8), "AES");
        cipher.init(Cipher.DECRYPT_MODE, key,
                new GCMParameterSpec(AES_GCM_TAG_BITS, nonce.getBytes(StandardCharsets.UTF_8)));
        if (StringUtils.hasText(associatedData)) {
            cipher.updateAAD(associatedData.getBytes(StandardCharsets.UTF_8));
        }
        byte[] decrypted = cipher.doFinal(Base64.getDecoder().decode(ciphertext));
        return new String(decrypted, StandardCharsets.UTF_8);
    }

    private String rsaSign(String message) {
        try {
            Signature signer = Signature.getInstance("SHA256withRSA");
            signer.initSign(merchantPrivateKey);
            signer.update(message.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(signer.sign());
        } catch (Exception e) {
            throw new IllegalStateException("微信支付调起参数签名失败", e);
        }
    }

    private String readKeyText(String location, String label) {
        if (!StringUtils.hasText(location)) {
            throw new IllegalStateException("未配置" + label + "路径");
        }
        try {
            if (location.startsWith(CLASSPATH_PREFIX)) {
                ClassPathResource resource = new ClassPathResource(location.substring(CLASSPATH_PREFIX.length()));
                try (InputStream in = resource.getInputStream()) {
                    return new String(in.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
            return Files.readString(resolveFile(location), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("读取" + label + "失败: " + location, e);
        }
    }

    /**
     * 相对路径从启动目录逐级向上查找，兼容从仓库根或父工程目录启动 dev 配置。
     */
    private static Path resolveFile(String location) {
        Path path = Path.of(location);
        if (path.isAbsolute()) {
            return path;
        }
        Path dir = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize();
        for (int i = 0; i < 3; i++) {
            Path candidate = dir.resolve(location).normalize();
            if (Files.exists(candidate)) {
                return candidate;
            }
            if (dir.getParent() == null) {
                break;
            }
            dir = dir.getParent();
        }
        return path;
    }

    private static PrivateKey parsePrivateKey(String pem) {
        try {
            return KeyFactory.getInstance("RSA")
                    .generatePrivate(new PKCS8EncodedKeySpec(decodePem(pem)));
        } catch (Exception e) {
            throw new IllegalStateException("商户私钥格式非法", e);
        }
    }

    private static PublicKey parsePublicKey(String pem) {
        try {
            return KeyFactory.getInstance("RSA")
                    .generatePublic(new X509EncodedKeySpec(decodePem(pem)));
        } catch (Exception e) {
            throw new IllegalStateException("微信支付公钥格式非法", e);
        }
    }

    private static byte[] decodePem(String pem) {
        return Base64.getMimeDecoder().decode(pem.replaceAll("-----[A-Z ]+-----", ""));
    }

    private static int toCents(BigDecimal amount) {
        try {
            return amount.movePointRight(2).setScale(0, RoundingMode.UNNECESSARY).intValueExact();
        } catch (ArithmeticException e) {
            throw new BizException(ErrorCode.ORDER_PAY_AMOUNT_INVALID, "支付金额最多两位小数");
        }
    }

    private static Long toCentsLong(BigDecimal amount) {
        return (long) toCents(amount);
    }

    private static String header(Map<String, String> headers, String name) {
        String value = headers.get(name);
        if (value != null) {
            return value;
        }
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(name)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private static String truncate(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    private static void requireText(String value, String key) {
        if (!StringUtils.hasText(value)) {
            throw new IllegalStateException("缺少微信支付配置: " + key);
        }
    }
}
