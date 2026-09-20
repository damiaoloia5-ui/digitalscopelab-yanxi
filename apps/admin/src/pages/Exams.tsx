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
  Tabs,
  Tag,
  Tree,
} from 'antd';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import type { DataNode } from 'antd/es/tree';
import { api } from '../api';
import type { Exam, Scheme, SchemeVersion, TreeNode } from '../api/types';

const NODE_TYPE_LABEL: Record<string, string> = {
  SUBJECT: '科目',
  DISCIPLINE: '学科',
  CHAPTER: '章节',
  KNOWLEDGE_POINT: '知识点',
};

function toTreeData(nodes: TreeNode[]): DataNode[] {
  return nodes.map((n) => ({
    key: n.id,
    title: `${NODE_TYPE_LABEL[n.nodeType] ?? n.nodeType} · ${n.name}`,
    children: toTreeData(n.children),
  }));
}

function flatten(nodes: TreeNode[], acc: { id: number; name: string; type: string }[] = []) {
  nodes.forEach((n) => {
    acc.push({ id: n.id, name: n.name, type: n.nodeType });
    flatten(n.children, acc);
  });
  return acc;
}

/** 考试 / 方案 / 版本 / Scope 管理（范围差异纯数据，计划书 7/9 章） */
export function ExamsPage() {
  const { message } = AntdApp.useApp();
  const queryClient = useQueryClient();
  const [examModal, setExamModal] = useState<{ open: boolean; editing?: Exam }>({ open: false });
  const [schemeModal, setSchemeModal] = useState<{ open: boolean; examId?: number; editing?: Scheme }>({
    open: false,
  });
  const [versionModal, setVersionModal] = useState<{ open: boolean; schemeId?: number }>({ open: false });
  const [scopeDrawer, setScopeDrawer] = useState<{ open: boolean; version?: SchemeVersion; schemeId?: number }>({
    open: false,
  });
  const [checked, setChecked] = useState<number[]>([]);
  const [examForm] = Form.useForm();
  const [schemeForm] = Form.useForm();
  const [versionForm] = Form.useForm();

  const examsQuery = useQuery({ queryKey: ['exams'], queryFn: api.listExams });
  const schemesQuery = useQuery({ queryKey: ['schemes'], queryFn: () => api.listSchemes() });

  const treeQuery = useQuery({
    queryKey: ['scheme-tree', scopeDrawer.schemeId],
    queryFn: () => api.schemeTree(scopeDrawer.schemeId!),
    enabled: !!scopeDrawer.schemeId && scopeDrawer.open,
  });

  const createExam = useMutation({
    mutationFn: api.createExam,
    onSuccess: () => {
      message.success('考试已创建');
      setExamModal({ open: false });
      queryClient.invalidateQueries({ queryKey: ['exams'] });
    },
    onError: (e) => message.error(`创建失败：${e.message}`),
  });
  const updateExam = useMutation({
    mutationFn: ({ id, data }: { id: number; data: Parameters<typeof api.updateExam>[1] }) =>
      api.updateExam(id, data),
    onSuccess: () => {
      message.success('已更新');
      setExamModal({ open: false });
      queryClient.invalidateQueries({ queryKey: ['exams'] });
    },
    onError: (e) => message.error(`更新失败：${e.message}`),
  });

  const invalidateSchemes = () => {
    queryClient.invalidateQueries({ queryKey: ['schemes'] });
    queryClient.invalidateQueries({ queryKey: ['exams'] });
  };

  const createScheme = useMutation({
    mutationFn: api.createScheme,
    onSuccess: () => {
      message.success('方案已创建');
      setSchemeModal({ open: false });
      invalidateSchemes();
    },
    onError: (e) => message.error(`创建失败：${e.message}`),
  });
  const updateScheme = useMutation({
    mutationFn: ({ id, data }: { id: number; data: Parameters<typeof api.updateScheme>[1] }) =>
      api.updateScheme(id, data),
    onSuccess: () => {
      message.success('方案已更新');
      setSchemeModal({ open: false });
      invalidateSchemes();
    },
    onError: (e) => message.error(`更新失败：${e.message}`),
  });
  const createVersion = useMutation({
    mutationFn: ({ schemeId, data }: { schemeId: number; data: Parameters<typeof api.createVersion>[1] }) =>
      api.createVersion(schemeId, data),
    onSuccess: () => {
      message.success('版本已创建');
      setVersionModal({ open: false });
      invalidateSchemes();
    },
    onError: (e) => message.error(`创建失败：${e.message}`),
  });
  const saveScope = useMutation({
    mutationFn: ({ versionId, nodeIds }: { versionId: number; nodeIds: number[] }) =>
      api.setScope(versionId, nodeIds),
    onSuccess: () => {
      message.success('Scope 已保存');
      setScopeDrawer({ open: false });
    },
    onError: (e) => message.error(`保存失败：${e.message}`),
  });

  const exams = examsQuery.data ?? [];

  const openScope = async (version: SchemeVersion) => {
    setScopeDrawer({ open: true, version, schemeId: version.schemeId });
    const current = await api.getScope(version.id);
    setChecked(current.nodeIds);
  };

  const schemeTabItems = exams.map((exam) => ({
    key: String(exam.id),
    label: `${exam.name}（${exam.code}）`,
    children: (
      <Space direction="vertical" style={{ width: '100%' }} size="middle">
        <Button
          type="primary"
          onClick={() => {
            schemeForm.resetFields();
            setSchemeModal({ open: true, examId: exam.id });
          }}
        >
          新建方案
        </Button>
        <Table<Scheme>
          rowKey="id"
          size="small"
          dataSource={schemesQuery.data?.filter((s) => s.examId === exam.id) ?? []}
          pagination={false}
          columns={[
            { title: '代码', dataIndex: 'code', width: 120 },
            { title: '名称', dataIndex: 'name' },
            {
              title: '当前版本',
              render: (_, scheme) =>
                scheme.versions.find((v) => v.id === scheme.currentVersionId)?.name ?? '（未设置）',
            },
            {
              title: '版本',
              render: (_, scheme) => (
                <Space wrap>
                  {scheme.versions.map((v) => (
                    <Space key={v.id} size={4}>
                      <Tag>{v.name}</Tag>
                      <a onClick={() => openScope(v)}>配置 Scope</a>
                    </Space>
                  ))}
                  <a
                    onClick={() => {
                      versionForm.resetFields();
                      setVersionModal({ open: true, schemeId: scheme.id });
                    }}
                  >
                    + 新版本
                  </a>
                </Space>
              ),
            },
            {
              title: '操作',
              width: 160,
              render: (_, scheme) => (
                <Space>
                  <a
                    onClick={() => {
                      schemeForm.setFieldsValue({
                        code: scheme.code,
                        name: scheme.name,
                        currentVersionId: scheme.currentVersionId ?? undefined,
                      });
                      setSchemeModal({ open: true, examId: exam.id, editing: scheme });
                    }}
                  >
                    编辑
                  </a>
                </Space>
              ),
            },
          ]}
        />
      </Space>
    ),
  }));

  return (
    <Space direction="vertical" style={{ width: '100%' }} size="middle">
      <Space>
        <Button
          type="primary"
          onClick={() => {
            examForm.resetFields();
            setExamModal({ open: true });
          }}
        >
          新建考试
        </Button>
      </Space>
      <Table<Exam>
        rowKey="id"
        size="small"
        loading={examsQuery.isLoading}
        dataSource={exams}
        pagination={false}
        columns={[
          { title: '代码', dataIndex: 'code', width: 120 },
          { title: '名称', dataIndex: 'name' },
          { title: '状态', dataIndex: 'status', width: 100, render: (s) => <Tag>{s}</Tag> },
          {
            title: '操作',
            width: 100,
            render: (_, exam) => (
              <a
                onClick={() => {
                  examForm.setFieldsValue({ code: exam.code, name: exam.name, description: exam.description });
                  setExamModal({ open: true, editing: exam });
                }}
              >
                编辑
              </a>
            ),
          },
        ]}
      />
      {exams.length > 0 ? <Tabs items={schemeTabItems} /> : null}

      <Modal
        title={examModal.editing ? '编辑考试' : '新建考试'}
        open={examModal.open}
        onCancel={() => setExamModal({ open: false })}
        onOk={() => examForm.submit()}
        destroyOnHidden
      >
        <Form
          form={examForm}
          layout="vertical"
          onFinish={(values) =>
            examModal.editing
              ? updateExam.mutate({ id: examModal.editing!.id, data: values })
              : createExam.mutate(values)
          }
        >
          <Form.Item name="code" label="代码" rules={[{ required: true }]}>
            <Input placeholder="如 MATH / CS_408" />
          </Form.Item>
          <Form.Item name="name" label="名称" rules={[{ required: true }]}>
            <Input />
          </Form.Item>
          <Form.Item name="description" label="描述">
            <Input />
          </Form.Item>
        </Form>
      </Modal>

      <Modal
        title={schemeModal.editing ? '编辑方案' : '新建方案'}
        open={schemeModal.open}
        onCancel={() => setSchemeModal({ open: false })}
        onOk={() => schemeForm.submit()}
        destroyOnHidden
      >
        <Form
          form={schemeForm}
          layout="vertical"
          onFinish={(values) => {
            const payload = { ...values, examId: schemeModal.examId!, status: 'ACTIVE' };
            if (schemeModal.editing) {
              updateScheme.mutate({ id: schemeModal.editing.id, data: payload });
            } else {
              createScheme.mutate(payload);
            }
          }}
        >
          <Form.Item name="code" label="代码" rules={[{ required: true }]}>
            <Input placeholder="如 MATH_2 / CS_408_STD" />
          </Form.Item>
          <Form.Item name="name" label="名称" rules={[{ required: true }]}>
            <Input />
          </Form.Item>
          <Form.Item name="currentVersionId" label="当前版本（可选）">
            <Select
              allowClear
              options={(schemesQuery.data ?? [])
                .find((s) => s.id === schemeModal.editing?.id)
                ?.versions.map((v) => ({ value: v.id, label: v.name })) ?? []}
            />
          </Form.Item>
        </Form>
      </Modal>

      <Modal
        title="新建方案版本"
        open={versionModal.open}
        onCancel={() => setVersionModal({ open: false })}
        onOk={() => versionForm.submit()}
        destroyOnHidden
      >
        <Form
          form={versionForm}
          layout="vertical"
          onFinish={(values) => versionModal.schemeId && createVersion.mutate({ schemeId: versionModal.schemeId, data: values })}
        >
          <Form.Item name="name" label="版本名" rules={[{ required: true }]}>
            <Input placeholder="如 2025 大纲" />
          </Form.Item>
          <Form.Item name="yearFrom" label="起始年份" rules={[{ required: true }]}>
            <InputNumber min={1990} max={2200} style={{ width: '100%' }} />
          </Form.Item>
          <Form.Item name="yearTo" label="结束年份（可空）">
            <InputNumber min={1990} max={2200} style={{ width: '100%' }} />
          </Form.Item>
          <Form.Item name="note" label="备注">
            <Input />
          </Form.Item>
        </Form>
      </Modal>

      <Drawer
        title={`Scope 配置 · ${scopeDrawer.version?.name ?? ''}（勾选=纳入范围的子树根）`}
        width={520}
        open={scopeDrawer.open}
        onClose={() => setScopeDrawer({ open: false })}
        extra={
          <Button
            type="primary"
            loading={saveScope.isPending}
            onClick={() =>
              scopeDrawer.version && saveScope.mutate({ versionId: scopeDrawer.version.id, nodeIds: checked })
            }
          >
            保存 Scope
          </Button>
        }
      >
        {treeQuery.data ? (
          <Tree
            checkable
            defaultExpandAll
            checkedKeys={checked}
            onCheck={(keys) => setChecked((keys as number[]).filter((k) => typeof k === 'number'))}
            treeData={toTreeData(treeQuery.data)}
          />
        ) : (
          '加载中…'
        )}
        {treeQuery.data ? (
          <div style={{ marginTop: 16, color: 'var(--yx-color-text-muted)' }}>
            已选 {checked.length} 个根节点；覆盖知识点{' '}
            {checked.reduce((sum, id) => sum + flatten(treeQuery.data ?? []).filter((n) => n.id === id).length, 0)}（示意）
          </div>
        ) : null}
      </Drawer>
    </Space>
  );
}
