'use client';

import { useEffect, useState } from 'react';
import { http } from '../../lib/api';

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

  async function startTraining(nodeId: number) {
    const r = await http.post<{ sessionId: number }>('/api/v1/special/sessions?nodeId=' + nodeId);
    await http.post(`/api/v1/sessions/${r.sessionId}/start`);
    location.href = `/practice/${r.sessionId}`;
  }

  return (
    <main style={{ maxWidth: 720, margin: '0 auto', padding: 24 }}>
      <h1>专项训练</h1>
      <section>
        <h2>选择考试方案</h2>
        <div style={{ display: 'grid', gap: 8 }}>
          {schemes.map((s) => (
            <button key={s.id} onClick={() => setSelected(s.id)} style={{ textAlign: 'left', padding: 10, border: selected === s.id ? '2px solid #1677ff' : '1px solid #d9d9d9' }}>
              {s.name}
            </button>
          ))}
        </div>
      </section>
      {selected != null && (
        <section style={{ marginTop: 16 }}>
          <h2>学科（Scope 数据驱动）</h2>
          {disciplines.length === 0 && <p>该方案暂无已发布题目的学科数据</p>}
          <div style={{ display: 'grid', gap: 8 }}>
            {disciplines.map((d) => {
              const s = stats[d.id];
              return (
                <div key={d.id} style={{ display: 'flex', gap: 12, alignItems: 'center', padding: 10, border: '1px solid #eee' }}>
                  <span style={{ flex: 1 }}>{d.name}</span>
                  <span>{s?.questionCount ?? 0} 道真题</span>
                  <span>已做 {s?.attemptedCount ?? 0}</span>
                  <span>正确率 {s ? Math.round((s.firstAttemptAccuracy ?? 0) * 100) : 0}%</span>
                  <button onClick={() => startTraining(d.id)}>开始训练</button>
                </div>
              );
            })}
          </div>
        </section>
      )}
    </main>
  );
}
