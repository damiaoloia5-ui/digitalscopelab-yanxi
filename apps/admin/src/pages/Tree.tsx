import { useState } from 'react';
import { App as AntdApp, Button, Form, Input, InputNumber, Modal, Select, Space, Tree } from 'antd';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import type { DataNode } from 'antd/es/tree';
import { api } from '../api';
import type { TreeNode } from '../api/types';

const NODE_TYPE_LABEL: Record<string, string> = {
  SUBJECT: '科目',
  DISCIPLINE: '学科',
  CHAPTER: '章节',
  KNOWLEDGE_POINT: '知识点',
};

interface UiNode extends TreeNode {
  children: UiNode[];
}

function toUi(nodes: TreeNode[]): UiNode[] {
  return nodes.map((n) => ({ ...n, children: toUi(n.children) }));
}

function toTreeData(nodes: UiNode[], onSelect: (id: number) => void): DataNode[] {
  return nodes.map((n) => ({
    key: n.id,
    title: (
      <span>
        <span style={{ color: n.status === 'DEPRECATED' ? 'var(--yx-color-text-muted)' : undefined }}>
          {NODE_TYPE_LABEL[n.nodeType]} · {n.name}
        </span>
        {n.status === 'DEPRECATED' ? <span style={{ marginLeft: 6 }}>（已废弃）</span> : null}
      </span>
    ),
    children: toTreeData(n.children, onSelect),
  }));
}

function findNode(nodes: UiNode[], id: number): UiNode | undefined {
  for (const n of nodes) {
    if (n.id === id) return n;
    const hit = findNode(n.children, id);
    if (hit) return hit;
  }
  return undefined;
}

function childTypeOf(type?: string): string {
  switch (type) {
    case 'SUBJECT':
      return 'DISCIPLINE';
    case 'DISCIPLINE':
      return 'CHAPTER';
    case 'CHAPTER':
      return 'KNOWLEDGE_POINT';
    default:
      return 'SUBJECT';
  }
}

