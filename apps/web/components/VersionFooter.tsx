'use client';

import { useEffect, useState } from 'react';

/** RP-6 版本信息（§二十三）：页脚展示 Product Version/Commit/Build/Env（读 API /version）。 */

interface VersionInfo {
  product: string;
  version: string;
  commit: string;
  buildTime: string;
  environment: string;
}

export function VersionFooter() {
  const [v, setV] = useState<VersionInfo | null>(null);
  useEffect(() => {
    fetch('/version')
      .then((r) => r.json())
      .then(setV)
      .catch(() => setV(null));
  }, []);
  if (!v) return null;
  return (
    <footer className="yx-footer">
      <div className="yx-container">
        {v.product} v{v.version} · {v.commit.slice(0, 8)} · {v.buildTime} · {v.environment} ·{' '}
        <a href="/legal">法律信息</a>
      </div>
    </footer>
  );
}
