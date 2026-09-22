'use client';

import { useEffect, useState } from 'react';
import { http } from '../../lib/api';

/** P6 学习数据页 v1（21 章规则版：概览 + 近 30 天趋势 + 掌握度对比 + 模考历史）。 */

interface Overview {
  totalQuestions: number;
  totalCorrect: number;
  accuracy: number;
  totalStudyMs: number;
  wrongEntries: number;
  unmasteredCount: number;
  todayReviewCount: number;
  recentDaily: { stat_date: string; questions_count: number; correct_count: number; study_ms: number }[];
  masteryTop: { kp_node_id: number; mastery_display: number; sample_count: number }[];
  masteryWeak: { kp_node_id: number; mastery_display: number; sample_count: number }[];
}

interface MockRecord {
  id: number;
  status: string;
  total_score: number | null;
  blueprint_id: string | null;
  submitted_at: string | null;
}

export default function StatsPage() {
  const [overview, setOverview] = useState<Overview | null>(null);
  const [mocks, setMocks] = useState<MockRecord[]>([]);
  const [msg, setMsg] = useState('');

  useEffect(() => {
    http.get<Overview>('/api/v1/stats/overview').then(setOverview).catch((e) => setMsg(e.message));
    http.get<MockRecord[]>('/api/v1/stats/mock-history?page=1&size=20').then(setMocks).catch(() => setMocks([]));
  }, []);

  function studyMinutes(ms: number): string {
    return ms > 0 ? `${Math.round(ms / 60000)} 分钟` : '—';
  }

  return (
    <main style={{ maxWidth: 860, margin: '0 auto', padding: 24, display: 'grid', gap: 16 }}>
      <h1>学习数据</h1>
      <nav style={{ display: 'flex', gap: 12 }}>
        <a href="/">首页</a>
        <a href="/wrongbook">错题本</a>
      </nav>
      {msg && <p role="status">{msg}</p>}
      {!overview ? (
        <p>加载中…</p>
      ) : (
        <>
          <section aria-label="总览" style={{ display: 'grid', gridTemplateColumns: 'repeat(4, 1fr)', gap: 8 }}>
            <div style={{ border: '1px solid #d9d9d9', borderRadius: 8, padding: 12 }}>
              <div>累计做题</div>
              <div style={{ fontSize: 24 }}>{overview.totalQuestions}</div>
            </div>
            <div style={{ border: '1px solid #d9d9d9', borderRadius: 8, padding: 12 }}>
              <div>正确率</div>
              <div style={{ fontSize: 24 }}>{Math.round(overview.accuracy * 100)}%</div>
            </div>
            <div style={{ border: '1px solid #d9d9d9', borderRadius: 8, padding: 12 }}>
              <div>累计学习</div>
              <div style={{ fontSize: 24 }}>{studyMinutes(overview.totalStudyMs)}</div>
            </div>
            <div style={{ border: '1px solid #d9d9d9', borderRadius: 8, padding: 12 }}>
              <div>今日待复习</div>
              <div style={{ fontSize: 24 }}>{overview.todayReviewCount}</div>
            </div>
          </section>

          <section aria-label="错题概况">
            错题档案 {overview.wrongEntries} 条 · 未掌握 {overview.unmasteredCount} 条
          </section>

          <section aria-label="近 30 天做题记录">
            <h2>近 30 天</h2>
            {overview.recentDaily.length === 0 ? (
              <p>暂无记录</p>
            ) : (
              <ul>
                {overview.recentDaily
                  .slice()
                  .reverse()
                  .map((d) => (
                    <li key={d.stat_date}>
                      {d.stat_date.slice(0, 10)}：{d.questions_count} 题 · 对 {d.correct_count} ·{' '}
                      {studyMinutes(d.study_ms)}
                    </li>
                  ))}
              </ul>
            )}
          </section>

          <section aria-label="知识点掌握度" style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 16 }}>
            <div>
              <h2>掌握较好</h2>
              {overview.masteryTop.length === 0 ? (
                <p>样本不足（每个知识点至少 3 次作答）</p>
              ) : (
                <ul>
                  {overview.masteryTop.map((m) => (
                    <li key={m.kp_node_id}>
                      KP #{m.kp_node_id} · {m.mastery_display} 分（{m.sample_count} 次）
                    </li>
                  ))}
                </ul>
              )}
            </div>
            <div>
              <h2>薄弱知识点</h2>
              {overview.masteryWeak.length === 0 ? (
                <p>样本不足（每个知识点至少 3 次作答）</p>
              ) : (
                <ul>
                  {overview.masteryWeak.map((m) => (
                    <li key={m.kp_node_id}>
                      KP #{m.kp_node_id} · {m.mastery_display} 分（{m.sample_count} 次）
                    </li>
                  ))}
                </ul>
              )}
              <button
                onClick={async () => {
                  try {
                    const created = await http.post<{ sessionId: number }>('/api/v1/weakness/session');
                    await http.post(`/api/v1/sessions/${created.sessionId}/start`);
                    location.href = `/practice/${created.sessionId}`;
                  } catch (e) {
                    setMsg(e instanceof Error ? e.message : '创建失败');
                  }
                }}
              >
                发起今日薄弱点训练
              </button>
            </div>
          </section>

          <section aria-label="模考历史">
            <h2>模考历史</h2>
            {mocks.length === 0 ? (
              <p>暂无模考记录</p>
            ) : (
              <table style={{ width: '100%', borderCollapse: 'collapse' }}>
                <thead>
                  <tr>
                    <th style={{ textAlign: 'left' }}>时间</th>
                    <th>蓝图</th>
                    <th>状态</th>
                    <th>总分</th>
                  </tr>
                </thead>
                <tbody>
                  {mocks.map((m) => (
                    <tr key={m.id} style={{ borderTop: '1px solid #f0f0f0' }}>
                      <td>{m.submitted_at ? new Date(m.submitted_at).toLocaleString() : '未提交'}</td>
                      <td style={{ textAlign: 'center' }}>#{m.blueprint_id ?? '—'}</td>
                      <td style={{ textAlign: 'center' }}>{m.status}</td>
                      <td style={{ textAlign: 'center' }}>{m.total_score ?? '—'}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </section>
        </>
      )}
    </main>
  );
}
