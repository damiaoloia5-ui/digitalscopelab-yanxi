/** @type {import('next').NextConfig} */
// 默认指向 staging 单入口（Nginx :80）——8080 常被本机其它服务占用（实测被无关
// Python 服务占用过：任何 HTTP 响应都会被误当后端），dev 裸 API 场景显式设
// YANXI_API_ORIGIN=http://localhost:8080 覆盖。
const apiOrigin = process.env.YANXI_API_ORIGIN || "http://localhost:80";

const nextConfig = {
  output: 'standalone', // D1 生产模式：Docker 多阶段构建的 standalone 输出
  devIndicators: false, // 关闭 dev 工具浮钮（用户可见页面不露开发工具）
  reactStrictMode: true,
  // TD-015：Web 使用 @yanxi/ui 权威 ContentBlock 渲染器（workspace TS 包需转译）
  transpilePackages: ["@yanxi/ui"],
  // RP 修复：api.ts 只发站内相对路径——dev 直连 :3000 时由 Next 反代到 API
  //（经 Nginx/Staging 入口时 Nginx 先行处理 /api，此 rewrites 不生效）
  async rewrites() {
    return [
      { source: "/api/:path*", destination: `${apiOrigin}/api/:path*` },
      { source: "/version", destination: `${apiOrigin}/version` },
    ];
  },
};

export default nextConfig;
