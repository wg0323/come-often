package com.comeoften.auth.service.impl;

import com.comeoften.auth.service.AppAuthService;
import com.comeoften.auth.util.AuthAssembler;
import com.comeoften.auth.vo.MemberInfoVO;
import com.comeoften.common.BizException;
import com.comeoften.common.ErrorCode;
import com.comeoften.member.entity.Member;
import com.comeoften.member.mapper.MemberMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 顾客端会员信息。
 *
 * <p>会员注册与手机号 upsert 已随登录流程迁到 auth-starter 的 PrincipalLoader，这里只保留查询。</p>
 */
@Service
@RequiredArgsConstructor
public class AppAuthServiceImpl implements AppAuthService {

    private final MemberMapper memberMapper;

    @Override
    public MemberInfoVO info(Long memberId) {
        Member member = memberMapper.selectById(memberId);
        if (member == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        return AuthAssembler.toMemberInfoVO(member);
    }
}
