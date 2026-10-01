'use client';

import { useEffect, useRef, useState } from 'react';
import { http } from '../lib/api';
import { loadPrefs, savePrefs, type ReadingPrefs } from '../lib/prefs';
import { getTheme, setTheme, type Theme } from '../lib/theme';
import { SchemePicker } from './scheme-picker';

interface Me {
  id: string;
  nickname: string;
  email: string;
  avatarUrl: string | null;
  targetSchemeIds?: string[];
}

/**
 * 设置弹层：从导航用户区点开——资料（头像/昵称）、安全（改密）、
 * 外观（主题 light/dark + 阅读字号/行距）三区。
 * 做题页不再内嵌阅读工具条，统一在此调整。
 */
export function SettingsModal({ open, onClose }: { open: boolean; onClose: () => void }) {
  const [tab, setTab] = useState<'profile' | 'security' | 'appearance'>('profile');
  const [me, setMe] = useState<Me | null>(null);
  const [nickname, setNickname] = useState('');
  const [nickMsg, setNickMsg] = useState('');
  const [busy, setBusy] = useState(false);
  const [oldPw, setOldPw] = useState('');
  const [newPw, setNewPw] = useState('');
  const [newPw2, setNewPw2] = useState('');
  const [pwMsg, setPwMsg] = useState('');
  const [theme, setThemeState] = useState<Theme>('light');
  const [prefs, setPrefsState] = useState<ReadingPrefs | null>(null);
  // 备考科目（选科）：chip 点击即存（SchemePicker 内部 PATCH），此处只镜像状态
  const [mySchemes, setMySchemes] = useState<number[]>([]);
  const fileRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    if (!open) return;
    http.get<Me>('/api/v1/auth/me').then((m) => {
      setMe(m);
      setNickname(m.nickname);
      setMySchemes((m.targetSchemeIds ?? []).map(Number));
    }).catch(() => setMe(null));
    setThemeState(getTheme());
    setPrefsState(loadPrefs());
    setNickMsg(''); setPwMsg(''); setOldPw(''); setNewPw(''); setNewPw2('');
  }, [open]);

  if (!open) return null;

  async function uploadAvatar(file: File) {
    if (!file.type.startsWith('image/')) { setNickMsg('请选择图片文件'); return; }
    if (file.size > 2 * 1024 * 1024) { setNickMsg('头像不能超过 2MB'); return; }
    setBusy(true); setNickMsg('');
    try {
      const r = await http.upload<{ avatarUrl: string }>('/api/v1/me/avatar', file);
      setMe((prev) => (prev ? { ...prev, avatarUrl: r.avatarUrl } : prev));
      window.dispatchEvent(new Event('yx-me-changed'));
      setNickMsg('头像已更新');
    } catch (e) {
      setNickMsg(e instanceof Error ? e.message : '上传失败');
    } finally { setBusy(false); }
  }

  async function saveNickname() {
    if (!me) return;
    setBusy(true); setNickMsg('');
    try {
      const next = await http.patch<Me>('/api/v1/me', { nickname: nickname.trim() });
      setMe(next);
      window.dispatchEvent(new Event('yx-me-changed'));
      setNickMsg('昵称已保存');
    } catch (e) {
      setNickMsg(e instanceof Error ? e.message : '保存失败');
    } finally { setBusy(false); }
  }

  async function changePassword() {
    if (newPw !== newPw2) { setPwMsg('两次输入的新密码不一致'); return; }
    setBusy(true); setPwMsg('');
    try {
      await http.put('/api/v1/me/password', { oldPassword: oldPw, newPassword: newPw });
      setPwMsg('密码已修改（其他设备需重新登录）');
      setOldPw(''); setNewPw(''); setNewPw2('');
    } catch (e) {
      setPwMsg(e instanceof Error ? e.message : '修改失败');
    } finally { setBusy(false); }
  }

  function applyTheme(next: Theme) {
    setTheme(next);
    setThemeState(next);
  }

  function applyPrefs(patch: Partial<ReadingPrefs>) {
    const next = { ...(prefs ?? loadPrefs()), ...patch };
    savePrefs(next);
    setPrefsState(next);
  }

  return (
    <div className="yx-modal-mask" onClick={(e) => e.target === e.currentTarget && onClose()}>
      <div className="yx-modal yx-settings" role="dialog" aria-label="设置">
        <div className="yx-modal-title">
          设置
          <button className="close" onClick={onClose} aria-label="关闭">✕</button>
        </div>

        <div className="yx-settings-tabs" role="tablist">
          <button role="tab" aria-selected={tab === 'profile'} className={tab === 'profile' ? 'on' : ''} onClick={() => setTab('profile')}>个人资料</button>
          <button role="tab" aria-selected={tab === 'security'} className={tab === 'security' ? 'on' : ''} onClick={() => setTab('security')}>账号安全</button>
          <button role="tab" aria-selected={tab === 'appearance'} className={tab === 'appearance' ? 'on' : ''} onClick={() => setTab('appearance')}>外观</button>
        </div>

        {tab === 'profile' && (
          <div className="yx-settings-body">
            <div style={{ display: 'flex', gap: 16, alignItems: 'center', marginBottom: 16 }}>
              <div className="yx-avatar-lg" onClick={() => fileRef.current?.click()} role="button" tabIndex={0} title="点击更换头像" style={{ width: 56, height: 56 }}>
                {me?.avatarUrl ? <img src={me.avatarUrl} alt="头像" /> : <span>{(me?.nickname || '?').slice(0, 1).toUpperCase()}</span>}
                <span className="yx-avatar-mask">{busy ? '上传中…' : '更换'}</span>
              </div>
              <input ref={fileRef} type="file" accept="image/png,image/jpeg,image/webp,image/gif" style={{ display: 'none' }}
                onChange={(e) => { const f = e.target.files?.[0]; if (f) void uploadAvatar(f); e.target.value = ''; }} />
              <div style={{ flex: 1 }}>
                <label className="label" htmlFor="set-nick" style={{ fontSize: 12, color: 'var(--yx-color-text-muted)', fontWeight: 600 }}>昵称</label>
                <div style={{ display: 'flex', gap: 8, marginTop: 4 }}>
                  <input id="set-nick" className="yx-input" value={nickname} maxLength={32}
                    onChange={(e) => setNickname(e.target.value)} style={{ flex: 1 }} />
                  <button className="yx-btn yx-btn-primary yx-btn-sm" disabled={busy || !nickname.trim() || nickname.trim() === me?.nickname} onClick={saveNickname}>
                    保存
                  </button>
                </div>
                <div style={{ fontSize: 12, color: 'var(--yx-color-text-muted)', marginTop: 4 }}>{me?.email}</div>
              </div>
            </div>
            {nickMsg && <div className={`yx-alert ${nickMsg.includes('失败') || nickMsg.includes('不能') || nickMsg.includes('请') ? 'is-error' : 'is-success'}`}>{nickMsg}</div>}

            <div style={{ borderTop: '1px solid var(--yx-color-border)', marginTop: 16, paddingTop: 14 }}>
              <div style={{ fontSize: 13, fontWeight: 700, marginBottom: 10 }}>备考科目</div>
              <SchemePicker value={mySchemes} onChange={setMySchemes} compact />
            </div>
          </div>
        )}

        {tab === 'security' && (
          <div className="yx-settings-body" style={{ display: 'grid', gap: 12 }}>
            <div>
              <label className="label" htmlFor="set-oldpw" style={{ fontSize: 12, color: 'var(--yx-color-text-muted)', fontWeight: 600 }}>当前密码</label>
              <input id="set-oldpw" className="yx-input" type="password" value={oldPw} onChange={(e) => setOldPw(e.target.value)} style={{ width: '100%', marginTop: 4 }} />
            </div>
            <div>
              <label className="label" htmlFor="set-newpw" style={{ fontSize: 12, color: 'var(--yx-color-text-muted)', fontWeight: 600 }}>新密码（8-72 位）</label>
              <input id="set-newpw" className="yx-input" type="password" value={newPw} onChange={(e) => setNewPw(e.target.value)} style={{ width: '100%', marginTop: 4 }} />
            </div>
            <div>
              <label className="label" htmlFor="set-newpw2" style={{ fontSize: 12, color: 'var(--yx-color-text-muted)', fontWeight: 600 }}>再次输入新密码</label>
              <input id="set-newpw2" className="yx-input" type="password" value={newPw2} onChange={(e) => setNewPw2(e.target.value)} style={{ width: '100%', marginTop: 4 }} />
            </div>
            {pwMsg && <div className={`yx-alert ${pwMsg.includes('不一致') || pwMsg.includes('错误') || pwMsg.includes('失败') ? 'is-error' : 'is-success'}`}>{pwMsg}</div>}
            <button className="yx-btn yx-btn-primary" style={{ width: '100%' }} disabled={busy || !oldPw || newPw.length < 8 || !newPw2} onClick={changePassword}>
              {busy ? '提交中…' : '确认修改'}
            </button>
          </div>
        )}

        {tab === 'appearance' && (
          <div className="yx-settings-body" style={{ display: 'grid', gap: 18 }}>
            <div>
              <div style={{ fontSize: 13, fontWeight: 700, marginBottom: 8 }}>颜色主题</div>
              <div className="yx-theme-toggle" role="radiogroup" aria-label="颜色主题">
                <button role="radio" aria-checked={theme === 'light'} className={theme === 'light' ? 'on' : ''} onClick={() => applyTheme('light')}>
                  <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2"><circle cx="12" cy="12" r="5"/><path d="M12 1v2m0 18v2M4.22 4.22l1.42 1.42m12.72 12.72 1.42 1.42M1 12h2m18 0h2M4.22 19.78l1.42-1.42M18.36 5.64l1.42-1.42"/></svg>
                  浅色
                </button>
                <button role="radio" aria-checked={theme === 'dark'} className={theme === 'dark' ? 'on' : ''} onClick={() => applyTheme('dark')}>
                  <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2"><path d="M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z"/></svg>
                  深色
                </button>
              </div>
            </div>
            <div>
              <div style={{ fontSize: 13, fontWeight: 700, marginBottom: 8 }}>阅读字号</div>
              <div style={{ display: 'flex', alignItems: 'center', gap: 12 }}>
                <input type="range" min={14} max={22} step={1} value={prefs?.fontSize ?? 16}
                  onChange={(e) => applyPrefs({ fontSize: Number(e.target.value) })} style={{ flex: 1 }} aria-label="阅读字号" />
                <span style={{ fontSize: 13, fontVariantNumeric: 'tabular-nums', minWidth: 32, textAlign: 'right' }}>{prefs?.fontSize ?? 16}px</span>
              </div>
            </div>
            <div>
              <div style={{ fontSize: 13, fontWeight: 700, marginBottom: 8 }}>阅读行距</div>
              <div style={{ display: 'flex', alignItems: 'center', gap: 12 }}>
                <input type="range" min={1.4} max={2.4} step={0.1} value={prefs?.lineHeight ?? 1.7}
                  onChange={(e) => applyPrefs({ lineHeight: Number(e.target.value) })} style={{ flex: 1 }} aria-label="阅读行距" />
                <span style={{ fontSize: 13, fontVariantNumeric: 'tabular-nums', minWidth: 32, textAlign: 'right' }}>{(prefs?.lineHeight ?? 1.7).toFixed(1)}</span>
              </div>
            </div>
            <div style={{ fontSize: 12, color: 'var(--yx-color-text-muted)' }}>设置即时生效并全局同步（做题页/结果页/错题本共用）。</div>
          </div>
        )}
      </div>
    </div>
  );
}
