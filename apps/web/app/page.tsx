import { fontSize, spacing } from '@yanxi/tokens';
import { APP_NAME, CURRENT_PHASE, PHASE_LABEL, phaseBanner } from '../lib/app-info';

/**
 * Phase 0 占位首页：仅验证工程链路与设计令牌生效。
 * 真实首页（26.1 页面树 / 首页）自 Phase 3 起建设。
 */
export default function HomePage() {
  return (
    <main style={{ maxWidth: 720, margin: '0 auto', padding: spacing[7], display: 'grid', gap: spacing[3] }}>
      <h1 style={{ fontSize: fontSize.xxl, margin: 0 }}>{APP_NAME}</h1>
      <p style={{ margin: 0, color: 'var(--yx-color-text-muted)' }}>{phaseBanner()}</p>
      <p style={{ margin: 0 }}>
        Phase {CURRENT_PHASE}（{PHASE_LABEL}）工程骨架已就绪。业务功能严格按{' '}
        <code>docs/PROJECT_MASTER_PLAN.md</code> 的 Phase 路线推进。
      </p>
    </main>
  );
}
