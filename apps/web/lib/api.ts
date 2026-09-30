/**
 * Web 端 API 客户端（Phase 3 起承载训练域调用）。
 * 安全设计：
 * - 仅浏览器端执行（window 守卫，SSR 页面不带用户令牌发请求）；
 * - 请求路径仅允许以 "/" 开头的站内相对路径（配合 Nginx 反向代理转发到 API），
 *   拒绝绝对 URL/协议相对 URL——不存在用户可控的目标地址（SSRF 面=0）；
 * - 401（令牌过期/无效）：清令牌并跳登录页带回跳地址（W5——避免停留原页
 *   把后续请求全部发失败，用户看到一屏报错）。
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

/** 401 统一处理：清令牌 → 登录页（带回跳；登录页自身与登录请求不跳，防循环）。 */
function onUnauthorized() {
  localStorage.removeItem('yx_access');
  if (typeof location !== 'undefined' && !location.pathname.startsWith('/login')) {
    const next = encodeURIComponent(location.pathname + location.search);
    location.href = `/login?next=${next}`;
  }
}

export async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  if (typeof window === 'undefined') {
    throw new Error('浏览器端专用客户端');
  }
  const headers = new Headers(init.headers);
  headers.set('Content-Type', 'application/json');
  const token = localStorage.getItem('yx_access');
  if (token) headers.set('Authorization', `Bearer ${token}`);
  const response = await fetch(safePath(path), { ...init, headers, cache: 'no-store' });
  let body: ApiResult<T> | null = null;
  try {
    body = (await response.json()) as ApiResult<T>;
  } catch {
    // 非 JSON 按状态处理
  }
  if (!response.ok || !body || body.code !== 0) {
    if (response.status === 401) {
      onUnauthorized();
    }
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
    const token = localStorage.getItem('yx_access');
    if (token) headers.set('Authorization', `Bearer ${token}`);
    const response = await fetch(safePath(path), { method: 'POST', headers, body: fd, cache: 'no-store' });
    let body: ApiResult<T> | null = null;
    try {
      body = (await response.json()) as ApiResult<T>;
    } catch {
      // 非 JSON 按状态处理
    }
    if (!response.ok || !body || body.code !== 0) {
      if (response.status === 401) {
        onUnauthorized();
      }
      throw new Error(body?.message ?? `HTTP ${response.status}`);
    }
    return body.data;
  },
};
