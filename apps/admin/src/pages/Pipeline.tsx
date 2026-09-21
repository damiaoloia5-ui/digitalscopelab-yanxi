import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { App as AntdApp, Button, Drawer, Select, Space, Steps, Table, Tag, Tooltip } from 'antd';
import { http } from '../api/client';

/** 管线任务台（28.2：阶段状态可视化、失败重跑）。 */
interface RunRow {
  id: number;
  uuid: string;
  assetId: number;
  status: string;
  currentStage?: string;
  error?: string;
  createdAt: string;
}

interface StageRow {
  id: number;
  stageCode: string;
  attempt: number;
  status: string;
  engine?: string;
  seconds?: number;
  error?: string;
  artifactKeys?: string;
}

const STATUS_COLOR: Record<string, string> = {
  COMPLETED: 'green',
  RUNNING: 'processing',
  PENDING: 'default',
  PARTIAL_FAILED: 'orange',
  NEEDS_MANUAL: 'red',
  CANCELLED: 'default',
  SUCCEEDED: 'green',
  FAILED: 'red',
  SKIPPED: 'default',
};

export function PipelinePage() {
  const { message } = AntdApp.useApp();
  const qc = useQueryClient();
  const [detailId, setDetailId] = useState<number | null>(null);
  const [status, setStatus] = useState<string | undefined>(undefined);

  const runs = useQuery({
    queryKey: ['pipeline-runs', status],
    queryFn: () => http.get<RunRow[]>(`/api/v1/admin/pipeline/runs?page=1&size=50${status ? `&status=${status}` : ''}`),
    refetchInterval: 5000,
  });

  const detail = useQuery({
    queryKey: ['pipeline-run', detailId],
    queryFn: () => http.get<RunRow & { stages: StageRow[] }>(`/api/v1/admin/pipeline/runs/${detailId}`),
    enabled: detailId != null,
    refetchInterval: 5000,
  });

  const retry = useMutation({
    mutationFn: ({ runId, stageCode }: { runId: number; stageCode: string }) =>
      http.post(`/api/v1/admin/pipeline/runs/${runId}/retry?stageCode=${stageCode}`, {}),
    onSuccess: () => {
      message.success('已投递单阶段重跑（新 attempt，不覆盖旧证据）');
      qc.invalidateQueries({ queryKey: ['pipeline-run'] });
    },
    onError: (e: Error) => message.error(e.message),
  });

  const lastByStage = (stages: StageRow[]): StageRow[] => {
    const map = new Map<string, StageRow>();
    for (const s of stages) {
      const prev = map.get(s.stageCode);
      if (!prev || s.attempt > prev.attempt) map.set(s.stageCode, s);
    }
    return [...map.values()];
  };

  return (
    <div>
      <Space style={{ marginBottom: 12 }}>
        <Select
          allowClear
          placeholder="状态筛选"
          style={{ width: 180 }}
          value={status}
          onChange={setStatus}
          options={['RUNNING', 'COMPLETED', 'PARTIAL_FAILED', 'NEEDS_MANUAL', 'PENDING'].map((v) => ({ value: v }))}
        />
      </Space>
      <Table<RunRow>
        rowKey="id"
        size="small"
        loading={runs.isLoading}
        dataSource={runs.data ?? []}
        onRow={(r) => ({ onClick: () => setDetailId(r.id), style: { cursor: 'pointer' } })}
        columns={[
          { title: 'Run', dataIndex: 'id', width: 100 },
          { title: '资产', dataIndex: 'assetId', width: 110 },
          {
            title: '状态',
            dataIndex: 'status',
            width: 140,
            render: (v: string) => <Tag color={STATUS_COLOR[v] ?? 'default'}>{v}</Tag>,
          },
          { title: '当前阶段', dataIndex: 'currentStage', width: 130 },
          { title: '错误', dataIndex: 'error', ellipsis: true },
          { title: '创建', dataIndex: 'createdAt', width: 180 },
        ]}
      />
      <Drawer
        title={`管线 Run#${detailId}`}
        width={720}
        open={detailId != null}
        onClose={() => setDetailId(null)}
      >
        {detail.data && (
          <>
            <Steps
              size="small"
              direction="vertical"
              items={lastByStage(detail.data.stages).map((s) => ({
                title: `${s.stageCode}（attempt ${s.attempt}）`,
                status:
                  s.status === 'SUCCEEDED' ? 'finish'
                  : s.status === 'RUNNING' ? 'process'
                  : s.status === 'FAILED' ? 'error'
                  : 'wait',
                description: (
                  <div>
                    <Tag color={STATUS_COLOR[s.status]}>{s.status}</Tag>
                    {s.engine && <Tag color="blue">{s.engine}</Tag>}
                    {s.seconds != null && <span>{s.seconds}s</span>}
                    {s.error && <div style={{ color: '#cf1322' }}>{s.error}</div>}
                    {(s.status === 'FAILED' || s.status === 'NEEDS_MANUAL') && (
                      <Button
                        size="small"
                        style={{ marginTop: 4 }}
                        onClick={() => retry.mutate({ runId: detail.data!.id, stageCode: s.stageCode })}
                      >
                        重跑此阶段
                      </Button>
                    )}
                    {s.artifactKeys && (
                      <Tooltip title={s.artifactKeys}>
                        <div style={{ color: '#999', fontSize: 12 }}>产物已归档</div>
                      </Tooltip>
                    )}
                  </div>
                ),
              }))}
            />
          </>
        )}
      </Drawer>
    </div>
  );
}
