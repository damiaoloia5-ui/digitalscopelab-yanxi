'use client';

import { useEffect, useState, type ReactNode } from 'react';

/**
 * 登录守卫（客户端第一道）：受保护页面挂载时若无令牌直接送登录页并带回跳。
 * 后端 401 拦截是最终防线——此守卫解决"公开端点不触发 401、页面半渲染"的
 * 中间态（实测：未登录进 /special 能看到方案 chips 的半成品页）。
 */
export function RequireAuth({ children }: { children: ReactNode }) {
  const [ok, setOk] = useState(false);

  useEffect(() => {
    if (typeof window === 'undefined') return;
    if (!localStorage.getItem('yx_access')) {
      const next = encodeURIComponent(window.location.pathname + window.location.search);
      window.location.replace(`/login?next=${next}`);
      return;
    }
    setOk(true);
  }, []);

  if (!ok) {
    return (
      <main className="yx-page">
        <div className="yx-container yx-narrow" style={{ paddingTop: 32 }}>
          <div className="yx-card yx-card-pad" aria-busy="true">
            <div className="yx-loading">
              <span className="yx-spin" /> 正在进入…
            </div>
          </div>
        </div>
      </main>
    );
  }
  return <>{children}</>;
}
