package com.comeoften.framework.security;

/**
 * 员工门店归属解析。starter 的 access token 不带业务字段，门店由业务侧按 userId 解析，
 * 实现方负责缓存，避免每个请求都回落数据库。
 */
public interface StoreResolver {

    /**
     * 解析员工所属门店。
     *
     * @param userId 员工 ID
     * @return 门店 ID；未绑定时返回 null
     */
    Long resolveStoreId(Long userId);
}
