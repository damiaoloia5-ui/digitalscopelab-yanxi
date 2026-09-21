import { tokenStore } from '../lib/auth-store';

/** 统一响应封装（计划书 36.1） */
export interface ApiResult<T> {
  code: number;
  message: string;
  data: T;
}

export class ApiError extends Error {
  constructor(
    public code: number,
    message: string,
    public status: number,
  ) {
    super(message);
  }
}

const BASE = import.meta.env.VITE_API_BASE ?? '';

/** fetch 封装：Bearer 注入、Result 解包、401 时清除登录态（后台 v0 不做静默刷新） */
export async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers);
  headers.set('Content-Type', 'application/json');
  const token = tokenStore.access();
  if (token) headers.set('Authorization', `Bearer ${token}`);

  const response = await fetch(`${BASE}${path}`, { ...init, headers });
  let body: ApiResult<T> | null = null;
  try {
    body = (await response.json()) as ApiResult<T>;
  } catch {
    // 非 JSON 响应按状态处理
  }
  if (!response.ok || !body || body.code !== 0) {
    if (response.status === 401) tokenStore.clear();
    throw new ApiError(body?.code ?? -1, body?.message ?? `HTTP ${response.status}`, response.status);
  }
  return body.data;
}

/** multipart 上传（FormData；不设 Content-Type，让浏览器带 boundary） */
export async function postForm<T>(path: string, form: FormData): Promise<T> {
  const headers = new Headers();
  const token = tokenStore.access();
  if (token) headers.set('Authorization', `Bearer ${token}`);
  const response = await fetch(`${BASE}${path}`, { method: 'POST', headers, body: form });
  let body: ApiResult<T> | null = null;
  try {
    body = (await response.json()) as ApiResult<T>;
  } catch {
    // 非 JSON 响应按状态处理
  }
  if (!response.ok || !body || body.code !== 0) {
    if (response.status === 401) tokenStore.clear();
    throw new ApiError(body?.code ?? -1, body?.message ?? `HTTP ${response.status}`, response.status);
  }
  return body.data;
}

export const http = {
  get: <T>(path: string) => request<T>(path),
  post: <T>(path: string, data: unknown) =>
    request<T>(path, { method: 'POST', body: JSON.stringify(data) }),
  put: <T>(path: string, data: unknown) => request<T>(path, { method: 'PUT', body: JSON.stringify(data) }),
  delete: <T>(path: string) => request<T>(path, { method: 'DELETE' }),
};

export interface PageData<T> {
  records: T[];
  total: number;
  page: number;
  size: number;
}
