'use client';

import { useState, type CSSProperties } from 'react';
import Link from 'next/link';
import { http } from '../../lib/api';

const d = (ms: number) => ({ '--d': `${ms}ms` }) as CSSProperties;

/** 登录/注册页（与 App 端同构：大标题随模式切换 + 主按钮 + 底部文字切换链接）。 */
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
      const data = await http.post<{ accessToken: string; refreshToken: string }>('/api/v1/auth/login', { email, password });
      localStorage.setItem('yx_access', data.accessToken);
      localStorage.setItem('yx_refresh', data.refreshToken);
      // 回跳：401/未登录被引来的场景登录后回原页（站内路径校验，防开放跳转）
      const next = new URLSearchParams(window.location.search).get('next') ?? '';
      const safeNext = next.startsWith('/') && !next.startsWith('//') ? next : '/';
      location.href = safeNext;
    } catch (e) {
      setError(e instanceof Error ? e.message : '操作失败，请稍后再试');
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
              <span className="pt">专项突破：考试 → 学科 → 章节 → 知识点逐层进入</span>
              <span className="pt">随机组卷：多维筛选 + 反记忆洗牌，防背题防手熟</span>
              <span className="pt">错题闭环：自动建档 + 错因标注 + 间隔复习</span>
              <span className="pt">掌握度画像：定位薄弱知识点，练得明白</span>
            </div>
          </section>

          {/* 表单卡（App 同款版式：大标题 + 表单 + 主按钮 + 切换链接） */}
          <div className="yx-card yx-auth yx-rise" style={d(160)}>
            <div className="brand">
              <span className="wordmark">
                研析
                <span className="seal" aria-hidden />
              </span>
              <span className="sub">{isRegister ? '创建账号' : '欢迎回来'}</span>
            </div>
            <p className="yx-auth-lead">{isRegister ? '一个账号，训练记录多端同步' : '登录后继续你的训练计划'}</p>

            <div className="yx-field">
              <label className="label" htmlFor="yx-email">
                邮箱
              </label>
              <input
                id="yx-email"
                className="yx-input"
                placeholder="请输入邮箱"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                type="email"
              />
            </div>

            <div className="yx-field">
              <label className="label" htmlFor="yx-pass">
                密码
              </label>
              <input
                id="yx-pass"
                className="yx-input"
                placeholder={isRegister ? '设置密码（至少 8 位）' : '请输入密码'}
                type="password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
              />
            </div>

            {isRegister && (
              <div className="yx-field">
                <label className="label" htmlFor="yx-nick">
                  昵称（选填）
                </label>
                <input
                  id="yx-nick"
                  className="yx-input"
                  placeholder="怎么称呼你"
                  value={nickname}
                  onChange={(e) => setNickname(e.target.value)}
                  maxLength={32}
                />
              </div>
            )}

            {error && (
              <div className="yx-alert is-error" role="alert">
                {error}
              </div>
            )}

            <button
              className="yx-btn yx-btn-primary yx-btn-block yx-btn-lg"
              onClick={submit}
              disabled={busy || !email || !password}
            >
              {busy ? (isRegister ? '创建中…' : '登录中…') : isRegister ? '注册并登录' : '登录'}
            </button>

            <p className="switchline">
              {isRegister ? '已有账号？' : '还没有账号？'}
              <button
                onClick={() => {
                  setIsRegister(!isRegister);
                  setError('');
                }}
              >
                {isRegister ? '去登录' : '立即注册'}
              </button>
            </p>

            <p className="yx-auth-agreement">
              登录即代表同意
              <Link href="/legal">《用户协议》与《隐私政策》</Link>
              <span style={{ margin: '0 4px' }}>·</span>
              <Link href="/app">手机版 App</Link>
            </p>
          </div>
        </div>
      </div>
    </main>
  );
}
