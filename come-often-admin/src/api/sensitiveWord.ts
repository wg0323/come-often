import { http } from './request';
import type { PageData } from './dish';

/** 敏感词条；保存后需发布才生效。 */
export interface SensitiveWordItem {
  id: string;
  word: string;
  action: string;
  remark: string;
  isEnabled: number;
  updateTime: string;
}

export interface SensitiveWordStatus {
  version: number;
  dbVersion: number;
  wordCount: number;
  builtAt: string | null;
}

export interface SensitiveWordForm {
  id?: string;
  word: string;
  action: string;
  remark: string;
  isEnabled: number;
}

const toQuery = (params: Record<string, string | number | undefined>): string => {
  const search = new URLSearchParams();
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') {
      search.set(key, String(value));
    }
  });
  return search.toString();
};

/** 内容安全：词库维护与发布。 */
export const sensitiveWordApi = {
  page: (params: Record<string, string | number | undefined>): Promise<PageData<SensitiveWordItem>> =>
    http<PageData<SensitiveWordItem>>(`/admin/content/sensitive-word/page?${toQuery(params)}`),
  save: (form: SensitiveWordForm): Promise<string> =>
    http<string>('/admin/content/sensitive-word', {
      method: 'POST',
      body: JSON.stringify(form),
    }),
  remove: (id: string): Promise<void> =>
    http<void>(`/admin/content/sensitive-word/${id}`, { method: 'DELETE' }),
  publish: (): Promise<number> =>
    http<number>('/admin/content/sensitive-word/publish', { method: 'POST' }),
  reload: (): Promise<boolean> =>
    http<boolean>('/admin/content/sensitive-word/reload', { method: 'POST' }),
  status: (): Promise<SensitiveWordStatus> =>
    http<SensitiveWordStatus>('/admin/content/sensitive-word/status'),
};
