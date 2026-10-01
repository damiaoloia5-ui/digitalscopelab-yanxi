/**
 * Web 端 API 客户端（D2 refresh token 静默续期版）。
 * 安全设计：
 * - 仅浏览器端执行（window 守卫，SSR 页面不带用户令牌发请求）；
 * - 请求路径仅允许以 "/" 开头的站内相对路径（配合 Nginx 反向代理转发到 API），
 *   拒绝绝对 URL/协议相对 URL——不存在用户可控的目标地址（SSRF 面=0）；
 * - 401（令牌过期）：先尝试用 refresh token 换新 access token 并重发原请求，
 *   refresh 也失败才清令牌跳登录（带回跳地址防丢失页面上下文）。
 */

export interface ApiResult<T> {
  code: number;
  message: string;
  data: T;
}

function safePath(path: string): string {
  if (!path.startsWith('/') || path.startsWith('//')) {
    throw new Error('仅允许站内相对路径');
  }
  return path;
}

/** 401 统一处理：refresh 成功→返回新 token；失败→清令牌跳登录（带回跳）。 */
async function tryRefresh(): Promise<string | null> {
  const refresh = localStorage.getItem('yx_refresh');
  if (!refresh) return null;
  try {
    const res = await fetch('/api/v1/auth/refresh', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ refreshToken: refresh }),
    });
    const body = await res.json();
    if (res.ok && body.code === 0 && body.data?.accessToken) {
      localStorage.setItem('yx_access', body.data.accessToken);
      if (body.data.refreshToken) {
        localStorage.setItem('yx_refresh', body.data.refreshToken);
      }
      return body.data.accessToken as string;
    }
  } catch {
    // 网络异常等——返回 null 走登出
  }
  return null;
}

function redirectToLogin() {
  localStorage.removeItem('yx_access');
  localStorage.removeItem('yx_refresh');
  if (typeof location !== 'undefined' && !location.pathname.startsWith('/login')) {
    const next = encodeURIComponent(location.pathname + location.search);
    location.href = `/login?next=${next}`;
  }
}

/** 静默刷新锁（防止并发请求同时触发多次 refresh） */
let refreshing: Promise<string | null> | null = null;

async function getValidToken(): Promise<string | null> {
  const token = localStorage.getItem('yx_access');
  if (!token) return null;
  // JWT payload 简易过期检查（exp 秒级时间戳；余量 30s 提前刷新）
  try {
    const payload = JSON.parse(atob(token.split('.')[1]));
    if (payload.exp && payload.exp * 1000 < Date.now() + 30_000) {
      // 即将过期——先刷新
      if (!refreshing) {
        refreshing = tryRefresh().finally(() => { refreshing = null; });
      }
      return await refreshing;
    }
  } catch {
    // payload 解析失败——让请求走 401 兜底
  }
  return token;
}

export async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  if (typeof window === 'undefined') {
    throw new Error('浏览器端专用客户端');
  }
  const headers = new Headers(init.headers);
  headers.set('Content-Type', 'application/json');
  const token = await getValidToken();
  if (token) headers.set('Authorization', `Bearer ${token}`);

  const response = await fetch(safePath(path), { ...init, headers, cache: 'no-store' });
  let body: ApiResult<T> | null = null;
  try {
    body = (await response.json()) as ApiResult<T>;
  } catch {
    // 非 JSON 按状态处理
  }

  if (response.status === 401) {
    // 静默续期：先 refresh 再重发（仅重试一次，防循环）
    const newToken = await (refreshing ??= tryRefresh().finally(() => { refreshing = null; }));
    if (newToken) {
      headers.set('Authorization', `Bearer ${newToken}`);
      const retry = await fetch(safePath(path), { ...init, headers, cache: 'no-store' });
      let retryBody: ApiResult<T> | null = null;
      try {
        retryBody = (await retry.json()) as ApiResult<T>;
      } catch { /* 非 JSON */ }
      if (retry.ok && retryBody && retryBody.code === 0) {
        return retryBody.data;
      }
    }
    // refresh 失败或重试仍 401 → 跳登录
    redirectToLogin();
    throw new Error(body?.message ?? '登录已过期，请重新登录');
  }

  if (!response.ok || !body || body.code !== 0) {
    throw new Error(body?.message ?? `HTTP ${response.status}`);
  }
  return body.data;
}

export const http = {
  get: <T>(path: string) => request<T>(path),
  post: <T>(path: string, data?: unknown) =>
    request<T>(path, { method: 'POST', body: data === undefined ? undefined : JSON.stringify(data) }),
  patch: <T>(path: string, data?: unknown) =>
    request<T>(path, { method: 'PATCH', body: data === undefined ? undefined : JSON.stringify(data) }),
  put: <T>(path: string, data?: unknown) =>
    request<T>(path, { method: 'PUT', body: data === undefined ? undefined : JSON.stringify(data) }),
  /** 文件上传（multipart）：Content-Type 由浏览器按 boundary 自动设置。 */
  upload: async <T>(path: string, file: File, field = 'file'): Promise<T> => {
    if (typeof window === 'undefined') {
      throw new Error('浏览器端专用客户端');
    }
    const fd = new FormData();
    fd.append(field, file);
    const headers = new Headers();
    const token = await getValidToken();
    if (token) headers.set('Authorization', `Bearer ${token}`);
    const response = await fetch(safePath(path), { method: 'POST', headers, body: fd, cache: 'no-store' });
    let body: ApiResult<T> | null = null;
    try {
      body = (await response.json()) as ApiResult<T>;
    } catch { /* 非 JSON */ }
    if (!response.ok || !body || body.code !== 0) {
      if (response.status === 401) redirectToLogin();
      throw new Error(body?.message ?? `HTTP ${response.status}`);
    }
    return body.data;
  },
};