/** 知识树管理：新建/改名/排序/废弃/移动（闭包表事务由后端维护） */
export function TreePage() {
  const { message } = AntdApp.useApp();
  const queryClient = useQueryClient();
  const [selected, setSelected] = useState<number | null>(null);
  const [nodeModal, setNodeModal] = useState<{ open: boolean; mode: 'create' | 'edit'; parentId?: number | null }>({
    open: false,
    mode: 'create',
  });
  const [moveModal, setMoveModal] = useState<{ open: boolean }>({ open: false });
  const [form] = Form.useForm();

  const treeQuery = useQuery({ queryKey: ['full-tree'], queryFn: api.fullTree });
  const tree = toUi(treeQuery.data ?? []);
  const current = selected != null ? findNode(tree, selected) : undefined;

  const refresh = () => queryClient.invalidateQueries({ queryKey: ['full-tree'] });

  const createNode = useMutation({
    mutationFn: api.createNode,
    onSuccess: () => {
      message.success('节点已创建');
      setNodeModal({ open: false, mode: 'create' });
      refresh();
    },
    onError: (e) => message.error(`创建失败：${e.message}`),
  });
  const updateNode = useMutation({
    mutationFn: ({ id, data }: { id: number; data: Parameters<typeof api.updateNode>[1] }) => api.updateNode(id, data),
    onSuccess: () => {
      message.success('节点已更新');
      setNodeModal({ open: false, mode: 'create' });
      refresh();
    },
    onError: (e) => message.error(`更新失败：${e.message}`),
  });
  const moveNode = useMutation({
    mutationFn: ({ id, newParentId }: { id: number; newParentId: number }) => api.moveNode(id, newParentId),
    onSuccess: () => {
      message.success('子树已移动');
      setMoveModal({ open: false });
      refresh();
    },
    onError: (e) => message.error(`移动失败：${e.message}`),
  });

  return (
    <Space direction="vertical" style={{ width: '100%' }} size="middle">
      <Space>
        <Button
          type="primary"
          onClick={() => {
            form.resetFields();
            setNodeModal({ open: true, mode: 'create', parentId: null });
          }}
        >
          新建科目根
        </Button>
        {current ? (
          <>
            <Button
              onClick={() => {
                form.setFieldsValue({
                  name: current.name,
                  sortOrder: current.sortOrder,
                  status: current.status,
                });
                setNodeModal({ open: true, mode: 'edit', parentId: current.parentId });
              }}
            >
              编辑当前
            </Button>
            {current.nodeType !== 'SUBJECT' ? (
              <Button
                onClick={() => {
                  form.resetFields();
                  setNodeModal({ open: true, mode: 'create', parentId: current.id });
                }}
              >
                新建子节点（{NODE_TYPE_LABEL[childTypeOf(current.nodeType)]}）
              </Button>
            ) : null}
            {current.nodeType !== 'SUBJECT' ? (
              <Button onClick={() => setMoveModal({ open: true })}>移动子树</Button>
            ) : null}
          </>
        ) : (
          <span style={{ color: 'var(--yx-color-text-muted)' }}>选择一个节点进行操作</span>
        )}
      </Space>

      {treeQuery.isLoading ? (
        '加载中…'
      ) : (
        <Tree
          defaultExpandAll
          selectedKeys={selected != null ? [selected] : []}
          onSelect={(keys) => {
            const key = keys[0];
            setSelected(typeof key === 'number' ? key : null);
          }}
          treeData={toTreeData(tree, () => {})}
        />
      )}

      <Modal
        title={nodeModal.mode === 'create' ? '新建节点' : `编辑节点 · ${current?.name ?? ''}`}
        open={nodeModal.open}
        onCancel={() => setNodeModal({ open: false, mode: 'create' })}
        onOk={() => form.submit()}
        destroyOnHidden
      >
        <Form
          form={form}
          layout="vertical"
          onFinish={(values) => {
            if (nodeModal.mode === 'create') {
              const parent = nodeModal.parentId != null ? findNode(tree, nodeModal.parentId) : undefined;
              createNode.mutate({
                parentId: nodeModal.parentId ?? null,
                nodeType: childTypeOf(parent?.nodeType),
                name: values.name,
                sortOrder: values.sortOrder ?? 0,
                status: 'ACTIVE',
              });
            } else if (current) {
              updateNode.mutate({
                id: current.id,
                data: {
                  parentId: current.parentId ?? null,
                  nodeType: current.nodeType,
                  name: values.name,
                  sortOrder: values.sortOrder ?? 0,
                  status: values.status ?? current.status,
                },
              });
            }
          }}
        >
          <Form.Item name="name" label="名称" rules={[{ required: true }]}>
            <Input />
          </Form.Item>
          <Form.Item name="sortOrder" label="排序">
            <InputNumber min={0} style={{ width: '100%' }} />
          </Form.Item>
          {nodeModal.mode === 'edit' ? (
            <Form.Item name="status" label="状态">
              <Select
                options={[
                  { value: 'ACTIVE', label: 'ACTIVE' },
                  { value: 'DEPRECATED', label: 'DEPRECATED（软废弃，题目与历史保留）' },
                ]}
              />
            </Form.Item>
          ) : null}
        </Form>
      </Modal>

      <Modal
        title={`移动子树 · ${current?.name ?? ''}`}
        open={moveModal.open}
        onCancel={() => setMoveModal({ open: false })}
        onOk={() => form.submit()}
        destroyOnHidden
      >
        <Form
          form={form}
          layout="vertical"
          onFinish={(values) =>
            current && values.newParentId && moveNode.mutate({ id: current.id, newParentId: values.newParentId })
          }
        >
          <Form.Item name="newParentId" label="新父节点（输入节点 ID）" rules={[{ required: true }]}>
            <InputNumber style={{ width: '100%' }} min={1} />
          </Form.Item>
        </Form>
      </Modal>
    </Space>
  );
}
