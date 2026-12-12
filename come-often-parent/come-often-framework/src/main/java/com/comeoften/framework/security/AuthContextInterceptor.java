package com.comeoften.framework.security;

import com.comeoften.common.BizException;
import com.comeoften.common.ErrorCode;
import com.example.auth.core.model.AuthPrincipal;
import com.example.auth.web.security.AuthAuthenticationToken;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.util.Locale;

/**
 * 把 auth-starter 解析出的 AuthPrincipal 桥接为业务 LoginUser。
 *
 * <p>取代原有的三套鉴权拦截器：JWT 验签、版本校验、账号状态、会话撤销全部由 starter 的 Security 链完成，
 * 这里只做上下文转换。门店归属不在 token 中，由 {@link StoreResolver} 按 userId 解析并缓存。</p>
 */
@Component
@RequiredArgsConstructor
public class AuthContextInterceptor implements HandlerInterceptor {

    private final StoreResolver storeResolver;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof AuthAuthenticationToken authToken)) {
            return true;
        }
        if (!(authToken.getPrincipal() instanceof AuthPrincipal principal)) {
            return true;
        }
        ClientType clientType = parseClientType(principal.clientId());
        if (clientType == null) {
            return true;
        }
        LoginUser loginUser = new LoginUser();
        loginUser.setClientType(clientType);
        loginUser.setUserId(principal.userId());
        if (clientType != ClientType.APP) {
            Long storeId = storeResolver.resolveStoreId(principal.userId());
            if (storeId == null) {
                // 员工登录时已校验门店，这里再兜一次：解绑门店后避免下游 storeId.equals 抛 NPE
                throw new BizException(ErrorCode.STORE_UNBOUND);
            }
            loginUser.setStoreId(storeId);
        }
        LoginUserHolder.set(loginUser);
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        LoginUserHolder.clear();
    }

    private ClientType parseClientType(String clientId) {
        if (clientId == null || clientId.isBlank()) {
            return null;
        }
        try {
            return ClientType.valueOf(clientId.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
