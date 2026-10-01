'use client';

import Link from 'next/link';

/**
 * 页脚（面向用户）：品牌语 + 法律入口。技术版本细节（commit/构建时间/环境）
 * 属于开发信息，不出现在用户页面——排查问题时经 API /version 或部署清单查看。
 */
export function VersionFooter() {
  return (
    <footer className="yx-footer">
      <div className="yx-container">
        研析 YanXi · 让每一道真题都有价值 · <Link href="/app">手机端 App</Link> · <Link href="/legal">法律信息</Link>
      </div>
    </footer>
  );
}
