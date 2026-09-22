import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { App as AntdApp, Button, Card, InputNumber, Select, Space, Statistic, Table, Tag, Tooltip, Upload } from 'antd';
import { http } from '../api/client';
import { tokenStore } from '../lib/auth-store';

/** P7 公式治理台（15.1：信号初判 + 人工裁决 + VALIDATED 比例报告；15.4：FAILED/SUSPECT 用户侧内嵌原图）。 */

interface FormulaRow {
  id: number;
  question_id: number | null;
  latex: string;
  status: 'VALIDATED' | 'SUSPECT' | 'FAILED';
  confidence: number | null;
  signals: string | null;
  verdict_source: 'AUTO' | 'HUMAN';
  updated_at: string;
  latex_raw: string | null;
  katex_ok: number | null;
  katex_error: string | null;
}

interface Report {
  total: number;
  validated: number;
  validatedRatio: number;
  byStatus: { status: string; cnt: number; avg_conf: number | null }[];
  publishedQuestions: { id: number; formulas: number; validated: number | null }[];
}

const STATUS_COLOR: Record<string, string> = {
  VALIDATED: 'green',
  SUSPECT: 'orange',
  FAILED: 'red',
};

export function FormulasPage() {
  const [status, setStatus] = useState<string | undefined>(undefined);
  const [redrawQid, setRedrawQid] = useState<number | null>(null);
  const [redrawPage, setRedrawPage] = useState<number>(1);
  const qc = useQueryClient();
  const { message } = AntdApp.useApp();

  const list = useQuery({
    queryKey: ['formulas', status],
    queryFn: () =>
      http.get<FormulaRow[]>(`/api/v1/admin/formula${status ? `?status=${status}` : ''}`),
  });

  const report = useQuery({
    queryKey: ['formula-report'],
    queryFn: () => http.get<Report>('/api/v1/admin/formula/report'),
  });

  const govern = useMutation({
    mutationFn: () => http.post<{ created: number; updated: number; scanned: number }>('/api/v1/admin/formula/govern', {}),
    onSuccess: (d) => {
      message.success(`治理完成：扫描 ${d.scanned}，新建 ${d.created}，更新 ${d.updated}`);
      void qc.invalidateQueries({ queryKey: ['formulas'] });
      void qc.invalidateQueries({ queryKey: ['formula-report'] });
    },
    onError: (e: Error) => message.error(e.message),
  });

  const upload = useMutation({
    mutationFn: async (file: File) => {
      if (redrawQid == null) throw new Error('请填写题目 ID');
      const form = new FormData();
      form.append('file', file);
      const res = await fetch(
        `/api/v1/admin/questions/${redrawQid}/attachments?kind=REDRAWN&sourcePage=${redrawPage}`,
        { method: 'POST', headers: { Authorization: `Bearer ${tokenStore.access() ?? ''}` }, body: form },
      );
      if (!res.ok) throw new Error(`上传失败 HTTP ${res.status}`);
      return res.json();
    },
    onSuccess: () => message.success('重绘图已上传（REDRAWN，原图仍保留）'),
    onError: (e: Error) => message.error(e.message),
  });

  const verdict = useMutation({
    mutationFn: ({ id, s }: { id: number; s: string }) =>
      http.post(`/api/v1/admin/formula/${id}/verdict?status=${s}`, {}),
    onSuccess: () => {
      message.success('已裁决');
      void qc.invalidateQueries({ queryKey: ['formulas'] });
      void qc.invalidateQueries({ queryKey: ['formula-report'] });
    },
    onError: (e: Error) => message.error(e.message),
  });

  const r = report.data;
  return (
    <Space direction="vertical" size={16} style={{ width: '100%' }}>
      <Card title="公式治理（存量批量信号初判 → 人工抽检裁决）">
        <Space wrap size={16}>
          <Statistic title="公式总数" value={r?.total ?? 0} />
          <Statistic title="VALIDATED" value={r?.validated ?? 0} suffix={`/ ${r?.total ?? 0}`} />
          <Statistic
            title="VALIDATED 比例"
            value={r ? Math.round(r.validatedRatio * 1000) / 10 : 0}
            suffix="%"
          />
          <Button type="primary" loading={govern.isPending} onClick={() => govern.mutate()}>
            执行批量治理（信号初判）
          </Button>
        </Space>
      </Card>

      <Card title="公式列表（SUSPECT 优先 + 低置信靠前）">
        <Space style={{ marginBottom: 12 }}>
          <Select
            allowClear
            placeholder="按状态筛选"
            style={{ width: 160 }}
            value={status}
            onChange={setStatus}
            options={[
              { value: 'VALIDATED', label: 'VALIDATED' },
              { value: 'SUSPECT', label: 'SUSPECT（待抽检）' },
              { value: 'FAILED', label: 'FAILED（原图兜底）' },
            ]}
          />
        </Space>
        <Table<FormulaRow>
          rowKey="id"
          size="small"
          loading={list.isLoading}
          dataSource={list.data ?? []}
          pagination={{ pageSize: 20 }}
          columns={[
            { title: 'ID', dataIndex: 'id', width: 90 },
            { title: '题目', dataIndex: 'question_id', width: 110, render: (v) => v ?? '—' },
            {
              title: 'LaTeX',
              dataIndex: 'latex',
              ellipsis: true,
              render: (v: string, row) => (
                <Tooltip title={<pre style={{ maxWidth: 480, whiteSpace: 'pre-wrap' }}>{row.latex_raw ?? v}</pre>}>
                  <code style={{ fontSize: 12 }}>{v}</code>
                </Tooltip>
              ),
            },
            {
              title: '状态',
              dataIndex: 'status',
              width: 110,
              render: (v: string) => <Tag color={STATUS_COLOR[v]}>{v}</Tag>,
            },
            {
              title: '置信',
              dataIndex: 'confidence',
              width: 80,
              render: (v: number | null) => (v == null ? '—' : v.toFixed(2)),
            },
            {
              title: 'KaTeX',
              dataIndex: 'katex_ok',
              width: 80,
              render: (v: number | null) =>
                v === 1 ? <Tag color="green">可渲染</Tag> : <Tag color="red">失败</Tag>,
            },
            { title: '来源', dataIndex: 'verdict_source', width: 80 },
            {
              title: '裁决',
              key: 'actions',
              width: 240,
              render: (_, row) => (
                <Space size={4}>
                  <Button
                    size="small"
                    disabled={row.status === 'VALIDATED' && row.verdict_source === 'HUMAN'}
                    onClick={() => verdict.mutate({ id: row.id, s: 'VALIDATED' })}
                  >
                    验证通过
                  </Button>
                  <Button size="small" onClick={() => verdict.mutate({ id: row.id, s: 'SUSPECT' })}>
                    存疑
                  </Button>
                  <Button
                    size="small"
                    danger
                    onClick={() => verdict.mutate({ id: row.id, s: 'FAILED' })}
                  >
                    判失败（回原图）
                  </Button>
                </Space>
              ),
            },
          ]}
        />
      </Card>

      <Card title="408 图示人工重绘上传（15.5：REDRAWN，原图保留可查）">
        <Space wrap>
          <InputNumber
            placeholder="题目 ID"
            min={1}
            value={redrawQid}
            onChange={(v) => setRedrawQid(v ?? null)}
          />
          <InputNumber placeholder="原卷页码" min={1} value={redrawPage} onChange={(v) => setRedrawPage(v ?? 1)} />
          <Upload
            accept="image/*"
            showUploadList={false}
            beforeUpload={(file) => {
              upload.mutate(file);
              return false;
            }}
          >
            <Button loading={upload.isPending}>选择图片上传</Button>
          </Upload>
        </Space>
      </Card>

      {r && r.publishedQuestions.length > 0 && (
        <Card title="已发布题的公式状态（48.P7 验收口径）">
          <Table
            rowKey="id"
            size="small"
            pagination={false}
            dataSource={r.publishedQuestions}
            columns={[
              { title: '题目', dataIndex: 'id' },
              { title: '公式数', dataIndex: 'formulas' },
              { title: 'VALIDATED', dataIndex: 'validated' },
            ]}
          />
        </Card>
      )}
    </Space>
  );
}
