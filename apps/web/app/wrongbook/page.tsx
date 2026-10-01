'use client';

import React, { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { RequireAuth } from '../../components/require-auth';
import { http } from '../../lib/api';
import { IconArrowRight, IconClock } from '../../components/icons';

/** P6 错题本（20 章：错误档案 + 今日待复习 + 错误类型标注 + 一键重练）。 */

interface WrongEntry {
  question_id: number;
  wrong_count: number;
  consecutive_wrong: number;
  error_types: string[] | string | null;
  status: 'UNMASTERED' | 'MASTERED';
  next_review_at: string | null;
  last_wrong_at: string;
  scheme_name?: string;
}

interface DueEntry {
  question_id: number;
  wrong_count: number;
  sm_interval: number;
  next_review_at: string;
}

const ERROR_TYPES = ['概念错误', '计算错误', '审题错误', '记忆错误', '方法错误', '步骤遗漏', '粗心', '时间不足'];

/** error_types 归一化：接口可能返回数组或 JSON 字符串（MySQL JSON 列直出），一律转数组。 */
function normTypes(v: string[] | string | null | undefined): string[] {
  if (Array.isArray(v)) return v.filter(Boolean);
  if (typeof v === 'string' && v.trim()) {
    try {
      const parsed = JSON.parse(v);
      if (Array.isArray(parsed)) return parsed.filter(Boolean);
    } catch {
      // 非 JSON 文本
    }
    return v.split(/[、,，]/).map((s) => s.trim()).filter(Boolean);
  }
  return [];
}

export default function WrongBookPage() {
  const [entries, setEntries] = useState<WrongEntry[]>([]);
  const [due, setDue] = useState<DueEntry[]>([]);
  const [status, setStatus] = useState('');
  const [errorType, setErrorType] = useState('');
  const [sort, setSort] = useState('RECENT');
  const [msg, setMsg] = useState('');
  const [annotating, setAnnotating] = useState<number | null>(null);
  const [pickedTypes, setPickedTypes] = useState<string[]>([]);

  const load = useCallback(() => {
    const params = new URLSearchParams({ sort, page: '1', size: '50' });
    if (status) params.set('status', status);
    if (errorType) params.set('errorType', errorType);
    http.get<WrongEntry[]>(`/api/v1/wrongbook?${params}`).then(setEntries).catch((e) => setMsg(e.message));
    http.get<DueEntry[]>('/api/v1/wrongbook/today-review').then(setDue).catch(() => setDue([]));
  }, [status, errorType, sort]);

  useEffect(load, [load]);

  async function startReview(questionIds?: number[]) {
    try {
      const body = questionIds ? { questionIds } : {};
      const created = await http.post<{ sessionId: number }>('/api/v1/wrongbook/review-session', body);
      await http.post(`/api/v1/sessions/${created.sessionId}/start`);
      location.href = `/practice/${created.sessionId}`;
    } catch (e) {
      setMsg(e instanceof Error ? e.message : '创建复习失败');
    }
  }

  async function saveTypes(questionId: number) {
    try {
      await http.patch(`/api/v1/wrongbook/${questionId}/error-types`, pickedTypes);
      setMsg('已保存错误类型');
      setAnnotating(null);
      load();
    } catch (e) {
      setMsg(e instanceof Error ? e.message : '保存失败');
    }
  }

  return (
    <RequireAuth>
      <main className="yx-page">
      <div className="yx-container">
        <div className="yx-pagehead">
          <div>
            <h1>错题本</h1>
            <p className="desc">自动建档 · 错因标注 · SM-2 间隔复习——错过的不再错。</p>
          </div>
        </div>

        {msg && (
          <div className="yx-alert is-info" role="status" style={{ marginBottom: 16 }}>
            {msg}
          </div>
        )}

        <section aria-label="今日待复习">
          <div className="yx-card yx-card-pad yx-due" style={{ display: 'grid', gap: 16 }}>
            <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
              <span className="tile-icon" style={{ width: 34, height: 34, display: 'grid', placeItems: 'center', borderRadius: 8, background: 'var(--yx-color-primary-subtle)', color: 'var(--yx-color-primary)' }}>
                <IconClock size={17} />
              </span>
              <h2 style={{ fontSize: 16 }}>今日待复习</h2>
              <span className={`yx-badge${due.length > 0 ? ' is-primary' : ' is-success'}`}>{due.length} 题</span>
              {due.length > 0 && (
                <button className="yx-btn yx-btn-primary yx-btn-sm" onClick={() => startReview()} style={{ marginLeft: 'auto' }}>
                  开始今日复习
                  <IconArrowRight size={14} />
                </button>
              )}
            </div>
            {due.length === 0 ? (
              <p style={{ fontSize: 13, color: 'var(--yx-color-text-muted)' }}>
                今天没有到期的错题。做错题后按 SM-2 间隔（1/3/7/14/30 天）自动安排复习。
              </p>
            ) : (
              <div className="yx-rows">
                {due.map((d) => (
                  <div key={d.question_id} className="yx-row">
                    <span className="id">题 #{d.question_id}</span>
                    <span className="yx-badge is-danger">错 {d.wrong_count} 次</span>
                    <span className="yx-badge">当前间隔 {d.sm_interval} 天</span>
                    <span className="actions">
                      <button className="yx-btn yx-btn-ghost yx-btn-sm" onClick={() => startReview([d.question_id])}>
                        重练本题
                      </button>
                    </span>
                  </div>
                ))}
              </div>
            )}
          </div>
        </section>

        <section className="yx-section" aria-label="筛选" style={{ display: 'flex', gap: 12, alignItems: 'center', flexWrap: 'wrap' }}>
          <select className="yx-select" style={{ width: 'auto' }} value={status} onChange={(e) => setStatus(e.target.value)} aria-label="状态">
            <option value="">全部状态</option>
            <option value="UNMASTERED">未掌握</option>
            <option value="MASTERED">已掌握</option>
          </select>
          <select className="yx-select" style={{ width: 'auto' }} value={errorType} onChange={(e) => setErrorType(e.target.value)} aria-label="错误类型">
            <option value="">全部错误类型</option>
            {ERROR_TYPES.map((t) => (
              <option key={t} value={t}>
                {t}
              </option>
            ))}
          </select>
          <select className="yx-select" style={{ width: 'auto' }} value={sort} onChange={(e) => setSort(e.target.value)} aria-label="排序">
            <option value="RECENT">最近错误</option>
            <option value="FREQ">高频错题</option>
          </select>
        </section>

        <section className="yx-section" aria-label="错题档案列表" style={{ marginBottom: 48 }}>
          <div className="yx-section-title">
            <h2>错题档案</h2>
            <span className="sub">错因标注越准，复习越有针对性</span>
          </div>
          <div className="yx-card yx-card-pad">
            {entries.length === 0 ? (
              <div className="yx-empty">
                <span className="glyph">赞</span>
                <span>暂无错题记录——保持全对也不错。</span>
                <Link href="/random" className="yx-btn yx-btn-subtle yx-btn-sm" style={{ marginTop: 10 }}>去做一组题</Link>
              </div>
            ) : (
              <table className="yx-datatable">
                <thead>
                  <tr>
                    <th>题目</th>
                    <th className="num">错误次数</th>
                    <th className="num">连续错</th>
                    <th className="num">状态</th>
                    <th className="num">下次复习</th>
                    <th>错误类型</th>
                    <th className="num">操作</th>
                  </tr>
                </thead>
                <tbody>
                  {Object.entries(
                    entries.reduce<Record<string, WrongEntry[]>>((acc, e) => {
                      const key = e.scheme_name ?? '未分科';
                      (acc[key] ??= []).push(e);
                      return acc;
                    }, {}),
                  ).map(([schemeName, group]) => (
                    <React.Fragment key={schemeName}>
                      <tr className="yx-group-header">
                        <td colSpan={7}>
                          <span className="yx-group-badge">{schemeName}</span>
                          <span style={{ fontSize: 12, color: 'var(--yx-color-text-muted)', marginLeft: 8 }}>{group.length} 题</span>
                        </td>
                      </tr>
                      {group.map((e) => (
                    <tr key={e.question_id}>
                      <td className="id" style={{ fontFamily: 'var(--yx-font-mono)', fontSize: 12, color: 'var(--yx-color-text-muted)' }}>#{e.question_id}</td>
                      <td className="num">{e.wrong_count}</td>
                      <td className="num">{e.consecutive_wrong}</td>
                      <td className="num">
                        {e.status === 'MASTERED' ? (
                          <span className="yx-badge is-success">已掌握</span>
                        ) : (
                          <span className="yx-badge is-danger">未掌握</span>
                        )}
                      </td>
                      <td className="num" style={{ fontSize: 13 }}>
                        {e.status === 'MASTERED'
                          ? '—'
                          : e.next_review_at
                            ? new Date(e.next_review_at).toLocaleDateString()
                            : '待定'}
                      </td>
                      <td style={{ fontSize: 13 }}>{normTypes(e.error_types).join('、') || '—'}</td>
                      <td className="num">
                        <span style={{ display: 'inline-flex', gap: 6 }}>
                          <button className="yx-btn yx-btn-ghost yx-btn-sm" onClick={() => startReview([e.question_id])}>
                            重练
                          </button>
                          <button
                            className="yx-btn yx-btn-subtle yx-btn-sm"
                            onClick={() => {
                              setAnnotating(e.question_id);
                              setPickedTypes(normTypes(e.error_types));
                            }}
                          >
                            标错因
                          </button>
                        </span>
                      </td>
                    </tr>
                      ))}
                    </React.Fragment>
                  ))}
                </tbody>
              </table>
            )}
          </div>
        </section>

        {annotating != null && (
          <div className="yx-modal-mask" onClick={(e) => e.target === e.currentTarget && setAnnotating(null)}>
            <div className="yx-modal" role="dialog" aria-label="错误类型标注">
              <div className="yx-modal-title">
                题 #{annotating} 的错误原因
                <span style={{ fontWeight: 400, fontSize: 12.5, color: 'var(--yx-color-text-muted)' }}>可多选</span>
                <button className="close" onClick={() => setAnnotating(null)} aria-label="关闭">
                  ✕
                </button>
              </div>
              <div className="yx-chips" style={{ marginBottom: 16 }}>
                {ERROR_TYPES.map((t) => (
                  <label
                    key={t}
                    className={`yx-chip${pickedTypes.includes(t) ? ' on' : ''}`}
                    style={{ cursor: 'pointer' }}
                  >
                    <input
                      type="checkbox"
                      checked={pickedTypes.includes(t)}
                      onChange={(e) =>
                        setPickedTypes((prev) => (e.target.checked ? [...prev, t] : prev.filter((x) => x !== t)))
                      }
                    />
                    {t}
                  </label>
                ))}
              </div>
              <div style={{ display: 'flex', gap: 10 }}>
                <button className="yx-btn yx-btn-primary" style={{ flex: 1 }} onClick={() => saveTypes(annotating)}>
                  保存
                </button>
                <button className="yx-btn yx-btn-ghost" style={{ flex: 1 }} onClick={() => setAnnotating(null)}>
                  取消
                </button>
              </div>
            </div>
          </div>
        )}
      </div>
    </main>
    </RequireAuth>
);
}
