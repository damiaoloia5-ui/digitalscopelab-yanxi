'use client';

import { useEffect, useState } from 'react';
import { http } from '../lib/api';

interface SessionSummary {
  sessionId: string;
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
      <main style={{ maxWidth: 640, margin: '0 auto', padding: 32, display: 'grid', gap: 16 }}>
        <h1 style={{ marginBottom: 0 }}>研析 YanXi</h1>
        <p style={{ color: '#555', marginTop: 0 }}>
          以历年真题为核心的考研智能训练平台——原卷训练 · 专项突破 · 随机组卷 · 错题复习（SM-2）。
        </p>
        <section style={{ display: 'flex', gap: 12 }}>
          <a
            href="/login"
            style={{
              padding: '10px 24px',
              background: '#1677ff',
              color: '#fff',
              borderRadius: 8,
              textDecoration: 'none',
            }}
          >
            登录 / 注册
          </a>
          <a
            href="/legal"
            style={{ padding: '10px 24px', border: '1px solid #d9d9d9', borderRadius: 8, textDecoration: 'none' }}
          >
            法律信息
          </a>
        </section>
        <section style={{ color: '#888', fontSize: 13, lineHeight: 1.8 }}>
          登录后可用：
          <br />
          · 专项训练（考试 → 学科 → 章节 → 知识点 → 考法逐层进入）
          <br />
          · 随机训练（多维筛选 + 反记忆洗牌 + 模拟组卷）
          <br />
          · 错题本（自动建档 + 间隔复习 + 错因标注）
          <br />· 学习数据（掌握度 / 薄弱点 / 模考历史）
        </section>
      </main>
    );
  }

  async function startTraining() {
    const created = await http.post<{ sessionId: string }>('/api/v1/sessions', { mode });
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
