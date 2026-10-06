'use client';

import { useEffect, useState } from 'react';
import { usePathname, useRouter } from 'next/navigation';
import Link from 'next/link';
import { IconLogout, IconSettings } from './icons';
import { SettingsModal } from './settings-modal';
import { AppDownloadNavButton } from './app-entry';
import { initTheme } from '../lib/theme';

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
 * 顶部导航：品牌 + 主导航 + 登录态。
 * 登录后显示头像+昵称——点击弹设置面板（资料/安全/外观）；
 * 齿轮快捷入口同弹设置；退出收在设置弹层底部（导航不再平铺退出按钮）。
 */
export function AppNav() {
  const pathname = usePathname();
  const router = useRouter();
  const [authed, setAuthed] = useState(false);
  const [me, setMe] = useState<Me | null>(null);
  const [settingsOpen, setSettingsOpen] = useState(false);

  useEffect(() => {
    initTheme();
  }, []);

  /**
   * W1-C10：主导航容器可横滑但滚动条被隐藏（scrollbar-width:none）——
   * 无渐隐暗示用户不知道能滑。按溢出状态挂右缘渐隐（滚到尽头消失），
   * 并把激活项滚入视口（页面直达 /stats 等深层时可见当前位）。
   */
  useEffect(() => {
    const nav = document.querySelector('.yx-nav-links');
    if (nav === null) return;
    const sync = () => {
      const scrollable = nav.scrollWidth > nav.clientWidth + 1;
      nav.classList.toggle('is-scrollable', scrollable);
      nav.classList.toggle(
        'is-at-end',
        scrollable && nav.scrollLeft + nav.clientWidth >= nav.scrollWidth - 2,
      );
    };
    sync();
    nav.addEventListener('scroll', sync, { passive: true });
    // Final Plan Phase 4f：字体加载后 nav 宽度变化不重判——补 ResizeObserver
    const observer = new ResizeObserver(sync);
    observer.observe(nav);
    return () => {
      nav.removeEventListener('scroll', sync);
      observer.disconnect();
    };
  }, [pathname]);

  useEffect(() => {
    document
      .querySelector('.yx-nav-links .yx-nav-link.active')
      ?.scrollIntoView({ inline: 'nearest', block: 'nearest' });
  }, [pathname]);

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
    setSettingsOpen(false);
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
          <AppDownloadNavButton />
          {authed ? (
            <>
              {me && (
                <button className="yx-user" title="点击设置" onClick={() => setSettingsOpen(true)}>
                  <span className="yx-user-avatar" aria-hidden>
                    {me.avatarUrl ? (
                      <img src={me.avatarUrl} alt="" />
                    ) : (
                      (me.nickname || me.email).slice(0, 1).toUpperCase()
                    )}
                  </span>
                  <span className="yx-user-name">{me.nickname || me.email.split('@')[0]}</span>
                  {me.role && me.role !== 'USER' && <span className="yx-badge is-info">{me.role}</span>}
                </button>
              )}
              <button className="yx-btn yx-btn-ghost yx-btn-sm yx-icon-btn" title="设置" aria-label="设置" onClick={() => setSettingsOpen(true)}>
                <IconSettings size={16} />
              </button>
            </>
          ) : (
            <Link href="/login" className="yx-btn yx-btn-primary yx-btn-sm">
              登录 / 注册
            </Link>
          )}
        </div>
      </div>

      {authed && (
        <SettingsModal open={settingsOpen} onClose={() => setSettingsOpen(false)} />
      )}
    </header>
  );
}
