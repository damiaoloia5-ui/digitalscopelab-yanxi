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
    <footer
      style={{
        marginTop: 48,
        padding: '12px 0',
        borderTop: '1px solid #f0f0f0',
        fontSize: 12,
        color: '#bbb',
        textAlign: 'center',
      }}
    >
      {v.product} v{v.version} · {v.commit.slice(0, 8)} · {v.buildTime} · {v.environment}
    </footer>
  );
}
