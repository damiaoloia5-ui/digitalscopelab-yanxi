'use client';

import { useEffect, useMemo, useState, type CSSProperties } from 'react';
import Link from 'next/link';
import { http } from '../lib/api';
import { CardSkeleton, RowSkeleton } from '../components/skeleton';
import {
  IconArrowRight,
  IconChart,
  IconClock,
  IconLayers,
  IconPhone,
  IconShuffle,
  IconWrongBook,
} from '../components/icons';
import { SchemePicker } from '../components/scheme-picker';
import { AppPromoCard } from '../components/app-entry';

/** 交错入场延迟工具（配合 .yx-rise） */
const d = (ms: number) => ({ '--d': `${ms}ms` }) as CSSProperties;

interface SessionSummary {
  sessionId: string;
  mode: string;
  status: string;
  questionCount: number;
}

interface DailyStat {
  stat_date: string;
  questions_count: number;
  correct_count: number;
  study_ms: number;
}

interface MasteryItem {
  kp_node_id: number;
  mastery_display: number;
  sample_count: number;
  name?: string;
}

interface Overview {
  totalQuestions: number;
  accuracy: number;
  todayReviewCount: number;
  recentDaily?: DailyStat[];
  masteryTop?: MasteryItem[];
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
  // 备考科目（选科）：用户在引导/设置里多选的方案 ID；空=未选科（全部科目）
  const [mySchemes, setMySchemes] = useState<number[]>([]);
  const [busy, setBusy] = useState(false);
  // W1 整卷训练：科目跟随快速开始的科目选择，套卷列表按科目拉取
  const [papers, setPapers] = useState<PaperRow[] | null>(null);
  const [paperBusy, setPaperBusy] = useState(false);
  // U8 新手引导：首次登录（无 yx_onboarded 标记）显示
  const [showOnboard, setShowOnboard] = useState(false);
  const dismissOnboard = () => {
    setShowOnboard(false);
    localStorage.setItem('yx_onboarded', '1');
  };
  // 手机端 App 引导横幅：新手引导之后再出现（避免两层引导叠加），可关闭
  const [showAppHint, setShowAppHint] = useState(false);
  const dismissAppHint = () => {
    setShowAppHint(false);
    localStorage.setItem('yx_app_hint_dismissed', '1');
  };

