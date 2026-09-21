'use client';

import { useCallback, useEffect, useRef, useState } from 'react';
import { http } from '../../../lib/api';
import { BlockRenderer, type ContentBlock } from '@yanxi/ui/content-blocks';

/**
 * 统一做题页（P3，26.1 /practice/[sessionId]）：
 * 左=题目（ContentBlock 渲染），右=题号导航/状态；自动保存（变更即存 + 15s 兜底），
 * clientOpId 幂等；刷新重进不丢作答（savedAnswer 回填）。
 */


interface QuestionView {
  instanceId: number;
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
  const enterAt = useRef<number>(Date.now());
  const dirty = useRef(false);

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
        <div style={{ display: 'flex', justifyContent: 'space-between' }}>
          <strong>
            第 {q.displayOrder} 题（{q.scoreWeight} 分）
          </strong>
          <span>{saveState === 'saving' ? '保存中…' : saveState === 'saved' ? '已保存' : ''}</span>
        </div>
        {error && <p style={{ color: '#cf1322' }}>{error}</p>}
        <BlockRenderer blocks={(q.snapshot.contentBlocks ?? []) as ContentBlock[]} />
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
