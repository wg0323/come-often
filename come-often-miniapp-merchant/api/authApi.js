/**
 * 商家端认证接口。首次绑定与免密登录共用 /api/merchant/auth/login，靠 grantType 区分。
 * @author come-often
 * @date 2026-11-08
 */
import request, { getDeviceId, getRefreshToken, setTokens } from '../utils/request';

/** 首次登录：校验密码后绑定当前微信。 */
export const loginWithAccount = async (username, password, code) => {
  const data = await request('/auth/login', {
    method: 'POST',
    data: {
      grantType: 'password_wechat_bind',
      username,
      password,
      code,
      deviceId: getDeviceId(),
    },
    skipAuth: true,
  });
  setTokens(data.accessToken, data.refreshToken);
  return data;
};

export const getInfo = () => request('/auth/info');

export const logout = () => request('/auth/logout', {
  method: 'POST',
  data: { refreshToken: getRefreshToken(), deviceId: getDeviceId() },
});
