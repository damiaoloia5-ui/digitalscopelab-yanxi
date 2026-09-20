import { Button, Card, Form, Input, App as AntdApp } from 'antd';
import { useNavigate } from 'react-router';
import { api } from '../api';
import { tokenStore } from '../lib/auth-store';

/** 登录页（Phase 1 v0：邮箱+密码；注册暂由后端 API/种子完成） */
export function LoginPage() {
  const navigate = useNavigate();
  const { message } = AntdApp.useApp();

  const onFinish = async (values: { email: string; password: string }) => {
    try {
      const tokens = await api.login(values.email, values.password);
      tokenStore.save(tokens.accessToken, tokens.refreshToken);
      message.success('登录成功');
      navigate('/exams', { replace: true });
    } catch (e) {
      message.error(`登录失败：${e instanceof Error ? e.message : '未知错误'}`);
    }
  };

  return (
    <div style={{ display: 'flex', justifyContent: 'center', alignItems: 'center', minHeight: '100vh' }}>
      <Card title="研析 YanXi · 管理后台登录" style={{ width: 380 }}>
        <Form layout="vertical" onFinish={onFinish}>
          <Form.Item name="email" label="邮箱" rules={[{ required: true, type: 'email' }]}>
            <Input placeholder="admin@example.com" />
          </Form.Item>
          <Form.Item name="password" label="密码" rules={[{ required: true, min: 8 }]}>
            <Input.Password />
          </Form.Item>
          <Button type="primary" htmlType="submit" block>
            登录
          </Button>
        </Form>
      </Card>
    </div>
  );
}
