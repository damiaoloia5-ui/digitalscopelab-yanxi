import { Table, Tag } from 'antd';
import { useQuery } from '@tanstack/react-query';
import { http } from '../api/client';

/** RP-4 内容覆盖 Dashboard（年份✅⚠❌ / 学科 / 题型 / 审核概览——真实计数不伪造）。 */

interface YearRow {
  year: number;
  papers: number;
  questions: number;
  human_verified: number;
  published: number;
}

interface DisciplineRow {
  node_id: number;
  name: string;
  node_type: string;
  questions: number;
  human_verified: number;
  published: number;
}

interface TypeRow {
  code: string;
  name: string;
  questions: number;
  human_verified: number;
  published: number;
}

interface Overview {
  byStatus: { verification_status: string; publish_status: string; cnt: number }[];
  answerConflicts: { kind: string; cnt: number }[];
  formulaPending: { status: string; cnt: number }[];
  patternAiUnverified: number;
}

function YearStatus({ row }: { row: YearRow }) {
  if (row.questions === 0) return <Tag>无题</Tag>;
  if (row.published === row.questions) return <Tag color="green">✅ 完整发布</Tag>;
  if (row.published > 0) return <Tag color="orange">⚠ 部分发布（{row.published}/{row.questions}）</Tag>;
  if (row.human_verified > 0) return <Tag color="blue">已验证未发布（版权?）</Tag>;
  return <Tag color="red">❌ 未审核</Tag>;
}

export function ContentCoveragePage() {
  const byYear = useQuery({
    queryKey: ['cov-year'],
    queryFn: () => http.get<YearRow[]>('/api/v1/admin/content/coverage/year'),
  });
  const byDiscipline = useQuery({
    queryKey: ['cov-discipline'],
    queryFn: () => http.get<DisciplineRow[]>('/api/v1/admin/content/coverage/discipline'),
  });
  const byType = useQuery({
    queryKey: ['cov-type'],
    queryFn: () => http.get<TypeRow[]>('/api/v1/admin/content/coverage/type'),
  });
  const overview = useQuery({
    queryKey: ['cov-overview'],
    queryFn: () => http.get<Overview>('/api/v1/admin/content/review/overview'),
  });

  return (
    <>
      <h2>年份覆盖（原卷口径）</h2>
      <Table<YearRow>
        rowKey="year"
        size="small"
        loading={byYear.isLoading}
        dataSource={byYear.data ?? []}
        pagination={false}
        columns={[
          { title: '年份', dataIndex: 'year', width: 80 },
          { title: '卷数', dataIndex: 'papers', width: 80 },
          { title: '题数', dataIndex: 'questions', width: 80 },
          { title: '已人工验证', dataIndex: 'human_verified', width: 110 },
          { title: 'PUBLISHED', dataIndex: 'published', width: 110 },
          { title: '状态', key: 'st', render: (_, r) => <YearStatus row={r} /> },
        ]}
      />

      <h2 style={{ marginTop: 24 }}>学科/知识点覆盖</h2>
      <Table<DisciplineRow>
        rowKey="node_id"
        size="small"
        loading={byDiscipline.isLoading}
        dataSource={byDiscipline.data ?? []}
        pagination={{ pageSize: 15 }}
        columns={[
          { title: '节点', dataIndex: 'name' },
          { title: '类型', dataIndex: 'node_type', width: 100 },
          { title: '题数', dataIndex: 'questions', width: 80 },
          { title: '已验证', dataIndex: 'human_verified', width: 90 },
          { title: 'PUBLISHED', dataIndex: 'published', width: 100 },
        ]}
      />

      <h2 style={{ marginTop: 24 }}>题型覆盖</h2>
      <Table<TypeRow>
        rowKey="code"
        size="small"
        loading={byType.isLoading}
        dataSource={byType.data ?? []}
        pagination={false}
        columns={[
          { title: '题型', dataIndex: 'code' },
          { title: '名称', dataIndex: 'name' },
          { title: '题数', dataIndex: 'questions', width: 80 },
          { title: '已验证', dataIndex: 'human_verified', width: 90 },
          { title: 'PUBLISHED', dataIndex: 'published', width: 100 },
        ]}
      />

      <h2 style={{ marginTop: 24 }}>审核概览</h2>
      <Table
        rowKey={(r) => `${r.verification_status}-${r.publish_status}`}
        size="small"
        loading={overview.isLoading}
        dataSource={overview.data?.byStatus ?? []}
        pagination={false}
        columns={[
          { title: '验证状态', dataIndex: 'verification_status' },
          { title: '发布状态', dataIndex: 'publish_status' },
          { title: '数量', dataIndex: 'cnt', width: 100 },
        ]}
      />
      <p style={{ marginTop: 8, color: '#888' }}>
        公式待裁决：{JSON.stringify(overview.data?.formulaPending ?? [])}｜Pattern AI 未确认：
        {overview.data?.patternAiUnverified ?? '…'}
      </p>
    </>
  );
}
