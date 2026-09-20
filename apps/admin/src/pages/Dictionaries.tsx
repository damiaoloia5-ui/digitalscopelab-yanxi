import { useState } from 'react';
import { App as AntdApp, Button, Form, Input, InputNumber, Modal, Select, Space, Table, Tabs, Tag } from 'antd';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api } from '../api';
import type { Pattern, QuestionType } from '../api/types';

/** 题型字典 + 考法（Phase 1 最小 CRUD；考法治理 Phase 4） */
export function DictionariesPage() {
  const { message } = AntdApp.useApp();
  const queryClient = useQueryClient();
  const [typeModal, setTypeModal] = useState<{ open: boolean; editing?: QuestionType }>({ open: false });
  const [patternModal, setPatternModal] = useState<{ open: boolean; editing?: Pattern }>({ open: false });
  const [typeForm] = Form.useForm();
  const [patternForm] = Form.useForm();

  const typesQuery = useQuery({ queryKey: ['question-types'], queryFn: api.listQuestionTypes });
  const patternsQuery = useQuery({ queryKey: ['patterns'], queryFn: () => api.listPatterns() });

  const saveType = useMutation({
    mutationFn: ({ id, data }: { id?: number; data: Parameters<typeof api.updateQuestionType>[1] }) =>
      id ? api.updateQuestionType(id, data) : api.createQuestionType(data),
    onSuccess: () => {
      message.success('已保存');
      setTypeModal({ open: false });
      queryClient.invalidateQueries({ queryKey: ['question-types'] });
    },
    onError: (e) => message.error(`保存失败：${e.message}`),
  });

  const savePattern = useMutation({
    mutationFn: ({ id, data }: { id?: number; data: Parameters<typeof api.updatePattern>[1] }) =>
      id ? api.updatePattern(id, data) : api.createPattern(data),
    onSuccess: () => {
      message.success('已保存');
      setPatternModal({ open: false });
      queryClient.invalidateQueries({ queryKey: ['patterns'] });
    },
    onError: (e) => message.error(`保存失败：${e.message}`),
  });

  const types = typesQuery.data ?? [];

  return (
    <>
      <Tabs
        items={[
        {
          key: 'types',
          label: '题型字典',
          children: (
            <Space direction="vertical" style={{ width: '100%' }}>
              <Button
                type="primary"
                onClick={() => {
                  typeForm.resetFields();
                  setTypeModal({ open: true });
                }}
              >
                新建题型
              </Button>
              <Table<QuestionType>
                rowKey="id"
                size="small"
                loading={typesQuery.isLoading}
                dataSource={types}
                pagination={false}
                columns={[
                  { title: '代码', dataIndex: 'code', width: 160 },
                  { title: '名称', dataIndex: 'name' },
                  { title: '批改路由', dataIndex: 'gradingRoute', width: 140 },
                  { title: '状态', dataIndex: 'status', width: 100, render: (s) => <Tag>{s}</Tag> },
                  {
                    title: '操作',
                    width: 100,
                    render: (_, t) => (
                      <a
                        onClick={() => {
                          typeForm.setFieldsValue({
                            code: t.code,
                            name: t.name,
                            gradingRoute: t.gradingRoute,
                            sortOrder: t.sortOrder,
                            status: t.status,
                          });
                          setTypeModal({ open: true, editing: t });
                        }}
                      >
                        编辑
                      </a>
                    ),
                  },
                ]}
              />
            </Space>
          ),
        },
        {
          key: 'patterns',
          label: '考法',
          children: (
            <Space direction="vertical" style={{ width: '100%' }}>
              <Button
                type="primary"
                onClick={() => {
                  patternForm.resetFields();
                  setPatternModal({ open: true });
                }}
              >
                新建考法
              </Button>
              <Table<Pattern>
                rowKey="id"
                size="small"
                loading={patternsQuery.isLoading}
                dataSource={patternsQuery.data ?? []}
                pagination={false}
                columns={[
                  { title: 'Slug', dataIndex: 'slug', width: 260 },
                  { title: '名称', dataIndex: 'name' },
                  { title: '锚点节点', dataIndex: 'disciplineNodeId', width: 130 },
                  { title: '状态', dataIndex: 'status', width: 100, render: (s) => <Tag>{s}</Tag> },
                  {
                    title: '操作',
                    width: 100,
                    render: (_, p) => (
                      <a
                        onClick={() => {
                          patternForm.setFieldsValue({
                            disciplineNodeId: p.disciplineNodeId,
                            slug: p.slug,
                            name: p.name,
                            description: p.description,
                          });
                          setPatternModal({ open: true, editing: p });
                        }}
                      >
                        编辑
                      </a>
                    ),
                  },
                ]}
              />
            </Space>
          ),
        },
      ]}
      />

      <Modal
        title={typeModal.editing ? '编辑题型' : '新建题型'}
        open={typeModal.open}
        onCancel={() => setTypeModal({ open: false })}
        onOk={() => typeForm.submit()}
        destroyOnHidden
      >
        <Form
          form={typeForm}
          layout="vertical"
          onFinish={(values) =>
            saveType.mutate({ id: typeModal.editing?.id, data: values })
          }
        >
          <Form.Item name="code" label="代码" rules={[{ required: true }]}>
            <Input placeholder="如 SINGLE_CHOICE" />
          </Form.Item>
          <Form.Item name="name" label="名称" rules={[{ required: true }]}>
            <Input />
          </Form.Item>
          <Form.Item name="gradingRoute" label="批改路由">
            <Select
              options={[
                { value: 'RULE_CHOICE', label: 'RULE_CHOICE（选择规则批改）' },
                { value: 'ALIAS_L3', label: 'ALIAS_L3（填空三级判定）' },
                { value: 'RUBRIC', label: 'RUBRIC（主观评分点）' },
              ]}
            />
          </Form.Item>
          <Form.Item name="sortOrder" label="排序">
            <InputNumber min={0} style={{ width: '100%' }} />
          </Form.Item>
          <Form.Item name="status" label="状态">
            <Select
              options={[
                { value: 'ACTIVE', label: 'ACTIVE' },
                { value: 'INACTIVE', label: 'INACTIVE' },
              ]}
            />
          </Form.Item>
        </Form>
      </Modal>

      <Modal
        title={patternModal.editing ? '编辑考法' : '新建考法'}
        open={patternModal.open}
        onCancel={() => setPatternModal({ open: false })}
        onOk={() => patternForm.submit()}
        destroyOnHidden
      >
        <Form
          form={patternForm}
          layout="vertical"
          onFinish={(values) => savePattern.mutate({ id: patternModal.editing?.id, data: values })}
        >
          <Form.Item name="disciplineNodeId" label="锚点节点 ID（学科/章节）" rules={[{ required: true }]}>
            <InputNumber style={{ width: '100%' }} min={1} />
          </Form.Item>
          <Form.Item name="slug" label="Slug" rules={[{ required: true }]}>
            <Input placeholder="如 os-virtual-memory-page-replacement" />
          </Form.Item>
          <Form.Item name="name" label="名称" rules={[{ required: true }]}>
            <Input />
          </Form.Item>
          <Form.Item name="description" label="考法定义/识别特征">
            <Input.TextArea rows={3} />
          </Form.Item>
        </Form>
      </Modal>
    </>
  );
}
