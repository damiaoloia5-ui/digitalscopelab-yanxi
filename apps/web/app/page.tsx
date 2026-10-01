'use client';

import { useEffect, useState, type CSSProperties } from 'react';
import Link from 'next/link';
import { http } from '../lib/api';
import { CardSkeleton, RowSkeleton } from '../components/skeleton';
import {
  IconArrowRight,
  IconChart,
  IconClock,
  IconLayers,
  IconShuffle,
  IconWrongBook,
} from '../components/icons';

/** 交错入场延迟工具（配合 .yx-rise） */
const d = (ms: number) => ({ '--d': `${ms}ms` }) as CSSProperties;

interface SessionSummary {
  sessionId: string;
  mode: string;
  status: string;
  questionCount: number;
}

interface Overview {
  totalQuestions: number;
  accuracy: number;
  todayReviewCount: number;
}

interface PaperRow {
  id: number;
  year: number;
  name: string;
  question_count: number;
  total_score: number;
}

const MODE_LABEL: Record<string, string> = {
  SPECIAL: '专项',
  CUSTOM: '自定义',
  RANDOM: '随机',
  REVIEW: '复习',
  WEAKNESS: '薄弱',
  MOCK: '模考',
  PAPER: '整卷',
};

const STATUS_LABEL: Record<string, { label: string; cls: string }> = {
  CREATED: { label: '未开始', cls: '' },
  RUNNING: { label: '进行中', cls: 'is-primary' },
  PAUSED: { label: '已暂停', cls: 'is-warning' },
  SUBMITTED: { label: '已交卷', cls: 'is-success' },
};

const ENTRIES = [
  {
    href: '/special',
    icon: IconLayers,
    name: '专项训练',
    desc: '考试 → 学科 → 章节 → 知识点 → 考法，逐层进入各个击破',
  },
  {
    href: '/random',
    icon: IconShuffle,
    name: '随机训练',
    desc: '多维筛选 + 反记忆洗牌 + 模拟组卷，随时来一组',
  },
  {
    href: '/wrongbook',
    icon: IconWrongBook,
    name: '错题本',
    desc: '自动建档 + 错因标注 + SM-2 间隔复习，错过的不再错',
  },
  {
    href: '/stats',
    icon: IconChart,
    name: '学习数据',
    desc: '掌握度 / 薄弱知识点 / 模考历史，练得明白',
  },
];

