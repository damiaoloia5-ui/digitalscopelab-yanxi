'use client';

import { useState, type CSSProperties } from 'react';
import Link from 'next/link';
import { http } from '../../lib/api';

const d = (ms: number) => ({ '--d': `${ms}ms` }) as CSSProperties;

/** 登录/注册页（训练域入口；令牌存 localStorage——训练页均为 CSR）。v2：品牌分栏布局。 */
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
        <div className="yx-auth-split">
          {/* 品牌区（窄屏自动隐藏） */}
          <section className="yx-auth-brand yx-fade" style={d(80)} aria-hidden>
            <span className="mark">
              研析
              <span className="seal" />
            </span>
            <p className="slogan">
              以历年考研真题为核心的智能训练平台。
              原卷级题库、逐题批改、SM-2 间隔复习——把做过的每一道真题，变成看得见的进步。
            </p>
            <div className="points">
              <span className="pt">专项突破：考试 → 学科 → 章节 → 知识点 → 考法逐层进入</span>
              <span className="pt">随机组卷：多维筛选 + 反记忆洗牌，防背题防手熟</span>
              <span className="pt">错题闭环：自动建档 + 错因标注 + 间隔复习</span>
              <span className="pt">掌握度画像：五因子模型定位薄弱知识点</span>
            </div>
          </section>

          {/* 表单卡 */}
          <div className="yx-card yx-auth yx-rise" style={d(160)}>
            <div className="brand">
              <span className="wordmark">
                研析
                <span className="seal" aria-hidden />
              </span>
              <span className="sub">{isRegister ? '注册账号' : '欢迎回来'}</span>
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
      </div>
    </main>
  );
}
