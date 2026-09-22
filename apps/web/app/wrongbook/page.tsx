'use client';

import { useCallback, useEffect, useState } from 'react';
import { http } from '../../lib/api';

/** P6 错题本（20 章：错误档案 + 今日待复习 + 错误类型标注 + 一键重练）。 */

interface WrongEntry {
  question_id: number;
  wrong_count: number;
  consecutive_wrong: number;
  error_types: string[] | null;
  status: 'UNMASTERED' | 'MASTERED';
  next_review_at: string | null;
  last_wrong_at: string;
}

interface DueEntry {
  question_id: number;
  wrong_count: number;
  sm_interval: number;
  next_review_at: string;
}

const ERROR_TYPES = ['概念错误', '计算错误', '审题错误', '记忆错误', '方法错误', '步骤遗漏', '粗心', '时间不足'];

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
    <main style={{ maxWidth: 860, margin: '0 auto', padding: 24, display: 'grid', gap: 16 }}>
      <h1>错题本</h1>
      <nav style={{ display: 'flex', gap: 12 }}>
        <a href="/">首页</a>
        <a href="/stats">学习数据</a>
      </nav>
      {msg && <p role="status">{msg}</p>}

      <section aria-label="今日待复习" style={{ border: '1px solid #d9d9d9', borderRadius: 8, padding: 12 }}>
        <h2>今日待复习（{due.length}）</h2>
        {due.length === 0 ? (
          <p>今天没有到期的错题。做错题后按 SM-2 间隔（1/3/7/14/30 天）自动安排复习。</p>
        ) : (
          <>
            <button onClick={() => startReview()} disabled={due.length === 0}>
              开始今日复习（{due.length} 题）
            </button>
            <ul>
              {due.map((d) => (
                <li key={d.question_id}>
                  题 #{d.question_id} · 错 {d.wrong_count} 次 · 当前间隔 {d.sm_interval} 天
                  <button style={{ marginLeft: 8 }} onClick={() => startReview([d.question_id])}>
                    重练本题
                  </button>
                </li>
              ))}
            </ul>
          </>
        )}
      </section>

      <section aria-label="筛选" style={{ display: 'flex', gap: 8, alignItems: 'center', flexWrap: 'wrap' }}>
        <select value={status} onChange={(e) => setStatus(e.target.value)} aria-label="状态">
          <option value="">全部状态</option>
          <option value="UNMASTERED">未掌握</option>
          <option value="MASTERED">已掌握</option>
        </select>
        <select value={errorType} onChange={(e) => setErrorType(e.target.value)} aria-label="错误类型">
          <option value="">全部错误类型</option>
          {ERROR_TYPES.map((t) => (
            <option key={t} value={t}>
              {t}
            </option>
          ))}
        </select>
        <select value={sort} onChange={(e) => setSort(e.target.value)} aria-label="排序">
          <option value="RECENT">最近错误</option>
          <option value="FREQ">高频错题</option>
        </select>
      </section>

      <section aria-label="错题档案列表">
        {entries.length === 0 ? (
          <p>暂无错题记录——保持全对也不错。</p>
        ) : (
          <table style={{ width: '100%', borderCollapse: 'collapse' }}>
            <thead>
              <tr>
                <th style={{ textAlign: 'left' }}>题目</th>
                <th>错误次数</th>
                <th>连续错</th>
                <th>状态</th>
                <th>下次复习</th>
                <th>错误类型</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              {entries.map((e) => (
                <tr key={e.question_id} style={{ borderTop: '1px solid #f0f0f0' }}>
                  <td>#{e.question_id}</td>
                  <td style={{ textAlign: 'center' }}>{e.wrong_count}</td>
                  <td style={{ textAlign: 'center' }}>{e.consecutive_wrong}</td>
                  <td style={{ textAlign: 'center' }}>
                    {e.status === 'MASTERED' ? '已掌握' : '未掌握'}
                  </td>
                  <td style={{ textAlign: 'center' }}>
                    {e.status === 'MASTERED'
                      ? '—'
                      : e.next_review_at
                        ? new Date(e.next_review_at).toLocaleDateString()
                        : '待定'}
                  </td>
                  <td style={{ textAlign: 'center' }}>
                    {e.error_types ? e.error_types.join('、') : '—'}
                  </td>
                  <td>
                    <button onClick={() => startReview([e.question_id])}>重练</button>
                    <button
                      style={{ marginLeft: 4 }}
                      onClick={() => {
                        setAnnotating(e.question_id);
                        setPickedTypes(e.error_types ?? []);
                      }}
                    >
                      标错因
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </section>

      {annotating != null && (
        <section aria-label="错误类型标注" style={{ border: '1px solid #d9d9d9', borderRadius: 8, padding: 12 }}>
          <h3>题 #{annotating} 的错误原因（可多选）</h3>
          <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
            {ERROR_TYPES.map((t) => (
              <label key={t} style={{ border: '1px solid #d9d9d9', borderRadius: 4, padding: '2px 8px' }}>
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
          <div style={{ marginTop: 8, display: 'flex', gap: 8 }}>
            <button onClick={() => saveTypes(annotating)}>保存</button>
            <button onClick={() => setAnnotating(null)}>取消</button>
          </div>
        </section>
      )}
    </main>
  );
}
