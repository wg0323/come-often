package com.comeoften.auth.service.impl;

import com.comeoften.auth.service.PermissionService;
import com.comeoften.framework.security.StoreResolver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

/**
 * 员工门店归属解析：60 秒 Redis 缓存，空结果也缓存，避免未绑定门店的员工把请求打到数据库。
 * 查询口径复用 {@link PermissionService#firstStoreId(Long)}，与登录时的门店校验保持一致。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StoreResolverImpl implements StoreResolver {

    private static final String KEY_PREFIX = "comeoften:auth:store:";

    private static final long CACHE_SECONDS = 60L;

    private final PermissionService permissionService;

    private final StringRedisTemplate stringRedisTemplate;

    @Override
    public Long resolveStoreId(Long userId) {
        if (userId == null) {
            return null;
        }
        String key = KEY_PREFIX + userId;
        String cached = stringRedisTemplate.opsForValue().get(key);
        if (cached != null) {
            return cached.isEmpty() ? null : Long.valueOf(cached);
        }
        Long storeId = permissionService.firstStoreId(userId);
        stringRedisTemplate.opsForValue().set(key, storeId == null ? "" : String.valueOf(storeId),
                CACHE_SECONDS, TimeUnit.SECONDS);
        return storeId;
    }
}
