/** 管理后台元信息（Phase 0 骨架） */
export const ADMIN_NAME = '研析 YanXi · 管理后台' as const;
export const CURRENT_PHASE = 0 as const;

export function phaseBanner(): string {
  return `${ADMIN_NAME} · Phase ${CURRENT_PHASE} 骨架`;
}
