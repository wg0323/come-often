package com.comeoften.auth.service;

import com.comeoften.auth.vo.MenuVO;
import com.comeoften.auth.vo.UserInfoVO;
import com.comeoften.framework.security.LoginUser;

import java.util.List;

/** 员工侧身份查询：PC 与商家端共用 sys_user 与同一套 RBAC。登录流程由 auth-starter 负责。 */
public interface StaffAuthService {

    UserInfoVO info(LoginUser loginUser);

    List<MenuVO> menus(Long userId);
}
