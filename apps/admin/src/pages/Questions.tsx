import { useState } from 'react';
import {
  App as AntdApp,
  Button,
  Drawer,
  Form,
  Input,
  InputNumber,
  Select,
  Space,
  Table,
  Tag,
  TreeSelect,
} from 'antd';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api } from '../api';
import type {
  ContentBlock,
  OptionBlock,
  QuestionDetail,
  QuestionSummary,
  QuestionUpsert,
  TreeNode,
} from '../api/types';

const ORIGINS = [
  { value: 'REAL_EXAM', label: 'REAL_EXAM（真题）' },
  { value: 'DERIVED', label: 'DERIVED（改编）' },
  { value: 'AI_VARIANT', label: 'AI_VARIANT（AI 变式）' },
  { value: 'AI_GENERATED', label: 'AI_GENERATED（AI 生成）' },
];

function flattenKp(nodes: TreeNode[], acc: { id: number; name: string }[] = []) {
  nodes.forEach((n) => {
    if (n.nodeType === 'KNOWLEDGE_POINT') acc.push({ id: n.id, name: n.name });
    flattenKp(n.children, acc);
  });
  return acc;
}

function blocksPreview(blocks?: ContentBlock[] | null): string {
  if (!blocks) return '';
  return blocks
    .map((b) => {
      if (b.type === 'text') return b.text ?? '';
      if (b.type === 'latex') return `[公式] ${b.latex ?? ''}`;
      if (b.type === 'image') return `[图片] ${b.storageKey ?? ''}`;
      return `[${b.type}]`;
    })
    .join(' ')
    .slice(0, 80);
}

