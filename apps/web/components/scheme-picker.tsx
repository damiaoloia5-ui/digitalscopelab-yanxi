'use client';

import { useEffect, useState } from 'react';
import { http } from '../lib/api';

export interface SchemeOption {
  id: number;
  name: string;
  examName: string;
}

/**
 * 备考科目选科器（数据驱动——考试/方案全部来自 /exams，未来加科目零改动）。
 * - 按考试分组展示方案 chips（如「数学」下数一/二/三、「计算机…综合」下 408）；
 * - 点击即调 PATCH /me/schemes 持久化（服务端过滤非法/停用 ID）；
 * - 保存成功后广播 yx-schemes-changed，首页等处据此重排默认科目。
 */
export function SchemePicker({
  value,
  onChange,
  compact = false,
}: {
  value: number[];
  onChange: (next: number[]) => void;
  compact?: boolean;
}) {
  const [groups, setGroups] = useState<{ exam: string; schemes: SchemeOption[] }[]>([]);
  const [busyId, setBusyId] = useState<number | null>(null);
  const [err, setErr] = useState('');

  useEffect(() => {
    let alive = true;
    http
      .get<{ id: number; name: string }[]>('/api/v1/exams')
      .then(async (exams) => {
        const all = await Promise.all(
          exams.map((e) =>
            http
              .get<{ id: number; name: string }[]>(`/api/v1/exams/${e.id}/schemes`)
              .then((s) => s.map((x) => ({ id: Number(x.id), name: x.name, examName: e.name })))
              .catch(() => [] as SchemeOption[]),
          ),
        );
        if (alive) {
          setGroups(
            Object.entries(
              all.flat().reduce<Record<string, SchemeOption[]>>((acc, s) => {
                (acc[s.examName] ??= []).push(s);
                return acc;
              }, {}),
            ).map(([exam, schemes]) => ({ exam, schemes })),
          );
        }
      })
      .catch(() => alive && setErr('科目体系加载失败，稍后可在此重新选择'));
    return () => {
      alive = false;
    };
  }, []);

  async function toggle(id: number) {
    const next = value.includes(id) ? value.filter((x) => x !== id) : [...value, id];
    onChange(next);
    setBusyId(id);
    setErr('');
    try {
      const saved = await http.patch<{ targetSchemeIds: string[] }>('/api/v1/me/schemes', { schemeIds: next });
      onChange((saved.targetSchemeIds ?? []).map(Number));
      window.dispatchEvent(new Event('yx-schemes-changed'));
    } catch (e) {
      setErr(e instanceof Error ? e.message : '保存失败，请重试');
      // 失败回滚到服务端语义前的本地态交由父级重取；此处仅提示
    } finally {
      setBusyId(null);
    }
  }

  if (err && groups.length === 0) {
    return <div className="yx-alert is-error" style={{ fontSize: 12.5 }}>{err}</div>;
  }

  return (
    <div style={{ display: 'grid', gap: compact ? 8 : 12 }}>
      {groups.length === 0 ? (
        <div style={{ fontSize: 12.5, color: 'var(--yx-color-text-muted)' }}>科目加载中…</div>
      ) : (
        groups.map((g) => (
          <div key={g.exam} style={{ display: 'grid', gap: 6 }}>
            {!compact && (
              <div style={{ fontSize: 11.5, fontWeight: 700, color: 'var(--yx-color-text-muted)', letterSpacing: '0.04em' }}>{g.exam}</div>
            )}
            <div className="yx-chips">
              {g.schemes.map((s) => {
                const on = value.includes(s.id);
                return (
                  <button
                    key={s.id}
                    type="button"
                    className={`yx-chip${on ? ' on' : ''}`}
                    aria-pressed={on}
                    disabled={busyId === s.id}
                    onClick={() => toggle(s.id)}
                    style={{ cursor: 'pointer' }}
                  >
                    {s.name}
                  </button>
                );
              })}
            </div>
          </div>
        ))
      )}
      {err && groups.length > 0 && <div style={{ fontSize: 12, color: 'var(--yx-color-danger)' }}>{err}</div>}
      <div style={{ fontSize: 11.5, color: 'var(--yx-color-text-muted)' }}>
        可多选（如 数学二 + 408）；选择后首页与训练默认聚焦你的科目。不选 = 展示全部科目。
      </div>
    </div>
  );
}
