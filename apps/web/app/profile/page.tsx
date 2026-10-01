'use client';

import { useEffect, useRef, useState, type CSSProperties } from 'react';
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

/** 弹层（W3）：修改昵称 / 修改密码共用外壳。 */
function Modal({ title, onClose, children }: { title: string; onClose: () => void; children: React.ReactNode }) {
  return (
    <div className="yx-modal-mask" onClick={(e) => e.target === e.currentTarget && onClose()}>
      <div className="yx-modal" role="dialog" aria-label={title}>
        <div className="yx-modal-title">
          {title}
          <button className="close" onClick={onClose} aria-label="关闭">
            ✕
          </button>
        </div>
        {children}
      </div>
    </div>
  );
}

/**
 * 个人中心（W3 重构：与 App 同构的分组设置页）：
 * 资料卡 + 账号与安全（改昵称/改密码走弹层）+ 数据与服务 + 危险区。
 */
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
  // modal: null | 'nick' | 'password'
  const [modal, setModal] = useState<'nick' | 'password' | null>(null);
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
      setNickMsg(e instanceof Error ? e.message : '上传失败，请重试');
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
      setModal(null);
      setNickMsg('昵称已更新');
    } catch (e) {
      setNickMsg(e instanceof Error ? e.message : '保存失败，请重试');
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
      setModal(null);
    } catch (e) {
      setPwMsg(e instanceof Error ? e.message : '修改失败，请重试');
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
      setNickMsg('导出失败，请重试');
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
            <p className="desc">账号资料与安全设置。</p>
          </div>
        </div>

        {/* 资料 */}
        <section className="yx-card yx-card-pad yx-rise" style={d(40)} aria-label="基本资料">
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
              <div style={{ display: 'flex', alignItems: 'center', gap: 10, flexWrap: 'wrap' }}>
                <strong style={{ fontSize: 18 }}>{me.nickname}</strong>
                <span className="yx-badge is-info">{ROLE_LABEL[me.role] ?? me.role}</span>
              </div>
              <div className="yx-meta-row">
                <span className="k">邮箱</span>
                <span className="v">{me.email}</span>
              </div>
              <button className="yx-btn yx-btn-ghost yx-btn-sm" onClick={() => { setNickname(me.nickname); setModal('nick'); }}>
                编辑资料
              </button>
            </div>
          </div>
          {nickMsg && (
            <div className={`yx-alert ${nickMsg.includes('失败') || nickMsg.includes('不能') || nickMsg.includes('请') ? 'is-error' : 'is-success'}`} role="status" style={{ marginTop: 12 }}>
              {nickMsg}
            </div>
          )}
        </section>

        {/* 账号与安全 */}
        <section className="yx-section" aria-label="账号与安全">
          <div className="yx-section-title">
            <h2>账号与安全</h2>
            <span className="sub">修改资料与密码</span>
          </div>
          <div className="yx-card yx-card-pad">
            <div className="yx-row">
              <span>修改昵称</span>
              <span className="actions">
                <button className="yx-btn yx-btn-subtle yx-btn-sm" onClick={() => { setNickname(me.nickname); setModal('nick'); }}>
                  修改
                </button>
              </span>
            </div>
            <div className="yx-row">
              <span>修改密码</span>
              <span className="actions">
                <span style={{ fontSize: 12, color: 'var(--yx-color-text-muted)', marginRight: 8 }}>定期更换密码更安全</span>
                <button className="yx-btn yx-btn-subtle yx-btn-sm" onClick={() => setModal('password')}>
                  修改
                </button>
              </span>
            </div>
          </div>
        </section>

        {/* 数据与服务 */}
        <section className="yx-section" aria-label="数据与服务">
          <div className="yx-section-title">
            <h2>数据与服务</h2>
          </div>
          <div className="yx-card yx-card-pad">
            <div className="yx-row">
              <span>导出我的数据</span>
              <span className="actions">
                <button className="yx-btn yx-btn-ghost yx-btn-sm" onClick={exportData}>
                  导出 JSON
                </button>
              </span>
            </div>
            <div className="yx-row">
              <span>法律信息</span>
              <span className="actions">
                <Link className="yx-btn yx-btn-ghost yx-btn-sm" href="/legal">
                  查看
                </Link>
              </span>
            </div>
          </div>
        </section>

        {/* 危险区 */}
        <section className="yx-section" style={{ marginBottom: 48 }} aria-label="账号操作">
          <div className="yx-card yx-card-pad">
            <div className="yx-row">
              <span>退出登录</span>
              <span className="actions">
                <button
                  className="yx-btn yx-btn-ghost yx-btn-sm"
                  onClick={() => {
                    localStorage.removeItem('yx_access');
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

        {/* 修改昵称弹层 */}
        {modal === 'nick' && (
          <Modal title="修改昵称" onClose={() => setModal(null)}>
            <div className="yx-field">
              <label className="label" htmlFor="yx-nickname">
                新昵称
              </label>
              <input id="yx-nickname" className="yx-input" value={nickname} maxLength={32} onChange={(e) => setNickname(e.target.value)} />
            </div>
            <button
              className="yx-btn yx-btn-primary yx-btn-block yx-btn-lg"
              style={{ marginTop: 12 }}
              disabled={nickBusy || !nickname.trim() || nickname.trim() === me.nickname}
              onClick={saveNickname}
            >
              {nickBusy ? '保存中…' : '保存'}
            </button>
          </Modal>
        )}

        {/* 修改密码弹层 */}
        {modal === 'password' && (
          <Modal title="修改密码" onClose={() => setModal(null)}>
            <div style={{ display: 'grid', gap: 12 }}>
              <div className="yx-field">
                <label className="label" htmlFor="yx-oldpw">
                  当前密码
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
                  再次输入新密码
                </label>
                <input id="yx-newpw2" className="yx-input" type="password" value={newPw2} onChange={(e) => setNewPw2(e.target.value)} />
              </div>
              {pwMsg && (
                <div className={`yx-alert ${pwMsg.includes('不一致') || pwMsg.includes('错误') || pwMsg.includes('失败') ? 'is-error' : 'is-success'}`} role="status">
                  {pwMsg}
                </div>
              )}
              <button
                className="yx-btn yx-btn-primary yx-btn-block yx-btn-lg"
                disabled={pwBusy || !oldPw || newPw.length < 8 || !newPw2}
                onClick={changePassword}
              >
                {pwBusy ? '提交中…' : '确认修改'}
              </button>
              <p style={{ fontSize: 12, color: 'var(--yx-color-text-muted)', textAlign: 'center', margin: 0 }}>
                修改成功后，其他设备需要重新登录
              </p>
            </div>
          </Modal>
        )}
      </div>
    </main>
    </RequireAuth>
  );
}