/** 题目列表 + 人工录入/编辑器 v0（内容块/选项/答案/知识点/子题；计划书 11/17 章） */
export function QuestionsPage() {
  const { message } = AntdApp.useApp();
  const queryClient = useQueryClient();
  const [editingId, setEditingId] = useState<number | null>(null);
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [form] = Form.useForm();

  const listQuery = useQuery({
    queryKey: ['questions'],
    queryFn: () => api.listQuestions({ page: 1, size: 50 }),
  });
  const detailQuery = useQuery({
    queryKey: ['question', editingId],
    queryFn: () => api.getQuestion(editingId!),
    enabled: !!editingId && drawerOpen,
  });
  const typesQuery = useQuery({ queryKey: ['question-types'], queryFn: api.listQuestionTypes });
  const treeQuery = useQuery({
    queryKey: ['full-tree'],
    queryFn: api.fullTree,
    enabled: drawerOpen,
  });

  const saveQuestion = useMutation({
    mutationFn: ({ id, data }: { id?: number; data: Parameters<typeof api.updateQuestion>[1] }) =>
      id ? api.updateQuestion(id, data) : api.createQuestion(data),
    onSuccess: () => {
      message.success('题目已保存（original_content 只读不覆盖）');
      setDrawerOpen(false);
      queryClient.invalidateQueries({ queryKey: ['questions'] });
    },
    onError: (e) => message.error(`保存失败：${e.message}`),
  });

  const kpOptions = flattenKp(treeQuery.data ?? []).map((k) => ({ value: k.id, title: k.name }));

  const openEditor = async (id?: number) => {
    setEditingId(id ?? null);
    setDrawerOpen(true);
    if (!id) {
      form.resetFields();
      form.setFieldsValue({
        origin: 'REAL_EXAM',
        stemBlocks: [{ type: 'text', text: '' }],
        options: [
          { key: 'A', blocks: [{ type: 'text', text: '' }] },
          { key: 'B', blocks: [{ type: 'text', text: '' }] },
          { key: 'C', blocks: [{ type: 'text', text: '' }] },
          { key: 'D', blocks: [{ type: 'text', text: '' }] },
        ],
      });
      return;
    }
    const detail: QuestionDetail = await api.getQuestion(id);
    form.setFieldsValue({
      origin: detail.origin,
      questionTypeId: detail.questionTypeId,
      difficulty: detail.difficulty ?? undefined,
      expectedSeconds: detail.expectedSeconds ?? undefined,
      stemBlocks: detail.stemBlocks,
      stemText: detail.stemText ?? undefined,
      originalContent: detail.originalContent ?? undefined,
      options: detail.options ?? [],
      correctKeys: ((detail.answer?.correctKeys as string[] | undefined) ?? []).join(','),
      explanationBlocks: detail.explanationBlocks ?? [{ type: 'text', text: '' }],
      kpPrimaryNodeId: detail.kpPrimaryNodeId ?? undefined,
      kpNodeIds: detail.kpNodeIds,
      subQuestions: detail.subQuestions.map((s) => ({
        sortOrder: s.sortOrder,
        questionNoText: s.questionNoText ?? undefined,
        stemText: blocksPreview(s.stemBlocks),
        score: s.score ?? undefined,
      })),
    });
  };

  const buildPayload = (values: Record<string, unknown>) => {
    const correctKeys = String(values.correctKeys ?? '')
      .split(/[,，]/)
      .map((s) => s.trim())
      .filter(Boolean);
    const options = (values.options as OptionBlock[] | undefined) ?? [];
    const isChoice = correctKeys.length > 0 || options.length > 0;
    const subQuestions = ((values.subQuestions as { stemText?: string; score?: number; sortOrder?: number; questionNoText?: string }[] | undefined) ?? []).map((s) => ({
      sortOrder: s.sortOrder,
      questionNoText: s.questionNoText,
      stemBlocks: [{ type: 'text', text: s.stemText ?? '' }] as ContentBlock[],
      score: s.score ?? 1,
    }));
    return {
      origin: values.origin as QuestionUpsert['origin'],
      questionTypeId: values.questionTypeId as number,
      difficulty: (values.difficulty as number | undefined) ?? null,
      expectedSeconds: (values.expectedSeconds as number | undefined) ?? null,
      stemBlocks: (values.stemBlocks as ContentBlock[]) ?? [],
      stemText: (values.stemText as string | undefined) ?? undefined,
      originalContent: editingId ? undefined : ((values.originalContent as string | undefined) ?? undefined),
      options: isChoice ? options : [],
      answer: isChoice ? { correctKeys } : {},
      explanationBlocks: ((values.explanationBlocks as ContentBlock[]) ?? []).filter(
        (b) => b.type !== 'text' || (b.text ?? '').trim() !== '',
      ),
      optionShuffleAllowed: false,
      kpPrimaryNodeId: (values.kpPrimaryNodeId as number | undefined) ?? null,
      kpNodeIds: ((values.kpNodeIds as number[] | undefined) ?? (values.kpPrimaryNodeId ? [values.kpPrimaryNodeId as number] : [])),
      subQuestions,
    };
  };

  return (
    <Space direction="vertical" style={{ width: '100%' }} size="middle">
      <Button type="primary" onClick={() => openEditor()}>
        录入新题目
      </Button>
      <Table<QuestionSummary>
        rowKey="id"
        size="small"
        loading={listQuery.isLoading}
        dataSource={listQuery.data?.records ?? []}
        columns={[
          { title: 'ID', dataIndex: 'id', width: 130 },
          {
            title: '来源',
            dataIndex: 'origin',
            width: 130,
            render: (o: string) => (
              <Tag color={o === 'REAL_EXAM' ? 'green' : o.startsWith('AI') ? 'orange' : 'blue'}>{o}</Tag>
            ),
          },
          { title: '状态', dataIndex: 'publishStatus', width: 90, render: (s) => <Tag>{s}</Tag> },
          { title: '题干预览', dataIndex: 'stemPreview', ellipsis: true },
          {
            title: '操作',
            width: 80,
            render: (_, q) => <a onClick={() => openEditor(q.id)}>编辑</a>,
          },
        ]}
      />

      <Drawer
        title={editingId ? `编辑题目 ${editingId}` : '录入新题目（内容块结构化，Phase 1 v0）'}
        width={680}
        open={drawerOpen}
        onClose={() => setDrawerOpen(false)}
        extra={
          <Button
            type="primary"
            loading={saveQuestion.isPending}
            onClick={() => form.submit()}
          >
            保存
          </Button>
        }
      >
        <Form
          form={form}
          layout="vertical"
          onFinish={(values) => saveQuestion.mutate({ id: editingId ?? undefined, data: buildPayload(values) })}
        >
          <Space wrap>
            <Form.Item name="origin" label="来源（红线：不可混标）" rules={[{ required: true }]} style={{ minWidth: 220 }}>
              <Select options={ORIGINS} disabled={!!editingId} />
            </Form.Item>
            <Form.Item name="questionTypeId" label="题型" rules={[{ required: true }]} style={{ minWidth: 180 }}>
              <Select options={(typesQuery.data ?? []).map((t) => ({ value: t.id, label: t.name }))} />
            </Form.Item>
            <Form.Item name="difficulty" label="难度 1-5">
              <InputNumber min={1} max={5} />
            </Form.Item>
            <Form.Item name="expectedSeconds" label="预计秒数">
              <InputNumber min={10} />
            </Form.Item>
          </Space>

          <Form.Item label="题干内容块（type: text/latex/image/table/code）" required>
            <Form.List name="stemBlocks">
              {(fields, { add, remove }) => (
                <>
                  {fields.map((field) => (
                    <Space key={field.key} align="baseline" style={{ display: 'flex', marginBottom: 4 }}>
                      <Form.Item name={[field.name, 'type']} noStyle initialValue="text">
                        <Select
                          style={{ width: 110 }}
                          options={['text', 'latex', 'image', 'table', 'code'].map((t) => ({ value: t }))}
                        />
                      </Form.Item>
                      <Form.Item noStyle shouldUpdate>
                        {() => {
                          const type = form.getFieldValue(['stemBlocks', field.name, 'type']) ?? 'text';
                          return (
                            <Form.Item
                              name={[field.name, type === 'image' ? 'storageKey' : type === 'code' ? 'code' : type === 'latex' ? 'latex' : 'text']}
                              noStyle
                              rules={[{ required: true, message: '内容必填' }]}
                            >
                              <Input
                                style={{ width: 400 }}
                                placeholder={
                                  type === 'latex'
                                    ? 'LaTeX，如 \\frac{a}{b}'
                                    : type === 'image'
                                      ? '对象存储 key'
                                      : type === 'code'
                                        ? '代码内容'
                                        : '文本'
                                }
                              />
                            </Form.Item>
                          );
                        }}
                      </Form.Item>
                      <Button type="link" danger onClick={() => remove(field.name)}>
                        删除
                      </Button>
                    </Space>
                  ))}
                  <Button type="dashed" onClick={() => add({ type: 'text', text: '' })}>
                    + 添加内容块
                  </Button>
                </>
              )}
            </Form.List>
          </Form.Item>

          <Form.Item name="stemText" label="题干纯文本（检索冗余，可选）">
            <Input.TextArea rows={2} />
          </Form.Item>
          {!editingId ? (
            <Form.Item name="originalContent" label="原始文本（只读证据，仅创建时可填）">
              <Input.TextArea rows={2} />
            </Form.Item>
          ) : null}

          <Form.Item label="选项（选择题；key 为原始标识，洗牌不改 key）">
            <Form.List name="options">
              {(fields, { add, remove }) => (
                <>
                  {fields.map((field) => (
                    <Space key={field.key} align="baseline" style={{ display: 'flex', marginBottom: 4 }}>
                      <Form.Item name={[field.name, 'key']} noStyle rules={[{ required: true }]}>
                        <Input style={{ width: 60 }} placeholder="A" />
                      </Form.Item>
                      <Form.Item
                        name={[field.name, 'blocks', 0, 'text']}
                        noStyle
                        rules={[{ required: true, message: '选项内容必填' }]}
                      >
                        <Input style={{ width: 420 }} placeholder="选项内容（文本；复杂内容 Phase 3 编辑器）" />
                      </Form.Item>
                      <Button type="link" danger onClick={() => remove(field.name)}>
                        删除
                      </Button>
                    </Space>
                  ))}
                  <Button type="dashed" onClick={() => add({ key: '', blocks: [{ type: 'text', text: '' }] })}>
                    + 添加选项
                  </Button>
                </>
              )}
            </Form.List>
          </Form.Item>

          <Form.Item
            name="correctKeys"
            label="正确答案 keys（逗号分隔，如 B 或 A,C；⊆ 选项 key）"
            rules={[
              ({ getFieldValue }) => ({
                validator(_, value) {
                  const keys = String(value ?? '')
                    .split(/[,，]/)
                    .map((s: string) => s.trim())
                    .filter(Boolean);
                  const optionKeys = ((getFieldValue('options') as OptionBlock[] | undefined) ?? []).map(
                    (o) => o.key,
                  );
                  if (keys.length === 0 && optionKeys.length > 0) return Promise.reject(new Error('选择题必须给答案'));
                  if (keys.some((k: string) => !optionKeys.includes(k)))
                    return Promise.reject(new Error('答案 key 必须存在于选项中'));
                  return Promise.resolve();
                },
              }),
            ]}
          >
            <Input placeholder="B" />
          </Form.Item>

          <Form.Item label="解析内容块">
            <Form.List name="explanationBlocks">
              {(fields, { add, remove }) => (
                <>
                  {fields.map((field) => (
                    <Space key={field.key} align="baseline" style={{ display: 'flex', marginBottom: 4 }}>
                      <Form.Item name={[field.name, 'type']} noStyle initialValue="text">
                        <Select style={{ width: 110 }} options={['text', 'latex'].map((t) => ({ value: t }))} />
                      </Form.Item>
                      <Form.Item
                        noStyle
                        shouldUpdate
                      >
                        {() => {
                          const type = form.getFieldValue(['explanationBlocks', field.name, 'type']) ?? 'text';
                          return (
                            <Form.Item
                              name={[field.name, type === 'latex' ? 'latex' : 'text']}
                              noStyle
                              rules={[{ required: true }]}
                            >
                              <Input style={{ width: 400 }} />
                            </Form.Item>
                          );
                        }}
                      </Form.Item>
                      <Button type="link" danger onClick={() => remove(field.name)}>
                        删除
                      </Button>
                    </Space>
                  ))}
                  <Button type="dashed" onClick={() => add({ type: 'text', text: '' })}>
                    + 添加解析块
                  </Button>
                </>
              )}
            </Form.List>
          </Form.Item>

          <Form.Item name="kpPrimaryNodeId" label="主知识点">
            <TreeSelect
              treeData={treeQuery.data?.map((n) => ({
                value: n.id,
                title: n.name,
                children: n.children.map((c) => ({
                  value: c.id,
                  title: c.name,
                  children: c.children.map((g) => ({
                    value: g.id,
                    title: g.name,
                    children: g.children
                      .filter((k) => k.nodeType === 'KNOWLEDGE_POINT')
                      .map((k) => ({ value: k.id, title: k.name })),
                  })),
                })),
              }))}
              treeDefaultExpandAll
              showSearch
              treeNodeFilterProp="title"
              style={{ width: '100%' }}
              placeholder="选择知识点（综合题可选章节）"
              allowClear
            />
          </Form.Item>
          <Form.Item name="kpNodeIds" label="辅助知识点（可选）">
            <Select mode="multiple" options={kpOptions} allowClear placeholder="可多选" />
          </Form.Item>

          <Form.Item label="子题（综合题，可选；v0 仅文本题干+分值）">
            <Form.List name="subQuestions">
              {(fields, { add, remove }) => (
                <>
                  {fields.map((field) => (
                    <Space key={field.key} align="baseline" style={{ display: 'flex', marginBottom: 4 }}>
                      <Form.Item name={[field.name, 'questionNoText']} noStyle>
                        <Input style={{ width: 70 }} placeholder="(1)" />
                      </Form.Item>
                      <Form.Item name={[field.name, 'stemText']} noStyle rules={[{ required: true }]}>
                        <Input style={{ width: 340 }} placeholder="子题题干" />
                      </Form.Item>
                      <Form.Item name={[field.name, 'score']} noStyle rules={[{ required: true }]}>
                        <InputNumber min={0.5} step={0.5} placeholder="分值" />
                      </Form.Item>
                      <Button type="link" danger onClick={() => remove(field.name)}>
                        删除
                      </Button>
                    </Space>
                  ))}
                  <Button type="dashed" onClick={() => add({})}>
                    + 添加子题
                  </Button>
                </>
              )}
            </Form.List>
          </Form.Item>
        </Form>
        {editingId && detailQuery.data ? (
          <div style={{ color: 'var(--yx-color-text-muted)', marginTop: 8 }}>
            verification: {detailQuery.data.verificationStatus} · publish: {detailQuery.data.publishStatus}（发布流
            Phase 2）
          </div>
        ) : null}
      </Drawer>
    </Space>
  );
}
