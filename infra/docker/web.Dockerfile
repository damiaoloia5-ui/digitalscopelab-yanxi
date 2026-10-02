# YanXi Web 镜像（多阶段构建：next build → next start 生产模式）
# 构建上下文 = 仓库根（需访问 packages/tokens、packages/ui 等 workspace 依赖）
# 用法：docker build -f infra/docker/web.Dockerfile -t yanxi/web:latest .
#        （注意：从仓库根构建，非 apps/web）

# ---- 阶段 1：构建 ----
FROM node:24-slim AS builder
WORKDIR /build

# 先拷贝依赖清单（缓存层：源码改动不重装依赖）
# pnpm-workspace.yaml 必须同拷——否则 workspace 协议依赖（@yanxi/tokens 等）无法解析
COPY package.json pnpm-workspace.yaml pnpm-lock.yaml ./
COPY apps/web/package.json apps/web/
COPY packages/tokens/package.json packages/tokens/
COPY packages/ui/package.json packages/ui/

RUN corepack enable && pnpm install --frozen-lockfile

# 拷贝源码并构建
COPY apps/web apps/web
COPY packages packages

WORKDIR /build/apps/web
RUN pnpm exec next build

# ---- 阶段 2：运行（standalone，保留 monorepo 目录树——server.js 相对 require 依赖该结构） ----
FROM node:24-slim AS runner
WORKDIR /srv
ENV NODE_ENV=production PORT=3000 HOSTNAME=0.0.0.0

COPY --from=builder /build/apps/web/.next/standalone ./
COPY --from=builder /build/apps/web/.next/static ./apps/web/.next/static
COPY --from=builder /build/apps/web/public ./apps/web/public

EXPOSE 3000
CMD ["node", "apps/web/server.js"]
