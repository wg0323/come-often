package com.comeoften.module.auth.utils;

import com.comeoften.common.MaskUtils;
import com.comeoften.module.auth.entity.SysUser;
import com.comeoften.module.auth.vo.MemberInfoVO;
import com.comeoften.module.auth.vo.UserInfoVO;
import com.comeoften.module.member.entity.Member;

import java.util.List;

/**
 * 认证域非等价映射：多源合并与手机号脱敏。
 */
public final class AuthAssembler {

    private AuthAssembler() {
    }

    public static UserInfoVO toUserInfoVO(SysUser user, Long storeId,
                                          List<String> roles, List<String> permissions) {
        UserInfoVO vo = new UserInfoVO();
        vo.setUserId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setRealName(user.getRealName());
        vo.setStoreId(storeId);
        vo.setRoles(roles);
        vo.setPermissions(permissions);
        return vo;
    }

    public static MemberInfoVO toMemberInfoVO(Member member) {
        MemberInfoVO vo = new MemberInfoVO();
        vo.setMemberId(member.getId());
        vo.setNickname(member.getNickname());
        vo.setAvatar(member.getAvatar());
        vo.setPhone(MaskUtils.maskPhone(member.getPhone()));
        vo.setLevelId(member.getLevelId());
        return vo;
    }
}
