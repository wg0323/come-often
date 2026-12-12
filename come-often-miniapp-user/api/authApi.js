/**
 * 顾客端认证接口。登录、刷新、登出由 auth-starter 提供，路径统一在 /api/app/auth 下。
 * @author come-often
 * @date 2026-11-08
 */
import request, { getDeviceId, getRefreshToken } from '../utils/request';

/** 手机号登录：grantType=wechat_phone，具体凭证由登录页组装。 */
export const login = (phoneCode, code) => request('/auth/login', {
  method: 'POST',
  data: {
    grantType: 'wechat_phone',
    phoneCode,
    code,
    deviceId: getDeviceId(),
  },
  skipAuth: true,
});

export const logout = () => request('/auth/logout', {
  method: 'POST',
  data: { refreshToken: getRefreshToken(), deviceId: getDeviceId() },
});

export const getInfo = () => request('/auth/info');
