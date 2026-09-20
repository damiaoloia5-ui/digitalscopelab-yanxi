/** 本地令牌存取（Phase 1 后台 v0：localStorage；生产化登录态随 Phase 3+ 统一） */
const ACCESS_KEY = 'yanxi.admin.accessToken';
const REFRESH_KEY = 'yanxi.admin.refreshToken';

export const tokenStore = {
  access: (): string | null => localStorage.getItem(ACCESS_KEY),
  refresh: (): string | null => localStorage.getItem(REFRESH_KEY),
  save(access: string, refresh: string): void {
    localStorage.setItem(ACCESS_KEY, access);
    localStorage.setItem(REFRESH_KEY, refresh);
  },
  clear(): void {
    localStorage.removeItem(ACCESS_KEY);
    localStorage.removeItem(REFRESH_KEY);
  },
  isLoggedIn(): boolean {
    return !!localStorage.getItem(ACCESS_KEY);
  },
};
