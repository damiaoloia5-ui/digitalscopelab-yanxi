'use client';

import { useEffect, useState } from 'react';
import { usePathname, useRouter } from 'next/navigation';
import Link from 'next/link';
import { IconLogout } from './icons';

const LINKS = [
  { href: '/', label: '首页' },
  { href: '/special', label: '专项训练' },
  { href: '/random', label: '随机训练' },
  { href: '/wrongbook', label: '错题本' },
  { href: '/stats', label: '学习数据' },
];

interface Me {
  nickname?: string;
  email: string;
  role?: string;
  avatarUrl?: string | null;
}

/**
 * 顶部导航（RP+ 视觉升级）：品牌 + 主导航 + 登录态。
 * 登录后显示当前用户（/auth/me，头像优先、首字回落）；监听 yx-me-changed 事件
 * （个人中心改昵称/头像后即时刷新）。
 */
export function AppNav() {
  const pathname = usePathname();
  const router = useRouter();
  const [authed, setAuthed] = useState(false);
  const [me, setMe] = useState<Me | null>(null);

  useEffect(() => {
    const refresh = () => {
      const token = localStorage.getItem('yx_access');
      setAuthed(Boolean(token));
      if (!token) {
        setMe(null);
        return;
      }
      fetch('/api/v1/auth/me', { headers: { Authorization: `Bearer ${token}` } })
        .then((r) => r.json())
        .then((b) => (b.code === 0 ? setMe(b.data) : setMe(null)))
        .catch(() => setMe(null));
    };
    refresh();
    window.addEventListener('yx-me-changed', refresh);
    return () => window.removeEventListener('yx-me-changed', refresh);
  }, [pathname]);

  function logout() {
    localStorage.removeItem('yx_access');
    setAuthed(false);
    setMe(null);
    router.push('/');
  }

  return (
    <header className="yx-nav">
      <div className="yx-container yx-nav-inner">
        <Link href="/" className="yx-logo">
          研析
          <span className="seal" aria-hidden />
        </Link>
        <nav className="yx-nav-links" aria-label="主导航">
          {LINKS.map((l) => {
            const active = l.href === '/' ? pathname === '/' : pathname.startsWith(l.href);
            return (
              <Link key={l.href} href={l.href} className={`yx-nav-link${active ? ' active' : ''}`}>
                {l.label}
              </Link>
            );
          })}
        </nav>
        <div className="yx-nav-user">
          {authed ? (
            <>
              {me && (
                <Link href="/profile" className="yx-user" title={me.email}>
                  <span className="yx-user-avatar" aria-hidden>
                    {me.avatarUrl ? (
                      <img src={me.avatarUrl} alt="" />
                    ) : (
                      (me.nickname || me.email).slice(0, 1).toUpperCase()
                    )}
                  </span>
                  <span className="yx-user-name">{me.nickname || me.email.split('@')[0]}</span>
                  {me.role && me.role !== 'USER' && <span className="yx-badge is-info">{me.role}</span>}
                </Link>
              )}
              <button className="yx-btn yx-btn-ghost yx-btn-sm" onClick={logout}>
                <IconLogout size={15} />
                退出
              </button>
            </>
          ) : (
            <Link href="/login" className="yx-btn yx-btn-primary yx-btn-sm">
              登录 / 注册
            </Link>
          )}
        </div>
      </div>
    </header>
  );
}
