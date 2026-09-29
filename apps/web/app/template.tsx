'use client';

import type { ReactNode } from 'react';

/**
 * 路由过渡层（App Router template）：每次导航重新挂载 → 触发 yx-page-enter
 * 入场动效（淡入 + 轻微上移，240ms ease-out）。prefers-reduced-motion 时
 * 由 globals.css 自动禁用。
 */
export default function Template({ children }: { children: ReactNode }) {
  return <div className="yx-tpl">{children}</div>;
}
