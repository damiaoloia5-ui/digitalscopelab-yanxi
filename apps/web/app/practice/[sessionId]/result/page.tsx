'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { http } from '../../../../lib/api';
import { IconArrowRight } from '../../../../components/icons';

/** 结果页（P3：得分/正确率/用时/每题状态）。 */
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
};

export default function ResultPage({ params }: { params: Promise<{ sessionId: string }> }) {
  const [result, setResult] = useState<ResultView | null>(null);
  const [error, setError] = useState('');

  useEffect(() => {
    params.then(async (p) => {
      try {
        setResult(await http.get<ResultView>(`/api/v1/sessions/${p.sessionId}/result`));
      } catch (e) {
        setError(e instanceof Error ? e.message : '加载失败');
      }
    });
  }, [params]);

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

  return (
    <main className="yx-page">
      <div className="yx-container yx-narrow">
        <div className="yx-pagehead">
          <div>
            <h1>训练结果</h1>
            <p className="desc">会话 #{String(result.sessionId)}</p>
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
            <span className="sub">错题已自动进入错题本</span>
          </div>
          <div className="yx-card yx-card-pad">
            <table className="yx-datatable">
              <thead>
                <tr>
                  <th>题</th>
                  <th className="num">结果</th>
                  <th className="num">得分</th>
                  <th className="num">耗时</th>
                </tr>
              </thead>
              <tbody>
                {result.items.map((it, i) => {
                  const badge = RESULT_BADGE[it.result] ?? { label: it.result, cls: '' };
                  return (
                    <tr key={it.instanceId}>
                      <td>第 {i + 1} 题</td>
                      <td className="num">
                        <span className={`yx-badge ${badge.cls}`}>{badge.label}</span>
                      </td>
                      <td className="num">
                        {it.score} / {it.maxScore}
                      </td>
                      <td className="num">{it.timeSpentMs ? `${(it.timeSpentMs / 1000).toFixed(1)}s` : '—'}</td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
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
  );
}
