'use client';

import { RequireAuth } from '../../../../components/require-auth';

import React, { useEffect, useState } from 'react';
import Link from 'next/link';
import { http } from '../../../../lib/api';
import { BlockRenderer, type ContentBlock } from '@yanxi/ui/content-blocks';
import { IconArrowRight } from '../../../../components/icons';

/** 结果页（P3 + 大题对照自评：AI 未配置时的人工兜底闭环）。 */
interface ResultItem {
  instanceId: string;
  questionId: string;
  result: string;
  score: number;
  maxScore: number;
  timeSpentMs: number | null;
}

interface ResultView {
  sessionId: number;
  totalScore: number;
  durationSeconds: number | null;
  correctCount: number;
  wrongCount: number;
  ungradedCount: number;
  accuracy: number;
  items: ResultItem[];
}

const RESULT_BADGE: Record<string, { label: string; cls: string }> = {
  CORRECT: { label: '正确', cls: 'is-success' },
  WRONG: { label: '错误', cls: 'is-danger' },
  UNGRADED: { label: '待批改', cls: 'is-warning' },
  PARTIAL: { label: '半对', cls: 'is-warning' },
  NEEDS_RUBRIC: { label: '待自评', cls: 'is-warning' },
  PENDING_MANUAL: { label: '待自评', cls: 'is-warning' },
  PENDING_REVIEW: { label: '待自评', cls: 'is-warning' },
}

/** 可对照自评的状态：未批 + P9 主观批改的"待人工"态。 */
const SELFABLE = new Set(['UNGRADED', 'PARTIAL', 'NEEDS_RUBRIC', 'PENDING_MANUAL', 'PENDING_REVIEW']);

