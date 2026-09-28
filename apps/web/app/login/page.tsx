'use client';

import { useState } from 'react';
import Link from 'next/link';
import { http } from '../../lib/api';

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
      setBusy(false);
    }
  }

  return (
    <main className="yx-page">
      <div className="yx-authwrap">
        <div className="yx-card yx-auth">
          <div className="brand">
            <span className="wordmark">
              研析
              <span className="seal" aria-hidden />
            </span>
            <span className="sub">考研真题智能训练平台</span>
          </div>

          <div className="yx-seg" style={{ justifySelf: 'center' }} role="tablist" aria-label="登录或注册">
            <button
              className={`yx-seg-btn${!isRegister ? ' on' : ''}`}
              role="tab"
              aria-selected={!isRegister}
              onClick={() => {
                setIsRegister(false);
                setError('');
              }}
            >
              登录
            </button>
            <button
              className={`yx-seg-btn${isRegister ? ' on' : ''}`}
              role="tab"
              aria-selected={isRegister}
              onClick={() => {
                setIsRegister(true);
                setError('');
              }}
            >
              注册
            </button>
          </div>

          <div className="yx-field">
            <label className="label" htmlFor="yx-email">
              邮箱
            </label>
            <input
              id="yx-email"
              className="yx-input"
              placeholder="you@example.com"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              type="email"
              autoComplete="username"
            />
          </div>

          <div className="yx-field">
            <label className="label" htmlFor="yx-pass">
              密码
            </label>
            <input
              id="yx-pass"
              className="yx-input"
              placeholder={isRegister ? '至少 8 位，含字母与数字' : '输入密码'}
              type="password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
            />
          </div>

          {isRegister && (
            <div className="yx-field">
              <label className="label" htmlFor="yx-nick">
                昵称（可选）
              </label>
              <input
                id="yx-nick"
                className="yx-input"
                placeholder="怎么称呼你"
                value={nickname}
                onChange={(e) => setNickname(e.target.value)}
              />
            </div>
          )}

          {error && (
            <div className="yx-alert is-error" role="alert">
              {error}
            </div>
          )}

          <button className="yx-btn yx-btn-primary yx-btn-block" onClick={submit} disabled={busy || !email || !password}>
            {busy ? '处理中…' : isRegister ? '注册并登录' : '登录'}
          </button>

          <p className="switchline">
            {isRegister ? '已有账号？' : '没有账号？'}
            <button
              onClick={() => {
                setIsRegister(!isRegister);
                setError('');
              }}
            >
              {isRegister ? '去登录' : '注册一个'}
            </button>
          </p>

          <p className="back">
            <Link href="/">← 返回首页</Link>
          </p>
        </div>
      </div>
    </main>
  );
}
