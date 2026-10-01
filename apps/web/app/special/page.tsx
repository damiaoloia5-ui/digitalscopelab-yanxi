'use client';

import { useEffect, useState } from 'react';
import { RequireAuth } from '../../components/require-auth';
import { http } from '../../lib/api';
import { CardSkeleton } from '../../components/skeleton';
import { IconArrowRight, IconCheck } from '../../components/icons';

/** P4 专项训练中心（§14-16：scheme 选择→学科→逐层进入）。 */
interface Discipline {
  id: number;
  name: string;
  node_type: string;
}

export default function SpecialPage() {
  const [schemes, setSchemes] = useState<{ id: number; name: string }[]>([]);
  const [selected, setSelected] = useState<number | null>(null);
  const [disciplines, setDisciplines] = useState<Discipline[]>([]);
  const [stats, setStats] = useState<Record<number, { questionCount: number; attemptedCount: number; firstAttemptAccuracy: number }>>({});

  useEffect(() => {
    // 正确链路：考试列表 → 各考试的方案（此前误调不存在的 /schemes 端点——专项页方案恒空，冒烟实测修复）
    http
      .get<{ id: number; name: string }[]>('/api/v1/exams')
      .then(async (exams) => {
        const all = await Promise.all(
          exams.map((e) =>
            http
              .get<{ id: number; name: string }[]>(`/api/v1/exams/${e.id}/schemes`)
              .catch(() => [] as { id: number; name: string }[]),
          ),
        );
        setSchemes(all.flat());
      })
      .catch(() => setSchemes([]));
  }, []);

  useEffect(() => {
    if (selected != null) {
      http.get<Discipline[]>(`/api/v1/special/schemes/${selected}/disciplines`)
        .then(async (ds) => {
          setDisciplines(ds);
          // 逐学科取统计（列表页少量学科，可接受；树深后改批量）
          const entries = await Promise.all(
            ds.map(async (d) => {
              try {
                const s = await http.get<{ questionCount: number; attemptedCount: number; firstAttemptAccuracy: number }>(
                  `/api/v1/special/nodes/${d.id}/stats`);
                return [d.id, s] as const;
              } catch {
                return [d.id, { questionCount: 0, attemptedCount: 0, firstAttemptAccuracy: 0 }] as const;
              }
            }),
          );
          setStats(Object.fromEntries(entries));
        })
        .catch(() => setDisciplines([]));
    }
  }, [selected]);

  const [startError, setStartError] = useState('');
  const [startingId, setStartingId] = useState<number | null>(null);

  async function startTraining(nodeId: number, questionCount: number) {
    if (questionCount === 0) {
      setStartError('该范围暂无可练真题——题库正在持续补充中，换个学科或科目试试。');
      return;
    }
    setStartingId(nodeId);
    setStartError('');
    try {
      const r = await http.post<{ sessionId: number }>('/api/v1/special/sessions?nodeId=' + nodeId);
      await http.post(`/api/v1/sessions/${r.sessionId}/start`);
      location.href = `/practice/${r.sessionId}`;
    } catch (e) {
      setStartError(e instanceof Error ? e.message : '暂时无法开始训练，请稍后再试');
      setStartingId(null);
    }
  }

  return (
    <RequireAuth>
      <main className="yx-page">
      <div className="yx-container yx-narrow">
        <div className="yx-pagehead">
          <div>
            <h1>专项训练</h1>
            <p className="desc">考试方案 → 学科 → 章节 → 知识点 → 考法，逐层进入、各个击破。</p>
          </div>
        </div>

        <section aria-label="选择考试方案">
          <div className="yx-section-title">
            <h2>选择考试方案</h2>
            <span className="sub">来自已发布真题的体系数据</span>
          </div>
          {schemes.length === 0 ? (
            <CardSkeleton lines={1} />
          ) : (
            <div className="yx-chips" style={{ padding: '4px 0 8px' }}>
              {schemes.map((s) => (
                <button
                  key={s.id}
                  className={`yx-chip${selected === s.id ? ' on' : ''}`}
                  onClick={() => setSelected(s.id)}
                >
                  {selected === s.id && <IconCheck size={13} />}
                  {s.name}
                </button>
              ))}
            </div>
          )}
        </section>

        {selected != null && (
          <section className="yx-section" aria-label="学科列表">
            <div className="yx-section-title">
              <h2>学科</h2>
              <span className="sub">正确率为首次作答口径</span>
            </div>
            {disciplines.length === 0 ? (
              <div className="yx-card">
                <div className="yx-empty">
                  <span className="glyph">科</span>
                  <span>该方案暂无已发布题目的学科数据。</span>
                </div>
              </div>
            ) : (
              <div className="yx-card yx-card-pad" style={{ display: 'grid', gap: 20 }}>
                {disciplines.map((d) => {
                  const s = stats[d.id];
                  // API 返回 questionCount 为字符串（"0"/"16"），统一转数字再做判断
                  const count = Number(s?.questionCount ?? 0);
                  const acc = s ? Math.round((s.firstAttemptAccuracy ?? 0) * 100) : 0;
                  return (
                    <div key={d.id} style={{ display: 'grid', gap: 10 }}>
                      <div style={{ display: 'flex', alignItems: 'center', gap: 12, flexWrap: 'wrap' }}>
                        <strong style={{ fontSize: 15 }}>{d.name}</strong>
                        <span className="yx-badge">{count} 道真题</span>
                        <span className="yx-badge is-info">已做 {s?.attemptedCount ?? 0}</span>
                        <span style={{ marginLeft: 'auto', display: 'flex', alignItems: 'center', gap: 10 }}>
                          <span className="yx-bar" style={{ width: 90 }}>
                            <span
                              className={`yx-bar-fill${acc >= 60 ? ' is-success' : acc > 0 ? ' is-danger' : ''}`}
                              style={{ width: `${acc}%`, display: 'block' }}
                            />
                          </span>
                          <span style={{ fontSize: 13, color: 'var(--yx-color-text-muted)', fontVariantNumeric: 'tabular-nums', width: 48 }}>
                            {acc}% 正确
                          </span>
                        </span>
                        <button
                          className="yx-btn yx-btn-primary yx-btn-sm"
                          disabled={count === 0 || startingId === d.id}
                          onClick={() => startTraining(d.id, count)}
                        >
                          {startingId === d.id ? '正在进入…' : count === 0 ? '暂无可练题' : '开始训练'}
                          <IconArrowRight size={14} />
                        </button>
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
            {startError && (
              <div className="yx-alert is-warning" role="status" style={{ marginTop: 14 }}>
                {startError}
              </div>
            )}
          </section>
        )}
        <div style={{ height: 48 }} />
      </div>
    </main>
    </RequireAuth>
);
}
