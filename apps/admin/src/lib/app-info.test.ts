import { describe, expect, it } from 'vitest';
import { ADMIN_NAME, phaseBanner } from './app-info';

describe('admin 应用元信息', () => {
  it('名称已定义且横幅格式正确', () => {
    expect(ADMIN_NAME).toContain('管理后台');
    expect(phaseBanner()).toBe(`${ADMIN_NAME} · Phase 0 骨架`);
  });
});
