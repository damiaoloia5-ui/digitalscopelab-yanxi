/**
 * 研析 YanXi · 移动端设计令牌 v2（纸墨 Paper & Ink，与 Web tokens 同源）
 * 暖纸色底（非纯白）+ 墨色文字 + 沉静靛蓝 + 朱砂点缀。
 * v2：字阶 T / 间距刻度 SP / 更柔和的浅浮阴影 / 亮一档的纸面。
 */

export const C = {
  // 面与文字
  bg: "#F7F5F0", // 暖纸底（全局背景，禁纯白）
  bgCard: "#FFFEFB", // 卡片面
  bgDeep: "#EFECE4", // 深一档纸色（按压/输入框底）
  ink: "#262A32", // 墨色主文字
  inkSoft: "#5F6675", // 次级文字
  inkFaint: "#9AA1AE", // 弱文字
  line: "#E6E3D9", // 分隔线
  hairline: "rgba(38,42,50,0.06)", // 发丝线

  // 品牌与语义
  primary: "#3A58C5",
  primaryDeep: "#2D47AD",
  primarySoft: "#ECF0FA",
  seal: "#B5482D", // 朱砂（品牌点缀）
  success: "#2E8B57",
  successSoft: "#E9F4EC",
  danger: "#C2453A",
  dangerSoft: "#FAEEEC",
  warning: "#B96A1D",
  warningSoft: "#F9F0E2",

  // 渐变（hero/品牌区）
  gradHero: ["#4463D6", "#2D47AD"],
  gradWarm: ["#B5482D", "#8F3520"],

  onPrimary: "#FFFFFF",
};

/** 圆角刻度 */
export const R = {
  sm: 10,
  md: 14,
  lg: 18,
  xl: 24,
  pill: 999,
};

/** 间距刻度（4 栅格） */
export const SP = {
  xs: 4,
  sm: 8,
  md: 12,
  base: 16,
  lg: 20,
  xl: 24,
  xxl: 32,
};

/** 字阶（现代 App 层级：display 大数字 / title 页题 / headline 区块 / body 正文 …） */
export const T = {
  display: { fontSize: 34, fontWeight: "800", letterSpacing: 0.5 },
  title: { fontSize: 22, fontWeight: "800", letterSpacing: 0.3 },
  headline: { fontSize: 17, fontWeight: "700" },
  body: { fontSize: 15, fontWeight: "400", lineHeight: 23 },
  callout: { fontSize: 13.5, fontWeight: "500", lineHeight: 20 },
  footnote: { fontSize: 12, fontWeight: "400", lineHeight: 17 },
  caption: { fontSize: 10.5, fontWeight: "500", letterSpacing: 0.3 },
  /** 统计数字：等宽表格数字（大数不跳） */
  num: { fontSize: 21, fontWeight: "800", fontVariant: ["tabular-nums"] },
};

/** 浅浮阴影（低透明度+大半径——现代"轻浮起"质感） */
export const SHADOW = {
  card: {
    shadowColor: "#3A4468",
    shadowOpacity: 0.07,
    shadowRadius: 16,
    shadowOffset: { width: 0, height: 6 },
    elevation: 2,
  },
  float: {
    shadowColor: "#3A4468",
    shadowOpacity: 0.13,
    shadowRadius: 24,
    shadowOffset: { width: 0, height: 10 },
    elevation: 6,
  },
};

/** 交错入场延迟步长（ms/项） */
export const STAGGER = 70;
