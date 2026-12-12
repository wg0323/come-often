/**
 * 统一请求封装：access token 注入、401 静默刷新一次、刷新失效才回登录页
 * @author come-often
 * @date 2026-11-08
 */
import { API_BASE_URL } from '../config/env';

const ACCESS_KEY = 'appAccessToken';
const REFRESH_KEY = 'appRefreshToken';
const DEVICE_KEY = 'appDeviceId';
const MOCK_KEY = 'appMockKey';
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

/** dev Mock 下 openid 由 mockKey 派生，持久化后可复现同一个微信号。 */
export const getOrCreateMockKey = () => {
  const existing = wx.getStorageSync(MOCK_KEY);
  if (existing) {
    return existing;
  }
  const created = `app-${Date.now()}-${Math.floor(Math.random() * 100000)}`;
  wx.setStorageSync(MOCK_KEY, created);
  return created;
};

/** 刷新必须带上与会话行一致的设备标识，长度 8~64，只允许字母数字、下划线、短横线。 */
export const getDeviceId = () => {
  const existing = wx.getStorageSync(DEVICE_KEY);
  if (existing) {
    return existing;
  }
  const created = `mp${Date.now().toString(36)}${Math.random().toString(36).slice(2, 10)}`;
  wx.setStorageSync(DEVICE_KEY, created);
  return created;
};

let redirecting = false;

/** 凭证失效统一回登录页；登录页自身不跳，避免死循环。 */
export const redirectToLogin = () => {
  clearToken();
  if (redirecting) {
    return;
  }
  const pages = getCurrentPages();
  const current = pages.length > 0 ? pages[pages.length - 1].route : '';
  if (current === LOGIN_PAGE.replace(/^\//, '')) {
    return;
  }
  redirecting = true;
  wx.reLaunch({
    url: LOGIN_PAGE,
    complete: () => {
      redirecting = false;
    },
  });
};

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
  const refreshToken = wx.getStorageSync(REFRESH_KEY);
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

export default request;
