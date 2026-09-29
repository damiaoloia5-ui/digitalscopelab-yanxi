/**
 * 研析 YanXi · 移动端设计令牌（纸墨 Paper & Ink，与 Web tokens 同源）
 * 暖纸色底（非纯白）+ 墨色文字 + 沉静靛蓝 + 朱砂点缀。
 */

export const C = {
  // 面与文字
  bg: "#F5F3EE", // 暖纸底（全局背景，禁纯白）
  bgCard: "#FFFDF8", // 卡片面
  bgDeep: "#EDEAE1", // 深一档纸色（按压/输入框底）
  ink: "#272B33", // 墨色主文字
  inkSoft: "#646C7C", // 次级文字
  inkFaint: "#9AA1AE", // 弱文字
  line: "#E3E0D5", // 分隔线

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
  gradHero: ["#3A58C5", "#2D47AD"],
  gradWarm: ["#B5482D", "#8F3520"],

  onPrimary: "#FFFFFF",
};

export const R = {
  sm: 8,
  md: 14,
  lg: 20,
  xl: 26,
  pill: 999,
};

export const SHADOW = {
  card: {
    shadowColor: "#38446E",
    shadowOpacity: 0.10,
    shadowRadius: 12,
    shadowOffset: { width: 0, height: 4 },
    elevation: 3,
  },
  float: {
    shadowColor: "#38446E",
    shadowOpacity: 0.16,
    shadowRadius: 18,
    shadowOffset: { width: 0, height: 8 },
    elevation: 8,
  },
};

/** 交错入场延迟步长（ms/项） */
export const STAGGER = 70;
