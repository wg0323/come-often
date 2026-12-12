package com.comeoften.auth.service.impl;

import com.comeoften.auth.entity.SysUser;
import com.comeoften.auth.mapper.SysUserMapper;
import com.comeoften.framework.security.ClientType;
import com.comeoften.member.entity.Member;
import com.comeoften.member.mapper.MemberMapper;
import com.example.auth.core.model.AuthState;
import com.example.auth.core.spi.AuthStateProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 账号状态：按端区分账号域，顾客端查 member、员工端查 sys_user。
 *
 * <p>starter 按 userId 缓存 60 秒，因此两张表的雪花 ID 必须全局唯一（MyBatis-Plus ASSIGN_ID 满足）。</p>
 */
@Service
@RequiredArgsConstructor
public class AuthStateProviderImpl implements AuthStateProvider {

    private static final Integer STATUS_ENABLED = 1;

    private final SysUserMapper sysUserMapper;

    private final MemberMapper memberMapper;

    @Override
    public AuthState load(String clientId, Long userId) {
        if (userId == null) {
            return AuthState.disabledState();
        }
        if (ClientType.APP.getPrefix().equals(clientId)) {
            Member member = memberMapper.selectById(userId);
            return stateOf(member != null && STATUS_ENABLED.equals(member.getStatus()));
        }
        if (ClientType.ADMIN.getPrefix().equals(clientId) || ClientType.MERCHANT.getPrefix().equals(clientId)) {
            SysUser user = sysUserMapper.selectById(userId);
            return stateOf(user != null && STATUS_ENABLED.equals(user.getStatus()));
        }
        // 未知端一律拒绝，宁可锁死也不猜账号域
        return AuthState.disabledState();
    }

    private AuthState stateOf(boolean enabled) {
        return enabled ? new AuthState(true, false) : AuthState.disabledState();
    }
}
