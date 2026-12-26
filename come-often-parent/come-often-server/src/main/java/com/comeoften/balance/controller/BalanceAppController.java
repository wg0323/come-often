package com.comeoften.balance.controller;

import com.comeoften.common.PageResult;
import com.comeoften.common.Result;
import com.comeoften.balance.dto.BalanceRechargeDTO;
import com.comeoften.balance.service.BalanceService;
import com.comeoften.balance.vo.BalanceAccountVO;
import com.comeoften.balance.vo.BalanceRechargeVO;
import com.comeoften.balance.vo.BalanceRecordVO;
import com.comeoften.framework.security.LoginUserHolder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

/**
 * 顾客端储值。会员 ID 取登录态，充值金额由服务端校验区间与小数位，赠送额按档位算。
 */
@Tag(name = "顾客端-储值", description = "储值账户、充值入口与余额流水")
@RestController
@RequestMapping("/api/app/balance")
@RequiredArgsConstructor
public class BalanceAppController {

    private final BalanceService balanceService;

    @Operation(summary = "储值账户", description = "余额、累计充值 / 赠送 / 消费与充值赠送档位；新会员返回零值账户")
    @ApiResponse(responseCode = "200", description = "返回账户概览")
    @GetMapping("/account")
    public Result<BalanceAccountVO> account() {
        return Result.ok(balanceService.account(LoginUserHolder.getRequired().getUserId()));
    }

    @Operation(summary = "储值充值",
            description = "创建充值单并微信支付 V3 预下单，返回 payParams；支付成功回调后入账，金额区间或小数位非法返回 30065，"
                    + "赠送额按 comeoften.balance.recharge-tiers 的最高命中档位计算")
    @ApiResponse(responseCode = "200", description = "返回充值单号、本金、赠送、当前余额与调起支付参数")
    @PostMapping("/recharge")
    public Result<BalanceRechargeVO> recharge(@Valid @RequestBody BalanceRechargeDTO dto) {
        return Result.ok(balanceService.recharge(LoginUserHolder.getRequired().getUserId(), dto));
    }

    @Operation(summary = "充值单状态", description = "用于支付后轮询充值单状态；仅本人可查")
    @ApiResponse(responseCode = "200", description = "返回充值单状态与当前余额")
    @GetMapping("/recharge/{rechargeNo}")
    public Result<BalanceRechargeVO> rechargeStatus(
            @Parameter(description = "充值单号", required = true) @PathVariable String rechargeNo) {
        return Result.ok(balanceService.rechargeStatus(
                LoginUserHolder.getRequired().getUserId(), rechargeNo));
    }

    @Operation(summary = "储值流水", description = "按发生时间倒序分页")
    @ApiResponse(responseCode = "200", description = "返回分页流水")
    @GetMapping("/record/page")
    public Result<PageResult<BalanceRecordVO>> recordPage(
            @Parameter(description = "当前页，从 1 开始") @RequestParam(defaultValue = "1") Long current,
            @Parameter(description = "每页条数，最大 50") @RequestParam(defaultValue = "10") Long size) {
        return Result.ok(balanceService.recordPage(LoginUserHolder.getRequired().getUserId(),
                current, size));
    }
}
