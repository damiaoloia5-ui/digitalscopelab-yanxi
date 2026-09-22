import { Card, Space, Statistic, Table, Tag } from 'antd';
import { useQuery } from '@tanstack/react-query';
import { http } from '../api/client';

/** P8 AI 管理（最小版：成本看板 + Flag 快照；Provider 未配置是正常态）。 */

interface CostRow {
  purpose: string;
  calls: number;
  in_tokens: number | null;
  out_tokens: number | null;
  cost_cents: number | null;
  cache_hits: number | null;
}

interface StatusRow {
  status: string;
  cnt: number;
}

interface CostsData {
  byPurpose: CostRow[];
  byStatus: StatusRow[];
  flags: Record<string, boolean>;
}

export function AiAdminPage() {
  const costs = useQuery({
    queryKey: ['ai-costs'],
    queryFn: () => http.get<CostsData>('/api/v1/admin/ai/costs'),
  });

  const d = costs.data;
  return (
    <Space direction="vertical" size={16} style={{ width: '100%' }}>
      <Card title="AI Feature Flags（默认关——配置真实 Provider 并通过 D1-LIVE 后开启）">
        <Space wrap size={12}>
          {d &&
            Object.entries(d.flags).map(([name, on]) => (
              <Statistic
                key={name}
                title={name}
                value={on ? 'ON' : 'OFF'}
                valueStyle={{ color: on ? '#389e0d' : '#999', fontSize: 20 }}
              />
            ))}
        </Space>
      </Card>
      <Card title="调用账本（与 ai_call_log 汇总一致）">
        <Table<CostRow>
          rowKey="purpose"
          size="small"
          loading={costs.isLoading}
          dataSource={d?.byPurpose ?? []}
          pagination={false}
          columns={[
            { title: '用途', dataIndex: 'purpose' },
            { title: '调用数', dataIndex: 'calls' },
            { title: '入 tokens', dataIndex: 'in_tokens', render: (v) => v ?? 0 },
            { title: '出 tokens', dataIndex: 'out_tokens', render: (v) => v ?? 0 },
            { title: '成本（分）', dataIndex: 'cost_cents', render: (v) => v ?? 0 },
            {
              title: '缓存命中',
              dataIndex: 'cache_hits',
              render: (v: number | null) => (v ? <Tag color="green">{v}</Tag> : '—'),
            },
          ]}
        />
        {d && d.byStatus.length > 0 && (
          <p style={{ marginTop: 8, fontSize: 12, color: '#888' }}>
            状态分布：{d.byStatus.map((s) => `${s.status}×${s.cnt}`).join(' · ')}
          </p>
        )}
      </Card>
      <Card title="启用真实 Provider（未来）">
        <ol style={{ paddingLeft: 20, lineHeight: 2 }}>
          <li>.env 填写 YANXI_LLM_ENDPOINT / YANXI_LLM_API_KEY（OpenAI 兼容协议，任意厂商或自托管 vLLM）</li>
          <li>ai_model_route 表启用 openai-compat 路由（provider 列）</li>
          <li>运行 D1-LIVE Benchmark：services/ai-worker 下 python -m eval.d1_live --mode live</li>
          <li>Benchmark PASS 后开启 op_config 的 ai.flag.* 开关（当前默认全关）</li>
        </ol>
      </Card>
    </Space>
  );
}
