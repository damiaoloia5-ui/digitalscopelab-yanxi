import { afterEach, describe, expect, it, vi } from 'vitest';
import { http, ApiError } from './client';
import { tokenStore } from '../lib/auth-store';

// Node 环境无 localStorage：注入内存实现
class MemoryStorage {
  private map = new Map<string, string>();
  getItem(key: string): string | null {
    return this.map.get(key) ?? null;
  }
  setItem(key: string, value: string): void {
    this.map.set(key, value);
  }
  removeItem(key: string): void {
    this.map.delete(key);
  }
  clear(): void {
    this.map.clear();
  }
}
vi.stubGlobal('localStorage', new MemoryStorage());

function mockFetchOnce(status: number, body: unknown) {
  const fn = vi.fn().mockResolvedValue(
    new Response(JSON.stringify(body), {
      status,
      headers: { 'Content-Type': 'application/json' },
    }),
  );
  vi.stubGlobal('fetch', fn);
  return fn;
}

afterEach(() => {
  vi.unstubAllGlobals();
  vi.stubGlobal('localStorage', new MemoryStorage());
});

describe('API client（统一 Result 解包，计划书 36.1）', () => {
  it('code=0 时解包 data 并注入 Bearer', async () => {
    tokenStore.save('tok-1', 'ref-1');
    const fn = mockFetchOnce(200, { code: 0, message: 'ok', data: { v: 42 } });
    const result = await http.get<{ v: number }>('/api/v1/demo');
    expect(result).toEqual({ v: 42 });
    const called = fn.mock.calls[0] as unknown as [string, RequestInit];
    expect(called[1].headers).toBeInstanceOf(Headers);
    expect((called[1].headers as Headers).get('Authorization')).toBe('Bearer tok-1');
  });

  it('业务错误码抛 ApiError 且携带 code', async () => {
    mockFetchOnce(400, { code: 1100, message: '邮箱已注册', data: null });
    const err = await http.post('/api/v1/auth/register', {}).catch((e: unknown) => e);
    expect(err).toBeInstanceOf(ApiError);
    expect((err as ApiError).code).toBe(1100);
    expect((err as ApiError).message).toBe('邮箱已注册');
  });

  it('401 时清除本地登录态', async () => {
    tokenStore.save('tok-2', 'ref-2');
    mockFetchOnce(401, { code: 1200, message: '未认证', data: null });
    await http.get('/api/v1/auth/me').catch(() => undefined);
    expect(tokenStore.isLoggedIn()).toBe(false);
  });
});
