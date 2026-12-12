package com.comeoften.auth.service.impl;

import com.comeoften.auth.entity.SysUser;
import com.comeoften.auth.mapper.SysUserMapper;
import com.comeoften.auth.service.PermissionService;
import com.comeoften.framework.integration.wechat.MiniAppClient;
import com.comeoften.member.entity.Member;
import com.comeoften.member.mapper.MemberMapper;
import com.example.auth.core.config.GrantType;
import com.example.auth.core.error.AuthErrorCode;
import com.example.auth.core.error.AuthException;
import com.example.auth.core.model.AuthPrincipal;
import com.example.auth.core.model.LoginCommand;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 身份加载的五个 grant 分支与三条拒绝路径。
 * 重点护栏：账号不存在时也必须消耗一次 BCrypt（防账号枚举）、停用与未绑定门店的拒绝码。
 */
@ExtendWith(MockitoExtension.class)
class AuthPrincipalLoaderImplTest {

    private static final String PASSWORD = "Come@2026";

    private static final String HASH = "$2a$10$abcdefghijklmnopqrstuv";

    private static final String DUMMY_HASH = "$2a$10$dummyhashdummyhashdummyh";

    @Mock
    private SysUserMapper sysUserMapper;

    @Mock
    private MemberMapper memberMapper;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private PermissionService permissionService;

    @Mock
    private MiniAppClient miniAppClient;

    @InjectMocks
    private AuthPrincipalLoaderImpl loader;

    @Test
    void should_throw_login_failed_and_spend_bcrypt_when_username_absent() {
        when(sysUserMapper.selectOne(any())).thenReturn(null);
        when(passwordEncoder.encode(anyString())).thenReturn(DUMMY_HASH);

        assertThatThrownBy(() -> loader.load(staffCommand(GrantType.PASSWORD, "nobody", PASSWORD)))
                .isInstanceOf(AuthException.class)
                .satisfies(error -> assertThat(((AuthException) error).getErrorCode())
                        .isEqualTo(AuthErrorCode.LOGIN_FAILED));

        verify(passwordEncoder).encode(anyString());
        verify(passwordEncoder).matches(eq(PASSWORD), eq(DUMMY_HASH));
    }

    @Test
    void should_throw_login_failed_when_password_wrong() {
        when(sysUserMapper.selectOne(any())).thenReturn(staff(1L, "admin", 1, null));
        when(passwordEncoder.matches(PASSWORD, HASH)).thenReturn(false);

        assertThatThrownBy(() -> loader.load(staffCommand(GrantType.PASSWORD, "admin", PASSWORD)))
                .isInstanceOf(AuthException.class)
                .satisfies(error -> assertThat(((AuthException) error).getErrorCode())
                        .isEqualTo(AuthErrorCode.LOGIN_FAILED));
        verify(sysUserMapper, never()).updateById(any(SysUser.class));
    }

    @Test
    void should_return_principal_when_admin_login_succeeds() {
        when(sysUserMapper.selectOne(any())).thenReturn(staff(1L, "admin", 1, null));
        when(passwordEncoder.matches(PASSWORD, HASH)).thenReturn(true);
        when(permissionService.firstStoreId(1L)).thenReturn(1L);

        AuthPrincipal principal = loader.load(staffCommand(GrantType.PASSWORD, "admin", PASSWORD));

        assertThat(principal.userId()).isEqualTo(1L);
        assertThat(principal.displayName()).isEqualTo("超级管理员");
        verify(sysUserMapper).updateById(argThat((SysUser update) -> update.getId() != null
                && update.getLastLoginTime() != null));
    }

    @Test
    void should_throw_forbidden_when_staff_has_no_store() {
        when(sysUserMapper.selectOne(any())).thenReturn(staff(4L, "waiter", 1, null));
        when(passwordEncoder.matches(PASSWORD, HASH)).thenReturn(true);
        when(permissionService.firstStoreId(4L)).thenReturn(null);

        assertThatThrownBy(() -> loader.load(staffCommand(GrantType.PASSWORD, "waiter", PASSWORD)))
                .isInstanceOf(AuthException.class)
                .satisfies(error -> assertThat(((AuthException) error).getErrorCode())
                        .isEqualTo(AuthErrorCode.FORBIDDEN));
        verify(sysUserMapper, never()).updateById(any(SysUser.class));
    }

    @Test
    void should_throw_account_disabled_when_staff_disabled() {
        when(sysUserMapper.selectOne(any())).thenReturn(staff(5L, "left", 0, null));
        when(passwordEncoder.matches(PASSWORD, HASH)).thenReturn(true);

        assertThatThrownBy(() -> loader.load(staffCommand(GrantType.PASSWORD, "left", PASSWORD)))
                .isInstanceOf(AuthException.class)
                .satisfies(error -> assertThat(((AuthException) error).getErrorCode())
                        .isEqualTo(AuthErrorCode.ACCOUNT_DISABLED));
    }

