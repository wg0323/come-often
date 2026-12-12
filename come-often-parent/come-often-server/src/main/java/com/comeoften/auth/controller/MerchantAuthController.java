package com.comeoften.auth.controller;

import com.comeoften.common.Result;
import com.comeoften.auth.service.StaffAuthService;
import com.comeoften.auth.vo.UserInfoVO;
import com.comeoften.framework.security.LoginUserHolder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商家端员工信息。首次绑定与静默登录统一走 auth-starter 的 {@code /api/merchant/auth/login}，
 * 由 grantType 区分 {@code password_wechat_bind} 与 {@code wechat_openid}。
 */
@Tag(name = "商家端-认证与权限", description = "首次绑定与免密登录由 auth-starter 提供；本控制器只返回当前员工信息")
@RestController
@RequestMapping("/api/merchant/auth")
@RequiredArgsConstructor
public class MerchantAuthController {

    private final StaffAuthService staffAuthService;

    @Operation(summary = "当前员工信息", description = "返回角色与权限点，商家端宫格按 permissions 渲染")
    @ApiResponse(responseCode = "200", description = "返回当前员工信息")
    @ApiResponse(responseCode = "401", description = "未登录或登录已失效")
    @GetMapping("/info")
    public Result<UserInfoVO> info() {
        return Result.ok(staffAuthService.info(LoginUserHolder.getRequired()));
    }
}
