import { useEffect, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { App as AntdApp, Button, Card, Input, Space, Statistic, Switch, Table, Tag } from 'antd';
import { http } from '../api/client';

/** P14 运营台（26.3 Dashboard：用户/训练/AI 成本/积压/告警 + flag 灰度 + 反馈闭环）。 */

interface FlagRow {
  cfg_key: string;
  cfg_value: string;
  rule_type: string;
  rule_value: string | null;
  updated_at: string;
}

interface FeedbackRow {
  id: number;
  user_id: number;
  kind: string;
  content: string;
  status: string;
  created_at: string;
}

interface Dash {
  users: { total: number; new_today: number };
  training: { attempts_today: number; correct_today: number };
  aiCost: { calls: number; cost_cents: number };
  backlog: Record<string, number>;
  alerts: { kind: string; detail: string; severity: string }[];
  announcements: { id: number; title: string; level: string }[];
}

export function OpsPage() {
  const qc = useQueryClient();
  const { message } = AntdApp.useApp();
  const [announceTitle, setAnnounceTitle] = useState('');
  const [announceBody, setAnnounceBody] = useState('');

  const dash = useQuery({
    queryKey: ['ops-dash'],
    queryFn: () => http.get<Dash>('/api/v1/admin/ops/dashboard'),
    refetchInterval: 30000,
  });
  const flags = useQuery({
    queryKey: ['ops-flags'],
    queryFn: () => http.get<FlagRow[]>('/api/v1/admin/ops/flags'),
  });
  const feedback = useQuery({
    queryKey: ['ops-feedback'],
    queryFn: () => http.get<FeedbackRow[]>('/api/v1/admin/ops/feedback'),
  });

  const toggleFlag = useMutation({
    mutationFn: ({ key, enabled, rule }: { key: string; enabled: boolean; rule?: string }) =>
      http.post(
        `/api/v1/admin/ops/flags?key=${encodeURIComponent(key)}&enabled=${enabled}` +
          (rule ? `&rule=${encodeURIComponent(rule)}` : ''),
        {},
      ),
    onSuccess: () => {
      message.success('flag 已更新');
      void qc.invalidateQueries({ queryKey: ['ops-flags'] });
    },
    onError: (e: Error) => message.error(e.message),
  });

  const publish = useMutation({
    mutationFn: () => http.post('/api/v1/admin/ops/announcements', { title: announceTitle, body: announceBody, hours: 24 } as never),
    onSuccess: () => {
      message.success('公告已发布（24h）');
      setAnnounceTitle('');
      setAnnounceBody('');
      void qc.invalidateQueries({ queryKey: ['ops-dash'] });
    },
    onError: (e: Error) => message.error(e.message),
  });

  const resolve = useMutation({
    mutationFn: (id: number) => http.post(`/api/v1/admin/ops/feedback/${id}/resolve`, { resolution: '已处理' }),
    onSuccess: () => {
      message.success('反馈已闭环');
      void qc.invalidateQueries({ queryKey: ['ops-feedback'] });
    },
  });

  useEffect(() => {
    void dash;
  }, [dash]);

  const d = dash.data;
  return (
    <Space direction="vertical" size={16} style={{ width: '100%' }}>
      <Card title="今日概览">
        <Space wrap size={24}>
          <Statistic title="用户（今日新增）" value={d ? `${d.users.total}（${d.users.new_today ?? 0}）` : '…'} />
          <Statistic title="今日作答" value={d?.training.attempts_today ?? '…'} />
          <Statistic title="AI 调用（今日）" value={d?.aiCost.calls ?? '…'} />
          <Statistic title="AI 成本（分）" value={d?.aiCost.cost_cents ?? '…'} />
        </Space>
        <Space wrap size={16} style={{ marginTop: 12 }}>
          {(Object.entries(d?.backlog ?? {})).map(([k, v]) => (
            <Tag key={k} color={Number(v) > 0 ? 'orange' : 'green'}>
              {k}: {String(v)}
            </Tag>
          ))}
        </Space>
      </Card>

      <Card title="发布公告（运营 SOP：全部后台完成，不操作 DB）">
        <Space direction="vertical" style={{ width: '100%' }} size={8}>
          <Input placeholder="标题" value={announceTitle} onChange={(e) => setAnnounceTitle(e.target.value)} />
          <Input.TextArea rows={2} placeholder="内容" value={announceBody} onChange={(e) => setAnnounceBody(e.target.value)} />
          <Button type="primary" loading={publish.isPending} disabled={!announceTitle || !announceBody} onClick={() => publish.mutate()}>
            发布（24 小时窗口）
          </Button>
        </Space>
      </Card>

      <Card title="Feature Flag（灰度：USER_WHITELIST=id,... / USER_PERCENT=20）">
        <Table<FlagRow>
          rowKey="cfg_key"
          size="small"
          loading={flags.isLoading}
          dataSource={flags.data ?? []}
          pagination={false}
          columns={[
            { title: '键', dataIndex: 'cfg_key' },
            { title: '规则', dataIndex: 'rule_type', width: 130 },
            { title: '规则值', dataIndex: 'rule_value', width: 180, render: (v) => v ?? '—' },
            {
              title: '状态',
              dataIndex: 'cfg_value',
              width: 100,
              render: (v: string, row) => (
                <Switch
                  checked={v === '1'}
                  onChange={(checked) => {
                    const rule = row.rule_value ?? undefined;
                    toggleFlag.mutate({ key: row.cfg_key, enabled: checked, rule });
                  }}
                />
              ),
            },
          ]}
        />
      </Card>

      <Card title="用户反馈（闭环）">
        <Table<FeedbackRow>
          rowKey="id"
          size="small"
          loading={feedback.isLoading}
          dataSource={feedback.data ?? []}
          pagination={{ pageSize: 10 }}
          columns={[
            { title: 'ID', dataIndex: 'id', width: 80 },
            { title: '用户', dataIndex: 'user_id', width: 120 },
            { title: '类型', dataIndex: 'kind', width: 90, render: (v) => <Tag>{v}</Tag> },
            { title: '内容', dataIndex: 'content', ellipsis: true },
            { title: '状态', dataIndex: 'status', width: 110 },
            {
              title: '操作',
              key: 'act',
              width: 110,
              render: (_, row) =>
                row.status !== 'RESOLVED' ? (
                  <Button size="small" type="primary" loading={resolve.isPending} onClick={() => resolve.mutate(row.id)}>
                    处理
                  </Button>
                ) : (
                  <Tag color="green">已闭环</Tag>
                ),
            },
          ]}
        />
      </Card>
    </Space>
  );
}
