'use client';

import { useEffect, useMemo, useState } from 'react';
import { RequireAuth } from '../../components/require-auth';
import { http } from '../../lib/api';
import { CardSkeleton, RowSkeleton } from '../../components/skeleton';
import { IconArrowRight, IconTarget } from '../../components/icons';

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
    return ms > 0 ? `${Math.round(ms / 60000)}` : '—';
  }

  // 固定 30 个柱形：从 29 天前到今天，无数据的天填 0（真实时间间隔，不做等分压缩）
  const daily = useMemo(() => {
    if (!overview) return [];
    const map = new Map(overview.recentDaily.map((d) => [d.stat_date.slice(0, 10), d]));
    const cells: { stat_date: string; questions_count: number; correct_count: number; study_ms: number }[] = [];
    for (let i = 29; i >= 0; i--) {
      const d = new Date();
      d.setDate(d.getDate() - i);
      const key = d.toISOString().slice(0, 10);
      const hit = map.get(key);
      cells.push({
        stat_date: key,
        questions_count: hit?.questions_count ?? 0,
        correct_count: hit?.correct_count ?? 0,
        study_ms: hit?.study_ms ?? 0,
      });
    }
    return cells;
  }, [overview]);
  const maxCount = Math.max(1, ...daily.map((d) => d.questions_count));
  const today = new Date().toISOString().slice(0, 10);

  return (
    <RequireAuth>
      <main className="yx-page">
      <div className="yx-container">
        <div className="yx-pagehead">
          <div>
            <h1>学习数据</h1>
            <p className="desc">掌握度 / 薄弱点 / 模考历史——练得明白。</p>
          </div>
        </div>

        {msg && (
          <div className="yx-alert is-error" role="status" style={{ marginBottom: 16 }}>
            {msg}
          </div>
        )}

        {!overview ? (
          <div style={{ display: 'grid', gap: 14 }}>
            <RowSkeleton rows={2} />
            <CardSkeleton lines={3} />
          </div>
        ) : (
          <>
            <section className="yx-stat-grid" aria-label="总览">
              <div className="yx-card yx-stat">
                <div className="label">累计做题</div>
                <div className="value">{overview.totalQuestions}</div>
              </div>
              <div className="yx-card yx-stat">
                <div className="label">正确率</div>
                <div className="value">{Math.round(overview.accuracy * 100)}%</div>
              </div>
              <div className="yx-card yx-stat">
                <div className="label">累计学习</div>
                <div className="value">
                  {studyMinutes(overview.totalStudyMs)}
                  <span className="unit">分钟</span>
                </div>
              </div>
              <div className="yx-card yx-stat">
                <div className="label">今日待复习</div>
                <div className="value">{overview.todayReviewCount}</div>
              </div>
            </section>

            <section className="yx-section" aria-label="错题概况">
              <div className="yx-alert is-info">
                错题档案 {overview.wrongEntries} 条 · 未掌握 {overview.unmasteredCount} 条——去
                <a href="/wrongbook">错题本</a>处理。
              </div>
            </section>

            <section className="yx-section" aria-label="近 30 天做题记录">
              <div className="yx-section-title">
                <h2>近 30 天</h2>
                <span className="sub">柱高 = 当日做题数，悬停看明细</span>
              </div>
              <div className="yx-card yx-card-pad">
                {daily.length === 0 ? (
                  <div className="yx-empty">
                    <span className="glyph">迹</span>
                    <span>暂无记录——做完第一组训练后这里会出现你的轨迹。</span>
                  </div>
                ) : (
                  <>
                    <div className="yx-chart">
                      {daily.map((d) => (
                        <div key={d.stat_date} className="yx-chart-col" title={`${d.stat_date.slice(0, 10)}：${d.questions_count} 题 · 对 ${d.correct_count} · ${d.study_ms > 0 ? Math.round(d.study_ms / 60000) + ' 分钟' : '—'}`}>
                          <div
                            className={`yx-chart-bar${d.stat_date.slice(0, 10) === today ? ' today' : ''}`}
                            style={{ height: `${Math.max(2, (d.questions_count / maxCount) * 100)}%` }}
                          />
                        </div>
                      ))}
                    </div>
                    <div className="yx-chart-axis">
                      <span>{daily[0]?.stat_date.slice(5, 10)}</span>
                      <span>{daily[daily.length - 1]?.stat_date.slice(5, 10)}</span>
                    </div>
                  </>
                )}
              </div>
            </section>

            <section className="yx-section" aria-label="知识点掌握度">
              <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(320px, 1fr))', gap: 16 }}>
                <div className="yx-card yx-card-pad">
                  <h2 style={{ marginBottom: 8 }}>掌握较好</h2>
                  {overview.masteryTop.length === 0 ? (
                    <p style={{ fontSize: 13, color: 'var(--yx-color-text-muted)', padding: '12px 0' }}>
                      样本不足（每个知识点至少 3 次作答）
                    </p>
                  ) : (
                    overview.masteryTop.map((m) => (
                      <div key={m.kp_node_id} className="yx-mastery-row">
                        <div className="head">
                          <span>KP #{m.kp_node_id}</span>
                          <span className="meta">
                            {m.mastery_display} 分 · {m.sample_count} 次
                          </span>
                        </div>
                        <div className="yx-bar">
                          <span className="yx-bar-fill is-success" style={{ width: `${Math.min(100, m.mastery_display)}%`, display: 'block' }} />
                        </div>
                      </div>
                    ))
                  )}
                </div>
                <div className="yx-card yx-card-pad">
                  <h2 style={{ marginBottom: 8 }}>薄弱知识点</h2>
                  {overview.masteryWeak.length === 0 ? (
                    <p style={{ fontSize: 13, color: 'var(--yx-color-text-muted)', padding: '12px 0' }}>
                      样本不足（每个知识点至少 3 次作答）
                    </p>
                  ) : (
                    overview.masteryWeak.map((m) => (
                      <div key={m.kp_node_id} className="yx-mastery-row">
                        <div className="head">
                          <span>KP #{m.kp_node_id}</span>
                          <span className="meta">
                            {m.mastery_display} 分 · {m.sample_count} 次
                          </span>
                        </div>
                        <div className="yx-bar">
                          <span className="yx-bar-fill is-danger" style={{ width: `${Math.min(100, m.mastery_display)}%`, display: 'block' }} />
                        </div>
                      </div>
                    ))
                  )}
                  <button
                    className="yx-btn yx-btn-subtle yx-btn-sm"
                    style={{ marginTop: 12 }}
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
                    <IconTarget size={14} />
                    发起今日薄弱点训练
                    <IconArrowRight size={13} />
                  </button>
                </div>
              </div>
            </section>

            <section className="yx-section" aria-label="模考历史" style={{ marginBottom: 48 }}>
              <div className="yx-section-title">
                <h2>模考历史</h2>
                <span className="sub">随机训练 · 交卷后反馈模式即模考</span>
              </div>
              <div className="yx-card yx-card-pad">
                {mocks.length === 0 ? (
                  <div className="yx-empty">
                    <span className="glyph">卷</span>
                    <span>暂无模考记录——去随机训练选「交卷后反馈」来一次模考。</span>
                  </div>
                ) : (
                  <table className="yx-datatable">
                    <thead>
                      <tr>
                        <th>时间</th>
                        <th>蓝图</th>
                        <th className="num">状态</th>
                        <th className="num">总分</th>
                      </tr>
                    </thead>
                    <tbody>
                      {mocks.map((m) => (
                        <tr key={m.id}>
                          <td style={{ fontSize: 13 }}>{m.submitted_at ? new Date(m.submitted_at).toLocaleString() : '未提交'}</td>
                          <td className="num" style={{ fontFamily: 'var(--yx-font-mono)', fontSize: 12 }}>#{m.blueprint_id ?? '—'}</td>
                          <td className="num">
                            <span className={`yx-badge${m.status === 'SUBMITTED' ? ' is-success' : ''}`}>{m.status}</span>
                          </td>
                          <td className="num">{m.total_score ?? '—'}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                )}
              </div>
            </section>
          </>
        )}
      </div>
    </main>
    </RequireAuth>
);
}
