'use client';

import { useCallback, useEffect, useRef, useState } from 'react';
import { http } from '../../../lib/api';
import { BlockRenderer, type ContentBlock } from '@yanxi/ui/content-blocks';
import { loadPrefs, savePrefs, type ReadingPrefs } from '../../../lib/prefs';

interface Attachment { id: number; kind: string; url: string; sourcePage: number | null; }

/**
 * 统一做题页（P3，26.1 /practice/[sessionId]）：
 * 左=题目（ContentBlock 渲染），右=题号导航/状态；自动保存（变更即存 + 15s 兜底），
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

  if (error && !q) return <main style={{ padding: 24 }}>{error}</main>;
  if (!q || !session) return <main style={{ padding: 24 }}>加载中…</main>;

  return (
    <main style={{ display: 'flex', gap: 16, padding: 16, maxWidth: 1100, margin: '0 auto' }}>
      <section style={{ flex: 1 }}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
          <strong>
            第 {q.displayOrder} 题（{q.scoreWeight} 分）
          </strong>
          <span>{saveState === 'saving' ? '保存中…' : saveState === 'saved' ? '已保存' : ''}</span>
        </div>
        {error && <p style={{ color: '#cf1322' }}>{error}</p>}
        {prefs && (
          <div style={{ display: 'flex', gap: 8, alignItems: 'center', padding: '6px 0', borderBottom: '1px solid #f0f0f0' }} role="toolbar" aria-label="阅读设置">
            <button
              aria-pressed={prefs.viewMode === 'modern'}
              onClick={() => setPrefs(updatePrefs(prefs, { viewMode: 'modern' }))}
            >
              现代排版
            </button>
            <button
              aria-pressed={prefs.viewMode === 'original'}
              onClick={() => setPrefs(updatePrefs(prefs, { viewMode: 'original' }))}
            >
              原题截图
            </button>
            <label style={{ marginLeft: 'auto', fontSize: 12 }}>
              字号
              <input
                type="range" min={12} max={24} step={1} value={prefs.fontSize}
                aria-label="字号"
                onChange={(e) => setPrefs(updatePrefs(prefs, { fontSize: Number(e.target.value) }))}
              />
              {prefs.fontSize}px
            </label>
            <label style={{ fontSize: 12 }}>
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
          <section aria-label="原题截图" style={{ padding: '12px 0' }}>
            {originals.length === 0 ? (
              <p>该题没有原始试卷截图（可能为人工录入题）。</p>
            ) : (
              originals.map((a) => (
                <figure key={a.id} style={{ margin: '8px 0' }}>
                  <img src={a.url} alt="原题截图" style={{ maxWidth: '100%', border: '1px solid #eee' }} />
                  {a.sourcePage != null && <figcaption style={{ fontSize: 12, color: '#888' }}>原卷第 {a.sourcePage} 页</figcaption>}
                </figure>
              ))
            )}
          </section>
        ) : (
          <BlockRenderer
            blocks={(q.snapshot.contentBlocks ?? []) as ContentBlock[]}
            config={{ formulaImageUrls: formulaUrls, fontSize: prefs?.fontSize, lineHeight: prefs?.lineHeight }}
          />
        )}
        {!q.snapshot.options && (
          <div style={{ marginTop: 12, display: 'grid', gap: 8 }}>
            <textarea
              aria-label="作答"
              rows={8}
              value={answer ?? ''}
              onChange={(e) => {
                setAnswer(e.target.value);
                dirty.current = true;
              }}
              placeholder="输入作答（支持 LaTeX：$...$），主观题可分步骤书写"
              style={{ padding: 10, border: '1px solid #d9d9d9', borderRadius: 6, fontFamily: 'inherit' }}
            />
            <div style={{ display: 'flex', gap: 8 }}>
              <button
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
              {hintText && <span style={{ fontSize: 12, color: '#888' }}>{hintText.slice(0, 120)}</span>}
            </div>
          </div>
        )}
        {q.snapshot.options && (
          <div style={{ display: 'grid', gap: 8, marginTop: 12 }}>
            {q.snapshot.options.map((opt) => (
              <button
                key={opt.key}
                onClick={() => choose(opt.key)}
                style={{
                  textAlign: 'left',
                  padding: 10,
                  border: answer === opt.key ? '2px solid #1677ff' : '1px solid #d9d9d9',
                  background: answer === opt.key ? '#e6f4ff' : '#fff',
                }}
              >
                <strong>{opt.key}.</strong> <span><BlockRenderer blocks={opt.blocks as ContentBlock[]} /></span>
              </button>
            ))}
          </div>
        )}
        {aiStatus && aiStatus.flags.AI_ENABLED && aiStatus.flags.AI_EXPLANATION_ENABLED ? (
          <div style={{ marginTop: 12, display: 'flex', gap: 8, alignItems: 'center' }}>
            <button disabled={aiBusy || !q.questionId} onClick={() => askExplain('CONCEPT')}>AI 讲解</button>
            <button disabled={aiBusy || !q.questionId} onClick={() => askExplain(answer ? 'WHY_WRONG' : 'WHY_CORRECT')}>
              {answer ? '为什么我错了' : '为什么是这个答案'}
            </button>
            {aiBusy && <span>AI 生成中…</span>}
          </div>
        ) : (
          <p style={{ marginTop: 12, fontSize: 12, color: '#999' }}>AI 功能暂未配置（可在设置中开启）</p>
        )}
        {aiPanel && (
          <section aria-label="AI 讲解" style={{ border: '1px solid #e6f4ff', background: '#f7fbff', borderRadius: 8, padding: 12, marginTop: 8 }}>
            {aiPanel}
          </section>
        )}
        <div style={{ display: 'flex', gap: 8, marginTop: 16 }}>
          <button disabled={order <= 1} onClick={() => setOrder(order - 1)}>
            上一题
          </button>
          <button disabled={order >= session.questions.length} onClick={() => setOrder(order + 1)}>
            下一题
          </button>
          <button onClick={submitPaper} style={{ marginLeft: 'auto' }}>
            交卷
          </button>
        </div>
      </section>
      <aside style={{ width: 220 }}>
        <h3>答题卡</h3>
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(5,1fr)', gap: 4 }}>
          {session.questions.map((item) => (
            <button
              key={item.instanceId}
              onClick={() => setOrder(item.displayOrder)}
              style={{
                padding: 6,
                border:
                  item.displayOrder === order ? '2px solid #1677ff' : '1px solid #d9d9d9',
                background:
                  item.status === 'ANSWERED' ? '#d9f7be' : '#fff',
              }}
            >
              {item.displayOrder}
            </button>
          ))}
        </div>
      </aside>
    </main>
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