/** 首页（RP+ 视觉升级 + W1/W7）：未登录=品牌落地页；登录后=训练台（问候统计 + 快速开始 + 整卷训练 + 入口 + 最近训练）。 */
export default function HomePage() {
  const [authed, setAuthed] = useState<boolean | null>(null);
  const [sessions, setSessions] = useState<SessionSummary[] | null>(null);
  const [overview, setOverview] = useState<Overview | null>(null);
  const [mode, setMode] = useState<'SPECIAL' | 'CUSTOM'>('SPECIAL');
  const [schemes, setSchemes] = useState<{ id: number; name: string }[]>([]);
  const [schemeId, setSchemeId] = useState<number | null>(null);
  const [busy, setBusy] = useState(false);
  // W1 整卷训练：科目跟随快速开始的科目选择，套卷列表按科目拉取
  const [papers, setPapers] = useState<PaperRow[] | null>(null);
  const [paperBusy, setPaperBusy] = useState(false);

  useEffect(() => {
    setAuthed(Boolean(localStorage.getItem('yx_access')));
  }, []);

  useEffect(() => {
    if (authed) {
      http
        .get<SessionSummary[]>('/api/v1/sessions?page=1')
        .then((s) => setSessions(Array.isArray(s) ? s : []))
        .catch(() => setSessions([]));
      http
        .get<Overview>('/api/v1/stats/overview')
        .then(setOverview)
        .catch(() => setOverview(null));
      // 科目下拉（按卷隔离 V763）：考试→方案；默认数学一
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
          const flat = all.flat();
          setSchemes(flat);
          const math1 = flat.find((s) => s.name.includes('数学一'));
          setSchemeId(math1?.id ?? flat[0]?.id ?? null);
        })
        .catch(() => setSchemes([]));
    }
  }, [authed]);

  // 整卷训练：科目变化即拉套卷列表（年份倒序，仅含可做题）
  useEffect(() => {
    if (!authed || schemeId == null) return;
    setPapers(null);
    http
      .get<PaperRow[]>(`/api/v1/papers?schemeId=${schemeId}`)
      .then((p) => setPapers(Array.isArray(p) ? p : []))
      .catch(() => setPapers([]));
  }, [authed, schemeId]);

  async function startPaper(paperId: number) {
    setPaperBusy(true);
    try {
      const created = await http.post<{ sessionId: string }>('/api/v1/sessions', {
        mode: 'PAPER',
        paperId,
      });
      await http.post(`/api/v1/sessions/${created.sessionId}/start`);
      location.href = `/practice/${created.sessionId}`;
    } catch (e) {
      alert(e instanceof Error ? e.message : '开始失败，请稍后再试');
      setPaperBusy(false);
    }
  }

  const now = new Date();
  const greet =
    now.getHours() < 6 ? '夜深了' : now.getHours() < 12 ? '早上好' : now.getHours() < 18 ? '下午好' : '晚上好';
  const dateLine = `${now.getMonth() + 1}月${now.getDate()}日 ${['周日', '周一', '周二', '周三', '周四', '周五', '周六'][now.getDay()]}`;

  if (authed === null) {
    return (
      <main className="yx-page">
        <div className="yx-container yx-narrow" style={{ paddingTop: 32 }}>
          <CardSkeleton lines={3} />
        </div>
      </main>
    );
  }

  if (!authed) {
    return (
      <main className="yx-page">
        <div className="yx-container">
          <section className="yx-hero">
            <h1 className="yx-hero-mark yx-rise" style={d(0)}>
              研析
              <span className="seal" aria-hidden />
            </h1>
            <p className="yx-hero-tag yx-rise" style={d(90)}>
              以历年考研真题为核心的智能训练平台。原卷级题库、逐题批改反馈、SM-2 间隔复习与掌握度画像——把「做过的每一道真题」变成看得见的进步。
            </p>
            <div className="yx-hero-cta yx-rise" style={d(180)}>
              <Link href="/login" className="yx-btn yx-btn-primary yx-btn-lg">
                登录 / 注册
                <IconArrowRight size={16} />
              </Link>
              <Link href="/legal" className="yx-btn yx-btn-ghost yx-btn-lg">
                法律信息
              </Link>
            </div>

            {/* 界面示意（纯视觉预览，非真实数据） */}
            <div className="yx-rise" style={{ ...d(260), display: 'grid', justifyItems: 'center', gap: 8 }} aria-hidden>
              <div
                className="yx-card"
                style={{
                  width: 'min(680px, 100%)',
                  padding: '20px 24px',
                  display: 'grid',
                  gap: 14,
                  textAlign: 'left',
                  boxShadow: 'var(--yx-shadow-pop)',
                }}
              >
                <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
                  <span className="yx-qnum">第 3 题</span>
                  <span className="yx-badge">5 分</span>
                  <span style={{ marginLeft: 'auto', fontSize: 12, color: 'var(--yx-color-text-muted)' }}>
                    共 10 题 · 08:32
                  </span>
                </div>
                <div style={{ display: 'grid', gap: 8 }}>
                  <span style={{ height: 10, borderRadius: 5, background: 'var(--yx-color-bg-subtle)', width: '92%' }} />
                  <span style={{ height: 10, borderRadius: 5, background: 'var(--yx-color-bg-subtle)', width: '78%' }} />
                  <span style={{ height: 10, borderRadius: 5, background: 'var(--yx-color-bg-subtle)', width: '85%' }} />
                </div>
                <div style={{ display: 'grid', gap: 8 }}>
                  {['A', 'B', 'C'].map((k, i) => (
                    <div
                      key={k}
                      className={`yx-opt${i === 1 ? ' sel' : ''}`}
                      style={{ padding: '9px 14px', fontSize: 13, pointerEvents: 'none' }}
                    >
                      <span className="key" style={{ width: 22, height: 22, fontSize: 12 }}>
                        {k}
                      </span>
                      <span style={{ height: 8, borderRadius: 4, background: i === 1 ? 'transparent' : 'var(--yx-color-bg-subtle)', width: `${88 - i * 14}%` }} />
                    </div>
                  ))}
                </div>
              </div>
              <span style={{ fontSize: 12, color: 'var(--yx-color-text-muted)', marginTop: -6 }}>界面示意 · 以实际产品为准</span>
            </div>
          </section>

          <div className="yx-loop" aria-label="训练闭环">
            <span className="step">真题原卷</span>
            <span className="arrow">→</span>
            <span className="step">作答练习</span>
            <span className="arrow">→</span>
            <span className="step">即时批改</span>
            <span className="arrow">→</span>
            <span className="step">错题建档</span>
            <span className="arrow">→</span>
            <span className="step">SM-2 间隔复习</span>
            <span className="arrow">→</span>
            <span className="step">掌握度画像</span>
          </div>

          <section className="yx-section">
            <div className="yx-features">
              {ENTRIES.map((e, i) => (
                <div key={e.href} className="yx-card yx-feature" style={d(60 + i * 80)}>
                  <div className="f-icon">
                    <e.icon size={19} />
                  </div>
                  <div className="f-name">{e.name}</div>
                  <p className="f-desc">{e.desc}</p>
                </div>
              ))}
            </div>
          </section>

          <section className="yx-section" style={{ paddingBottom: '48px' }}>
            <div className="yx-card yx-card-pad" style={{ display: 'flex', gap: 16, alignItems: 'center', justifyContent: 'center', flexWrap: 'wrap' }}>
              <span style={{ fontSize: 14, color: 'var(--yx-color-text-muted)' }}>
                已内置数学（一/二/三）真题体系与考法标注，注册即可开始训练。
              </span>
              <Link href="/login" className="yx-btn yx-btn-subtle">
                开始使用
              </Link>
            </div>
          </section>
        </div>
      </main>
    );
  }

  async function startTraining() {
    setBusy(true);
    try {
      const created = await http.post<{ sessionId: string }>('/api/v1/sessions', { mode, schemeId });
      await http.post(`/api/v1/sessions/${created.sessionId}/start`);
      location.href = `/practice/${created.sessionId}`;
    } catch {
      setBusy(false);
    }
  }

  return (
    <main className="yx-page">
      <div className="yx-container">
        <div className="yx-pagehead">
          <div className="yx-greet-row">
            <div>
              <h1>{greet}，继续加油</h1>
              <p className="desc" style={{ marginTop: 2 }}>{dateLine} · 真题训练闭环从这里开始。</p>
            </div>
            <div className="yx-greet-stats">
              <span className="yx-greet-stat">
                <b>{overview?.totalQuestions ?? '—'}</b>累计做题
              </span>
              <span className="yx-greet-stat">
                <b>{overview ? `${Math.round(overview.accuracy * 100)}%` : '—'}</b>正确率
              </span>
              <span className="yx-greet-stat is-warm">
                <b>{overview?.todayReviewCount ?? '—'}</b>今日待复习
              </span>
            </div>
          </div>
        </div>

        <section className="yx-card yx-card-pad" aria-label="快速开始" style={{ display: 'flex', gap: 16, alignItems: 'center', flexWrap: 'wrap' }}>
          <div className="yx-seg" role="group" aria-label="训练模式">
            <button
              className={`yx-seg-btn${mode === 'SPECIAL' ? ' on' : ''}`}
              aria-pressed={mode === 'SPECIAL'}
              onClick={() => setMode('SPECIAL')}
            >
              专项训练
            </button>
            <button
              className={`yx-seg-btn${mode === 'CUSTOM' ? ' on' : ''}`}
              aria-pressed={mode === 'CUSTOM'}
              onClick={() => setMode('CUSTOM')}
            >
              自定义训练
            </button>
          </div>
          <label style={{ display: 'inline-flex', alignItems: 'center', gap: 8, fontSize: 13, color: 'var(--yx-color-text-muted)' }}>
            科目
            <select
              className="yx-select"
              style={{ width: 130 }}
              value={schemeId ?? ''}
              onChange={(e) => setSchemeId(Number(e.target.value))}
              aria-label="科目（按卷隔离）"
            >
              {schemes.map((s) => (
                <option key={s.id} value={s.id}>
                  {s.name}
                </option>
              ))}
            </select>
          </label>
          <button className="yx-btn yx-btn-primary" onClick={startTraining} disabled={busy || !schemeId}>
            {busy ? '创建中…' : '开始训练'}
            <IconArrowRight size={15} />
          </button>
          <span style={{ fontSize: 13, color: 'var(--yx-color-text-muted)' }}>
            只练所选科目的已发布真题——数一/数二/数三/408 互不混卷。
          </span>
        </section>

        {/* W1 整卷训练：科目跟随快速开始选择，套卷按年份倒序列出，点击整卷开练 */}
        <section className="yx-section" aria-label="整卷训练">
          <div className="yx-section-title">
            <h2>整卷训练</h2>
            <span className="sub">选一份完整试卷，按考试原顺序作答——阶段自测与考前模拟</span>
          </div>
          {papers === null ? (
            <RowSkeleton rows={2} />
          ) : papers.length === 0 ? (
            <div className="yx-card">
              <div className="yx-empty">
                <span className="glyph">卷</span>
                <span>该科目暂无可练套卷——真题卷宗正在补充中，稍后再来看看。</span>
              </div>
            </div>
          ) : (
            <div className="yx-paper-list">
              {papers.map((p, i) => (
                <button
                  key={p.id}
                  className="yx-paper-row"
                  style={d(60 + i * 60)}
                  disabled={paperBusy}
                  onClick={() => startPaper(p.id)}
                >
                  <span className="yx-paper-year">{String(p.year).slice(2)}</span>
                  <span className="info">
                    <span className="name">{p.name}</span>
                    <span className="meta">
                      {p.question_count} 题 · 卷面 {Math.round(p.total_score)} 分 · 按原卷顺序
                    </span>
                  </span>
                  <span className="arrow">
                    <IconArrowRight size={16} />
                  </span>
                </button>
              ))}
            </div>
          )}
        </section>

        <section className="yx-section" aria-label="功能入口">
          <div className="yx-features">
            {ENTRIES.map((e, i) => (
              <Link key={e.href} href={e.href} className="yx-tile" style={d(80 + i * 70)}>
                <span className="tile-icon">
                  <e.icon size={19} />
                </span>
                <span>
                  <span className="tile-name">{e.name}</span>
                  <div className="tile-desc">{e.desc}</div>
                </span>
                <span className="tile-arrow">
                  <IconArrowRight size={16} />
                </span>
              </Link>
            ))}
          </div>
        </section>

        <section className="yx-section" aria-label="最近训练">
          <div className="yx-section-title">
            <h2>最近训练</h2>
            <span className="sub">最近 10 次训练</span>
          </div>
          {sessions === null ? (
            <RowSkeleton rows={3} />
          ) : sessions.length === 0 ? (
            <div className="yx-card yx-card-pad">
              <div className="yx-empty">
                <span className="glyph">练</span>
                <span>还没有训练记录——点上方「开始训练」来第一组。</span>
              </div>
            </div>
          ) : (
            <div className="yx-card yx-card-pad">
              <div className="yx-rows">
                {sessions.map((s) => {
                  const st = STATUS_LABEL[s.status] ?? { label: s.status, cls: '' };
                  return (
                    <div key={s.sessionId} className="yx-row">
                      <span className="yx-badge">{MODE_LABEL[s.mode] ?? s.mode}</span>
                      <span className={`yx-badge ${st.cls}`}>{st.label}</span>
                      <span style={{ color: 'var(--yx-color-text-muted)' }}>{s.questionCount} 题</span>
                      <span className="actions">
                        {s.status !== 'SUBMITTED' && (
                          <Link href={`/practice/${s.sessionId}`} className="yx-btn yx-btn-subtle yx-btn-sm">
                            继续
                          </Link>
                        )}
                        <Link href={`/practice/${s.sessionId}/result`} className="yx-btn yx-btn-ghost yx-btn-sm">
                          结果
                        </Link>
                      </span>
                    </div>
                  );
                })}
              </div>
            </div>
          )}
        </section>

        <section className="yx-section" aria-label="复习提醒" style={{ marginBottom: '48px' }}>
          <Link href="/wrongbook" className="yx-tile yx-due">
            <span className="tile-icon">
              <IconClock size={19} />
            </span>
            <span>
              <span className="tile-name">今日待复习</span>
              <div className="tile-desc">错题按 SM-2 间隔（1/3/7/14/30 天）自动安排——去错题本看看今天有没有到期的。</div>
            </span>
            <span className="tile-arrow">
              <IconArrowRight size={16} />
            </span>
          </Link>
        </section>
      </div>
    </main>
  );
}
