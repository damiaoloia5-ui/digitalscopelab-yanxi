# YanXi Web 镜像（Next standalone；构建上下文 = apps/web）
FROM node:24-slim AS runner
WORKDIR /app
ENV NODE_ENV=production PORT=3000
# dev 模式起 Next（staging 等价验证；正式 standalone 输出待 next.config output 调整）
COPY . .
RUN rm -rf node_modules || true
EXPOSE 3000
CMD ["npx", "next", "dev", "-p", "3000"]
