'use client';

/**
 * P7 阅读偏好（计划书 48.P7：字号/行距设置 + 现代排版/原题截图切换全局）。
 * localStorage 即时生效 + 全站共享（做题页/结果页/错题本均读同一键）。
 */

export type ViewMode = 'modern' | 'original';

export interface ReadingPrefs {
  viewMode: ViewMode;
  fontSize: number;
  lineHeight: number;
}

const KEY = 'yx_reading_prefs';

export const DEFAULT_PREFS: ReadingPrefs = { viewMode: 'modern', fontSize: 16, lineHeight: 1.7 };

export function loadPrefs(): ReadingPrefs {
  if (typeof window === 'undefined') return DEFAULT_PREFS;
  try {
    const raw = localStorage.getItem(KEY);
    if (!raw) return DEFAULT_PREFS;
    const p = JSON.parse(raw) as Partial<ReadingPrefs>;
    return {
      viewMode: p.viewMode === 'original' ? 'original' : 'modern',
      fontSize: clamp(p.fontSize ?? 16, 12, 24),
      lineHeight: clamp(p.lineHeight ?? 1.7, 1.3, 2.4),
    };
  } catch {
    return DEFAULT_PREFS;
  }
}

export function savePrefs(p: ReadingPrefs): void {
  if (typeof window === 'undefined') return;
  localStorage.setItem(KEY, JSON.stringify(p));
}

function clamp(v: number, min: number, max: number): number {
  return Number.isFinite(v) ? Math.min(max, Math.max(min, v)) : min;
}
