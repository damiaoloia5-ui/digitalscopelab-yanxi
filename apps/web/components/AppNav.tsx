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

/** 顶部导航（RP+ 视觉升级）：品牌 + 主导航 + 登录态。令牌存 localStorage——nav 客户端感知。 */
export function AppNav() {
  const pathname = usePathname();
  const router = useRouter();
  const [authed, setAuthed] = useState(false);

  useEffect(() => {
    const sync = () => setAuthed(Boolean(localStorage.getItem('yx_access')));
    sync();
    window.addEventListener('storage', sync);
    return () => window.removeEventListener('storage', sync);
  }, []);

  // 登录/退出后路由内跳转（location.href 整页刷新）也需要重查：路由变化时同步
  useEffect(() => {
    setAuthed(Boolean(localStorage.getItem('yx_access')));
  }, [pathname]);

  function logout() {
    localStorage.removeItem('yx_access');
    setAuthed(false);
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
            <button className="yx-btn yx-btn-ghost yx-btn-sm" onClick={logout}>
              <IconLogout size={15} />
              退出
            </button>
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
