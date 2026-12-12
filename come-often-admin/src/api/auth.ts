import { clearToken, getDeviceId, getRefreshToken, http, setTokens } from './request';

export interface TokenResult {
  accessToken: string;
  tokenType: string;
  expiresIn: number;
  refreshToken: string | null;
  user: {
    id: string;
    clientId: string;
    displayName: string;
  };
}

export interface UserInfo {
  userId: string;
  username: string;
  realName: string;
  storeId: string;
  roles: string[];
  permissions: string[];
}

export interface MenuItem {
  id: string;
  parentId: string;
  name: string;
  path: string;
  perm: string;
  type: number;
  sort: number;
}

export const authApi = {
  login: async (username: string, password: string): Promise<TokenResult> => {
    const result = await http<TokenResult>('/admin/auth/login', {
      method: 'POST',
      body: JSON.stringify({
        grantType: 'password',
        username,
        password,
        deviceId: getDeviceId(),
      }),
      skipAuth: true,
    });
    setTokens(result.accessToken, result.refreshToken);
    return result;
  },
  info: (): Promise<UserInfo> => http<UserInfo>('/admin/auth/info'),
  menus: (): Promise<MenuItem[]> => http<MenuItem[]>('/admin/auth/menus'),
  logout: async (): Promise<void> => {
    try {
      await http<void>('/admin/auth/logout', {
        method: 'POST',
        body: JSON.stringify({ refreshToken: getRefreshToken(), deviceId: getDeviceId() }),
      });
    } finally {
      clearToken();
    }
  },
};
