'use client';

/**
 * 主题管理（手动切换）：light / dark。
 * - 默认跟随系统（首次无存储时）
 * - 用户点选后固定（localStorage 持久化，不再跟随系统）
 */

export type Theme = 'light' | 'dark';
const KEY = 'yx_theme';

export function getTheme(): Theme {
  if (typeof window === 'undefined') return 'light';
  const saved = localStorage.getItem(KEY) as Theme | null;
  if (saved === 'light' || saved === 'dark') return saved;
  // 默认跟随系统
  return window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
}

export function setTheme(theme: Theme) {
  localStorage.setItem(KEY, theme);
  document.documentElement.setAttribute('data-theme', theme);
}

export function toggleTheme(): Theme {
  const next = getTheme() === 'dark' ? 'light' : 'dark';
  setTheme(next);
  return next;
}

/** 初始化（layout 挂载时调用一次）：读取偏好并写入 <html data-theme> */
export function initTheme() {
  if (typeof document === 'undefined') return;
  document.documentElement.setAttribute('data-theme', getTheme());
}
