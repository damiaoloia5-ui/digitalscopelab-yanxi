'use client';

import { useState } from 'react';
import { http } from '../../lib/api';

/** 登录页（P3：训练域入口；令牌存 localStorage——训练页均为 CSR）。 */
export default function LoginPage() {
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  async function submit() {
    setBusy(true);
    setError('');
    try {
      const data = await http.post<{ accessToken: string }>('/api/v1/auth/login', { email, password });
      localStorage.setItem('yx_access', data.accessToken);
      location.href = '/';
    } catch (e) {
      setError(e instanceof Error ? e.message : '登录失败');
    } finally {
      setBusy(false);
    }
  }

  return (
    <main style={{ maxWidth: 360, margin: '15vh auto', display: 'grid', gap: 12 }}>
      <h1>登录 研析</h1>
      <input
        placeholder="邮箱"
        value={email}
        onChange={(e) => setEmail(e.target.value)}
        type="email"
        autoComplete="username"
      />
      <input
        placeholder="密码"
        type="password"
        value={password}
        onChange={(e) => setPassword(e.target.value)}
        autoComplete="current-password"
      />
      {error && <p style={{ color: '#cf1322' }}>{error}</p>}
      <button onClick={submit} disabled={busy || !email || !password}>
        {busy ? '登录中…' : '登录'}
      </button>
    </main>
  );
}