export default function ResultPage({ params }: { params: Promise<{ sessionId: string }> }) {
  const [result, setResult] = useState<ResultView | null>(null);
  const [error, setError] = useState('');
  const [selfOpen, setSelfOpen] = useState<string | null>(null);
  const [revealData, setRevealData] = useState<{
    userAnswer: unknown;
    correctAnswer: unknown;
    explanationBlocks: ContentBlock[];
  } | null>(null);
  const [selfBusy, setSelfBusy] = useState(false);
  const [explainOpen, setExplainOpen] = useState<string | null>(null);
  const [explainData, setExplainData] = useState<{
    stemBlocks: ContentBlock[];
    userAnswer: unknown;
    correctAnswer: unknown;
    explanationBlocks: ContentBlock[];
  } | null>(null);

  /** U4 展开某题完整解析（reveal 拿题干快照+答案+解析）。 */
  async function openExplain(sid: string, index: number, instanceId: string) {
    if (explainOpen === instanceId) { setExplainOpen(null); return; }
    setExplainOpen(instanceId);
    setExplainData(null);
    try {
      const r = await http.get<{
        correctAnswer: unknown;
        userAnswer: unknown;
        explanationBlocks: ContentBlock[];
      }>(`/api/v1/sessions/${sid}/questions/${index + 1}/reveal`);
      setExplainData({ stemBlocks: [], userAnswer: r.userAnswer, correctAnswer: r.correctAnswer, explanationBlocks: r.explanationBlocks ?? [] });
    } catch {
      setExplainData({ stemBlocks: [], userAnswer: null, correctAnswer: null, explanationBlocks: [] });
    }
  }

  useEffect(() => {
    params.then(async (p) => {
      try {
        setResult(await http.get<ResultView>(`/api/v1/sessions/${p.sessionId}/result`));
      } catch (e) {
        setError(e instanceof Error ? e.message : '加载失败');
      }
    });
  }, [params]);

  /** 展开某待批题的对照自评（reveal 下发 标准答案+解析+本人作答）。 */
  async function openSelf(sessionId: string, index: number, instanceId: string) {
    if (selfOpen === instanceId) {
      setSelfOpen(null);
      return;
    }
    setSelfOpen(instanceId);
    setRevealData(null);
    try {
      const r = await http.get<{
        correctAnswer: unknown;
        userAnswer: unknown;
        explanationBlocks: ContentBlock[];
      }>(`/api/v1/sessions/${sessionId}/questions/${index + 1}/reveal`);
      setRevealData({ userAnswer: r.userAnswer, correctAnswer: r.correctAnswer, explanationBlocks: r.explanationBlocks ?? [] });
    } catch {
      setRevealData({ userAnswer: null, correctAnswer: null, explanationBlocks: [] });
    }
  }

  async function submitSelf(sessionId: string, instanceId: string, grade: 'CORRECT' | 'PARTIAL' | 'WRONG') {
    setSelfBusy(true);
    try {
      const r = await http.post<{ score: number; sessionTotalScore: number }>(
        `/api/v1/sessions/${sessionId}/instances/${instanceId}/self-grade`,
        { result: grade },
      );
      setResult((prev) =>
        prev
          ? {
              ...prev,
              totalScore: r.sessionTotalScore,
              ungradedCount: Math.max(0, prev.ungradedCount - 1),
              correctCount: grade === 'CORRECT' ? prev.correctCount + 1 : prev.correctCount,
              wrongCount: grade === 'WRONG' ? prev.wrongCount + 1 : prev.wrongCount,
              items: prev.items.map((it) =>
                it.instanceId === instanceId
                  ? {
                      ...it,
                      result: grade,
                      score: r.score,
                    }
                  : it,
              ),
            }
          : prev,
      );
      setSelfOpen(null);
    } catch (e) {
      setError(e instanceof Error ? e.message : '自评失败');
    } finally {
      setSelfBusy(false);
    }
  }

  if (error) {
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
  if (!result) {
    return (
      <main className="yx-page">
        <div className="yx-loading" style={{ padding: 96 }}>
          <span className="yx-spin" /> 正在结算
        </div>
      </main>
    );
  }
  const sid = String(result.sessionId);

  return (
    <RequireAuth>
      <main className="yx-page">
      <div className="yx-container yx-narrow">
        <div className="yx-pagehead">
          <div>
            <h1>训练结果</h1>
            <p className="desc">训练编号 {sid}</p>
          </div>
        </div>

        <section className="yx-card yx-result-hero" aria-label="总览">
          <div className="big">{result.totalScore}</div>
          <div style={{ fontSize: 13, color: 'var(--yx-color-text-muted)' }}>总分</div>
          <div className="yx-result-stats" style={{ width: '100%', marginTop: 12 }}>
            <div className="yx-card yx-stat">
              <div className="label">正确率</div>
              <div className="value">{(result.accuracy * 100).toFixed(0)}%</div>
            </div>
            <div className="yx-card yx-stat">
              <div className="label">对 / 错 / 待批</div>
              <div className="value" style={{ fontSize: 22 }}>
                {result.correctCount} / {result.wrongCount} / {result.ungradedCount}
              </div>
            </div>
            <div className="yx-card yx-stat">
              <div className="label">用时</div>
              <div className="value" style={{ fontSize: 22 }}>
                {result.durationSeconds ? `${Math.floor(result.durationSeconds / 60)}′${result.durationSeconds % 60}″` : '—'}
              </div>
            </div>
          </div>
        </section>

        <section className="yx-section" aria-label="每题状态">
          <div className="yx-section-title">
            <h2>每题状态</h2>
            <span className="sub">错题自动进入错题本 · 待批题可对照答案自评</span>
          </div>
          <div className="yx-card yx-card-pad">
            <table className="yx-datatable">
              <thead>
                <tr>
                  <th>题</th>
                  <th className="num">结果</th>
                  <th className="num">得分</th>
                  <th className="num">耗时</th>
                  <th className="num">操作</th>
                </tr>
              </thead>
              <tbody>
                {result.items.map((it, i) => {
                  const badge = RESULT_BADGE[it.result] ?? { label: it.result, cls: '' };
                  const selfable = SELFABLE.has(it.result);
                  return (
                    <React.Fragment key={it.instanceId}>
                    <tr>
                      <td>第 {i + 1} 题</td>
                      <td className="num">
                        <span className={`yx-badge ${badge.cls}`}>{badge.label}</span>
                      </td>
                      <td className="num">
                        {it.score} / {it.maxScore}
                      </td>
                      <td className="num">{it.timeSpentMs ? `${(it.timeSpentMs / 1000).toFixed(1)}s` : '—'}</td>
                      <td className="num">
                        <button
                          className="yx-btn yx-btn-ghost yx-btn-sm"
                          style={{ marginRight: 6 }}
                          onClick={() => openExplain(sid, i, it.instanceId)}
                        >
                          {explainOpen === it.instanceId ? '收起解析' : '解析'}
                        </button>
                        {selfable && (
                          <button className="yx-btn yx-btn-subtle yx-btn-sm" onClick={() => openSelf(sid, i, it.instanceId)}>
                            {selfOpen === it.instanceId ? '收起' : '对照自评'}
                          </button>
                        )}
                      </td>
                    </tr>
                    {explainOpen === it.instanceId && (
                      <tr>
                        <td colSpan={5} style={{ padding: '0 12px 16px' }}>
                          <div style={{ background: 'var(--yx-color-bg-subtle)', borderRadius: 'var(--yx-radius-md)', padding: 16, display: 'grid', gap: 12 }}>
                            <div>
                              <div style={{ fontSize: 12, fontWeight: 700, color: 'var(--yx-color-text-muted)', marginBottom: 4 }}>我的答案</div>
                              <div style={{ fontSize: 14, color: 'var(--yx-color-text)' }}>
                                {explainData == null ? '加载中…' : explainData.userAnswer == null ? '（未作答）' : typeof explainData.userAnswer === 'string' ? explainData.userAnswer : JSON.stringify(explainData.userAnswer)}
                              </div>
                            </div>
                            <div>
                              <div style={{ fontSize: 12, fontWeight: 700, color: 'var(--yx-color-text-muted)', marginBottom: 4 }}>正确答案</div>
                              <div style={{ fontSize: 14, color: 'var(--yx-color-success)', fontWeight: 600 }}>
                                {explainData == null ? '加载中…' : explainData.correctAnswer == null ? '（暂无登记）' : typeof explainData.correctAnswer === 'string' ? explainData.correctAnswer : JSON.stringify(explainData.correctAnswer)}
                              </div>
                            </div>
                            {explainData != null && explainData.explanationBlocks != null && explainData.explanationBlocks.length > 0 && (
                              <div>
                                <div style={{ fontSize: 12, fontWeight: 700, color: 'var(--yx-color-text-muted)', marginBottom: 4 }}>解析</div>
                                <BlockRenderer blocks={explainData.explanationBlocks} />
                              </div>
                            )}
                          </div>
                        </td>
                      </tr>
                    )}
                    </React.Fragment>
                  );
                })}
              </tbody>
            </table>

            {selfOpen && (
              <div
                className="yx-card"
                style={{ marginTop: 14, padding: 16, background: 'var(--yx-color-bg-subtle)', display: 'grid', gap: 14 }}
                aria-label="对照自评"
              >
                <div>
                  <div style={{ fontSize: 13, fontWeight: 700, marginBottom: 6 }}>我的作答</div>
                  <div style={{ fontSize: 14, whiteSpace: 'pre-wrap', color: 'var(--yx-color-text)' }}>
                    {revealData == null
                      ? '加载中…'
                      : revealData.userAnswer == null
                        ? '（未作答）'
                        : typeof revealData.userAnswer === 'string'
                          ? revealData.userAnswer
                          : JSON.stringify(revealData.userAnswer)}
                  </div>
                </div>
                <div>
                  <div style={{ fontSize: 13, fontWeight: 700, marginBottom: 6 }}>标准答案</div>
                  <div style={{ fontSize: 14, color: 'var(--yx-color-text)' }}>
                    {revealData == null
                      ? '加载中…'
                      : revealData.correctAnswer == null
                        ? '（本题暂无登记答案）'
                        : typeof revealData.correctAnswer === 'string'
                          ? revealData.correctAnswer
                          : JSON.stringify(revealData.correctAnswer)}
                  </div>
                </div>
                {revealData != null && revealData.explanationBlocks != null && revealData.explanationBlocks.length > 0 && (
                  <div>
                    <div style={{ fontSize: 13, fontWeight: 700, marginBottom: 6 }}>解析</div>
                    <BlockRenderer blocks={revealData.explanationBlocks} />
                  </div>
                )}
                <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap', alignItems: 'center' }}>
                  <span style={{ fontSize: 13, color: 'var(--yx-color-text-muted)' }}>对照后自评：</span>
                  <button className="yx-btn yx-btn-sm" style={{ borderColor: 'var(--yx-color-success)', color: 'var(--yx-color-success)' }} disabled={selfBusy} onClick={() => submitSelf(sid, selfOpen, 'CORRECT')}>
                    做对了
                  </button>
                  <button className="yx-btn yx-btn-ghost yx-btn-sm" disabled={selfBusy} onClick={() => submitSelf(sid, selfOpen, 'PARTIAL')}>
                    半对
                  </button>
                  <button className="yx-btn yx-btn-ghost yx-btn-sm" style={{ borderColor: 'var(--yx-color-danger)', color: 'var(--yx-color-danger)' }} disabled={selfBusy} onClick={() => submitSelf(sid, selfOpen, 'WRONG')}>
                    做错了
                  </button>
                </div>
              </div>
            )}
          </div>
        </section>

        <div style={{ display: 'flex', gap: 12, margin: '32px 0 48px', flexWrap: 'wrap' }}>
          <Link href="/wrongbook" className="yx-btn yx-btn-primary">
            去错题本复习
            <IconArrowRight size={14} />
          </Link>
          <Link href="/" className="yx-btn yx-btn-ghost">
            返回首页
          </Link>
        </div>
      </div>
    </main>
    </RequireAuth>
);
}
