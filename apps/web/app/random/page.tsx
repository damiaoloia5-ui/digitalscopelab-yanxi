'use client';

import { useEffect, useState } from 'react';
import { RequireAuth } from '../../components/require-auth';
import { http } from '../../lib/api';
import { IconArrowRight, IconShuffle } from '../../components/icons';

/** P5 随机训练配置页（指令 §14-15）：多维筛选 + 题型筛选 + 预览 + 反记忆 + 生成。 */
interface Preset {
  id: number;
  name: string;
  config: Record<string, unknown>;
}

interface QType {
  id: number;
  code: string;
  name: string;
}

export default function RandomPage() {
  const [schemes, setSchemes] = useState<{ id: number; name: string }[]>([]);
  const [schemeId, setSchemeId] = useState<number | null>(null);
  const [types, setTypes] = useState<QType[]>([]);
  const [typeIds, setTypeIds] = useState<number[]>([]);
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
    // 题型字典（过滤内部 E2E 夹具型）
    http.get<QType[]>('/api/v1/question-types')
      .then((ts) => setTypes(ts.filter((t) => !t.code.includes('E2E'))))
      .catch(() => {});
    http.get<Preset[]>('/api/v1/quiz/presets').then(setPresets).catch(() => {});
  }, []);

  function body() {
    return {
      schemeId, nodeId: null, patternId: null,
      questionTypeIds: typeIds.length > 0 ? typeIds : null,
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
    <RequireAuth>
      <main className="yx-page">
      <div className="yx-container yx-narrow">
        <div className="yx-pagehead">
          <div>
            <h1>随机训练</h1>
            <p className="desc">多维筛选 + 反记忆洗牌——从真题池里随机抽一组，防背题、防手熟。</p>
          </div>
        </div>

        <div className="yx-card yx-card-pad" style={{ display: 'grid', gap: 20 }}>
          <div className="yx-field">
            <label className="label" htmlFor="yx-scheme">
              考试方案
            </label>
            <select id="yx-scheme" className="yx-select" value={schemeId ?? ''} onChange={(e) => setSchemeId(Number(e.target.value))}>
              <option value="">选择方案</option>
              {schemes.map((s) => (
                <option key={s.id} value={s.id}>{s.name}</option>
              ))}
            </select>
          </div>

          <div className="yx-field">
            <span className="label">
              年份范围 · {yearFrom} – {yearTo}
            </span>
            <div style={{ display: 'flex', gap: 16, alignItems: 'center', paddingTop: 4 }}>
              <input type="range" min={2009} max={2026} value={yearFrom} onChange={(e) => setYearFrom(Number(e.target.value))} aria-label="起始年份" style={{ flex: 1 }} />
              <span style={{ fontSize: 13, color: 'var(--yx-color-text-muted)', fontVariantNumeric: 'tabular-nums' }}>–</span>
              <input type="range" min={2009} max={2026} value={yearTo} onChange={(e) => setYearTo(Number(e.target.value))} aria-label="结束年份" style={{ flex: 1 }} />
            </div>
          </div>

          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(200px, 1fr))', gap: 16 }}>
            <div className="yx-field">
              <label className="label" htmlFor="yx-count">
                题量
              </label>
              <select id="yx-count" className="yx-select" value={count} onChange={(e) => setCount(Number(e.target.value))}>
                {[5, 10, 20, 30].map((n) => <option key={n} value={n}>{n} 题</option>)}
              </select>
            </div>
            <div className="yx-field">
              <label className="label" htmlFor="yx-strategy">
                抽题策略
              </label>
              <select id="yx-strategy" className="yx-select" value={strategy} onChange={(e) => setStrategy(e.target.value)}>
                <option value="UNIFORM">全部随机</option>
                <option value="UNSEEN_FIRST">未做优先</option>
                <option value="WEAKNESS_BIASED">薄弱优先</option>
              </select>
            </div>
            <div className="yx-field">
              <label className="label" htmlFor="yx-feedback">
                反馈方式
              </label>
              <select id="yx-feedback" className="yx-select" value={feedbackPolicy} onChange={(e) => setFeedbackPolicy(e.target.value)}>
                <option value="IMMEDIATE">逐题反馈（练习）</option>
                <option value="AFTER_SUBMIT">交卷后反馈（模拟）</option>
              </select>
            </div>
          </div>

          <div className="yx-field">
            <span className="label">
              题型（不选=全部）{typeIds.length > 0 && <span style={{ color: 'var(--yx-color-primary)' }}>已选 {typeIds.length} 类</span>}
            </span>
            <div className="yx-chips" style={{ paddingTop: 4 }}>
              {types.map((t) => {
                const on = typeIds.includes(t.id);
                return (
                  <button
                    key={t.id}
                    type="button"
                    className={`yx-chip${on ? ' on' : ''}`}
                    onClick={() => setTypeIds(on ? typeIds.filter((x) => x !== t.id) : [...typeIds, t.id])}
                  >
                    {t.name}
                  </button>
                );
              })}
            </div>
          </div>

          <div className="yx-field">
            <span className="label">反记忆（防背题）</span>
            <div className="yx-chips" style={{ paddingTop: 4 }}>
              <label className={`yx-chip${shuffleOrder ? ' on' : ''}`} style={{ cursor: 'pointer' }}>
                <input type="checkbox" checked={shuffleOrder} onChange={(e) => setShuffleOrder(e.target.checked)} />
                打乱题目顺序
              </label>
              <label className={`yx-chip${shuffleOptions ? ' on' : ''}`} style={{ cursor: 'pointer' }}>
                <input type="checkbox" checked={shuffleOptions} onChange={(e) => setShuffleOptions(e.target.checked)} />
                安全打乱选项
              </label>
              <label className="yx-chip yx-chip-static" style={{ gap: 8 }}>
                排除近
                <input
                  size={2}
                  value={cooldownDays}
                  onChange={(e) => setCooldownDays(Number(e.target.value))}
                  aria-label="冷却天数"
                  style={{ width: 34, textAlign: 'center', border: 'none', background: 'transparent', font: 'inherit', color: 'inherit' }}
                />
                天做过的题
              </label>
            </div>
          </div>

          {preview && (
            <div className={`yx-alert ${preview.shortage ? 'is-warning' : 'is-success'}`} role="status">
              当前条件可选真题：{preview.poolSize} 题
              {preview.shortage ? '（不足所需题量——宁缺毋滥，不会重复填充）' : ''}
            </div>
          )}
          {msg && (
            <div className="yx-alert is-error" role="status">
              {msg}
            </div>
          )}

          <div style={{ display: 'flex', gap: 12, flexWrap: 'wrap' }}>
            <button className="yx-btn yx-btn-ghost" onClick={doPreview} disabled={!schemeId}>
              预览题池
            </button>
            <button className="yx-btn yx-btn-primary" onClick={generate} disabled={!schemeId}>
              <IconShuffle size={15} />
              生成训练
              <IconArrowRight size={14} />
            </button>
            <button className="yx-btn yx-btn-ghost" onClick={savePreset} disabled={!schemeId}>
              存为预设
            </button>
          </div>
        </div>

        {presets.length > 0 && (
          <section className="yx-section" aria-label="我的预设">
            <div className="yx-section-title">
              <h2>我的预设</h2>
              <span className="sub">点击可快速复用</span>
            </div>
            <div className="yx-card yx-card-pad">
              <div className="yx-rows">
                {presets.map((p) => (
                  <div key={p.id} className="yx-row">
                    <span>{p.name}</span>
                    <span className="actions">
                      <span style={{ fontSize: 12, color: 'var(--yx-color-text-muted)' }}>
                        {String(p.config?.count ?? '')} 题 · {String(p.config?.strategy ?? '')}
                      </span>
                    </span>
                  </div>
                ))}
              </div>
            </div>
          </section>
        )}
        <div style={{ height: 48 }} />
      </div>
    </main>
    </RequireAuth>
);
}
