/** @type {import('next').NextConfig} */
const nextConfig = {
  reactStrictMode: true,
  // TD-015：Web 使用 @yanxi/ui 权威 ContentBlock 渲染器（workspace TS 包需转译）
  transpilePackages: ["@yanxi/ui"],
};

export default nextConfig;
