'use client';

import { useEffect, useState } from 'react';
import { http } from '../../lib/api';

/** P5 随机训练配置页（指令 §14-15）：多维筛选 + 预览 + 反记忆 + 生成。 */
interface Preset {
  id: number;
  name: string;
  config: Record<string, unknown>;
}

export default function RandomPage() {
  const [schemes, setSchemes] = useState<{ id: number; name: string }[]>([]);
  const [schemeId, setSchemeId] = useState<number | null>(null);
  const [count, setCount] = useState(10);
  const [strategy, setStrategy] = useState('UNIFORM');
  const [shuffleOrder, setShuffleOrder] = useState(true);
  const [shuffleOptions, setShuffleOptions] = useState(true);
  const [cooldownDays, setCooldownDays] = useState(7);
  const [feedbackPolicy, setFeedbackPolicy] = useState('IMMEDIATE');
  const [yearFrom, setYearFrom] = useState(2009);
  const [yearTo, setYearTo] = useState(2026);
  const [preview, setPreview] = useState<{ poolSize: number; shortage: boolean } | null>(null);
  const [presets, setPresets] = useState<Preset[]>([]);
  const [msg, setMsg] = useState('');

  useEffect(() => {
    http.get<{ id: number; name: string }[]>('/api/v1/schemes').then(setSchemes).catch(() => {});
    http.get<Preset[]>('/api/v1/quiz/presets').then(setPresets).catch(() => {});
  }, []);

  function body() {
    return {
      schemeId, nodeId: null, patternId: null, questionTypeIds: null,
      yearFrom, yearTo, difficultyMin: null, difficultyMax: null,
      count, strategy, shuffleOrder, shuffleOptions, cooldownDays, feedbackPolicy,
      durationMinutes: null, seed: null,
    };
  }

  async function doPreview() {
    try {
      const p = await http.post<{ poolSize: number; shortage: boolean }>('/api/v1/quiz/preview', body());
      setPreview(p);
      setMsg('');
    } catch (e) {
      setMsg(e instanceof Error ? e.message : '预览失败');
    }
  }

  async function generate() {
    try {
      const r = await http.post<{ sessionId: number; seed: number; poolSize: number }>('/api/v1/quiz/generate', body());
      await http.post(`/api/v1/sessions/${r.sessionId}/start`);
      location.href = `/practice/${r.sessionId}`;
    } catch (e) {
      setMsg(e instanceof Error ? e.message : '生成失败');
    }
  }

  async function savePreset() {
    const name = prompt('预设名称');
    if (!name) return;
    try {
      await http.post(`/api/v1/quiz/presets?name=${encodeURIComponent(name)}`, body());
      const list = await http.get<Preset[]>('/api/v1/quiz/presets');
      setPresets(list);
      setMsg('预设已保存');
    } catch (e) {
      setMsg(e instanceof Error ? e.message : '保存失败');
    }
  }

  return (
    <main style={{ maxWidth: 640, margin: '0 auto', padding: 24, display: 'grid', gap: 12 }}>
      <h1>随机训练</h1>
      <label>
        考试方案
        <select value={schemeId ?? ''} onChange={(e) => setSchemeId(Number(e.target.value))}>
          <option value="">选择方案</option>
          {schemes.map((s) => (
            <option key={s.id} value={s.id}>{s.name}</option>
          ))}
        </select>
      </label>
      <label style={{ display: 'flex', gap: 8, alignItems: 'center' }}>
        年份 {yearFrom}–{yearTo}
        <input type="range" min={2009} max={2026} value={yearFrom} onChange={(e) => setYearFrom(Number(e.target.value))} />
        <input type="range" min={2009} max={2026} value={yearTo} onChange={(e) => setYearTo(Number(e.target.value))} />
      </label>
      <label>
        题量
        <select value={count} onChange={(e) => setCount(Number(e.target.value))}>
          {[5, 10, 20, 30].map((n) => <option key={n} value={n}>{n} 题</option>)}
        </select>
      </label>
      <label>
        策略
        <select value={strategy} onChange={(e) => setStrategy(e.target.value)}>
          <option value="UNIFORM">全部随机</option>
          <option value="UNSEEN_FIRST">未做优先</option>
          <option value="WEAKNESS_BIASED">薄弱优先</option>
        </select>
      </label>
      <label>反记忆
        <label><input type="checkbox" checked={shuffleOrder} onChange={(e) => setShuffleOrder(e.target.checked)} /> 打乱题目顺序</label>
        <label><input type="checkbox" checked={shuffleOptions} onChange={(e) => setShuffleOptions(e.target.checked)} /> 安全打乱选项</label>
        <label>排除近 <input size={2} value={cooldownDays} onChange={(e) => setCooldownDays(Number(e.target.value))} /> 天做过的题</label>
      </label>
      <label>
        反馈
        <select value={feedbackPolicy} onChange={(e) => setFeedbackPolicy(e.target.value)}>
          <option value="IMMEDIATE">逐题反馈（练习）</option>
          <option value="AFTER_SUBMIT">交卷后反馈（模拟）</option>
        </select>
      </label>
      {preview && (
        <p style={{ color: preview.shortage ? '#faad14' : '#52c41a' }}>
          当前条件可选真题：{preview.poolSize}{preview.shortage ? '（不足所需题量，不会重复填充）' : ''}
        </p>
      )}
      {msg && <p style={{ color: '#cf1322' }}>{msg}</p>}
      <div style={{ display: 'flex', gap: 8 }}>
        <button onClick={doPreview}>预览</button>
        <button onClick={generate} disabled={!schemeId}>生成训练</button>
        <button onClick={savePreset} disabled={!schemeId}>存为预设</button>
      </div>
      {presets.length > 0 && (
        <section>
          <h3>我的预设</h3>
          {presets.map((p) => <div key={p.id}>{p.name}</div>)}
        </section>
      )}
    </main>
  );
}
