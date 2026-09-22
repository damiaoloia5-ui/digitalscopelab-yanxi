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
  instanceId: number;
  questionId: number;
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
  sessionId: number;
  status: string;
  questions: { instanceId: number; displayOrder: number; status: string }[];
}

export default function PracticePage({ params }: { params: Promise<{ sessionId: string }> }) {
  const [sessionId, setSessionId] = useState<number | null>(null);
  const [session, setSession] = useState<SessionDetail | null>(null);
  const [q, setQ] = useState<QuestionView | null>(null);
  const [order, setOrder] = useState(1);
  const [answer, setAnswer] = useState<string | null>(null);
  const [saveState, setSaveState] = useState<'idle' | 'saving' | 'saved'>('idle');
  const [error, setError] = useState('');
  const [prefs, setPrefs] = useState<ReadingPrefs | null>(null);
  const [formulaUrls, setFormulaUrls] = useState<Record<number, string>>({});
  const [originals, setOriginals] = useState<Attachment[]>([]);
  const enterAt = useRef<number>(Date.now());
  const dirty = useRef(false);

  useEffect(() => {
    setPrefs(loadPrefs());
    const onStorage = () => setPrefs(loadPrefs());
    window.addEventListener('storage', onStorage);
    return () => window.removeEventListener('storage', onStorage);
  }, []);

  useEffect(() => {
    params.then((p) => setSessionId(Number(p.sessionId)));
  }, [params]);

  const loadSession = useCallback(async (sid: number) => {
    const s = await http.get<SessionDetail>(`/api/v1/sessions/${sid}`);
    setSession(s);
    if (s.status === 'CREATED') {
      await http.post(`/api/v1/sessions/${sid}/start`);
    }
  }, []);

  const loadQuestion = useCallback(async (sid: number, ord: number) => {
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
    if (sessionId != null) void loadQuestion(sessionId, order);
  }, [sessionId, order, loadQuestion]);

  const save = useCallback(
    async (sid: number, instId: number, ans: string | null) => {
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
