/**
 * 统一请求封装：员工 access token 注入、401 静默刷新一次、刷新失效才回登录页
 * @author come-often
 * @date 2026-11-08
 */
import { API_BASE_URL, CURRENT_ENV } from '../config/env';

const ACCESS_KEY = 'merchantAccessToken';
const REFRESH_KEY = 'merchantRefreshToken';
const DEVICE_KEY = 'merchantDeviceId';
const MOCK_KEY = 'merchantMockKey';
const HTTP_UNAUTHORIZED = 401;
const SUCCESS_CODE = 0;
const REFRESH_RETRY_CODE = 40109;
const REFRESH_RETRY_TIMES = 3;
const REFRESH_RETRY_DELAY = 300;
const LOGIN_PAGE = '/pages/login/login';

export const getToken = () => wx.getStorageSync(ACCESS_KEY);

export const getRefreshToken = () => wx.getStorageSync(REFRESH_KEY);

export const setTokens = (accessToken, refreshToken) => {
  wx.setStorageSync(ACCESS_KEY, accessToken);
  if (refreshToken) {
    wx.setStorageSync(REFRESH_KEY, refreshToken);
  }
};

export const clearToken = () => {
  wx.removeStorageSync(ACCESS_KEY);
  wx.removeStorageSync(REFRESH_KEY);
};

const getOrCreateMockKey = () => {
  const existing = wx.getStorageSync(MOCK_KEY);
  if (existing) {
    return existing;
  }
  const created = `merchant-${Date.now()}-${Math.floor(Math.random() * 100000)}`;
  wx.setStorageSync(MOCK_KEY, created);
  return created;
};

/** 刷新必须带上与会话行一致的设备标识，长度 8~64，只允许字母数字、下划线、短横线。 */
export const getDeviceId = () => {
  const existing = wx.getStorageSync(DEVICE_KEY);
  if (existing) {
    return existing;
  }
  const created = `mc${Date.now().toString(36)}${Math.random().toString(36).slice(2, 10)}`;
  wx.setStorageSync(DEVICE_KEY, created);
  return created;
};

const getWxLoginCode = async () => {
  try {
    const result = await wx.login();
    return result?.code ?? '';
  } catch (error) {
    return '';
  }
};

/** dev Mock：<稳定 key>#<随机串>，既满足 starter 的一次性 code 校验，又让 openid 保持稳定。 */
const mockCode = () => `${getOrCreateMockKey()}#${Date.now()}`;

/** 首次绑定与免密登录共用同一组微信凭证参数。 */
export const buildLoginPayload = async () => ({
  code: CURRENT_ENV === 'dev' ? mockCode() : await getWxLoginCode(),
  deviceId: getDeviceId(),
});

const rawRequest = (path, options) => new Promise((resolve, reject) => {
  const header = { 'Content-Type': 'application/json', ...options.header };
  const token = options.skipAuth ? '' : getToken();
  if (token) {
    header.Authorization = `Bearer ${token}`;
  }
  wx.request({
    url: `${API_BASE_URL}${path}`,
    method: options.method ?? 'GET',
    data: options.data ?? {},
    header,
    success: resolve,
    fail: reject,
  });
});

/** 刷新轮换：40109 表示并发刷新，退避 300ms 重试，最多 3 次。 */
const refreshRequest = (attempt) => new Promise((resolve, reject) => {
  const refreshToken = getRefreshToken();
  if (!refreshToken) {
    reject(new Error('登录已失效，请重新登录'));
    return;
  }
  wx.request({
    url: `${API_BASE_URL}/auth/refresh`,
    method: 'POST',
    data: { refreshToken, deviceId: getDeviceId() },
    success: (response) => {
      const body = response.data ?? {};
      if (response.statusCode === 200 && body.code === SUCCESS_CODE) {
        setTokens(body.data.accessToken, body.data.refreshToken);
        resolve(body.data.accessToken);
        return;
      }
      if (body.code === REFRESH_RETRY_CODE && attempt < REFRESH_RETRY_TIMES) {
        setTimeout(() => {
          refreshRequest(attempt + 1).then(resolve).catch(reject);
        }, REFRESH_RETRY_DELAY);
        return;
      }
      reject(new Error(body.message ?? '登录已失效，请重新登录'));
    },
    fail: () => reject(new Error('网络异常，请稍后重试')),
  });
});

let refreshing = null;

/** 单飞刷新：并发 401 只换一次 token。 */
export const refreshAccess = () => {
  if (!refreshing) {
    refreshing = refreshRequest(0).finally(() => {
      refreshing = null;
    });
  }
  return refreshing;
};

/** 冷启动免密登录：按已绑定 openid 换新会话，未绑定或已解绑时抛错，由调用方回登录页。 */
export const silentLogin = async () => {
  const payload = await buildLoginPayload();
  const data = await request('/auth/login', {
    method: 'POST',
    data: { grantType: 'wechat_openid', ...payload },
    skipAuth: true,
  });
  setTokens(data.accessToken, data.refreshToken);
  return data;
};

const redirectToLogin = () => {
  clearToken();
  wx.reLaunch({ url: LOGIN_PAGE });
};

const request = async (path, options = {}) => {
  const response = await rawRequest(path, options);
  const body = response.data ?? {};
  if (response.statusCode === HTTP_UNAUTHORIZED && !options.skipAuth) {
    if (options.retried) {
      redirectToLogin();
      throw new Error('登录已失效，请重新登录');
    }
    try {
      await refreshAccess();
    } catch (error) {
      redirectToLogin();
      throw error;
    }
    return request(path, { ...options, retried: true });
  }
  if (response.statusCode < 200 || response.statusCode >= 300) {
    throw new Error(body.message ?? `请求失败：${response.statusCode}`);
  }
  if (body.code !== SUCCESS_CODE) {
    throw new Error(body.message ?? '请求失败');
  }
  return body.data;
};

/** 冷启动优先用 refresh 续期，失败再走 openid 免密登录。 */
export const ensureLogin = async () => {
  if (getToken()) {
    return null;
  }
  if (getRefreshToken()) {
    try {
      await refreshAccess();
      return null;
    } catch (error) {
      clearToken();
    }
  }
  return silentLogin();
};

export default request;
