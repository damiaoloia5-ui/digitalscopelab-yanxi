import { readFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { describe, expect, it } from 'vitest';
import {
  darkTheme,
  fontSize,
  getQuestionFontSize,
  lightTheme,
  questionFontSize,
  spacing,
} from './index';

const cssPath = join(dirname(fileURLToPath(import.meta.url)), 'tokens.css');
const css = readFileSync(cssPath, 'utf-8');

describe('设计令牌一致性（TS ↔ CSS）', () => {
  it('亮/暗主题键集合一致', () => {
    expect(Object.keys(darkTheme).sort()).toEqual(Object.keys(lightTheme).sort());
  });

  it('CSS 变量已覆盖核心语义令牌（亮 + 暗两套）', () => {
    // :root 一套 + prefers-color-scheme 一套 + [data-theme='dark'] 一套
    for (const key of ['--yx-color-bg', '--yx-color-primary', '--yx-color-text'] as const) {
      const count = css.split(key).length - 1;
      expect(count, `${key} 应至少出现在亮/暗两套定义中`).toBeGreaterThanOrEqual(2);
    }
  });

  it('间距遵循 4px 栅格', () => {
    for (const [k, v] of Object.entries(spacing)) {
      if (k === '0') continue;
      expect(v % 4, `spacing.${k}=${v} 应为 4 的倍数`).toBe(0);
    }
  });

  it('题目正文字号全部 ≥16px（可读性红线，计划书 27.2）', () => {
    for (const v of Object.values(questionFontSize)) {
      expect(v).toBeGreaterThanOrEqual(16);
    }
    expect(getQuestionFontSize(99)).toBe(16); // 越界回落
  });

  it('UI 基础字号 ≥16px，注释/辅助字号仅用于非正文', () => {
    expect(fontSize.base).toBeGreaterThanOrEqual(16);
  });
});
