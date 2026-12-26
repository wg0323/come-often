package com.comeoften.payment.controller;

import com.comeoften.common.BizException;
import com.comeoften.common.ErrorCode;
import com.comeoften.common.Result;
import com.comeoften.payment.service.PaymentNotifyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 渠道支付回调。按微信支付 APIv3 协议先验签、再 AES-256-GCM 解密解析；
 * 成功返回 2xx，验签/报文/金额异常返回非 2xx 让渠道按策略重试。
 */
@Tag(name = "支付回调", description = "微信支付 APIv3 异步通知入口：验签、解密与幂等入账")
@RestController
@RequestMapping("/api/pay")
@RequiredArgsConstructor
@Slf4j
public class PayNotifyController {

    private final PaymentNotifyService paymentNotifyService;

    @Operation(summary = "渠道支付/退款回调", description = "先验签解密，支付成功与退款事件分发处理；异常返回非 2xx 触发渠道重试")
    @ApiResponse(responseCode = "200", description = "渠道要求的成功应答")
    @PostMapping("/notify")
    public ResponseEntity<Result<Void>> notify(
            @Parameter(description = "渠道回调原始报文", required = true) @RequestBody(required = false) String body,
            @Parameter(description = "渠道签名相关请求头") @RequestHeader Map<String, String> headers) {
        try {
            paymentNotifyService.handleNotify(body, headers);
            return ResponseEntity.ok().build();
        } catch (BizException e) {
            log.warn("支付回调处理失败: code={}, message={}", e.getErrorCode().getCode(), e.getMessage());
            return ResponseEntity.status(callbackHttpStatus(e.getErrorCode()))
                    .body(Result.fail(e.getErrorCode(), e.getMessage()));
        } catch (Exception e) {
            log.error("支付回调处理异常", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Result.fail(ErrorCode.SYSTEM_ERROR));
        }
    }

    private static HttpStatus callbackHttpStatus(ErrorCode errorCode) {
        return switch (errorCode) {
            case PAY_SIGN_INVALID -> HttpStatus.UNAUTHORIZED;
            case PAY_NOTIFY_INVALID, ORDER_PAY_AMOUNT_INVALID -> HttpStatus.BAD_REQUEST;
            default -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
    }
}
