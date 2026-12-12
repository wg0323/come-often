package com.comeoften.auth.controller;

import com.comeoften.common.Result;
import com.comeoften.auth.service.AppAuthService;
import com.comeoften.auth.vo.MemberInfoVO;
import com.comeoften.framework.security.LoginUserHolder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 顾客端当前会员信息。手机号登录、刷新、登出由 auth-starter 在 {@code /api/app/auth} 下自动注册。
 */
@Tag(name = "顾客端-认证", description = "手机号登录由 auth-starter 提供；本控制器只返回当前会员信息")
@RestController
@RequestMapping("/api/app/auth")
@RequiredArgsConstructor
public class AppAuthController {

    private final AppAuthService appAuthService;

    @Operation(summary = "当前会员信息", description = "需顾客端 token；手机号脱敏返回，可用于验收 401")
    @ApiResponse(responseCode = "200", description = "返回当前会员信息")
    @ApiResponse(responseCode = "401", description = "未登录或登录已失效")
    @GetMapping("/info")
    public Result<MemberInfoVO> info() {
        return Result.ok(appAuthService.info(LoginUserHolder.getRequired().getUserId()));
    }
}
