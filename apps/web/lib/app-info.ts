/** 应用元信息（Phase 0 骨架；供页面与测试使用） */
export const APP_NAME = '研析 YanXi' as const;
export const CURRENT_PHASE = 0 as const;
export const PHASE_LABEL = '工程地基与规范落地' as const;

export function phaseBanner(): string {
  return `${APP_NAME} · Phase ${CURRENT_PHASE} · ${PHASE_LABEL}`;
}
