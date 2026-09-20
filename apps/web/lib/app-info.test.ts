import { describe, expect, it } from 'vitest';
import { APP_NAME, CURRENT_PHASE, PHASE_LABEL, phaseBanner } from './app-info';

describe('web 应用元信息', () => {
  it('名称与阶段已定义', () => {
    expect(APP_NAME).toBe('研析 YanXi');
    expect(CURRENT_PHASE).toBe(0);
    expect(PHASE_LABEL.length).toBeGreaterThan(0);
  });

  it('phaseBanner 格式正确', () => {
    expect(phaseBanner()).toBe(`研析 YanXi · Phase 0 · ${PHASE_LABEL}`);
  });
});
