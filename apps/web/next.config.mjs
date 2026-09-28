/** @type {import('next').NextConfig} */
const apiOrigin = process.env.YANXI_API_ORIGIN || "http://localhost:8080";

const nextConfig = {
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
