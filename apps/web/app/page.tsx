'use client';

import { useEffect, useState } from 'react';
import { http } from '../lib/api';

interface SessionSummary {
  sessionId: number;
  mode: string;
  status: string;
  questionCount: number;
}

/** 首页 v1（P3：训练入口 + 最近会话续练卡片，26.1 树的最小子集）。 */
export default function HomePage() {
  const [authed, setAuthed] = useState<boolean | null>(null);
  const [sessions, setSessions] = useState<SessionSummary[]>([]);
  const [mode, setMode] = useState<'SPECIAL' | 'CUSTOM'>('SPECIAL');

  useEffect(() => {
    setAuthed(Boolean(localStorage.getItem('yx_access')));
  }, []);

  useEffect(() => {
    if (authed) {
      http
        .get<SessionSummary[]>('/api/v1/sessions?page=1')
        .then(setSessions)
        .catch(() => setSessions([]));
    }
  }, [authed]);

  if (authed === null) return <main>…</main>;
  if (!authed) {
    return (
      <main style={{ padding: 24 }}>
        <a href="/login">请先登录</a>
      </main>
    );
  }

  async function startTraining() {
    const created = await http.post<{ sessionId: number }>('/api/v1/sessions', { mode });
    await http.post(`/api/v1/sessions/${created.sessionId}/start`);
    location.href = `/practice/${created.sessionId}`;
  }

  return (
    <main style={{ maxWidth: 720, margin: '0 auto', padding: 24, display: 'grid', gap: 16 }}>
      <h1>研析 · 训练</h1>
      <section style={{ display: 'flex', gap: 8 }}>
        <select value={mode} onChange={(e) => setMode(e.target.value as 'SPECIAL' | 'CUSTOM')}>
          <option value="SPECIAL">专项训练（按已发布题目）</option>
          <option value="CUSTOM">自定义训练</option>
        </select>
        <button onClick={startTraining}>开始训练</button>
      </section>
      <section>
        <a href="/special">进入专项训练（分科/章节/知识点/考法）</a>
        <br />
        <a href="/random">随机训练（多维筛选+反记忆+模拟组卷）</a>
        <br />
        <a href="/wrongbook">错题本（今日待复习 + 错误档案）</a>
        <br />
        <a href="/stats">学习数据（趋势/掌握度/模考历史）</a>
      </section>
      <section>
        <h2>最近训练</h2>
        {sessions.length === 0 && <p>暂无会话</p>}
        {sessions.map((s) => (
          <div key={s.sessionId} style={{ display: 'flex', gap: 8, padding: '4px 0' }}>
            <span>
              #{s.sessionId} {s.mode} · {s.status} · {s.questionCount} 题
            </span>
            <a href={`/practice/${s.sessionId}`}>继续</a>
            <a href={`/practice/${s.sessionId}/result`}>结果</a>
          </div>
        ))}
      </section>
    </main>
  );
}
