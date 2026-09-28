'use client';

import { useState } from 'react';
import { http } from '../../lib/api';

const inputStyle = { padding: 10, border: '1px solid #d9d9d9', borderRadius: 8 } as const;

/** 登录/注册页（训练域入口；令牌存 localStorage——训练页均为 CSR）。 */
export default function LoginPage() {
  const [isRegister, setIsRegister] = useState(false);
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [nickname, setNickname] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  async function submit() {
    setBusy(true);
    setError('');
    try {
      if (isRegister) {
        await http.post('/api/v1/auth/register', {
          email,
          password,
          nickname: nickname || email.split('@')[0],
        });
      }
      const data = await http.post<{ accessToken: string }>('/api/v1/auth/login', { email, password });
      localStorage.setItem('yx_access', data.accessToken);
      location.href = '/';
    } catch (e) {
      setError(e instanceof Error ? e.message : '操作失败');
    } finally {
      setBusy(false);
    }
  }

  return (
    <main style={{ maxWidth: 360, margin: '10vh auto', display: 'grid', gap: 12 }}>
      <h1>{isRegister ? '注册 研析' : '登录 研析'}</h1>
      <input
        placeholder="邮箱"
        value={email}
        onChange={(e) => setEmail(e.target.value)}
        type="email"
        autoComplete="username"
        style={inputStyle}
      />
      <input
        placeholder="密码（至少 8 位）"
        type="password"
        value={password}
        onChange={(e) => setPassword(e.target.value)}
        style={inputStyle}
      />
      {isRegister && (
        <input
          placeholder="昵称（可选）"
          value={nickname}
          onChange={(e) => setNickname(e.target.value)}
          style={inputStyle}
        />
      )}
      {error && <p style={{ color: '#cf1322' }}>{error}</p>}
      <button
        onClick={submit}
        disabled={busy || !email || !password}
        style={{ padding: 10, background: '#1677ff', color: '#fff', border: 'none', borderRadius: 8 }}
      >
        {busy ? '处理中…' : isRegister ? '注册并登录' : '登录'}
      </button>
      <button
        onClick={() => {
          setIsRegister(!isRegister);
          setError('');
        }}
        style={{ padding: 10, background: 'none', border: 'none', color: '#1677ff', cursor: 'pointer' }}
      >
        {isRegister ? '已有账号？去登录' : '没有账号？注册一个'}
      </button>
      <a href="/" style={{ color: '#888', fontSize: 13, textAlign: 'center' }}>
        ← 返回首页
      </a>
    </main>
  );
}
