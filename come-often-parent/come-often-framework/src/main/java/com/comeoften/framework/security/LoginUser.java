package com.comeoften.framework.security;

import lombok.Data;

import java.io.Serializable;

/**
 * 一次请求内的登录上下文，由 AuthContextInterceptor 从 auth-starter 的 AuthPrincipal 桥接后写入 ThreadLocal。
 */
@Data
public class LoginUser implements Serializable {

    private static final long serialVersionUID = 1L;

    private ClientType clientType;

    private Long userId;

    /** 员工所属门店；顾客端为 null。 */
    private Long storeId;
}
