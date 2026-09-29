'use client';

import { useEffect, useRef, useState, type CSSProperties } from 'react';
import Link from 'next/link';
import { http } from '../../lib/api';
import { IconArrowRight } from '../../components/icons';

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

/** 个人中心（/profile）：头像/昵称/密码自助管理 + 账号工具（导出/注销/退出）。 */
export default function ProfilePage() {
  const [me, setMe] = useState<Me | null>(null);
  const [nickname, setNickname] = useState('');
  const [avatarBusy, setAvatarBusy] = useState(false);
  const [nickBusy, setNickBusy] = useState(false);
  const [nickMsg, setNickMsg] = useState('');
  const [oldPw, setOldPw] = useState('');
  const [newPw, setNewPw] = useState('');
  const [newPw2, setNewPw2] = useState('');
  const [pwBusy, setPwBusy] = useState(false);
  const [pwMsg, setPwMsg] = useState('');
  const [deleting, setDeleting] = useState(false);
  const fileRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    http
      .get<Me>('/api/v1/auth/me')
      .then((m) => {
        setMe(m);
        setNickname(m.nickname);
      })
      .catch(() => setMe(null));
  }, []);

  function meChanged(next: Me | null) {
    if (next) setMe(next);
    window.dispatchEvent(new Event('yx-me-changed'));
  }

  async function uploadAvatar(file: File) {
    if (!file.type.startsWith('image/')) {
      setNickMsg('请选择图片文件');
      return;
    }
    if (file.size > 2 * 1024 * 1024) {
      setNickMsg('头像不能超过 2MB');
      return;
    }
    setAvatarBusy(true);
    setNickMsg('');
    try {
      const r = await http.upload<{ avatarUrl: string }>('/api/v1/me/avatar', file);
      meChanged({ ...(me as Me), avatarUrl: r.avatarUrl });
      setNickMsg('头像已更新');
    } catch (e) {
      setNickMsg(e instanceof Error ? e.message : '上传失败');
    } finally {
      setAvatarBusy(false);
    }
  }

  async function saveNickname() {
    if (!me) return;
    setNickBusy(true);
    setNickMsg('');
    try {
      const next = await http.patch<Me>('/api/v1/me', { nickname: nickname.trim() });
      meChanged(next);
      setNickMsg('昵称已保存');
    } catch (e) {
      setNickMsg(e instanceof Error ? e.message : '保存失败');
    } finally {
      setNickBusy(false);
    }
  }

  async function changePassword() {
    if (newPw !== newPw2) {
      setPwMsg('两次输入的新密码不一致');
      return;
    }
    setPwBusy(true);
    setPwMsg('');
    try {
      const r = await http.put<{ note: string }>('/api/v1/me/password', {
        oldPassword: oldPw,
        newPassword: newPw,
      });
      setPwMsg('密码已修改' + (r?.note ? `（${r.note}）` : ''));
      setOldPw('');
      setNewPw('');
      setNewPw2('');
    } catch (e) {
      setPwMsg(e instanceof Error ? e.message : '修改失败');
    } finally {
      setPwBusy(false);
    }
  }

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
    } catch {
      setNickMsg('导出失败');
    }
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
      window.dispatchEvent(new Event('yx-me-changed'));
      location.href = '/';
    } finally {
      setDeleting(false);
    }
  }

  if (!me) {
    return (
      <main className="yx-page">
        <div className="yx-loading" style={{ padding: 96 }}>
          <span className="yx-spin" /> 正在加载
        </div>
      </main>
    );
  }

  return (
    <main className="yx-page">
      <div className="yx-container yx-narrow">
        <div className="yx-pagehead">
          <div>
            <h1>个人中心</h1>
            <p className="desc">头像、昵称与密码的自助管理。</p>
          </div>
        </div>

        {/* 基本信息 + 头像 */}
        <section className="yx-card yx-card-pad yx-rise" style={d(40)} aria-label="基本信息">
          <div className="yx-profile-head">
            <div className="yx-avatar-lg" onClick={() => fileRef.current?.click()} role="button" tabIndex={0} title="点击更换头像">
              {me.avatarUrl ? (
                <img src={me.avatarUrl} alt="头像" />
              ) : (
                <span>{(me.nickname || me.email).slice(0, 1).toUpperCase()}</span>
              )}
              <span className="yx-avatar-mask">{avatarBusy ? '上传中…' : '更换'}</span>
            </div>
            <input
              ref={fileRef}
              type="file"
              accept="image/png,image/jpeg,image/webp,image/gif"
              style={{ display: 'none' }}
              onChange={(e) => {
                const f = e.target.files?.[0];
                if (f) void uploadAvatar(f);
                e.target.value = '';
              }}
            />
            <div className="yx-profile-meta">
              <div className="yx-field">
                <label className="label" htmlFor="yx-nickname">
                  昵称
                </label>
                <div style={{ display: 'flex', gap: 10 }}>
                  <input
                    id="yx-nickname"
                    className="yx-input"
                    value={nickname}
                    maxLength={32}
                    onChange={(e) => setNickname(e.target.value)}
                  />
                  <button
                    className="yx-btn yx-btn-primary"
                    disabled={nickBusy || !nickname.trim() || nickname.trim() === me.nickname}
                    onClick={saveNickname}
                  >
                    {nickBusy ? '保存中…' : '保存'}
                  </button>
                </div>
              </div>
              <div className="yx-meta-row">
                <span className="k">邮箱</span>
                <span className="v">{me.email}</span>
              </div>
              <div className="yx-meta-row">
                <span className="k">角色</span>
                <span className="v">
                  <span className="yx-badge is-info">{ROLE_LABEL[me.role] ?? me.role}</span>
                </span>
              </div>
            </div>
          </div>
          {nickMsg && (
            <div className={`yx-alert ${nickMsg.includes('失败') || nickMsg.includes('不能') || nickMsg.includes('请') ? 'is-error' : 'is-success'}`} role="status" style={{ marginTop: 12 }}>
              {nickMsg}
            </div>
          )}
        </section>

        {/* 修改密码 */}
        <section className="yx-card yx-card-pad yx-rise" style={d(110)} aria-label="修改密码">
          <div className="yx-card-title">修改密码</div>
          <div style={{ display: 'grid', gap: 14, maxWidth: 420 }}>
            <div className="yx-field">
              <label className="label" htmlFor="yx-oldpw">
                原密码
              </label>
              <input id="yx-oldpw" className="yx-input" type="password" value={oldPw} onChange={(e) => setOldPw(e.target.value)} />
            </div>
            <div className="yx-field">
              <label className="label" htmlFor="yx-newpw">
                新密码（8-72 位）
              </label>
              <input id="yx-newpw" className="yx-input" type="password" value={newPw} onChange={(e) => setNewPw(e.target.value)} />
            </div>
            <div className="yx-field">
              <label className="label" htmlFor="yx-newpw2">
                确认新密码
              </label>
              <input id="yx-newpw2" className="yx-input" type="password" value={newPw2} onChange={(e) => setNewPw2(e.target.value)} />
            </div>
            {pwMsg && (
              <div className={`yx-alert ${pwMsg.includes('不一致') || pwMsg.includes('错误') || pwMsg.includes('失败') || pwMsg.includes('不能') ? 'is-error' : 'is-success'}`} role="status">
                {pwMsg}
              </div>
            )}
            <div>
              <button className="yx-btn yx-btn-primary" disabled={pwBusy || !oldPw || newPw.length < 8 || !newPw2} onClick={changePassword}>
                {pwBusy ? '提交中…' : '修改密码'}
              </button>
              <span style={{ marginLeft: 12, fontSize: 12, color: 'var(--yx-color-text-muted)' }}>
                修改成功后其他设备需重新登录
              </span>
            </div>
          </div>
        </section>

        {/* 账号与数据 */}
        <section className="yx-card yx-card-pad yx-rise" style={{ ...d(180), marginBottom: 48 }} aria-label="账号与数据">
          <div className="yx-card-title">账号与数据</div>
          <div className="yx-rows">
            <div className="yx-row">
              <span>导出我的全部数据</span>
              <span className="actions">
                <button className="yx-btn yx-btn-ghost yx-btn-sm" onClick={exportData}>
                  导出 JSON
                </button>
              </span>
            </div>
            <div className="yx-row">
              <span>退出登录</span>
              <span className="actions">
                <button
                  className="yx-btn yx-btn-ghost yx-btn-sm"
                  onClick={() => {
                    localStorage.removeItem('yx_access');
                    window.dispatchEvent(new Event('yx-me-changed'));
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
            <IconArrowRight size={12} />
          </p>
        </section>
      </div>
    </main>
  );
}
