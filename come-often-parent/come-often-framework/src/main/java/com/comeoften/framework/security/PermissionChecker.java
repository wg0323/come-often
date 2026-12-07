package com.comeoften.framework.security;

/**
 * 权限判定 SPI。framework 只负责拦截器装配，具体权限来源由 server 的认证模块实现。
 */
public interface PermissionChecker {

    /**
     * 判断用户是否具备指定权限点。
     */
    boolean hasPermission(Long userId, String perm);
}
