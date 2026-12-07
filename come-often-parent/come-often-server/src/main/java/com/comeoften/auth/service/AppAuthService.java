package com.comeoften.auth.service;

import com.comeoften.auth.dto.AppLoginDTO;
import com.comeoften.auth.vo.LoginVO;
import com.comeoften.auth.vo.MemberInfoVO;
import com.comeoften.framework.security.LoginUser;

/** 顾客端手机号登录与退出。 */
public interface AppAuthService {

    LoginVO login(AppLoginDTO dto);

    void logout(LoginUser loginUser);

    MemberInfoVO info(Long memberId);
}