  useEffect(() => {
    if (authed && !localStorage.getItem('yx_onboarded')) {
      setShowOnboard(true);
    }
    if (
      authed &&
      localStorage.getItem('yx_onboarded') &&
      !localStorage.getItem('yx_app_hint_dismissed')
    ) {
      setShowAppHint(true);
    }
  }, [authed]);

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
      http
        .get<{ targetSchemeIds?: string[] }>('/api/v1/auth/me')
        .then((m) => setMySchemes((m.targetSchemeIds ?? []).map(Number)))
        .catch(() => setMySchemes([]));
      // 科目体系（按卷隔离 V763）：考试→方案；默认取用户备考科目第一项，未选科回退第一项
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
    }
  }, [authed]);

  // 备考科目（选科）变化（设置弹层/引导保存）→ 重取并重排默认科目
  useEffect(() => {
    const reload = () => {
      http
        .get<{ targetSchemeIds?: string[] }>('/api/v1/auth/me')
        .then((m) => setMySchemes((m.targetSchemeIds ?? []).map(Number)))
        .catch(() => {});
    };
    window.addEventListener('yx-schemes-changed', reload);
    return () => window.removeEventListener('yx-schemes-changed', reload);
  }, []);

  // 默认科目：用户备考科目第一项（存在于科目体系时）> 科目体系第一项
  useEffect(() => {
    if (schemes.length === 0) return;
    const pick = mySchemes.map((id) => schemes.find((s) => Number(s.id) === id)).find(Boolean);
    setSchemeId((prev) => prev ?? pick?.id ?? schemes[0]?.id ?? null);
  }, [schemes, mySchemes]);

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

  // 热力图数据（近 14 天，从 overview.recentDaily 构建）
  const heatmapData = useMemo(() => {
    const daily = overview?.recentDaily ?? [];
    const map = new Map(daily.map((d) => [d.stat_date.slice(0, 10), d.questions_count]));
    const cells: { date: string; count: number; level: number; today: boolean }[] = [];
    const todayStr = now.toISOString().slice(0, 10);
    for (let i = 13; i >= 0; i--) {
      const d = new Date(now);
      d.setDate(d.getDate() - i);
      const key = d.toISOString().slice(0, 10);
      const count = map.get(key) ?? 0;
      const level = count === 0 ? 0 : count < 5 ? 1 : count < 10 ? 2 : count < 20 ? 3 : 4;
      cells.push({ date: `${d.getMonth() + 1}/${d.getDate()}`, count, level, today: key === todayStr });
    }
    return cells;
  }, [overview, now]);

  // 连续学习天数（从热力图倒推）
  const streakDays = useMemo(() => {
    let streak = 0;
    for (let i = heatmapData.length - 1; i >= 0; i--) {
      if (heatmapData[i].count > 0) streak++;
      else break;
    }
    return streak;
  }, [heatmapData]);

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
              <Link href="/app" className="yx-btn yx-btn-ghost yx-btn-lg">
                <IconPhone size={16} />
                下载手机 App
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

          {/* 手机端 App 下载（可发现性：落地页独立区块 + 二维码引导） */}
          <section className="yx-section" aria-label="手机端 App">
            <div className="yx-section-title">
              <h2>手机端 App</h2>
              <span className="sub">真题训练装进口袋——通勤、排队、睡前都能刷</span>
            </div>
            <AppPromoCard />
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
        {/* U8 新手引导：首次登录显示 3 步浮层 */}
        {showOnboard && (
          <div className="yx-onboard-mask" onClick={() => dismissOnboard()}>
            <div className="yx-onboard" role="dialog" aria-label="快速上手" onClick={(e) => e.stopPropagation()}>
              <div style={{ fontSize: 22, fontWeight: 800, marginBottom: 6 }}>欢迎使用研析 👋</div>
              <div style={{ fontSize: 14, color: 'var(--yx-color-text-muted)', marginBottom: 18 }}>三步开始你的真题训练：</div>
              <div style={{ display: 'grid', gap: 12 }}>
                {[
                  { n: 1, t: '选科目', d: '在下方点选你备考的科目（可多选，随时可改）' },
                  { n: 2, t: '开始训练', d: '点击「开始训练」即可做题，支持公式渲染与原题截图' },
                  { n: 3, t: '看数据', d: '做完后在「学习数据」查看掌握度和薄弱知识点' },
                ].map((s) => (
                  <div key={s.n} style={{ display: 'flex', gap: 12, alignItems: 'flex-start' }}>
                    <span style={{ width: 28, height: 28, borderRadius: 14, background: 'var(--yx-color-primary)', color: 'var(--yx-color-on-primary)', display: 'grid', placeItems: 'center', fontSize: 13, fontWeight: 700, flexShrink: 0 }}>{s.n}</span>
                    <div>
                      <div style={{ fontSize: 14, fontWeight: 700 }}>{s.t}</div>
                      <div style={{ fontSize: 12.5, color: 'var(--yx-color-text-muted)' }}>{s.d}</div>
                    </div>
                  </div>
                ))}
              </div>
              {/* 选科（数据驱动：考试/方案来自科目体系，未来新增科目自动出现） */}
              <div style={{ marginTop: 14, padding: '12px 14px', background: 'var(--yx-color-bg-subtle)', borderRadius: 12 }}>
                <div style={{ fontSize: 12.5, fontWeight: 700, marginBottom: 8 }}>我的备考科目</div>
                <div style={{ maxHeight: 180, overflowY: 'auto', paddingRight: 4 }}>
                  <SchemePicker value={mySchemes} onChange={setMySchemes} />
                </div>
              </div>
              <button className="yx-btn yx-btn-primary" style={{ width: '100%', marginTop: 18 }} onClick={dismissOnboard}>
                开始训练
              </button>
              <button style={{ width: '100%', marginTop: 8, border: 0, background: 'none', font: 'inherit', fontSize: 13, color: 'var(--yx-color-text-muted)', cursor: 'pointer' }} onClick={dismissOnboard}>
                跳过
              </button>
            </div>
          </div>
        )}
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

        {/* 手机端 App 引导横幅（可关闭）：提示已登录用户下载手机版 */}
        {showAppHint && (
          <div className="yx-app-banner" role="status">
            <span className="yx-app-banner-icon">
              <IconPhone size={15} />
            </span>
            <span className="txt">
              <b>手机端 App 已上线</b>
              <span className="sep">·</span>
              同账号同数据——错题本、间隔复习装进口袋，碎片时间也能刷
            </span>
            <Link href="/app" className="yx-btn yx-btn-subtle yx-btn-sm">
              去下载
            </Link>
            <button className="yx-app-banner-close" aria-label="关闭引导" onClick={dismissAppHint}>
              ×
            </button>
          </div>
        )}

        {/* 今日学习 Bento 网格：目标进度 + 热力图 + 科目掌握度 + 考试倒计时 */}
        <div className="yx-bento" aria-label="今日学习概览">
          {/* 每日目标 + 进度环 */}
          <div className="yx-bento-card" style={d(0)}>
            <span className="yx-bento-label">今日目标</span>
            <div className="yx-bento-ring">
              <svg width="56" height="56" viewBox="0 0 56 56" aria-hidden>
                <circle cx="28" cy="28" r="24" fill="none" stroke="var(--yx-color-bg-subtle)" strokeWidth="6" />
                <circle
                  cx="28" cy="28" r="24" fill="none"
                  stroke="var(--yx-color-primary)" strokeWidth="6" strokeLinecap="round"
                  strokeDasharray={`${(Math.min(1, (overview?.totalQuestions ?? 0) / 10)) * 150.8} 150.8`}
                  transform="rotate(-90 28 28)"
                />
              </svg>
              <div>
                <div className="yx-bento-value" style={{ fontSize: 20 }}>{overview?.totalQuestions ?? 0}</div>
                <div className="yx-bento-sub">/ 10 题</div>
              </div>
            </div>
            <div className="yx-bento-sub">
              {overview && overview.totalQuestions >= 10
                ? '🎉 今日目标已达成'
                : overview && overview.totalQuestions > 0
                  ? `再做 ${10 - (overview.totalQuestions ?? 0)} 题达成今日目标`
                  : '开始今天的第一次训练吧'}
            </div>
          </div>

          {/* 连续学习 */}
          <div className="yx-bento-card" style={d(60)}>
            <span className="yx-bento-label">学习热力</span>
            <div>
              <span className="yx-streak-badge">
                <svg width="13" height="13" viewBox="0 0 24 24" fill="currentColor"><path d="M13.5.67s.74 2.65.74 4.8c0 2.06-1.35 3.73-3.41 3.73-2.07 0-3.63-1.67-3.63-3.73l.03-.36C5.21 7.51 4 10.62 4 14c0 4.42 3.58 8 8 8s8-3.58 8-8C20 8.61 17.41 3.8 13.5.67z"/></svg>
                {streakDays} 天
              </span>
            </div>
            <div className="yx-bento-sub">连续学习{streakDays > 0 ? `，坚持就是胜利` : '——今天开始第一课'}</div>
          </div>

          {/* 近 14 天热力图 */}
          <div className="yx-bento-card" style={{ ...d(120), gridColumn: 'span 2' }}>
            <span className="yx-bento-label">最近 14 天</span>
            <div className="yx-heatmap" aria-label="学习热力图">
              <div className="yx-heatmap-row">
                {heatmapData.slice(0, 7).map((c, i) => (
                  <div key={i} className={`yx-heatmap-cell${c.today ? ' today' : ''}`} data-lv={c.level} title={`${c.date}：${c.count} 题`} />
                ))}
              </div>
              <div className="yx-heatmap-row">
                {heatmapData.slice(7, 14).map((c, i) => (
                  <div key={i} className={`yx-heatmap-cell${c.today ? ' today' : ''}`} data-lv={c.level} title={`${c.date}：${c.count} 题`} />
                ))}
              </div>
            </div>
            <div className="yx-bento-sub">
              {heatmapData.filter(c => c.count > 0).length > 0
                ? `近两周有 ${heatmapData.filter(c => c.count > 0).length} 天在练习`
                : '最近两周暂无记录'}
            </div>
          </div>
        </div>

        {/* 科目掌握度速览 + 考试倒计时 */}
        <div className="yx-bento" style={{ marginBottom: 20 }} aria-label="掌握度与倒计时">
          {/* 科目掌握度 */}
          <div className="yx-bento-card" style={{ ...d(180), gridColumn: 'span 2' }}>
            <span className="yx-bento-label">科目掌握度</span>
            <div className="yx-subject-bars">
              {overview && overview.masteryTop && overview.masteryTop.length > 0 ? (
                overview.masteryTop.slice(0, 3).map((m, i) => (
                  <div key={m.kp_node_id} className="yx-subject-bar">
                    <span className="name">{m.name || `知识点 ${String(m.kp_node_id).slice(-4)}`}</span>
                    <span className="yx-bar">
                      <span
                        className="yx-bar-fill"
                        style={{
                          width: `${Math.min(100, m.mastery_display)}%`,
                          background: i === 0 ? 'var(--yx-color-success)' : i === 1 ? 'var(--yx-color-primary)' : 'var(--yx-color-warning)',
                        }}
                      />
                    </span>
                    <span className="pct">{Math.round(m.mastery_display)}%</span>
                  </div>
                ))
              ) : (
                <div className="yx-bento-sub">做多几组题后这里会出现你的知识点画像</div>
              )}
            </div>
          </div>

          {/* 考试倒计时 */}
          <div className="yx-bento-card" style={{ ...d(240), gridColumn: 'span 2', background: 'linear-gradient(135deg, color-mix(in srgb, var(--yx-color-primary) 6%, var(--yx-color-bg-card)), var(--yx-color-bg-card))' }}>
            <span className="yx-bento-label">距 2027 考研</span>
            <div className="yx-countdown-nums">
              {(() => {
                const exam = new Date('2026-12-26');
                const now = new Date();
                const diff = Math.max(0, Math.floor((exam.getTime() - now.getTime()) / 86400000));
                return (
                  <>
                    <div className="yx-countdown-num"><b>{Math.floor(diff / 100)}</b><span>百</span></div>
                    <div className="yx-countdown-num"><b>{Math.floor((diff % 100) / 10)}</b><span>十</span></div>
                    <div className="yx-countdown-num"><b>{diff % 10}</b><span>天</span></div>
                  </>
                );
              })()}
            </div>
            <div className="yx-bento-sub">每天一组真题，考场从容不迫。</div>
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
              {/* 备考科目排前（数据驱动，无硬编码科目表） */}
              {[...schemes]
                .sort(
                  (a, b) =>
                    Number(mySchemes.includes(Number(b.id))) - Number(mySchemes.includes(Number(a.id))),
                )
                .map((s) => (
                  <option key={s.id} value={s.id}>
                    {mySchemes.includes(Number(s.id)) ? '★ ' : ''}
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
            只练所选科目的已发布真题——不同科目互不混卷。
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
                <span>该科目暂无可练套卷——真题卷宗正在补充中。</span>
                <Link href="/random" className="yx-btn yx-btn-subtle yx-btn-sm" style={{ marginTop: 10 }}>去随机训练试试</Link>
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
            {/* 手机端 App 入口（可发现性：与功能入口同级展示） */}
            <Link
              href="/app"
              className="yx-tile yx-tile-app"
              style={d(80 + ENTRIES.length * 70)}
            >
              <span className="tile-icon">
                <IconPhone size={19} />
              </span>
              <span>
                <span className="tile-name">手机端 App</span>
                <div className="tile-desc">同账号数据同步——通勤、排队、睡前随时刷</div>
              </span>
              <span className="tile-arrow">
                <IconArrowRight size={16} />
              </span>
            </Link>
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
