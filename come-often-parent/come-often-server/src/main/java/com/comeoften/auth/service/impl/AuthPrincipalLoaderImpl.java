package com.comeoften.auth.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.comeoften.auth.entity.SysUser;
import com.comeoften.auth.mapper.SysUserMapper;
import com.comeoften.auth.service.PermissionService;
import com.comeoften.auth.util.WxMockCodeUtils;
import com.comeoften.framework.integration.wechat.MiniAppClient;
import com.comeoften.framework.integration.wechat.WxSession;
import com.comeoften.member.entity.Member;
import com.comeoften.member.mapper.MemberMapper;
import com.example.auth.core.error.AuthErrorCode;
import com.example.auth.core.error.AuthException;
import com.example.auth.core.model.AuthPrincipal;
import com.example.auth.core.model.LoginCommand;
import com.example.auth.core.spi.PrincipalLoader;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 身份加载：starter 只负责协议，账号查询、密码校验、微信绑定与会员注册都在这里。
 *
 * <p>失败一律抛 {@link AuthException}，让 starter 的认证异常处理器输出统一 JSON；
 * 抛 BizException 会被当成未知异常返回 500。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AuthPrincipalLoaderImpl implements PrincipalLoader {

    private static final Integer STATUS_ENABLED = 1;

    private static final String DEFAULT_NICKNAME = "微信用户";

    private static final String DUMMY_PASSWORD = "come-often-dummy-password";

    /** 账号不存在时消耗等量 BCrypt 时间用的散列，首次命中后缓存，避免每次 login 都重新计算。 */
    private volatile String dummyHash;

    private final SysUserMapper sysUserMapper;

    private final MemberMapper memberMapper;

    private final PasswordEncoder passwordEncoder;

    private final PermissionService permissionService;

    private final MiniAppClient miniAppClient;

    @Override
    public AuthPrincipal load(LoginCommand command) {
        return switch (command.grantType()) {
            case PASSWORD -> staffLogin(command);
            case PASSWORD_WECHAT_BIND -> staffBindWechat(command);
            case WECHAT_OPENID -> staffWechatLogin(command);
            case WECHAT_PHONE -> memberLogin(command);
            default -> throw AuthException.unsupportedGrant();
        };
    }

    /** PC 后台账号密码登录。 */
    private AuthPrincipal staffLogin(LoginCommand command) {
        SysUser user = loadByUsername(command.username());
        verifyPassword(command.password(), user);
        assertStaffEnabled(user);
        requireStore(user.getId());
        touchLastLogin(user.getId());
        return AuthPrincipal.of(user.getId(), user.getRealName());
    }

    /** 商家端首次登录：校验密码后绑定当前微信，此后可免密进入。 */
    private AuthPrincipal staffBindWechat(LoginCommand command) {
        SysUser user = loadByUsername(command.username());
        verifyPassword(command.password(), user);
        assertStaffEnabled(user);
        bindOpenid(user, requireOpenid(command.verifiedOpenid()));
        requireStore(user.getId());
        touchLastLogin(user.getId());
        return AuthPrincipal.of(user.getId(), user.getRealName());
    }

    /** 商家端静默登录：按已绑定 openid 查员工，未绑定按未登录处理。 */
    private AuthPrincipal staffWechatLogin(LoginCommand command) {
        String openid = requireOpenid(command.verifiedOpenid());
        SysUser user = sysUserMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getWxOpenid, openid));
        if (user == null) {
            throw new AuthException(AuthErrorCode.UNAUTHENTICATED, "未绑定员工账号，请使用账号密码登录");
        }
        assertStaffEnabled(user);
        requireStore(user.getId());
        touchLastLogin(user.getId());
        return AuthPrincipal.of(user.getId(), user.getRealName());
    }

    /** 顾客端手机号登录：按手机号 upsert 会员，openid 仅记录最近一次。 */
    private AuthPrincipal memberLogin(LoginCommand command) {
        String phone = command.verifiedPhone();
        if (!StringUtils.hasText(phone)) {
            throw AuthException.wechatCodeInvalid();
        }
        WxSession session = resolveSession(command.wxCode());
        Member member = memberMapper.selectOne(new LambdaQueryWrapper<Member>()
                .eq(Member::getPhone, phone));
        if (member == null) {
            member = createMember(phone, session);
        } else {
            refreshLoginTrace(member, session);
        }
        if (!STATUS_ENABLED.equals(member.getStatus())) {
            throw AuthException.accountDisabled();
        }
        return AuthPrincipal.of(member.getId(), member.getNickname());
    }

    private SysUser loadByUsername(String username) {
        if (!StringUtils.hasText(username)) {
            return null;
        }
        return sysUserMapper.selectOne(new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username));
    }

    /**
     * 统一在 miss 与密码错误时各做一次 BCrypt，避免通过响应耗时枚举在册账号。
     * 账号不存在时用启动期预置的 dummy hash，耗时与真实账号同一量级。
     */
    private void verifyPassword(String rawPassword, SysUser user) {
        String hash = user == null ? dummyHash() : user.getPasswordHash();
        if (!StringUtils.hasText(rawPassword) || !passwordEncoder.matches(rawPassword, hash)) {
            throw AuthException.loginFailed();
        }
    }

    private String dummyHash() {
        String cached = dummyHash;
        if (cached == null) {
            cached = passwordEncoder.encode(DUMMY_PASSWORD);
            dummyHash = cached;
        }
        return cached;
    }

    private void assertStaffEnabled(SysUser user) {
        if (!STATUS_ENABLED.equals(user.getStatus())) {
            throw AuthException.accountDisabled();
        }
    }

    private void requireStore(Long userId) {
        if (permissionService.firstStoreId(userId) == null) {
            throw new AuthException(AuthErrorCode.FORBIDDEN, "员工未绑定门店，请联系管理员");
        }
    }

    private String requireOpenid(String openid) {
        if (!StringUtils.hasText(openid)) {
            throw AuthException.wechatCodeInvalid();
        }
        return openid;
    }

    private void bindOpenid(SysUser user, String openid) {
        SysUser bound = sysUserMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getWxOpenid, openid));
        if (bound != null && !bound.getId().equals(user.getId())) {
            throw new AuthException(AuthErrorCode.FORBIDDEN, "该微信已绑定其他员工");
        }
        if (openid.equals(user.getWxOpenid())) {
            return;
        }
        SysUser update = new SysUser();
        update.setId(user.getId());
        update.setWxOpenid(openid);
        try {
            sysUserMapper.updateById(update);
        } catch (DuplicateKeyException e) {
            log.warn("微信绑定并发冲突: userId={}", user.getId());
            throw new AuthException(AuthErrorCode.FORBIDDEN, "该微信已绑定其他员工");
        }
    }

    private void touchLastLogin(Long userId) {
        SysUser update = new SysUser();
        update.setId(userId);
        update.setLastLoginTime(LocalDateTime.now());
        sysUserMapper.updateById(update);
    }

    /** openid 只用于记录，微信侧失败不影响手机号登录。 */
    private WxSession resolveSession(String wxCode) {
        if (!StringUtils.hasText(wxCode)) {
            return null;
        }
        try {
            return miniAppClient.code2Session(WxMockCodeUtils.stripNonce(wxCode), null);
        } catch (RuntimeException e) {
            log.warn("顾客登录获取 openid 失败，按手机号继续: {}", e.getMessage());
            return null;
        }
    }

    private Member createMember(String phone, WxSession session) {
        Member member = new Member();
        member.setPhone(phone);
        member.setOpenid(session == null ? null : session.getOpenid());
        member.setUnionId(session == null ? null : session.getUnionId());
        member.setNickname(DEFAULT_NICKNAME);
        member.setAvatar("");
        member.setStatus(STATUS_ENABLED);
        try {
            memberMapper.insert(member);
            return member;
        } catch (DuplicateKeyException e) {
            log.info("会员并发注册命中手机号唯一索引，改为查询: phone={}", phone);
            return memberMapper.selectOne(new LambdaQueryWrapper<Member>().eq(Member::getPhone, phone));
        }
    }

    /** 同一手机号换微信号登录时，把 openid 刷新成最近一次，历史数据仍归这个会员。 */
    private void refreshLoginTrace(Member member, WxSession session) {
        if (session == null) {
            return;
        }
        boolean changed = false;
        if (StringUtils.hasText(session.getOpenid())
                && !Objects.equals(session.getOpenid(), member.getOpenid())) {
            member.setOpenid(session.getOpenid());
            changed = true;
        }
        if (StringUtils.hasText(session.getUnionId())
                && !Objects.equals(session.getUnionId(), member.getUnionId())) {
            member.setUnionId(session.getUnionId());
            changed = true;
        }
        if (changed) {
            memberMapper.updateById(member);
        }
    }
}
