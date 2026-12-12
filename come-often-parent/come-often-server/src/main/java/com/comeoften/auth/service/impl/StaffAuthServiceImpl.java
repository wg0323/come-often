package com.comeoften.auth.service.impl;

import com.comeoften.auth.entity.SysUser;
import com.comeoften.auth.mapper.SysUserMapper;
import com.comeoften.auth.service.PermissionService;
import com.comeoften.auth.service.StaffAuthService;
import com.comeoften.auth.util.AuthAssembler;
import com.comeoften.auth.vo.MenuVO;
import com.comeoften.auth.vo.UserInfoVO;
import com.comeoften.common.BizException;
import com.comeoften.common.ErrorCode;
import com.comeoften.framework.security.LoginUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 员工身份与权限查询。
 *
 * <p>账号密码校验、微信绑定与免密登录已随登录流程迁到 auth-starter 的 PrincipalLoader，
 * 这里只负责把 sys_user 与 RBAC 数据组装成前端需要的身份结构。</p>
 */
@Service
@RequiredArgsConstructor
public class StaffAuthServiceImpl implements StaffAuthService {

    private final SysUserMapper sysUserMapper;

    private final PermissionService permissionService;

    @Override
    public UserInfoVO info(LoginUser loginUser) {
        SysUser user = sysUserMapper.selectById(loginUser.getUserId());
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        List<String> permissions = permissionService.listPermissions(user.getId()).stream()
                .sorted()
                .collect(Collectors.toList());
        return AuthAssembler.toUserInfoVO(user, loginUser.getStoreId(),
                permissionService.listRoleCodes(user.getId()), permissions);
    }

    @Override
    public List<MenuVO> menus(Long userId) {
        return permissionService.listMenus(userId);
    }
}
