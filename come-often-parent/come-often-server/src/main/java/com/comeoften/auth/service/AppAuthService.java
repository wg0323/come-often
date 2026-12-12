package com.comeoften.auth.service;

import com.comeoften.auth.vo.MemberInfoVO;

/** 顾客端会员信息查询。手机号登录流程由 auth-starter 负责。 */
public interface AppAuthService {

    MemberInfoVO info(Long memberId);
}
