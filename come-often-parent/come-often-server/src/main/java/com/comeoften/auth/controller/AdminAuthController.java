package com.comeoften.auth.controller;

import com.comeoften.common.Result;
import com.comeoften.auth.service.StaffAuthService;
import com.comeoften.auth.vo.MenuVO;
import com.comeoften.auth.vo.UserInfoVO;
import com.comeoften.framework.security.LoginUserHolder;
import com.comeoften.framework.security.RequirePerm;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * PC 后台身份信息与权限。登录、刷新、登出由 auth-starter 在 {@code /api/admin/auth} 下自动注册。
 */
@Tag(name = "PC 后台-认证与权限", description = "员工账号登录由 auth-starter 提供；本控制器只返回身份、菜单与权限点")
@RestController
@RequestMapping("/api/admin/auth")
@RequiredArgsConstructor
public class AdminAuthController {

    private final StaffAuthService staffAuthService;

    @Operation(summary = "当前员工信息", description = "返回角色与权限点，PC 菜单按 permissions 渲染")
    @ApiResponse(responseCode = "200", description = "返回当前员工信息")
    @ApiResponse(responseCode = "401", description = "未登录或登录已失效")
    @GetMapping("/info")
    public Result<UserInfoVO> info() {
        return Result.ok(staffAuthService.info(LoginUserHolder.getRequired()));
    }

    @Operation(summary = "可见菜单", description = "只返回该员工角色拥有的目录与页面，按 sort 排序")
    @ApiResponse(responseCode = "200", description = "返回菜单列表")
    @GetMapping("/menus")
    public Result<List<MenuVO>> menus() {
        return Result.ok(staffAuthService.menus(LoginUserHolder.getRequired().getUserId()));
    }

    @Operation(summary = "权限校验探针", description = "仅演示 @RequirePerm：需要 system:user，其余角色返回 403")
    @ApiResponse(responseCode = "200", description = "拥有该权限")
    @ApiResponse(responseCode = "403", description = "无该权限")
    @RequirePerm("system:user")
    @GetMapping("/permission-probe")
    public Result<String> permissionProbe() {
        return Result.ok("system:user granted");
    }
}
