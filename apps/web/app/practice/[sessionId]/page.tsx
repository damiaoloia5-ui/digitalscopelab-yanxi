'use client';

import { RequireAuth } from '../../../components/require-auth';

import { useCallback, useEffect, useRef, useState } from 'react';
import { http } from '../../../lib/api';
import { BlockRenderer, type ContentBlock } from '@yanxi/ui/content-blocks';
import { loadPrefs, savePrefs, type ReadingPrefs } from '../../../lib/prefs';
import { IconArrowRight, IconCheck, IconSpark } from '../../../components/icons';

interface Attachment { id: number; kind: string; url: string; sourcePage: number | null; }

/**
 * 统一做题页（P3，26.1 /practice/[sessionId]）：
 * 左=题目（ContentBlock 渲染），右=答题卡；自动保存（变更即存 + 15s 兜底），
 * clientOpId 幂等；刷新重进不丢作答（savedAnswer 回填）。
 */


interface QuestionView {
  instanceId: string;
  questionId: string;
  displayOrder: number;
  scoreWeight: number;
  status: string;
  optionPermutation: string | null;
  snapshot: {
    contentBlocks?: ContentBlock[];
    options?: { key: string; blocks: ContentBlock[] }[];
    stemText?: string;
  };
  savedAnswer?: string | null;
}

interface SessionDetail {
  sessionId: string;
  status: string;
  questions: { instanceId: string; displayOrder: number; status: string }[];
}

