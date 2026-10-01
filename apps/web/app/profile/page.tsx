'use client';

import { useEffect, useState, type CSSProperties } from 'react';
import Link from 'next/link';
import { RequireAuth } from '../../components/require-auth';
import { http } from '../../lib/api';
import { CardSkeleton } from '../../components/skeleton';

const d = (ms: number) => ({ '--d': `${ms}ms` }) as CSSProperties;

interface Me {
  id: string;
  uuid: string;
  email: string;
  nickname: string;
  role: string;
  status: string;
  avatarUrl: string | null;
}

const ROLE_LABEL: Record<string, string> = {
  USER: '普通用户',
  REVIEWER: '审核员',
  ADMIN: '管理员',
  SUPER_ADMIN: '超级管理员',
};

/**
 * U7 个人中心（简化版）：只读展示 + 导出/注销/退出。
 * 编辑操作（改头像/昵称/密码/主题）统一收在导航设置弹层——此页不再重复表单。
 */
export default function ProfilePage() {
  const [me, setMe] = useState<Me | null>(null);
  const [deleting, setDeleting] = useState(false);

  useEffect(() => {
    http.get<Me>('/api/v1/auth/me').then(setMe).catch(() => setMe(null));
  }, []);

  async function exportData() {
    try {
      const token = localStorage.getItem('yx_access');
      const res = await fetch('/api/v1/account/export', {
        headers: token ? { Authorization: `Bearer ${token}` } : undefined,
      });
      const blob = await res.blob();
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = 'yanxi-account-export.json';
      a.click();
      URL.revokeObjectURL(url);
    } catch { /* 静默 */ }
  }

  async function deactivate() {
    if (!confirm('确认注销账号？该操作不可恢复：账号将被停用并脱敏（训练数据保留用于统计）。')) return;
    setDeleting(true);
    try {
      const token = localStorage.getItem('yx_access');
      await fetch('/api/v1/account/deactivate', {
        method: 'POST',
        headers: token ? { Authorization: `Bearer ${token}`, 'X-Confirm': 'DELETE-ACCOUNT' } : { 'X-Confirm': 'DELETE-ACCOUNT' },
      });
      localStorage.removeItem('yx_access');
      localStorage.removeItem('yx_refresh');
      location.href = '/';
    } finally {
      setDeleting(false);
    }
  }

  if (!me) {
    return (
      <RequireAuth>
        <main className="yx-page">
          <div className="yx-container yx-narrow" style={{ paddingTop: 32 }}>
            <CardSkeleton lines={4} />
          </div>
        </main>
      </RequireAuth>
    );
  }

  return (
    <RequireAuth>
    <main className="yx-page">
      <div className="yx-container yx-narrow">
        <div className="yx-pagehead">
          <div>
            <h1>个人中心</h1>
            <p className="desc">账号信息展示——编辑请点导航栏头像打开设置。</p>
          </div>
        </div>

        {/* 账号信息（只读） */}
        <section className="yx-card yx-card-pad yx-rise" style={d(40)} aria-label="账号信息">
          <div className="yx-profile-head">
            <div className="yx-avatar-lg" aria-hidden>
              {me.avatarUrl ? (
                <img src={me.avatarUrl} alt="头像" />
              ) : (
                <span>{(me.nickname || me.email).slice(0, 1).toUpperCase()}</span>
              )}
            </div>
            <div className="yx-profile-meta">
              <div style={{ display: 'flex', alignItems: 'center', gap: 10, flexWrap: 'wrap' }}>
                <strong style={{ fontSize: 18 }}>{me.nickname}</strong>
                <span className="yx-badge is-info">{ROLE_LABEL[me.role] ?? me.role}</span>
                <span className={`yx-badge ${me.status === 'ACTIVE' ? 'is-success' : 'is-warning'}`}>
                  {me.status === 'ACTIVE' ? '正常' : me.status}
                </span>
              </div>
              <div className="yx-meta-row">
                <span className="k">邮箱</span>
                <span className="v">{me.email}</span>
              </div>
              <div className="yx-meta-row">
                <span className="k">编辑</span>
                <span className="v" style={{ fontSize: 12, color: 'var(--yx-color-text-muted)' }}>
                  点导航栏头像或齿轮 → 设置（改头像/昵称/密码/主题）
                </span>
              </div>
            </div>
          </div>
        </section>

        {/* 数据与服务 */}
        <section className="yx-section" aria-label="数据与服务">
          <div className="yx-card yx-card-pad">
            <div className="yx-row">
              <span>导出我的数据</span>
              <span className="actions">
                <button className="yx-btn yx-btn-ghost yx-btn-sm" onClick={exportData}>导出 JSON</button>
              </span>
            </div>
            <div className="yx-row">
              <span>法律信息</span>
              <span className="actions">
                <Link className="yx-btn yx-btn-ghost yx-btn-sm" href="/legal">查看</Link>
              </span>
            </div>
          </div>
        </section>

        {/* 危险区 */}
        <section className="yx-section" style={{ marginBottom: 48 }}>
          <div className="yx-card yx-card-pad">
            <div className="yx-row">
              <span>退出登录</span>
              <span className="actions">
                <button
                  className="yx-btn yx-btn-ghost yx-btn-sm"
                  onClick={() => {
                    localStorage.removeItem('yx_access');
                    localStorage.removeItem('yx_refresh');
                    location.href = '/';
                  }}
                >
                  退出
                </button>
              </span>
            </div>
            <div className="yx-row">
              <span style={{ color: 'var(--yx-color-danger)' }}>注销账号（不可恢复）</span>
              <span className="actions">
                <button className="yx-btn yx-btn-danger yx-btn-sm" disabled={deleting} onClick={deactivate}>
                  {deleting ? '处理中…' : '注销'}
                </button>
              </span>
            </div>
          </div>
          <p style={{ marginTop: 12, fontSize: 12, color: 'var(--yx-color-text-muted)' }}>
            注册即代表同意
            <Link href="/legal">《用户协议》与《隐私政策》</Link>
          </p>
        </section>
      </div>
    </main>
    </RequireAuth>
  );
}
