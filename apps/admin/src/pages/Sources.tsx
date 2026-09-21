import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  App as AntdApp,
  Button,
  Form,
  Input,
  Modal,
  Select,
  Switch,
  Table,
  Tag,
  Upload,
} from 'antd';
import { http, postForm } from '../api/client';

/** 来源登记 + 源文件上传（Phase 2：无来源文件禁止进入流水线）。 */
export interface SourceRow {
  id: number;
  name: string;
  url?: string;
  type: string;
  credibility: string;
  licenseStatus: string;
  publishable: boolean;
  assetCount?: number;
}

export interface UploadResult {
  assetId: number;
  duplicated: boolean;
  sha256: string;
  runId: number;
  runUuid: string;
}

const CREDIBILITY = ['OFFICIAL', 'AUTHORITATIVE', 'THIRD_PARTY', 'UNKNOWN'];
const LICENSE = ['PUBLIC_DOMAIN', 'LICENSED', 'FAIR_USE_TBD', 'RESTRICTED', 'UNKNOWN'];

export function SourcesPage() {
  const { message } = AntdApp.useApp();
  const qc = useQueryClient();
  const [open, setOpen] = useState(false);
  const [form] = Form.useForm();

  const sources = useQuery({
    queryKey: ['admin-sources'],
    queryFn: () => http.get<SourceRow[]>('/api/v1/admin/sources?page=1&size=50'),
  });

  const create = useMutation({
    mutationFn: (values: Record<string, unknown>) => http.post('/api/v1/admin/sources', values),
    onSuccess: () => {
      message.success('来源已登记');
      setOpen(false);
      form.resetFields();
      qc.invalidateQueries({ queryKey: ['admin-sources'] });
    },
    onError: (e: Error) => message.error(e.message),
  });

  const upload = useMutation({
    mutationFn: async ({ sourceId, file }: { sourceId: number; file: File }) => {
      const fd = new FormData();
      fd.append('sourceId', String(sourceId));
      fd.append('file', file);
      return postForm<UploadResult>('/api/v1/admin/assets/upload', fd);
    },
    onSuccess: (r) => {
      message.success(
        r.duplicated
          ? `SHA256 去重：复用 asset#${r.assetId}（新来源证据已记录）`
          : `已入库 asset#${r.assetId}，管线 run#${r.runId} 已投递`,
      );
    },
    onError: (e: Error) => message.error(`上传失败：${e.message}`),
  });

  return (
    <div>
      <div style={{ marginBottom: 12, display: 'flex', gap: 8 }}>
        <Button type="primary" onClick={() => setOpen(true)}>
          登记来源
        </Button>
        <Upload
          showUploadList={false}
          accept=".pdf,.png,.jpg,.jpeg"
          customRequest={({ file, onSuccess: done }) => {
            const row = sources.data?.[0];
            if (!row) {
              message.warning('请先登记来源（无来源文件禁止入库）');
              return;
            }
            upload.mutate(
              { sourceId: row.id, file: file as File },
              { onSettled: () => done?.({}) },
            );
          }}
        >
          <Button loading={upload.isPending}>上传真题文件（用列表第一个来源）</Button>
        </Upload>
      </div>
      <Table<SourceRow>
        rowKey="id"
        size="small"
        loading={sources.isLoading}
        dataSource={sources.data ?? []}
        columns={[
          { title: 'ID', dataIndex: 'id', width: 90 },
          { title: '名称', dataIndex: 'name' },
          { title: '类型', dataIndex: 'type', width: 90 },
          { title: '可信度', dataIndex: 'credibility', width: 120 },
          { title: '许可', dataIndex: 'licenseStatus', width: 130 },
          {
            title: '可发布',
            dataIndex: 'publishable',
            width: 90,
            render: (v: boolean) => (v ? <Tag color="green">是</Tag> : <Tag>否</Tag>),
          },
          { title: '资产数', dataIndex: 'assetCount', width: 80 },
        ]}
      />
      <Modal
        title="登记来源"
        open={open}
        onCancel={() => setOpen(false)}
        onOk={() => form.submit()}
        confirmLoading={create.isPending}
      >
        <Form
          form={form}
          layout="vertical"
          onFinish={(v) => create.mutate(v)}
          initialValues={{ type: 'UPLOAD', credibility: 'THIRD_PARTY', licenseStatus: 'UNKNOWN', publishable: false }}
        >
          <Form.Item name="name" label="来源名称" rules={[{ required: true }]}>
            <Input placeholder="例：2015年408真题（某教辅扫描）" />
          </Form.Item>
          <Form.Item name="url" label="来源 URL（可选）">
            <Input />
          </Form.Item>
          <Form.Item name="type" label="获取方式">
            <Select options={[{ value: 'UPLOAD' }, { value: 'URL' }]} />
          </Form.Item>
          <Form.Item name="credibility" label="可信度" rules={[{ required: true }]}>
            <Select options={CREDIBILITY.map((v) => ({ value: v }))} />
          </Form.Item>
          <Form.Item name="licenseStatus" label="许可状态" rules={[{ required: true }]}>
            <Select options={LICENSE.map((v) => ({ value: v }))} />
          </Form.Item>
          <Form.Item name="authorizationNote" label="授权说明（可选）">
            <Input />
          </Form.Item>
          <Form.Item name="publishable" label="可公开发布" valuePropName="checked">
            <Switch />
          </Form.Item>
        </Form>
      </Modal>
    </div>
  );
}
