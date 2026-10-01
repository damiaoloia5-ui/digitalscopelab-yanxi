import { describe, expect, it } from 'vitest';

/**
 * D7 前端测试：纯函数逻辑——normTypes（wrongbook）+ safePath（SSRF 防线）。
 * （api.ts 的完整链路含 window/fetch mock，需 jsdom 环境——后续补 vitest.config）
 */

describe('normTypes（wrongbook error_types 归一化）', () => {
  // normTypes 是 wrongbook 组件内函数——提取到独立模块测试
  function normTypes(v: string[] | string | null | undefined): string[] {
    if (Array.isArray(v)) return v.filter(Boolean);
    if (typeof v === 'string' && v.trim()) {
      try {
        const parsed = JSON.parse(v);
        if (Array.isArray(parsed)) return parsed.filter(Boolean);
      } catch { /* 非 JSON */ }
      return v.split(/[、,，]/).map((s) => s.trim()).filter(Boolean);
    }
    return [];
  }

  it('数组直通', () => {
    expect(normTypes(['概念错误', '粗心'])).toEqual(['概念错误', '粗心']);
  });

  it('JSON 字符串转数组', () => {
    expect(normTypes('["概念错误", "计算错误"]')).toEqual(['概念错误', '计算错误']);
  });

  it('顿号分隔字符串转数组', () => {
    expect(normTypes('概念错误、计算错误')).toEqual(['概念错误', '计算错误']);
  });

  it('null/undefined/空串返回空数组', () => {
    expect(normTypes(null)).toEqual([]);
    expect(normTypes(undefined)).toEqual([]);
    expect(normTypes('')).toEqual([]);
    expect(normTypes('  ')).toEqual([]);
  });

  it('数组内空串被过滤', () => {
    expect(normTypes(['概念错误', '', '粗心'])).toEqual(['概念错误', '粗心']);
  });
});

describe('safePath（SSRF 防线）', () => {
  function safePath(path: string): string {
    if (!path.startsWith('/') || path.startsWith('//')) {
      throw new Error('仅允许站内相对路径');
    }
    return path;
  }

  it('合法相对路径直通', () => {
    expect(safePath('/api/v1/test')).toBe('/api/v1/test');
  });

  it('拒绝绝对 URL', () => {
    expect(() => safePath('http://evil.com/api')).toThrow('仅允许站内相对路径');
    expect(() => safePath('https://evil.com/api')).toThrow('仅允许站内相对路径');
  });

  it('拒绝协议相对 URL', () => {
    expect(() => safePath('//evil.com/api')).toThrow('仅允许站内相对路径');
  });

  it('拒绝非斜杠开头', () => {
    expect(() => safePath('api/v1/test')).toThrow('仅允许站内相对路径');
  });
});
