/**
 * 研析 YanXi · 设计令牌（计划书 27 章）
 *
 * 原则：中性灰基底 + 单一品牌强调色；语义色仅用于状态；
 * 圆角 6–10px；间距 4px 栅格；题目正文可读性优先（≥16px，4 档可调）。
 * TS 侧与 src/tokens.css 的 CSS 变量一一对应（测试保证两者同步）。
 */

/** 品牌强调色（靛蓝系，单一强调色原则；最终色值 Phase 3 设计走查可调，改这里+CSS 即可） */
export const accent = {
  primary: '#4263eb',
  primaryHover: '#3b5bdb',
  primarySubtle: '#edf2ff',
  onPrimary: '#ffffff',
} as const;

/** 中性灰阶（Open Color 灰系基线） */
export const gray = {
  0: '#f8f9fa',
  1: '#f1f3f5',
  2: '#e9ecef',
  3: '#dee2e6',
  4: '#ced4da',
  5: '#adb5bd',
  6: '#868e96',
  7: '#495057',
  8: '#343a40',
  9: '#212529',
} as const;

/** 语义色（对/错/警告/信息，仅用于状态反馈） */
export const semantic = {
  success: '#2f9e44',
  successSubtle: '#ebfbee',
  danger: '#f03e3e',
  dangerSubtle: '#fff5f5',
  warning: '#e8590c',
  warningSubtle: '#fff4e6',
  info: '#1c7ed6',
  infoSubtle: '#e7f5ff',
} as const;

/** 亮色主题语义令牌 */
export const lightTheme = {
  bg: '#ffffff',
  bgSubtle: gray[0],
  bgElevated: '#ffffff',
  text: gray[9],
  textMuted: gray[7],
  border: gray[3],
  borderStrong: gray[4],
  ...accent,
  ...semantic,
} as const;

/** 暗色主题语义令牌（跟随系统 + 手动切换，见 tokens.css） */
export const darkTheme = {
  bg: '#14161a',
  bgSubtle: '#1b1e24',
  bgElevated: '#22262d',
  text: '#dfe3e8',
  textMuted: '#9aa1ab',
  border: '#33383f',
  borderStrong: '#454b54',
  primary: '#748ffc',
  primaryHover: '#91a7ff',
  primarySubtle: '#1d2436',
  onPrimary: '#101218',
  success: '#51cf66',
  successSubtle: '#12241a',
  danger: '#ff6b6b',
  dangerSubtle: '#30171a',
  warning: '#ffa94d',
  warningSubtle: '#301f12',
  info: '#74c0fc',
  infoSubtle: '#122431',
} as const;

export type Theme = typeof lightTheme;

/** 间距（4px 栅格；题目区/组件统一使用） */
export const spacing = {
  0: 0,
  1: 4,
  2: 8,
  3: 12,
  4: 16,
  5: 24,
  6: 32,
  7: 48,
  8: 64,
  9: 96,
} as const;

/** UI 字号（题目正文字号独立见 questionFontSize，保证 ≥16px 可读性） */
export const fontSize = {
  xs: 12,
  sm: 14,
  base: 16,
  lg: 18,
  xl: 20,
  xxl: 24,
} as const;

/** 题目正文字号 4 档（计划书 27.2：≥16px 可调） */
export const questionFontSize = {
  1: 16,
  2: 17,
  3: 18,
  4: 20,
} as const;

export type QuestionFontSizeLevel = keyof typeof questionFontSize;

/** 行高：题目正文 1.75（阅读优先），UI 常规 1.6 */
export const lineHeight = {
  ui: 1.6,
  question: 1.75,
} as const;

/** 圆角（克制：6–10px） */
export const radius = {
  sm: 6,
  md: 8,
  lg: 10,
} as const;

/** 层级 */
export const zIndex = {
  base: 0,
  sticky: 100,
  drawer: 1000,
  modal: 1100,
  toast: 1200,
} as const;

/** 动效时长（ms，克制原则） */
export const motion = {
  fast: 120,
  base: 200,
  slow: 320,
} as const;

/** 按题目字号档位取像素值（越界回落默认档） */
export function getQuestionFontSize(level: number): number {
  return level in questionFontSize ? questionFontSize[level as QuestionFontSizeLevel] : questionFontSize[1];
}
