import Link from 'next/link';

/** 全站 404（RP+ 视觉升级：品牌化「找不到」页）。 */
export default function NotFound() {
  return (
    <main className="yx-404">
      <div>
        <div className="code">404</div>
        <h1 style={{ fontSize: 20, marginTop: 12 }}>这一页不存在</h1>
        <p style={{ marginTop: 8, color: 'var(--yx-color-text-muted)', fontSize: 14 }}>
          地址可能输入有误，或者页面已经移动。
        </p>
        <div style={{ display: 'flex', gap: 12, justifyContent: 'center', marginTop: 24 }}>
          <Link href="/" className="yx-btn yx-btn-primary">
            回首页
          </Link>
          <Link href="/random" className="yx-btn yx-btn-ghost">
            去随机训练
          </Link>
        </div>
      </div>
    </main>
  );
}