export default function PracticePage({ params }: { params: Promise<{ sessionId: string }> }) {
  const [sessionId, setSessionId] = useState<string | null>(null);
  const [session, setSession] = useState<SessionDetail | null>(null);
  const [q, setQ] = useState<QuestionView | null>(null);
  const [order, setOrder] = useState(1);
  const [answer, setAnswer] = useState<string | null>(null);
  const [saveState, setSaveState] = useState<'idle' | 'saving' | 'saved'>('idle');
  const [error, setError] = useState('');
  const [prefs, setPrefs] = useState<ReadingPrefs | null>(null);
  const [formulaUrls, setFormulaUrls] = useState<Record<number, string>>({});
  const [originals, setOriginals] = useState<Attachment[]>([]);
  const [aiStatus, setAiStatus] = useState<{ flags: Record<string, boolean>; realProviderConfigured: boolean } | null>(null);
  const [aiPanel, setAiPanel] = useState<string | null>(null);
  const [aiBusy, setAiBusy] = useState(false);
  const [hintLevel, setHintLevel] = useState(0);
  const [hintText, setHintText] = useState('');
  const enterAt = useRef<number>(Date.now());
  const dirty = useRef(false);

  useEffect(() => {
    setPrefs(loadPrefs());
    http.get<{ flags: Record<string, boolean>; realProviderConfigured: boolean }>('/api/v1/ai/status')
      .then(setAiStatus)
      .catch(() => setAiStatus(null));
    const onStorage = () => setPrefs(loadPrefs());
    window.addEventListener('storage', onStorage);
    return () => window.removeEventListener('storage', onStorage);
  }, []);

  useEffect(() => {
    // ID 保真：雪花 ID 超 JS 安全整数——保持字符串，禁止 Number()（UI 检验实测精度缺陷）
    params.then((p) => setSessionId(p.sessionId));
  }, [params]);

  const loadSession = useCallback(async (sid: string) => {
    let s = await http.get<SessionDetail>(`/api/v1/sessions/${sid}`);
    if (s.status === 'CREATED') {
      // 直接进入 CREATED 会话（继续链接/刷新）：启动后回读——并行 questionAt 会因
      // 状态未变 RUNNING 报「不可继续作答」（UI 检验实测竞态）
      await http.post(`/api/v1/sessions/${sid}/start`);
      s = await http.get<SessionDetail>(`/api/v1/sessions/${sid}`);
    }
    setSession(s);
  }, []);

  const loadQuestion = useCallback(async (sid: string, ord: number) => {
    try {
      const view = await http.get<QuestionView>(`/api/v1/sessions/${sid}/questions/${ord}`);
      setQ(view);
      setAnswer(view.savedAnswer ?? null);
      dirty.current = false;
      enterAt.current = Date.now();
      setError('');
      // P7：SUSPECT/FAILED 公式原图预取（15.4 内嵌） + 原题截图附件
      const fids = collectFallbackIds(view.snapshot);
      if (view.questionId && fids.length > 0) {
        Promise.all(
          fids.map(async (fid) => {
            try {
              const r = await http.get<{ url: string }>(
                `/api/v1/questions/${view.questionId}/formula-image/${fid}`);
              return [fid, r.url] as const;
            } catch {
              return null;
            }
          }),
        ).then((pairs) => {
          setFormulaUrls(Object.fromEntries(pairs.filter((x): x is [number, string] => x !== null)));
        });
      } else {
        setFormulaUrls({});
      }
      if (view.questionId) {
        http.get<Attachment[]>(`/api/v1/questions/${view.questionId}/attachments?kind=ORIGINAL_CROP`)
          .then(setOriginals)
          .catch(() => setOriginals([]));
      }
    } catch (e) {
      setError(e instanceof Error ? e.message : '加载失败');
    }
  }, []);

  useEffect(() => {
    if (sessionId != null) void loadSession(sessionId);
  }, [sessionId, loadSession]);

  useEffect(() => {
    const active = session == null || session.status === 'RUNNING' || session.status === 'PAUSED';
    if (sessionId != null && session != null && active) void loadQuestion(sessionId, order);
  }, [sessionId, order, session, loadQuestion]);

  const save = useCallback(
    async (sid: string, instId: string, ans: string | null) => {
      if (ans == null) return;
      setSaveState('saving');
      try {
        await http.post(`/api/v1/sessions/${sid}/answers`, {
          instanceId: instId,
          answer: ans,
          dwellMs: Date.now() - enterAt.current,
          clientOpId: `web-${instId}-${Date.now()}`,
        });
        dirty.current = false;
        setSaveState('saved');
      } catch (e) {
        setError(e instanceof Error ? e.message : '保存失败');
        setSaveState('idle');
      }
    },
    [],
  );

  // 15s 兜底自动保存（变更触发的保存在选择处立即执行）
  useEffect(() => {
    const t = setInterval(() => {
      if (sessionId != null && q != null && dirty.current) {
        void save(sessionId, q.instanceId, answer);
      }
    }, 15000);
    return () => clearInterval(t);
  }, [sessionId, q, answer, save]);

  async function choose(key: string) {
    if (q == null || sessionId == null) return;
    setAnswer(key);
    dirty.current = true;
    await save(sessionId, q.instanceId, key);
  }

  async function askExplain(kind: string) {
    if (!q?.questionId) return;
    setAiBusy(true);
    setAiPanel(null);
    try {
      const r = await http.post<{ structured: { explanation?: string; keySteps?: string[] }; mock: boolean }>(
        `/api/v1/questions/${q.questionId}/explain`,
        { kind, userAnswer: answer ?? undefined },
      );
      const body = r.structured?.explanation ?? '（无内容）';
      const steps = (r.structured?.keySteps ?? []).map((st, i) => `${i + 1}. ${st}`).join('\n');
      const prefix = r.mock ? '【MOCK 输出】\n' : '';
      const stepsBlock = steps ? `\n\n${steps}` : '';
      setAiPanel(`${prefix}${body}${stepsBlock}`);
    } catch (e) {
      setAiPanel(`AI 讲解不可用：${e instanceof Error ? e.message : '未知错误'}`);
    } finally {
      setAiBusy(false);
    }
  }

  async function submitPaper() {
    if (sessionId == null) return;
    if (dirty.current && q != null && answer != null) await save(sessionId, q.instanceId, answer);
    await http.post(`/api/v1/sessions/${sessionId}/submit`);
    location.href = `/practice/${sessionId}/result`;
  }

  if (error && !q) {
    return (
              <main className="yx-page">
        <div className="yx-container">
          <div className="yx-alert is-error" role="alert" style={{ margin: '32px 0' }}>
            {error}
          </div>
        </div>
      </main>
    );
  }
  if (!q || !session) {
    return (
      <main className="yx-page">
        <div className="yx-loading" style={{ padding: 96 }}>
          <span className="yx-spin" /> 正在加载题目
        </div>
      </main>
    );
  }

  return (
    <RequireAuth>
      <main className="yx-page">
      <div className="yx-container">
        <div className="yx-practice">
          <section className="yx-card yx-qcard">
            <div className="yx-qhead">
              <span className="yx-qnum">第 {q.displayOrder} 题</span>
              <span className="yx-badge">{q.scoreWeight} 分</span>
              {session.questions.length > 0 && (
                <span style={{ fontSize: 13, color: 'var(--yx-color-text-muted)', fontVariantNumeric: 'tabular-nums' }}>
                  共 {session.questions.length} 题
                </span>
              )}
              <span className="save-state" role="status">
                {saveState === 'saving' && (
                  <>
                    <span className="yx-spin" style={{ width: 13, height: 13, borderWidth: 1.5 }} /> 保存中
                  </>
                )}
                {saveState === 'saved' && (
                  <>
                    <IconCheck size={13} /> 已保存
                  </>
                )}
              </span>
            </div>

            {error && (
              <div className="yx-alert is-error" role="alert" style={{ marginTop: 12 }}>
                {error}
              </div>
            )}

            {prefs && (
              <div className="yx-toolbar" role="toolbar" aria-label="阅读设置">
                <div className="yx-seg">
                  <button
                    className={`yx-seg-btn${prefs.viewMode === 'modern' ? ' on' : ''}`}
                    aria-pressed={prefs.viewMode === 'modern'}
                    onClick={() => setPrefs(updatePrefs(prefs, { viewMode: 'modern' }))}
                  >
                    现代排版
                  </button>
                  <button
                    className={`yx-seg-btn${prefs.viewMode === 'original' ? ' on' : ''}`}
                    aria-pressed={prefs.viewMode === 'original'}
                    onClick={() => setPrefs(updatePrefs(prefs, { viewMode: 'original' }))}
                  >
                    原题截图
                  </button>
                </div>
                <label className="spacer">
                  字号
                  <input
                    type="range" min={12} max={24} step={1} value={prefs.fontSize}
                    aria-label="字号"
                    onChange={(e) => setPrefs(updatePrefs(prefs, { fontSize: Number(e.target.value) }))}
                  />
                  {prefs.fontSize}px
                </label>
                <label>
                  行距
                  <input
                    type="range" min={1.3} max={2.4} step={0.1} value={prefs.lineHeight}
                    aria-label="行距"
                    onChange={(e) => setPrefs(updatePrefs(prefs, { lineHeight: Number(e.target.value) }))}
                  />
                  {prefs.lineHeight.toFixed(1)}
                </label>
              </div>
            )}

            {prefs?.viewMode === 'original' ? (
              <section aria-label="原题截图" className="yx-qbody">
                {originals.length === 0 ? (
                  <div className="yx-empty">
                    <span className="glyph">卷</span>
                    <span>该题没有原始试卷截图（可能为人工录入题）。</span>
                  </div>
                ) : (
                  originals.map((a) => (
                    <figure key={a.id} style={{ margin: '8px 0' }}>
                      <img src={a.url} alt="原题截图" style={{ maxWidth: '100%' }} />
                      {a.sourcePage != null && (
                        <figcaption style={{ fontSize: 12, color: 'var(--yx-color-text-muted)', marginTop: 4 }}>
                          原卷第 {a.sourcePage} 页
                        </figcaption>
                      )}
                    </figure>
                  ))
                )}
              </section>
            ) : (
              <div
                className="yx-qbody"
                style={prefs ? { fontSize: prefs.fontSize, lineHeight: prefs.lineHeight } : undefined}
              >
                <BlockRenderer
                  blocks={(q.snapshot.contentBlocks ?? []) as ContentBlock[]}
                  config={{
                    formulaImageUrls: formulaUrls,
                    fontSize: prefs?.fontSize,
                    lineHeight: prefs?.lineHeight,
                    // 内容图（公式保真截图等）：storageKey → 公开只读端点相对 URL
                    resolveImageUrl: (key: string) => `/api/v1/content-images/${key}`,
                  }}
                />
              </div>
            )}

            {!q.snapshot.options && (
              <div style={{ display: 'grid', gap: 12 }}>
                <textarea
                  className="yx-textarea"
                  aria-label="作答"
                  rows={8}
                  value={answer ?? ''}
                  onChange={(e) => {
                    setAnswer(e.target.value);
                    dirty.current = true;
                  }}
                  placeholder="输入作答（支持 LaTeX：$...$），主观题可分步骤书写"
                />
                <div style={{ display: 'flex', gap: 10, alignItems: 'center', flexWrap: 'wrap' }}>
                  <button
                    className="yx-btn yx-btn-ghost yx-btn-sm"
                    onClick={async () => {
                      if (!q.questionId) return;
                      setHintLevel((lv) => lv + 1);
                      try {
                        const h = await http.post<{ contentBlocks: unknown }>(
                          `/api/v1/questions/${q.questionId}/hint`,
                          { level: hintLevel + 1, attemptId: undefined },
                        );
                        setHintText(String(h.contentBlocks));
                      } catch (e) {
                        setHintText(e instanceof Error ? e.message : '提示不可用');
                      }
                    }}
                  >
                    提示 L{hintLevel + 1}
                  </button>
                  {hintText && (
                    <span style={{ fontSize: 12, color: 'var(--yx-color-text-muted)', maxWidth: 480 }}>{hintText.slice(0, 120)}</span>
                  )}
                </div>
              </div>
            )}

            {q.snapshot.options && (
              <div className="yx-opts" role="group" aria-label="选项">
                {q.snapshot.options.map((opt) => (
                  <button
                    key={opt.key}
                    className={`yx-opt${answer === opt.key ? ' sel' : ''}`}
                    onClick={() => choose(opt.key)}
                    aria-pressed={answer === opt.key}
                  >
                    <span className="key">{opt.key}</span>
                    <span style={{ minWidth: 0 }}>
                      <BlockRenderer blocks={opt.blocks as ContentBlock[]} />
                    </span>
                  </button>
                ))}
              </div>
            )}

            {aiStatus && aiStatus.flags.AI_ENABLED && aiStatus.flags.AI_EXPLANATION_ENABLED ? (
              <div style={{ display: 'flex', gap: 10, alignItems: 'center', marginTop: 16, flexWrap: 'wrap' }}>
                <button className="yx-btn yx-btn-subtle yx-btn-sm" disabled={aiBusy || !q.questionId} onClick={() => askExplain('CONCEPT')}>
                  <IconSpark size={14} />
                  AI 讲解
                </button>
                <button
                  className="yx-btn yx-btn-ghost yx-btn-sm"
                  disabled={aiBusy || !q.questionId}
                  onClick={() => askExplain(answer ? 'WHY_WRONG' : 'WHY_CORRECT')}
                >
                  {answer ? '为什么我错了' : '为什么是这个答案'}
                </button>
                {aiBusy && (
                  <span style={{ fontSize: 13, color: 'var(--yx-color-text-muted)', display: 'inline-flex', gap: 8, alignItems: 'center' }}>
                    <span className="yx-spin" style={{ width: 13, height: 13, borderWidth: 1.5 }} /> AI 生成中
                  </span>
                )}
              </div>
            ) : (
              <p style={{ marginTop: 16, fontSize: 12, color: 'var(--yx-color-text-muted)' }}>
                AI 讲解功能即将上线，敬请期待
              </p>
            )}

            {aiPanel && (
              <section
                aria-label="AI 讲解"
                className="yx-card"
                style={{ marginTop: 12, padding: 16, background: 'var(--yx-color-info-subtle)', borderColor: 'color-mix(in srgb, var(--yx-color-info) 22%, transparent)', whiteSpace: 'pre-wrap', fontSize: 14, lineHeight: 1.75 }}
              >
                {aiPanel}
              </section>
            )}

            <div className="yx-qfoot">
              <button className="yx-btn yx-btn-ghost" disabled={order <= 1} onClick={() => setOrder(order - 1)}>
                上一题
              </button>
              <button className="yx-btn yx-btn-ghost" disabled={order >= session.questions.length} onClick={() => setOrder(order + 1)}>
                下一题
                <IconArrowRight size={14} />
              </button>
              <span className="grow" />
              <button className="yx-btn yx-btn-primary" onClick={submitPaper}>
                交卷
              </button>
            </div>
          </section>

          <aside className="yx-card yx-anside" aria-label="答题卡">
            <h3>答题卡</h3>
            <div className="yx-ansgrid">
              {session.questions.map((item) => (
                <button
                  key={item.instanceId}
                  className={`yx-ans${item.status === 'ANSWERED' ? ' answered' : ''}${item.displayOrder === order ? ' current' : ''}`}
                  onClick={() => setOrder(item.displayOrder)}
                  aria-label={`第 ${item.displayOrder} 题${item.status === 'ANSWERED' ? '（已答）' : ''}`}
                >
                  {item.displayOrder}
                </button>
              ))}
            </div>
            <div className="yx-legend">
              <span>
                <span className="dot current" /> 当前
              </span>
              <span>
                <span className="dot answered" /> 已答
              </span>
              <span>
                <span className="dot" /> 未答
              </span>
            </div>
          </aside>
        </div>
      </div>
    </main>
    </RequireAuth>
);
}

function collectFallbackIds(snapshot: QuestionView['snapshot'] | undefined): number[] {
  const out = new Set<number>();
  function walk(blocks: unknown): void {
    if (Array.isArray(blocks)) {
      for (const b of blocks) {
        if (b && typeof b === 'object') {
          const m = b as Record<string, unknown>;
          if (m.type === 'latex' && typeof m.fallbackFormulaId === 'number') out.add(m.fallbackFormulaId);
          walk(m.blocks);
        }
      }
    }
  }
  if (snapshot) {
    walk(snapshot.contentBlocks);
    walk(snapshot.options);
  }
  return [...out];
}

function updatePrefs(prev: ReadingPrefs, patch: Partial<ReadingPrefs>): ReadingPrefs {
  const next = { ...prev, ...patch };
  savePrefs(next);
  return next;
}
