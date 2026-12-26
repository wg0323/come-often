package com.comeoften.framework.integration.pay.impl;

import com.comeoften.common.BizException;
import com.comeoften.common.ErrorCode;
import com.comeoften.framework.config.PayProperties;
import com.comeoften.framework.integration.pay.PayChannel;
import com.comeoften.framework.integration.pay.model.PayNotifyResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WxPayV3GatewayTest {

    private static final String APP_ID = "wx0000000000000001";
    private static final String MCH_ID = "1900000001";
    private static final String SERIAL = "5A1B2C3D4E5F60718293A4B5C6D7E8F901234567";
    private static final String PUBLIC_KEY_ID = "PUB_KEY_ID_TEST";
    private static final String API_V3_KEY = "0123456789abcdef0123456789abcdef";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private KeyPair merchantKeys;
    private KeyPair platformKeys;
    private WxPayV3Gateway gateway;

    @BeforeEach
    void setUp(@TempDir Path tempDir) throws Exception {
        merchantKeys = rsaKeyPair();
        platformKeys = rsaKeyPair();
        Path privateKeyFile = tempDir.resolve("merchant_private.pem");
        Path publicKeyFile = tempDir.resolve("wechatpay_public.pem");
        Files.writeString(privateKeyFile, pem("PRIVATE KEY", merchantKeys.getPrivate().getEncoded()));
        Files.writeString(publicKeyFile, pem("PUBLIC KEY", platformKeys.getPublic().getEncoded()));

        PayProperties.WxPay wxPay = new PayProperties.WxPay();
        wxPay.setAppId(APP_ID);
        wxPay.setMchId(MCH_ID);
        wxPay.setCertSerialNo(SERIAL);
        wxPay.setApiV3Key(API_V3_KEY);
        wxPay.setPrivateKeyPath(privateKeyFile.toString());
        wxPay.setPublicKeyPath(publicKeyFile.toString());
        wxPay.setPublicKeyId(PUBLIC_KEY_ID);
        wxPay.setNotifyUrl("http://127.0.0.1:8080/api/pay/notify");
        PayProperties properties = new PayProperties();
        properties.setWxpay(wxPay);
        gateway = new WxPayV3Gateway(properties);
        gateway.init();
    }

    @Test
    void should_build_signed_jsapi_pay_params() throws Exception {
        @SuppressWarnings("unchecked")
        Map<String, String> params = ReflectionTestUtils.invokeMethod(gateway, "buildJsapiPayParams", "wx123");
        assertThat(params).containsKeys("timeStamp", "nonceStr", "package", "signType", "paySign");
        assertThat(params.get("package")).isEqualTo("prepay_id=wx123");
        assertThat(params.get("signType")).isEqualTo("RSA");
        String message = APP_ID + "\n" + params.get("timeStamp") + "\n" + params.get("nonceStr")
                + "\n" + params.get("package") + "\n";
        assertThat(verify(message, params.get("paySign"), merchantKeys.getPublic())).isTrue();
    }

    @Test
    void should_verify_and_decrypt_transaction_success_notification() throws Exception {
        String body = transactionNotification("TRANSACTION.SUCCESS", "CO202612260001", 6800);
        Map<String, String> headers = signedHeaders(body);

        assertThat(gateway.verifySign(body, headers)).isTrue();
        PayNotifyResult result = gateway.parseNotify(body, headers);

        assertThat(result.getEventType()).isEqualTo("TRANSACTION.SUCCESS");
        assertThat(result.getOutTradeNo()).isEqualTo("CO202612260001");
        assertThat(result.getTradeNo()).isEqualTo("4200000000000000000000000001");
        assertThat(result.getPayAmount()).isEqualByComparingTo("68.00");
        assertThat(result.getChannel()).isEqualTo(PayChannel.WXPAY_V3);
        assertThat(result.getSuccess()).isTrue();
        assertThat(result.getPaidAt()).isEqualTo(OffsetDateTime.parse("2026-12-26T13:29:36+08:00")
                .atZoneSameInstant(java.time.ZoneId.systemDefault()).toLocalDateTime());
    }

    @Test
    void should_ignore_non_payment_event_after_decryption() throws Exception {
        String body = transactionNotification("REFUND.SUCCESS", "CO202612260001", 6800);
        Map<String, String> headers = signedHeaders(body);

        PayNotifyResult result = gateway.parseNotify(body, headers);

        assertThat(result.getEventType()).isEqualTo("REFUND.SUCCESS");
        assertThat(result.getOutTradeNo()).isNull();
    }

    @Test
    void should_decrypt_refund_notification() throws Exception {
        Map<String, Object> refund = new LinkedHashMap<>();
        refund.put("mchid", MCH_ID);
        refund.put("out_trade_no", "CO202612260001");
        refund.put("transaction_id", "4200000000000000000000000001");
        refund.put("out_refund_no", "RF202612260001");
        refund.put("refund_id", "50331722254395801145383255276419");
        refund.put("refund_status", "SUCCESS");
        refund.put("success_time", "2026-12-26T13:30:12+08:00");
        refund.put("amount", Map.of("total", 6800, "refund", 6800,
                "payer_total", 6800, "payer_refund", 6800));
        String body = notification("REFUND.SUCCESS", "refund", refund);
        Map<String, String> headers = signedHeaders(body);

        PayNotifyResult result = gateway.parseNotify(body, headers);

        assertThat(result.getEventType()).isEqualTo("REFUND.SUCCESS");
        assertThat(result.getOutRefundNo()).isEqualTo("RF202612260001");
        assertThat(result.getChannelRefundNo()).isEqualTo("50331722254395801145383255276419");
        assertThat(result.getRefundStatus()).isEqualTo("SUCCESS");
        assertThat(result.getRefundAmount()).isEqualByComparingTo("68.00");
        assertThat(result.getSuccess()).isTrue();
    }

    @Test
    void should_reject_notification_when_merchant_does_not_match() throws Exception {
        Map<String, Object> transaction = transaction("CO202612260001", 6800);
        transaction.put("mchid", "1900009999");
        String body = notification("TRANSACTION.SUCCESS", "transaction", transaction);
        Map<String, String> headers = signedHeaders(body);

        assertThatThrownBy(() -> gateway.parseNotify(body, headers))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getErrorCode())
                .isEqualTo(ErrorCode.PAY_NOTIFY_INVALID);
    }

    @Test
    void should_reject_tampered_body_or_wrong_serial() throws Exception {
        String body = transactionNotification("TRANSACTION.SUCCESS", "CO202612260001", 6800);
        Map<String, String> headers = signedHeaders(body);

        assertThat(gateway.verifySign(body + " ", headers)).isFalse();

        Map<String, String> wrongSerial = new LinkedHashMap<>(headers);
        wrongSerial.put("Wechatpay-Serial", "PUB_KEY_ID_OTHER");
        assertThat(gateway.verifySign(body, wrongSerial)).isFalse();
        assertThatThrownBy(() -> gateway.parseNotify(body, wrongSerial))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getErrorCode())
                .isEqualTo(ErrorCode.PAY_SIGN_INVALID);
    }

    private String transactionNotification(String eventType, String outTradeNo, int total) throws Exception {
        return notification(eventType, "transaction", transaction(outTradeNo, total));
    }

    private Map<String, Object> transaction(String outTradeNo, int total) {
        Map<String, Object> transaction = new LinkedHashMap<>();
        transaction.put("appid", APP_ID);
        transaction.put("mchid", MCH_ID);
        transaction.put("out_trade_no", outTradeNo);
        transaction.put("transaction_id", "4200000000000000000000000001");
        transaction.put("trade_state", "SUCCESS");
        transaction.put("success_time", "2026-12-26T13:29:36+08:00");
        transaction.put("amount", Map.of("total", total, "payer_total", total, "currency", "CNY"));
        return transaction;
    }

    private String notification(String eventType, String originalType, Map<String, Object> resourceData)
            throws Exception {
        String plaintext = MAPPER.writeValueAsString(resourceData);
        String resourceNonce = "resourceNonce1";
        String ciphertext = encrypt(plaintext, originalType, resourceNonce);
        Map<String, Object> resource = new LinkedHashMap<>();
        resource.put("original_type", originalType);
        resource.put("algorithm", "AEAD_AES_256_GCM");
        resource.put("ciphertext", ciphertext);
        resource.put("associated_data", originalType);
        resource.put("nonce", resourceNonce);
        Map<String, Object> outer = new LinkedHashMap<>();
        outer.put("id", "evt-1");
        outer.put("create_time", "2026-12-26T13:29:36+08:00");
        outer.put("resource_type", "encrypt-resource");
        outer.put("event_type", eventType);
        outer.put("summary", "支付成功");
        outer.put("resource", resource);
        return MAPPER.writeValueAsString(outer);
    }

    private Map<String, String> signedHeaders(String body) throws Exception {
        String timestamp = String.valueOf(System.currentTimeMillis() / 1000);
        String nonce = "headerNonce1234";
        String message = timestamp + "\n" + nonce + "\n" + body + "\n";
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Wechatpay-Timestamp", timestamp);
        headers.put("Wechatpay-Nonce", nonce);
        headers.put("Wechatpay-Signature", sign(message, platformKeys.getPrivate()));
        headers.put("Wechatpay-Serial", PUBLIC_KEY_ID);
        return headers;
    }

    private static String encrypt(String plaintext, String associatedData, String nonce) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        SecretKeySpec key = new SecretKeySpec(API_V3_KEY.getBytes(StandardCharsets.UTF_8), "AES");
        cipher.init(Cipher.ENCRYPT_MODE, key,
                new GCMParameterSpec(128, nonce.getBytes(StandardCharsets.UTF_8)));
        cipher.updateAAD(associatedData.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8)));
    }

    private static String sign(String message, PrivateKey privateKey) throws Exception {
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(privateKey);
        signer.update(message.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(signer.sign());
    }

    private static boolean verify(String message, String signatureBase64, PublicKey publicKey) throws Exception {
        Signature verifier = Signature.getInstance("SHA256withRSA");
        verifier.initVerify(publicKey);
        verifier.update(message.getBytes(StandardCharsets.UTF_8));
        return verifier.verify(Base64.getDecoder().decode(signatureBase64));
    }

    private static KeyPair rsaKeyPair() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        return generator.generateKeyPair();
    }

    private static String pem(String type, byte[] der) {
        return "-----BEGIN " + type + "-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII)).encodeToString(der)
                + "\n-----END " + type + "-----\n";
    }
}
