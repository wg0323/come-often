package com.comeoften.auth.service;

import com.comeoften.auth.dto.AccountLoginDTO;
import com.comeoften.auth.dto.MerchantLoginDTO;
import com.comeoften.auth.dto.WxLoginDTO;
import com.comeoften.auth.vo.LoginVO;
import com.comeoften.auth.vo.MenuVO;
import com.comeoften.auth.vo.UserInfoVO;
import com.comeoften.framework.security.LoginUser;

import java.util.List;

/** 员工侧登录：PC 账号登录、商家端首次绑定与免密登录。 */
public interface StaffAuthService {

    LoginVO adminLogin(AccountLoginDTO dto);

    LoginVO merchantLogin(MerchantLoginDTO dto);

    LoginVO merchantAutoLogin(WxLoginDTO dto);

    UserInfoVO info(LoginUser loginUser);

    LoginVO refresh(LoginUser loginUser);

    List<MenuVO> menus(Long userId);

    void logout(LoginUser loginUser);
}
