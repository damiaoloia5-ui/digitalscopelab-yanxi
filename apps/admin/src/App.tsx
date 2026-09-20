import { fontSize, spacing } from '@yanxi/tokens';
import { ADMIN_NAME, phaseBanner } from './lib/app-info';

/**
 * Phase 0 占位壳：仅验证 Vite + React + tokens 链路。
 * 真实后台（26.3 页面树：登录/知识树编辑/题目编辑器/审核工作台…）自 Phase 1 起建设。
 */
export function App() {
  return (
    <main style={{ maxWidth: 960, margin: '0 auto', padding: spacing[7], display: 'grid', gap: spacing[3] }}>
      <h1 style={{ fontSize: fontSize.xxl, margin: 0 }}>{ADMIN_NAME}</h1>
      <p style={{ margin: 0, color: 'var(--yx-color-text-muted)' }}>{phaseBanner()}</p>
      <p style={{ margin: 0 }}>管理后台为内部系统（工效优先，Ant Design 于 Phase 1 引入）。</p>
    </main>
  );
}