    @Test
    void should_bind_openid_when_merchant_first_login() {
        when(sysUserMapper.selectOne(any())).thenReturn(staff(2L, "manager", 1, null)).thenReturn(null);
        when(passwordEncoder.matches(PASSWORD, HASH)).thenReturn(true);
        when(permissionService.firstStoreId(2L)).thenReturn(1L);

        AuthPrincipal principal = loader.load(withOpenid(GrantType.PASSWORD_WECHAT_BIND, "manager", PASSWORD,
                "openid-a"));

        assertThat(principal.userId()).isEqualTo(2L);
        verify(sysUserMapper).updateById(argThat((SysUser update) -> "openid-a".equals(update.getWxOpenid())));
    }

    @Test
    void should_throw_forbidden_when_openid_bound_to_another_staff() {
        when(sysUserMapper.selectOne(any())).thenReturn(staff(2L, "manager", 1, null))
                .thenReturn(staff(3L, "waiter", 1, "openid-a"));
        when(passwordEncoder.matches(PASSWORD, HASH)).thenReturn(true);

        assertThatThrownBy(() -> loader.load(withOpenid(GrantType.PASSWORD_WECHAT_BIND, "manager", PASSWORD,
                "openid-a")))
                .isInstanceOf(AuthException.class)
                .satisfies(error -> assertThat(((AuthException) error).getErrorCode())
                        .isEqualTo(AuthErrorCode.FORBIDDEN));
    }

    @Test
    void should_throw_unauthenticated_when_openid_not_bound() {
        when(sysUserMapper.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> loader.load(withOpenid(GrantType.WECHAT_OPENID, null, null, "openid-b")))
                .isInstanceOf(AuthException.class)
                .satisfies(error -> assertThat(((AuthException) error).getErrorCode())
                        .isEqualTo(AuthErrorCode.UNAUTHENTICATED));
    }

    @Test
    void should_register_member_when_phone_is_new() {
        when(memberMapper.selectOne(any())).thenReturn(null);
        doAnswer(invocation -> {
            Member created = invocation.getArgument(0);
            created.setId(9L);
            return 1;
        }).when(memberMapper).insert(any(Member.class));

        AuthPrincipal principal = loader.load(wechatPhoneCommand("13800000001"));

        assertThat(principal.userId()).isEqualTo(9L);
        verify(memberMapper).insert(argThat((Member member) -> "13800000001".equals(member.getPhone())));
    }

    @Test
    void should_throw_account_disabled_when_member_disabled() {
        when(memberMapper.selectOne(any())).thenReturn(member(8L, 0));

        assertThatThrownBy(() -> loader.load(wechatPhoneCommand("13800000002")))
                .isInstanceOf(AuthException.class)
                .satisfies(error -> assertThat(((AuthException) error).getErrorCode())
                        .isEqualTo(AuthErrorCode.ACCOUNT_DISABLED));
    }

    @Test
    void should_throw_wechat_code_invalid_when_verified_phone_absent() {
        assertThatThrownBy(() -> loader.load(wechatPhoneCommand(null)))
                .isInstanceOf(AuthException.class)
                .satisfies(error -> assertThat(((AuthException) error).getErrorCode())
                        .isEqualTo(AuthErrorCode.WECHAT_CODE_INVALID));
    }

    private LoginCommand staffCommand(GrantType grantType, String username, String password) {
        return LoginCommand.builder()
                .grantType(grantType)
                .clientId("admin")
                .username(username)
                .password(password)
                .build();
    }

    private LoginCommand withOpenid(GrantType grantType, String username, String password, String openid) {
        return LoginCommand.builder()
                .grantType(grantType)
                .clientId("merchant")
                .username(username)
                .password(password)
                .verifiedOpenid(openid)
                .build();
    }

    private LoginCommand wechatPhoneCommand(String phone) {
        return LoginCommand.builder()
                .grantType(GrantType.WECHAT_PHONE)
                .clientId("app")
                .verifiedPhone(phone)
                .build();
    }

    private SysUser staff(Long id, String username, Integer status, String wxOpenid) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setUsername(username);
        user.setPasswordHash(HASH);
        user.setRealName("超级管理员");
        user.setStatus(status);
        user.setWxOpenid(wxOpenid);
        return user;
    }

    private Member member(Long id, Integer status) {
        Member member = new Member();
        member.setId(id);
        member.setPhone("13800000002");
        member.setNickname("微信用户");
        member.setStatus(status);
        return member;
    }
}
