import { useState } from 'react';
import {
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
} from 'antd';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api } from '../api';
import type { Paper, PaperDetail } from '../api/types';

/** 试卷管理：列表 + 结构编辑（section/编入题目/分值） */
export function PapersPage() {
  const { message } = AntdApp.useApp();
  const queryClient = useQueryClient();
  const [createOpen, setCreateOpen] = useState(false);
  const [detailId, setDetailId] = useState<number | null>(null);
  const [sectionModal, setSectionModal] = useState<{ open: boolean; sectionId?: number }>({ open: false });
  const [linkModal, setLinkModal] = useState<{ open: boolean; linkId?: number; questionId?: number }>({
    open: false,
  });
  const [paperForm] = Form.useForm();
  const [sectionForm] = Form.useForm();
  const [linkForm] = Form.useForm();

  const examsQuery = useQuery({ queryKey: ['exams'], queryFn: api.listExams });
  const schemesQuery = useQuery({ queryKey: ['schemes'], queryFn: () => api.listSchemes() });
  const typesQuery = useQuery({ queryKey: ['question-types'], queryFn: api.listQuestionTypes });

  const papersQuery = useQuery({
    queryKey: ['papers'],
    queryFn: () => api.listPapers({ page: 1, size: 50 }),
  });
  const detailQuery = useQuery({
    queryKey: ['paper', detailId],
    queryFn: () => api.getPaper(detailId!),
    enabled: !!detailId,
  });

  const refresh = () => {
    queryClient.invalidateQueries({ queryKey: ['papers'] });
    queryClient.invalidateQueries({ queryKey: ['paper', detailId] });
  };

  const createPaper = useMutation({
    mutationFn: api.createPaper,
    onSuccess: () => {
      message.success('试卷已创建');
      setCreateOpen(false);
      refresh();
    },
    onError: (e) => message.error(`创建失败：${e.message}`),
  });
  const updatePaper = useMutation({
    mutationFn: ({ id, data }: { id: number; data: Parameters<typeof api.updatePaper>[1] }) => api.updatePaper(id, data),
    onSuccess: () => {
      message.success('已更新');
      refresh();
    },
    onError: (e) => message.error(`更新失败：${e.message}`),
  });
  const saveSection = useMutation({
    mutationFn: ({
      paperId,
      sectionId,
      data,
    }: {
      paperId: number;
      sectionId?: number;
      data: { sortOrder: number; title: string; questionTypeId?: number | null };
    }) => (sectionId ? api.updateSection(paperId, sectionId, data) : api.addSection(paperId, data)),
    onSuccess: () => {
      message.success('Section 已保存');
      setSectionModal({ open: false });
      refresh();
    },
    onError: (e) => message.error(`保存失败：${e.message}`),
  });
  const removeSection = useMutation({
    mutationFn: ({ paperId, sectionId }: { paperId: number; sectionId: number }) =>
      api.deleteSection(paperId, sectionId),
    onSuccess: () => {
      message.success('Section 已删除');
      refresh();
    },
    onError: (e) => message.error(`删除失败：${e.message}`),
  });
  const saveLink = useMutation({
    mutationFn: ({
      paperId,
      linkId,
      data,
    }: {
      paperId: number;
      linkId?: number;
      data: { questionId: number; sectionId?: number | null; sortOrder: number; score: number };
    }) =>
      linkId ? api.updateLinkedQuestion(paperId, linkId, data) : api.linkQuestion(paperId, data),
    onSuccess: () => {
      message.success('已编入/更新');
      setLinkModal({ open: false });
      refresh();
    },
    onError: (e) => message.error(`保存失败：${e.message}`),
  });
  const removeLink = useMutation({
    mutationFn: ({ paperId, linkId }: { paperId: number; linkId: number }) => api.unlinkQuestion(paperId, linkId),
    onSuccess: () => {
      message.success('已移出');
      refresh();
    },
    onError: (e) => message.error(`删除失败：${e.message}`),
  });

  const detail: PaperDetail | undefined = detailQuery.data;

  return (
    <Space direction="vertical" style={{ width: '100%' }} size="middle">
      <Button type="primary" onClick={() => { paperForm.resetFields(); setCreateOpen(true); }}>
        新建试卷
      </Button>
      <Table<Paper>
        rowKey="id"
        size="small"
        loading={papersQuery.isLoading}
        dataSource={papersQuery.data?.records ?? []}
        columns={[
          { title: '年份', dataIndex: 'year', width: 80 },
          { title: '名称', dataIndex: 'name' },
          { title: '状态', dataIndex: 'status', width: 90, render: (s) => <Tag>{s}</Tag> },
          {
            title: '操作',
            width: 140,
            render: (_, p) => (
              <a onClick={() => setDetailId(p.id)}>结构编辑</a>
            ),
          },
        ]}
      />

      <Modal
        title="新建试卷"
        open={createOpen}
        onCancel={() => setCreateOpen(false)}
        onOk={() => paperForm.submit()}
        destroyOnHidden
      >
        <Form form={paperForm} layout="vertical" onFinish={(v) => createPaper.mutate(v)}>
          <Form.Item name="examId" label="考试" rules={[{ required: true }]}>
            <Select options={(examsQuery.data ?? []).map((e) => ({ value: e.id, label: e.name }))} />
          </Form.Item>
          <Form.Item name="schemeId" label="方案" rules={[{ required: true }]}>
            <Select options={(schemesQuery.data ?? []).map((s) => ({ value: s.id, label: s.name }))} />
          </Form.Item>
          <Form.Item name="year" label="年份" rules={[{ required: true }]}>
            <InputNumber min={1990} max={2200} style={{ width: '100%' }} />
          </Form.Item>
          <Form.Item name="name" label="名称" rules={[{ required: true }]}>
            <Input placeholder="如 2024年数学二" />
          </Form.Item>
        </Form>
      </Modal>

      <Drawer
        title={`试卷结构 · ${detail?.paper.name ?? ''}（总分 ${detail?.totalScore ?? '-'}）`}
        width={640}
        open={!!detailId}
        onClose={() => setDetailId(null)}
      >
        {detail ? (
          <Space direction="vertical" style={{ width: '100%' }} size="middle">
            <Space>
              <Button
                onClick={() => {
                  const p = detail.paper;
                  paperForm.setFieldsValue({
                    examId: p.examId,
                    schemeId: p.schemeId,
                    schemeVersionId: p.schemeVersionId ?? undefined,
                    year: p.year,
                    name: p.name,
                    structureConfirmed: p.structureConfirmed,
                  });
                }}
              >
                载入基础信息到下方
              </Button>
              <Button
                onClick={() => {
                  sectionForm.resetFields();
                  setSectionModal({ open: true });
                }}
              >
                新增 Section
              </Button>
              <Button
                onClick={() => {
                  linkForm.resetFields();
                  setLinkModal({ open: true });
                }}
              >
                编入题目
              </Button>
            </Space>

            <Table
              rowKey="id"
              size="small"
              pagination={false}
              dataSource={detail.sections}
              columns={[
                { title: '#', dataIndex: 'sortOrder', width: 50 },
                { title: 'Section', dataIndex: 'title' },
                {
                  title: '操作',
                  width: 120,
                  render: (_, s) => (
                    <Space>
                      <a
                        onClick={() => {
                          sectionForm.setFieldsValue({
                            sortOrder: s.sortOrder,
                            title: s.title,
                            questionTypeId: s.questionTypeId ?? undefined,
                          });
                          setSectionModal({ open: true, sectionId: s.id });
                        }}
                      >
                        编辑
                      </a>
                      <a
                        onClick={() =>
                          removeSection.mutate({ paperId: detail.paper.id, sectionId: s.id })
                        }
                      >
                        删除
                      </a>
                    </Space>
                  ),
                },
              ]}
            />

            <Table
              rowKey="linkId"
              size="small"
              pagination={false}
              dataSource={detail.questions}
              columns={[
                { title: '卷内序号', dataIndex: 'sortOrder', width: 90 },
                { title: '题目 ID', dataIndex: 'questionId', width: 140 },
                { title: '分值', dataIndex: 'score', width: 80 },
                { title: 'Section', dataIndex: 'sectionId', width: 100 },
                {
                  title: '操作',
                  width: 120,
                  render: (_, link) => (
                    <Space>
                      <a
                        onClick={() => {
                          linkForm.setFieldsValue({
                            questionId: link.questionId,
                            sectionId: link.sectionId ?? undefined,
                            sortOrder: link.sortOrder,
                            score: link.score,
                          });
                          setLinkModal({ open: true, linkId: link.linkId, questionId: link.questionId });
                        }}
                      >
                        编辑
                      </a>
                      <a
                        onClick={() =>
                          removeLink.mutate({ paperId: detail.paper.id, linkId: link.linkId })
                        }
                      >
                        移出
                      </a>
                    </Space>
                  ),
                },
              ]}
            />

            <Form
              form={paperForm}
              layout="vertical"
              onFinish={(v) => updatePaper.mutate({ id: detail.paper.id, data: v })}
            >
              <Space wrap>
                <Form.Item name="year" label="年份" rules={[{ required: true }]}>
                  <InputNumber min={1990} max={2200} />
                </Form.Item>
                <Form.Item name="name" label="名称" rules={[{ required: true }]}>
                  <Input style={{ width: 240 }} />
                </Form.Item>
                <Form.Item name="structureConfirmed" label="结构已确认" valuePropName="checked">
                  <Select
                    style={{ width: 120 }}
                    options={[
                      { value: true, label: '是' },
                      { value: false, label: '否' },
                    ]}
                  />
                </Form.Item>
                <Button htmlType="submit">保存基础信息</Button>
              </Space>
            </Form>
          </Space>
        ) : (
          '加载中…'
        )}
      </Drawer>

      <Modal
        title={sectionModal.sectionId ? '编辑 Section' : '新增 Section'}
        open={sectionModal.open}
        onCancel={() => setSectionModal({ open: false })}
        onOk={() => sectionForm.submit()}
        destroyOnHidden
      >
        <Form
          form={sectionForm}
          layout="vertical"
          onFinish={(v) =>
            detailId &&
            saveSection.mutate({
              paperId: detailId,
              sectionId: sectionModal.sectionId,
              data: { ...v, questionTypeId: v.questionTypeId ?? null },
            })
          }
        >
          <Form.Item name="sortOrder" label="序号" rules={[{ required: true }]}>
            <InputNumber min={1} style={{ width: '100%' }} />
          </Form.Item>
          <Form.Item name="title" label="标题" rules={[{ required: true }]}>
            <Input placeholder="如 一、单项选择题" />
          </Form.Item>
          <Form.Item name="questionTypeId" label="题型（可选）">
            <Select
              allowClear
              options={(typesQuery.data ?? []).map((t) => ({ value: t.id, label: t.name }))}
            />
          </Form.Item>
        </Form>
      </Modal>

      <Modal
        title={linkModal.linkId ? '更新编入题目' : '编入题目'}
        open={linkModal.open}
        onCancel={() => setLinkModal({ open: false })}
        onOk={() => linkForm.submit()}
        destroyOnHidden
      >
        <Form
          form={linkForm}
          layout="vertical"
          onFinish={(v) =>
            detailId &&
            saveLink.mutate({
              paperId: detailId,
              linkId: linkModal.linkId,
              data: { ...v, sectionId: v.sectionId ?? null },
            })
          }
        >
          <Form.Item name="questionId" label="题目 ID" rules={[{ required: true }]}>
            <InputNumber style={{ width: '100%' }} min={1} />
          </Form.Item>
          <Form.Item name="sectionId" label="Section（可选）">
            <Select
              allowClear
              options={(detail?.sections ?? []).map((s) => ({
                value: s.id,
                label: `${s.sortOrder}. ${s.title}`,
              }))}
            />
          </Form.Item>
          <Form.Item name="sortOrder" label="卷内序号" rules={[{ required: true }]}>
            <InputNumber min={1} style={{ width: '100%' }} />
          </Form.Item>
          <Form.Item name="score" label="分值" rules={[{ required: true }]}>
            <InputNumber min={0.5} step={0.5} style={{ width: '100%' }} />
          </Form.Item>
        </Form>
      </Modal>
    </Space>
  );
}
