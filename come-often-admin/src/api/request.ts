const BASE_URL = '/api';
const ACCESS_KEY = 'adminAccessToken';
const REFRESH_KEY = 'adminRefreshToken';
const DEVICE_KEY = 'adminDeviceId';
const HTTP_UNAUTHORIZED = 401;
const REFRESH_RETRY_CODE = 40109;
const REFRESH_RETRY_TIMES = 3;
const REFRESH_RETRY_DELAY = 300;
const SUCCESS_CODE = 0;

export interface ApiResult<T> {
  code: number;
  message: string;
  data: T;
}

export class ApiError extends Error {
  readonly code: number;

  readonly status: number;

  constructor(message: string, code: number, status: number) {
    super(message);
    this.name = 'ApiError';
    this.code = code;
    this.status = status;
  }
}

export interface HttpOptions extends RequestInit {
  skipAuth?: boolean;
  retried?: boolean;
}

export interface TokenPair {
  accessToken: string;
  refreshToken: string | null;
}

export const getToken = (): string | null => sessionStorage.getItem(ACCESS_KEY);

export const getRefreshToken = (): string | null => sessionStorage.getItem(REFRESH_KEY);

export const setTokens = (accessToken: string, refreshToken: string | null): void => {
  sessionStorage.setItem(ACCESS_KEY, accessToken);
  if (refreshToken) {
    sessionStorage.setItem(REFRESH_KEY, refreshToken);
  }
};

export const clearToken = (): void => {
  sessionStorage.removeItem(ACCESS_KEY);
  sessionStorage.removeItem(REFRESH_KEY);
};

/** 设备标识：登录与刷新都必须与会话行里的一致，8~64 位字母数字/下划线/短横线。 */
export const getDeviceId = (): string => {
  const existing = localStorage.getItem(DEVICE_KEY);
  if (existing) {
    return existing;
  }
  const random = typeof crypto !== 'undefined' && crypto.randomUUID
    ? crypto.randomUUID().replace(/-/g, '')
    : `web${Date.now().toString(36)}${Math.random().toString(36).slice(2, 10)}`;
  const created = random.slice(0, 64);
  localStorage.setItem(DEVICE_KEY, created);
  return created;
};

const redirectToLogin = (): void => {
  clearToken();
  if (window.location.pathname !== '/login') {
    window.location.assign('/login');
  }
};

let refreshing: Promise<string> | null = null;

/** 单飞刷新：并发 401 只换一次 token，避免 refresh 轮换被并发消费；40109 表示并发刷新，退避重试。 */
const refreshRequest = (attempt: number): Promise<string> => (async () => {
  const refreshToken = getRefreshToken();
  if (!refreshToken) {
    throw new ApiError('登录已失效，请重新登录', 40100, HTTP_UNAUTHORIZED);
  }
  const response = await fetch(`${BASE_URL}/admin/auth/refresh`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ refreshToken, deviceId: getDeviceId() }),
  });
  const body = (await response.json()) as ApiResult<TokenPair>;
  if (!response.ok || body.code !== SUCCESS_CODE) {
    if (body.code === REFRESH_RETRY_CODE && attempt < REFRESH_RETRY_TIMES) {
      await new Promise((resolve) => {
        setTimeout(resolve, REFRESH_RETRY_DELAY);
      });
      return refreshRequest(attempt + 1);
    }
    throw new ApiError(body?.message ?? '登录已失效，请重新登录', body?.code ?? -1, response.status);
  }
  setTokens(body.data.accessToken, body.data.refreshToken);
  return body.data.accessToken;
})();

const refreshAccess = (): Promise<string> => {
  if (!refreshing) {
    refreshing = refreshRequest(0).finally(() => {
      refreshing = null;
    });
  }
  return refreshing;
};

/**
 * 带认证的 fetch：401 先静默续期再重放一次；登录接口用 skipAuth 跳过该分支。
 * 供 multipart 上传等无法走 http<T>() 的调用复用。
 */
export const authorizedFetch = async (path: string, options: HttpOptions): Promise<Response> => {
  const { skipAuth = false, retried = false, ...init } = options;
  const headers = new Headers(init.headers);
  // 只对字符串体设 JSON；FormData 必须由浏览器自带 multipart boundary
  if (typeof init.body === 'string') {
    headers.set('Content-Type', 'application/json');
  }
  const token = getToken();
  if (!skipAuth && token) {
    headers.set('Authorization', `Bearer ${token}`);
  }
  const response = await fetch(`${BASE_URL}${path}`, { ...init, headers });
  if (response.status !== HTTP_UNAUTHORIZED || skipAuth) {
    return response;
  }
  if (retried) {
    redirectToLogin();
    throw new ApiError('登录已失效，请重新登录', 40100, HTTP_UNAUTHORIZED);
  }
  try {
    await refreshAccess();
  } catch (error) {
    redirectToLogin();
    throw error instanceof ApiError ? error : new ApiError('登录已失效，请重新登录', 40100, HTTP_UNAUTHORIZED);
  }
  return authorizedFetch(path, { ...options, retried: true });
};

/** 统一请求封装：注入 access token、解包业务 data、401 静默续期一次。 */
export const http = async <T>(path: string, options: HttpOptions = {}): Promise<T> => {
  const response = await authorizedFetch(path, options);
  const body = (await response.json()) as ApiResult<T>;
  if (!response.ok || body.code !== SUCCESS_CODE) {
    throw new ApiError(body?.message ?? `请求失败：${response.status}`, body?.code ?? -1, response.status);
  }
  return body.data;
};

/**
 * 二进制下载封装（报表 Excel）。与 http 共用 token 注入与续期逻辑，
 * 后端出错时仍返回 JSON，因此按 Content-Type 判断走错误分支，不让调用方拿到坏文件。
 */
export const httpBlob = async (path: string, options: HttpOptions = {}): Promise<Blob> => {
  const response = await authorizedFetch(path, options);
  const contentType = response.headers.get('Content-Type') ?? '';
  if (!response.ok || contentType.includes('application/json')) {
    const body = (await response.json()) as ApiResult<unknown>;
    throw new ApiError(body?.message ?? `请求失败：${response.status}`, body?.code ?? -1, response.status);
  }
  return response.blob();
};
