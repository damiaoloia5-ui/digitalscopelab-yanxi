'use client';

/**
 * 法务入口（RP-6 · 总指令 §二十）：隐私政策/用户协议页面入口。
 * 正式法律文本 DEFERRED——等用户提供，绝不 AI 生成冒充合规。
 */

export default function LegalPage() {
  return (
    <main style={{ maxWidth: 720, margin: '0 auto', padding: 24 }}>
      <h1>法律信息</h1>
      <section style={{ marginTop: 16 }}>
        <h2>隐私政策</h2>
        <p style={{ color: '#666' }}>
          正式文本待发布（等待项目方法务资源提供）。工程承诺（以实现为准）：数据最小化收集（邮箱+昵称）；
          全部作答数据可在「我的-导出」自助下载；账号可自助注销（数据脱敏保留用于统计）。
        </p>
      </section>
      <section style={{ marginTop: 16 }}>
        <h2>用户协议</h2>
        <p style={{ color: '#666' }}>正式文本待发布（等待项目方法务资源提供）。</p>
      </section>
      <section style={{ marginTop: 16 }}>
        <h2>联系方式</h2>
        <p style={{ color: '#666' }}>待配置（运营提供）。</p>
      </section>
      <p style={{ marginTop: 32, fontSize: 12, color: '#999' }}>
        注：本页为工程占位入口，不构成任何法律声明。
      </p>
    </main>
  );
}
