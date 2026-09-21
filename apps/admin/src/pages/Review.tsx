import { useCallback, useEffect, useRef, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Alert,
  App as AntdApp,
  Button,
  Input,
  List,
  Space,
  Spin,
  Tag,
  Typography,
} from 'antd';
import { http } from '../api/client';

/**
 * 审核工作台 v1（计划书 16.3 + Phase2 指令 15/16 节）：
 * 左=原试卷页（bbox 高亮由结构化 sourceBbox 提示），中=结构化预览，右=编辑器/校验报告；
 * 快捷键：A=通过并下一题 / R=退回 / B=BLOCK / J/K=上下题。
 */
interface TaskRow {
  id: number;
  runId: number;
  questionId?: number;
  type: string;
  priority: number;
  status: string;
}

interface GateFinding {
  code: string;
  message: string;
}

interface FormulaItem {
  id: number;
  latex?: string;
  katexOk?: boolean;
  status: string;
  cropUrl?: string;
}

interface ReviewDetail {
  task: TaskRow;
  question?: Record<string, unknown>;
  gateFindings?: GateFinding[];
  pageImageUrl?: string;
  formulas?: FormulaItem[];
}

export function ReviewPage() {
  const { message } = AntdApp.useApp();
  const qc = useQueryClient();
  const [selected, setSelected] = useState<number | null>(null);
  const [stemText, setStemText] = useState('');
  const [answerKey, setAnswerKey] = useState('');
  const startedAt = useRef<number>(Date.now());

  const queue = useQuery({
    queryKey: ['review-queue'],
    queryFn: () => http.get<TaskRow[]>('/api/v1/admin/review/tasks?status=OPEN&page=1&size=50'),
    refetchInterval: 8000,
  });

  const detail = useQuery({
    queryKey: ['review-detail', selected],
    queryFn: () => http.get<ReviewDetail>(`/api/v1/admin/review/tasks/${selected}`),
    enabled: selected != null,
  });

  useEffect(() => {
    if (detail.data?.question) {
      setStemText(String(detail.data.question.stemText ?? ''));
      const answer = detail.data.question.answer as { correctKeys?: string[]; key?: string } | undefined;
      setAnswerKey(answer?.correctKeys?.[0] ?? answer?.key ?? '');
      startedAt.current = Date.now();
    }
  }, [detail.data]);

  const act = useMutation({
    mutationFn: ({ taskId, action, edits }: { taskId: number; action: string; edits?: Record<string, unknown> }) =>
      http.post<{ status: string; questionId?: number }>('/api/v1/admin/review/act', {
        taskId,
        action,
        edits,
        reason: `工作台${action}`,
        reviewSeconds: Math.round((Date.now() - startedAt.current) / 1000),
      }),
    onSuccess: (r) => {
      message.success(`已${r.status}`);
      qc.invalidateQueries({ queryKey: ['review-queue'] });
      const rows = queue.data ?? [];
      const idx = rows.findIndex((t) => t.id === selected);
      const next = rows[idx + 1] ?? rows[0];
      setSelected(next ? next.id : null);
    },
    onError: (e: Error) => message.error(e.message),
  });

  const resolveFormula = useMutation({
    mutationFn: ({ id, decision, latex }: { id: number; decision: string; latex?: string }) =>
      http.post(`/api/v1/admin/review/formulas/${id}/resolve?decision=${decision}${latex ? `&latex=${encodeURIComponent(latex)}` : ''}`, {}),
    onSuccess: () => {
      message.success('公式已裁决');
      qc.invalidateQueries({ queryKey: ['review-detail'] });
    },
    onError: (e: Error) => message.error(e.message),
  });

  const doApprove = useCallback(() => {
    if (selected == null) return;
    act.mutate({ taskId: selected, action: 'approve', edits: { stemText, answer: { type: 'choice', key: answerKey || undefined } } });
  }, [selected, act, stemText, answerKey]);

  const doReject = useCallback(() => {
    if (selected != null) act.mutate({ taskId: selected, action: 'reject' });
  }, [selected, act]);

  const doBlock = useCallback(() => {
    if (selected != null) act.mutate({ taskId: selected, action: 'block' });
  }, [selected, act]);

  useEffect(() => {
    const h = (e: KeyboardEvent) => {
      if ((e.target as HTMLElement)?.tagName === 'INPUT' || (e.target as HTMLElement)?.tagName === 'TEXTAREA') return;
      if (e.key === 'a' || e.key === 'A') doApprove();
      if (e.key === 'r' || e.key === 'R') doReject();
      if (e.key === 'b' || e.key === 'B') doBlock();
      if (e.key === 'j' || e.key === 'J') {
        const rows = queue.data ?? [];
        const idx = rows.findIndex((t) => t.id === selected);
        if (rows[idx + 1]) setSelected(rows[idx + 1].id);
      }
      if (e.key === 'k' || e.key === 'K') {
        const rows = queue.data ?? [];
        const idx = rows.findIndex((t) => t.id === selected);
        if (idx > 0) setSelected(rows[idx - 1].id);
      }
    };
    window.addEventListener('keydown', h);
    return () => window.removeEventListener('keydown', h);
  }, [doApprove, doReject, doBlock, queue.data, selected]);

  const q = detail.data?.question;
  const findings = detail.data?.gateFindings ?? [];

  return (
    <div style={{ display: 'flex', gap: 12, height: 'calc(100vh - 120px)' }}>
      <div style={{ width: 280, overflow: 'auto' }}>
        <Typography.Title level={5}>审核队列（{queue.data?.length ?? 0}）</Typography.Title>
        <List
          size="small"
          loading={queue.isLoading}
          dataSource={queue.data ?? []}
          renderItem={(t) => (
            <List.Item
              style={{ cursor: 'pointer', background: t.id === selected ? '#e6f4ff' : undefined, padding: '6px 8px' }}
              onClick={() => setSelected(t.id)}
            >
              <List.Item.Meta
                title={`#${t.id} ${t.type}${t.priority === 1 ? ' 🔴' : ''}`}
                description={`run ${t.runId}${t.questionId ? ` · Q${t.questionId}` : ''}`}
              />
            </List.Item>
          )}
        />
      </div>
      <div style={{ flex: 1, overflow: 'auto', border: '1px solid #f0f0f0', borderRadius: 8, padding: 12 }}>
        <Typography.Title level={5}>原试卷页</Typography.Title>
        {detail.isLoading && <Spin />}
        {detail.data?.pageImageUrl ? (
          <img src={detail.data.pageImageUrl} alt="原题页" style={{ width: '100%', border: '1px solid #eee' }} />
        ) : (
          <Typography.Text type="secondary">无渲染页（管线 PREPROCESS 未完成或非 PDF）</Typography.Text>
        )}
        {q?.sourcePage != null && (
          <Alert style={{ marginTop: 8 }} type="info" message={`题源页：第 ${q.sourcePage} 页`} />
        )}
      </div>
      <div style={{ flex: 1.2, overflow: 'auto' }}>
        <Typography.Title level={5}>结构化题目（编辑）</Typography.Title>
        {findings.length > 0 && (
          <Alert
            type="warning"
            showIcon
            message="校验报告"
            description={
              <ul style={{ margin: 0, paddingLeft: 16 }}>
                {findings.map((f) => (
                  <li key={f.code}>
                    <Tag color="red">{f.code}</Tag>
                    {f.message}
                  </li>
                ))}
              </ul>
            }
            style={{ marginBottom: 12 }}
          />
        )}
        <Typography.Paragraph type="secondary">题干（stemText）</Typography.Paragraph>
        <Input.TextArea rows={4} value={stemText} onChange={(e) => setStemText(e.target.value)} />
        <Typography.Paragraph type="secondary" style={{ marginTop: 8 }}>
          选择题答案 key（A–D；数学解答题经此空缺由后续阶段补）
        </Typography.Paragraph>
        <Space>
          <Input style={{ width: 80 }} value={answerKey} onChange={(e) => setAnswerKey(e.target.value.toUpperCase())} />
          <Tag>verification: {String(q?.verificationStatus)}</Tag>
          <Tag>publish: {String(q?.publishStatus)}</Tag>
        </Space>
        {(detail.data?.formulas ?? []).length > 0 && (
          <>
            <Typography.Paragraph style={{ marginTop: 12 }}>公式候选（KaTeX 通过≠正确，须人工裁决）</Typography.Paragraph>
            {detail.data?.formulas?.map((f) => (
              <div key={f.id} style={{ border: '1px solid #f0f0f0', borderRadius: 6, padding: 8, marginBottom: 8 }}>
                <code>{f.latex}</code>
                <div>
                  {f.katexOk === false && <Tag color="red">KaTeX 失败</Tag>}
                  <Tag>{f.status}</Tag>
                  {f.cropUrl && (
                    <a href={f.cropUrl} target="_blank" rel="noreferrer">
                      原图
                    </a>
                  )}
                </div>
                <Space style={{ marginTop: 4 }}>
                  <Button
                    size="small"
                    type="primary"
                    onClick={() => resolveFormula.mutate({ id: f.id, decision: 'confirm', latex: f.latex })}
                  >
                    确认 LaTeX
                  </Button>
                  <Button size="small" danger onClick={() => resolveFormula.mutate({ id: f.id, decision: 'fallback' })}>
                    降级原图块
                  </Button>
                </Space>
              </div>
            ))}
          </>
        )}
        <Space style={{ marginTop: 16 }}>
          <Button type="primary" onClick={doApprove} loading={act.isPending}>
            通过并下一题 (A)
          </Button>
          <Button danger onClick={doReject}>
            退回 (R)
          </Button>
          <Button onClick={doBlock}>
            BLOCK (B)
          </Button>
          <Typography.Text type="secondary">J/K 切换任务</Typography.Text>
        </Space>
      </div>
    </div>
  );
}
