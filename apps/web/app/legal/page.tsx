'use client';

import Link from 'next/link';

/**
 * 法务入口（RP-6 · 总指令 §二十）：隐私政策/用户协议页面入口。
 * 正式法律文本 DEFERRED——等用户提供，绝不 AI 生成冒充合规。
 */

export default function LegalPage() {
  const sections: { title: string; body: string }[] = [
    {
      title: '隐私政策',
      body: '正式文本待发布（等待项目方法务资源提供）。工程承诺（以实现为准）：数据最小化收集（邮箱+昵称）；全部作答数据可在「我的-导出」自助下载；账号可自助注销（数据脱敏保留用于统计）。',
    },
    { title: '用户协议', body: '正式文本待发布（等待项目方法务资源提供）。' },
    { title: '联系方式', body: '待配置（运营提供）。' },
  ];

  return (
    <main className="yx-page">
      <div className="yx-container yx-narrow">
        <div className="yx-pagehead">
          <div>
            <h1>法律信息</h1>
            <p className="desc">隐私政策 · 用户协议 · 联系方式</p>
          </div>
        </div>
        <div className="yx-card yx-card-pad" style={{ display: 'grid', gap: 24 }}>
          {sections.map((s) => (
            <section key={s.title}>
              <h2 style={{ marginBottom: 8 }}>{s.title}</h2>
              <p style={{ fontSize: 14, color: 'var(--yx-color-text-muted)', lineHeight: 1.8 }}>{s.body}</p>
            </section>
          ))}
          <p style={{ fontSize: 12, color: 'var(--yx-color-text-muted)' }}>
            注：本页为工程占位入口，不构成任何法律声明。
          </p>
        </div>
        <div style={{ margin: '24px 0 48px' }}>
          <Link href="/" className="yx-btn yx-btn-ghost">
            ← 返回首页
          </Link>
        </div>
      </div>
    </main>
  );
}
