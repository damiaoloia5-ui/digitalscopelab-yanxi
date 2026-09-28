# 怎么启动（Quick Start）

> 环境：Windows + Git Bash + Docker Desktop + JDK 21 + Node 24/pnpm。首次执行前先 `source .env` 相关步骤已写入脚本。

## 方式一（推荐）：Staging 栈 —— 一条命令

```bash
cd "D:/AIProjects/研析考研真题训练平台"
bash scripts/staging-up.sh --build     # 首次/代码有变更：构建 jar+镜像并起 7 容器栈
bash scripts/staging-up.sh             # 之后：直接起栈
```

起来的是**生产等价容器栈**：Nginx(:80) + API + AI Worker + MySQL + Redis + MinIO（AI 默认关闭）。
Web 不在容器里（workspace 依赖无法容器化），**另开一个终端**跑：

```bash
cd "D:/AIProjects/研析考研真题训练平台/apps/web"
YANXI_API_ORIGIN=http://localhost:80 npx next dev -p 3200
```

> 端口说明：本机 3000 被 open-webui 容器占用、3001 被另一项目占用，所以固定用 **3200**。

> 更稳的方式（生产模式、独立进程、关终端不掉）：
> ```bash
> bash scripts/start-web-prod.sh            # 首次会自动构建；代码变更后加 --rebuild
> ```

然后浏览器打开：

| 入口 | 地址 |
|---|---|
| **Web 首页（注册/登录/做题）** | http://localhost:3200 |
| 同上（经 Nginx 入口） | http://localhost:80/ |
| API 健康检查 | http://localhost:80/healthz |
| 版本信息（Commit/Build/Env） | http://localhost:80/version |
| 法务入口 | http://localhost:3200/legal |

登录：首页点「请先登录」→ 注册任意邮箱（如 `test@yanxi.local` / `Passw0rd!test`）→ 开始训练。
做题需要已发布试卷：当前库卷 **8001**（含 1 道 PUBLISHED 题可全链体验；50 题金集待人工审核后放量）。

**停止**：`docker compose --env-file infra/docker/staging.env -f infra/docker/docker-compose.staging.yml down`（数据卷保留；加 `-v` 连数据一起删）。

## 方式二：开发模式（改代码热调）

```bash
# 1) 开发基础设施（MySQL:13306 / Redis / MinIO:19000）
cd "D:/AIProjects/研析考研真题训练平台"
pnpm dev:up

# 2) API（jar 直跑，dev profile 含种子数据）
cd services/api
set -a && source ../.env && set +a
SPRING_DATASOURCE_URL="jdbc:mysql://localhost:13306/yanxi?useSSL=false&allowPublicKeyRetrieval=true" \
SPRING_DATASOURCE_USERNAME=yanxi SPRING_DATASOURCE_PASSWORD=dev-only-change-me \
SPRING_PROFILES_ACTIVE=dev \
java -jar yanxi-boot/target/yanxi-boot-0.1.0-SNAPSHOT.jar
#（代码变更后：./mvnw -DskipTests clean package -pl yanxi-boot -am 再跑）

# 3) Web（API 反代指向 8080）
cd apps/web
YANXI_API_ORIGIN=http://localhost:8080 npx next dev -p 3200

# 4) 管理后台（审核/运营/内容覆盖）
cd apps/admin
pnpm dev        # 默认 http://localhost:5173（若占用看启动输出）

# 5) AI Worker（可选——AI 功能默认关；仅需要 Mock 演示时）
cd services/ai-worker
uv run --frozen uvicorn app.main:app --port 8100
```

## 方式三：Windows 桌面端

```bash
cd apps/desktop
YANXI_WEB_URL=http://localhost:3200 pnpm start     # 连本机 Web
# 打包：pnpm dist（NSIS 安装包，未签名——内部测试）
```

## 方式四：Android（Expo Go）

```bash
cd apps/mobile
pnpm start        # 出二维码 → 手机 Expo Go 扫码
# 手机上把 API base 改为电脑局域网 IP（api.js AsyncStorage 或 DEFAULT_BASE）
```

## 常见问题

| 现象 | 原因/处理 |
|---|---|
| 3200 打不开 | Web dev 没起或被占用：看 `/tmp/web-dev.log`（或你终端输出）；确认用 `-p 3200` |
| :80 返回 502 | Web dev 没起（Nginx 反代 host:3200）——先起方式一的 Web 命令 |
| `docker compose` 报 env 缺失 | `infra/docker/staging.env` 不存在：从根 `.env` 复制生成（脚本已自动，若手动删过重新生成） |
| API 起不来（flyway validation） | 旧库与迁移不一致：开发库可 `docker exec yanxi-mysql mysql... -e "DELETE FROM flyway_schema_history WHERE version='770'"` 后按需重建对象；staging 卷可直接 `down -v` 重来 |
| 做题提示「没有可训练的已发布题目」 | 正常——PUBLISHED 题极少（19），用卷 8001；放量等内容审核 |

## 账号角色说明

- 注册用户默认 `USER`（只能刷题）。
- 管理台登录需要 `REVIEWER`+：注册后手动提权（当前无自助提升）：
  `docker exec yanxi-staging-mysql-1 mysql -uroot -p<root密码> -e "UPDATE yanxi.sys_user SET role='REVIEWER' WHERE email='...'"`
