import { Button, Card, Form, Input, App as AntdApp } from 'antd';
import { useNavigate } from 'react-router';
import { api } from '../api';
import { tokenStore } from '../lib/auth-store';

/** 后台可登录角色（与后端 SecurityConfig 的 /admin/** 门禁一致） */
const BACKSTAGE_ROLES = ['REVIEWER', 'ADMIN', 'SUPER_ADMIN'];

/** 登录页：登录成功后校验角色——普通用户不允许进入后台（边界红线） */
export function LoginPage() {
  const navigate = useNavigate();
  const { message } = AntdApp.useApp();

  const onFinish = async (values: { email: string; password: string }) => {
    try {
      const tokens = await api.login(values.email, values.password);
      // 先落令牌再查身份（me 需携带刚签发的 token）
      tokenStore.save(tokens.accessToken, tokens.refreshToken);
      const me = await api.me();
      if (!BACKSTAGE_ROLES.includes(me.role)) {
        tokenStore.clear();
        message.error('该账号没有后台管理权限，请联系管理员开通');
        return;
      }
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
