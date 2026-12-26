package com.comeoften.payment.controller;

import com.comeoften.common.Result;
import com.comeoften.order.vo.OrderVO;
import com.comeoften.payment.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 开发环境仿真支付推进入口：替小程序端模拟「用户确认支付」，调用仿真网关控制面把订单置为已支付，
 * 再等仿真网关的真实异步回调入账。
 *
 * <p>仅在 dev profile 装配，prod 不存在；匿名访问与微信回调一致，不带登录态。待支付订单尚未预下单时
 * 先补一次预下单，重复调用按 out_trade_no 幂等。</p>
 */
@Tag(name = "仿真支付推进", description = "dev 专用：推进仿真网关订单支付并等待异步回调入账")
@RestController
@RequestMapping("/api/dev/pay")
@RequiredArgsConstructor
@Profile("dev")
public class DevPayController {

    private final PaymentService paymentService;

    @Operation(summary = "推进仿真网关订单支付成功",
            description = "金额由服务端订单快照给出；推进后等仿真回调入账，重复调用按 out_trade_no 幂等")
    @ApiResponse(responseCode = "200", description = "返回入账后的订单详情")
    @PostMapping("/success")
    public Result<OrderVO> success(
            @Parameter(description = "订单号", required = true) @RequestParam String orderNo) {
        return Result.ok(paymentService.simulateSuccess(orderNo));
    }
}
