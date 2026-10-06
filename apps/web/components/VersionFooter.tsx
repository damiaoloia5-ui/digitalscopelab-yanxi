'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';

import { ecoFooterGroups, ecoFooterHref, ecoFooterLabel } from '../lib/eco-footer';

/**
 * 页脚（面向用户）：统一生态导航 + 品牌语 + 法律入口。技术版本细节
 * （commit/构建时间/环境）属于开发信息，不出现在用户页面——排查问题时经
 * API /version 或部署清单查看。
 *
 * W1.1/Task B：生态导航为契约镜像渲染（ADR-029 边界内——纯内容链接，
 * 零生态共享包）。localhost 重写需挂载后生效（SSR 输出生产登记值，
 * 与 intel EcoLinks 同一「客户端快照」语义）。
 */
export function VersionFooter() {
  const [mounted, setMounted] = useState(false);
  useEffect(() => setMounted(true), []);

  return (
    <footer className="yx-footer">
      <div className="yx-container">
        <nav className="yx-footer__eco" aria-label="DigitalScopeLab 生态">
          {ecoFooterGroups.map((group) => (
            <span key={group.id} className="yx-footer__eco-group">
              <span className="yx-footer__eco-label">{ecoFooterLabel(group)}</span>
              {group.links.map((link) => (
                <a
                  key={link.id}
                  href={mounted ? ecoFooterHref(link.url) : link.url}
                  target="_blank"
                  rel="noopener noreferrer"
                >
                  {ecoFooterLabel(link)}
                </a>
              ))}
            </span>
          ))}
        </nav>
        <div className="yx-footer__line">
          研析 YanXi · 让每一道真题都有价值 · <Link href="/app">手机端 App</Link> ·{' '}
          <Link href="/legal">法律信息</Link>
        </div>
      </div>
    </footer>
  );
}
