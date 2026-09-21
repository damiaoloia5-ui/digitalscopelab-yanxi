'use client';

import { useEffect, useState } from 'react';
import { http } from '../../../../lib/api';

/** 结果页（P3：得分/正确率/用时/每题状态）。 */
interface ResultItem {
  instanceId: number;
  questionId: number;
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

const COLOR: Record<string, string> = { CORRECT: '#52c41a', WRONG: '#ff4d4f', UNGRADED: '#faad14' };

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

  if (error) return <main style={{ padding: 24 }}>{error}</main>;
  if (!result) return <main style={{ padding: 24 }}>加载中…</main>;

  return (
    <main style={{ maxWidth: 720, margin: '0 auto', padding: 24, display: 'grid', gap: 16 }}>
      <h1>训练结果</h1>
      <section style={{ display: 'flex', gap: 24 }}>
        <div>
          <div style={{ fontSize: 32, fontWeight: 700 }}>{result.totalScore}</div>
          <div>总分</div>
        </div>
        <div>
          <div style={{ fontSize: 32, fontWeight: 700 }}>
            {(result.accuracy * 100).toFixed(0)}%
          </div>
          <div>正确率</div>
        </div>
        <div>
          <div style={{ fontSize: 32, fontWeight: 700 }}>
            {result.durationSeconds ? `${Math.floor(result.durationSeconds / 60)}′${result.durationSeconds % 60}″` : '-'}
          </div>
          <div>用时</div>
        </div>
      </section>
      <section>
        <h2>每题状态</h2>
        <table>
          <thead>
            <tr>
              <th>题</th>
              <th>结果</th>
              <th>得分</th>
              <th>耗时</th>
            </tr>
          </thead>
          <tbody>
            {result.items.map((it, i) => (
              <tr key={it.instanceId}>
                <td>{i + 1}</td>
                <td style={{ color: COLOR[it.result] ?? '#999' }}>{it.result}</td>
                <td>
                  {it.score} / {it.maxScore}
                </td>
                <td>{it.timeSpentMs ? `${(it.timeSpentMs / 1000).toFixed(1)}s` : '-'}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </section>
      <a href="/">返回首页</a>
    </main>
  );
}
