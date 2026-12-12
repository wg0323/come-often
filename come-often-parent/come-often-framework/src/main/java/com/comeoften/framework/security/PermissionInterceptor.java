package com.comeoften.framework.security;

import com.comeoften.common.BizException;
import com.comeoften.common.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 方法级 RBAC 校验，只作用于标注 @RequirePerm 的接口。
 */
@Component
@RequiredArgsConstructor
public class PermissionInterceptor implements HandlerInterceptor {

    private final PermissionChecker permissionChecker;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod)) {
            return true;
        }
        RequirePerm requirePerm = ((HandlerMethod) handler).getMethodAnnotation(RequirePerm.class);
        if (requirePerm == null) {
            return true;
        }
        LoginUser loginUser = LoginUserHolder.getRequired();
        if (!permissionChecker.hasPermission(loginUser.getUserId(), requirePerm.value())) {
            throw new BizException(ErrorCode.PERMISSION_DENIED, requirePerm.value());
        }
        return true;
    }
}
