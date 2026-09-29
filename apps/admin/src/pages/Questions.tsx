import { useState } from 'react';
import {
  Alert,
  App as AntdApp,
  Button,
  Drawer,
  Form,
  Input,
  InputNumber,
  Modal,
  Select,
  Space,
  Table,
  Tag,
  TreeSelect,
  Upload,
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

/** 批量导入示例（与后端 QuestionUpsertRequest 一一对应；questionTypeId 需换成环境实际值） */
const IMPORT_EXAMPLE = [
  {
    origin: 'REAL_EXAM',
    questionTypeId: 1,
    difficulty: 3,
    expectedSeconds: 180,
    stemBlocks: [{ type: 'text', text: '设函数 f(x) 在 x=0 处可导，且 f(0)=0，则 …' }],
    stemText: '设函数 f(x) 在 x=0 处可导…（检索冗余，可选）',
    options: [
      { key: 'A', blocks: [{ type: 'text', text: '选项 A 内容' }] },
      { key: 'B', blocks: [{ type: 'text', text: '选项 B 内容' }] },
      { key: 'C', blocks: [{ type: 'text', text: '选项 C 内容' }] },
      { key: 'D', blocks: [{ type: 'text', text: '选项 D 内容' }] },
    ],
    answer: { correctKeys: ['B'] },
    explanationBlocks: [{ type: 'text', text: '解析：…' }],
    optionShuffleAllowed: true,
    kpPrimaryNodeId: null,
    kpNodeIds: [],
    paperId: 8001,
    paperSortOrder: 1,
    paperScore: 10,
  },
];

/** 题目列表 + 人工录入/编辑器 v0 + 批量导入（内容块/选项/答案/知识点/子题；计划书 11/17 章） */
export function QuestionsPage() {
  const { message } = AntdApp.useApp();
  const queryClient = useQueryClient();
  const [editingId, setEditingId] = useState<number | null>(null);
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [form] = Form.useForm();
  const [importOpen, setImportOpen] = useState(false);
  const [importText, setImportText] = useState('');
  const [importResult, setImportResult] = useState<Awaited<ReturnType<typeof api.batchImportQuestions>> | null>(null);
  const [importError, setImportError] = useState('');
  const [selectedIds, setSelectedIds] = useState<number[]>([]);
  const [bulkResult, setBulkResult] = useState<Awaited<ReturnType<typeof api.bulkVerifyPublish>> | null>(null);

  const bulkPublishMutation = useMutation({
    mutationFn: (ids: number[]) => api.bulkVerifyPublish(ids),
    onSuccess: (rows) => {
      const ok = rows.filter((r) => r.ok).length;
      const fail = rows.length - ok;
      setBulkResult(rows);
      message.success(`批量核验+发布完成：成功 ${ok} / 未过门禁 ${fail}（失败明细见弹窗）`);
      queryClient.invalidateQueries({ queryKey: ['questions'] });
    },
    onError: (e: Error) => message.error(`批量发布失败：${e.message}`),
  });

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

  const runImport = useMutation({
    mutationFn: (items: unknown[]) => api.batchImportQuestions(items),
    onSuccess: (r) => {
      setImportResult(r);
      setImportError('');
      queryClient.invalidateQueries({ queryKey: ['questions'] });
      if (r.failed === 0) message.success(`导入成功 ${r.ok}/${r.total}（全部 DRAFT，待审核发布）`);
      else message.warning(`完成：成功 ${r.ok}，失败 ${r.failed}（见下方明细）`);
    },
    onError: (e) => {
      setImportResult(null);
      setImportError(e.message);
    },
  });

  const submitImport = () => {
    setImportResult(null);
    setImportError('');
    let items: unknown;
    try {
      items = JSON.parse(importText);
    } catch {
      setImportError('JSON 解析失败：请检查格式（必须是一个数组 [...]）');
      return;
    }
    if (!Array.isArray(items)) {
      setImportError('顶层必须是数组：[{...题目1}, {...题目2}]');
      return;
    }
    if (items.length === 0) {
      setImportError('数组为空');
      return;
    }
    if (items.length > 200) {
      setImportError(`单批最多 200 题（当前 ${items.length}），请分批`);
      return;
    }
    runImport.mutate(items);
  };

  const downloadExample = () => {
    const blob = new Blob([JSON.stringify(IMPORT_EXAMPLE, null, 2)], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = 'yanxi-batch-import-example.json';
    a.click();
    URL.revokeObjectURL(url);
  };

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
      <Space>
        <Button type="primary" onClick={() => openEditor()}>
          录入新题目
        </Button>
        <Button
          onClick={() => {
            setImportResult(null);
            setImportError('');
            setImportOpen(true);
          }}
        >
          批量导入（JSON）
        </Button>
        <Button
          danger
          disabled={selectedIds.length === 0 || bulkPublishMutation.isPending}
          loading={bulkPublishMutation.isPending}
          onClick={() => bulkPublishMutation.mutate(selectedIds)}
        >
          核验并发布选中 {selectedIds.length > 0 ? `(${selectedIds.length})` : ''} 题
        </Button>
      </Space>
      <Modal
        open={!!bulkResult}
        title="批量发布结果（逐题走全量发布门禁）"
        footer={null}
        onCancel={() => setBulkResult(null)}
        width={720}
      >
        {bulkResult && (
          <>
            <Alert
              type={bulkResult.every((r) => r.ok) ? 'success' : 'warning'}
              message={`成功 ${bulkResult.filter((r) => r.ok).length} / ${bulkResult.length}`}
              description="未过门禁的题保持 DRAFT：按错误码补数据（答案缺失→编辑补答案；来源缺失→补溯源）后重试。"
            />
            <Table
              size="small"
              rowKey="questionId"
              dataSource={bulkResult}
              pagination={false}
              scroll={{ y: 360 }}
              columns={[
                { title: '题目', dataIndex: 'questionId', width: 150 },
                {
                  title: '结果',
                  dataIndex: 'ok',
                  width: 90,
                  render: (ok: boolean) => (ok ? <Tag color="green">已发布</Tag> : <Tag color="orange">未过门禁</Tag>),
                },
                { title: '原因', dataIndex: 'error', ellipsis: true },
              ]}
            />
          </>
        )}
      </Modal>
      <Table<QuestionSummary>
        rowKey="id"
        size="small"
        loading={listQuery.isLoading}
        dataSource={listQuery.data?.records ?? []}
        rowSelection={{ selectedRowKeys: selectedIds, onChange: (keys) => setSelectedIds(keys as number[]) }}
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

      <Modal
        title="批量导入题目（JSON 数组，单批 ≤200 题）"
        open={importOpen}
        onCancel={() => setImportOpen(false)}
        width={760}
        footer={[
          <Button key="example" onClick={downloadExample}>
            下载示例 JSON
          </Button>,
          <Button key="cancel" onClick={() => setImportOpen(false)}>
            关闭
          </Button>,
          <Button key="submit" type="primary" loading={runImport.isPending} disabled={!importText.trim()} onClick={submitImport}>
            开始导入
          </Button>,
        ]}
      >
        <Space direction="vertical" style={{ width: '100%' }} size="small">
          <Alert
            type="info"
            showIcon
            message="导入语义"
            description={
              <ul style={{ margin: 0, paddingLeft: 18 }}>
                <li>字段与「录入新题目」一致；<b>questionTypeId / paperId / kpPrimaryNodeId 用本环境实际 ID</b>（题型见「题型与考法」页，试卷见「试卷」页）</li>
                <li>逐题独立导入：单题失败不影响其他题，完成后逐条报告原因</li>
                <li>全部以 <b>DRAFT</b> 入库——统一去「审核工作台」人工发布（内容门禁不绕过）</li>
                <li>公式用 <code>{'{ type: "latex", latex: "\\\\frac{a}{b}" }'}</code> 块；选择题答案 <code>answer:{'{ correctKeys: ["B"] }'}</code></li>
              </ul>
            }
          />
          <Upload
            accept=".json,application/json"
            maxCount={1}
            showUploadList={false}
            beforeUpload={(file) => {
              file.text().then((t) => {
                setImportText(t);
                setImportResult(null);
                setImportError('');
                message.success(`已读取 ${file.name}`);
              });
              return false;
            }}
          >
            <Button>选择 .json 文件</Button>
          </Upload>
          <Input.TextArea
            rows={10}
            value={importText}
            onChange={(e) => setImportText(e.target.value)}
            placeholder='粘贴 JSON 数组，如 [{"origin":"REAL_EXAM","questionTypeId":1,"stemBlocks":[{"type":"text","text":"…"}],...}]'
            style={{ fontFamily: 'monospace', fontSize: 12 }}
          />
          {importError ? <Alert type="error" showIcon message={importError} /> : null}
          {importResult ? (
            <>
              <Alert
                type={importResult.failed === 0 ? 'success' : 'warning'}
                showIcon
                message={`成功 ${importResult.ok} / ${importResult.total}，失败 ${importResult.failed}（全部为 DRAFT，待审核发布）`}
              />
              {importResult.failed > 0 ? (
                <Table
                  rowKey="index"
                  size="small"
                  pagination={false}
                  scroll={{ y: 240 }}
                  dataSource={importResult.results.filter((r) => !r.ok)}
                  columns={[
                    { title: '序号', dataIndex: 'index', width: 70 },
                    { title: '失败原因', dataIndex: 'error' },
                  ]}
                />
              ) : null}
            </>
          ) : null}
        </Space>
      </Modal>
    </Space>
  );
}
