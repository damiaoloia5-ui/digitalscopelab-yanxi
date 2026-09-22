import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { App as AntdApp, Button, Card, InputNumber, Space, Table, Tag } from 'antd';
import { http } from '../api/client';

/** P9 复核工作台（22.5/22.6：低置信 + 申诉队列；裁决=改判+版本链）。 */

interface ReviewRow {
  id: number;
  attempt_id: number;
  question_id: number;
  user_id: number;
  reason: string;
  ai_confidence: number | null;
  ai_total: number | null;
  status: string;
  answer: string | null;
}

export function ReviewsPage() {
  const [status, setStatus] = useState('PENDING');
  const [scores, setScores] = useState<Record<number, number | null>>({});
  const qc = useQueryClient();
  const { message } = AntdApp.useApp();

  const list = useQuery({
    queryKey: ['reviews', status],
    queryFn: () => http.get<ReviewRow[]>(`/api/v1/admin/reviews?status=${status}`),
  });

  const resolve = useMutation({
    mutationFn: ({ id, total }: { id: number; total: number }) =>
      http.post(`/api/v1/admin/reviews/${id}/resolve`, { total }),
    onSuccess: () => {
      message.success('已裁决（改判写入版本链）');
      void qc.invalidateQueries({ queryKey: ['reviews'] });
    },
    onError: (e: Error) => message.error(e.message),
  });

  return (
    <Space direction="vertical" size={16} style={{ width: '100%' }}>
      <Card title="人工复核队列（AI 低置信 / 用户申诉）">
        <Space style={{ marginBottom: 12 }}>
          {['PENDING', 'RESOLVED'].map((s) => (
            <Button key={s} type={status === s ? 'primary' : 'default'} onClick={() => setStatus(s)}>
              {s === 'PENDING' ? '待复核' : '已裁决'}
            </Button>
          ))}
        </Space>
        <Table<ReviewRow>
          rowKey="id"
          size="small"
          loading={list.isLoading}
          dataSource={list.data ?? []}
          pagination={{ pageSize: 20 }}
          columns={[
            { title: 'ID', dataIndex: 'id', width: 100 },
            { title: '题目', dataIndex: 'question_id', width: 110 },
            {
              title: '原因',
              dataIndex: 'reason',
              width: 140,
              render: (v: string) =>
                v === 'APPEAL' ? <Tag color="orange">申诉</Tag> : <Tag color="red">低置信</Tag>,
            },
            {
              title: 'AI 置信',
              dataIndex: 'ai_confidence',
              width: 90,
              render: (v: number | null) => (v == null ? '—' : v.toFixed(2)),
            },
            {
              title: 'AI 估分',
              dataIndex: 'ai_total',
              width: 90,
              render: (v: number | null) => v ?? '—',
            },
            {
              title: '学生作答',
              dataIndex: 'answer',
              ellipsis: true,
              render: (v: string | null) => <span style={{ fontSize: 12 }}>{(v ?? '').slice(0, 120)}</span>,
            },
            {
              title: '裁决',
              key: 'actions',
              width: 200,
              render: (_, row) =>
                row.status === 'PENDING' ? (
                  <Space>
                    <InputNumber
                      min={0}
                      placeholder="分数"
                      value={scores[row.id] ?? null}
                      onChange={(v) => setScores((prev) => ({ ...prev, [row.id]: v }))}
                    />
                    <Button
                      size="small"
                      type="primary"
                      disabled={scores[row.id] == null}
                      loading={resolve.isPending}
                      onClick={() => resolve.mutate({ id: row.id, total: scores[row.id]! })}
                    >
                      改判
                    </Button>
                  </Space>
                ) : (
                  <Tag color="green">已裁决</Tag>
                ),
            },
          ]}
        />
      </Card>
    </Space>
  );
}
