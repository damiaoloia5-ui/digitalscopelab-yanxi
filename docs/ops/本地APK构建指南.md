# Windows 本地构建 Android Release APK 指南

> 背景：S4 曾结论"本机不可产 APK，走 CI"。2026-10-01 攻坚后**本机可稳定产出**
> （已验证正式签名 APK 67MB 落地网页下载）。本文固化完整配方——五道墙与解法。

## 前置事实

- 仓库物理路径含中文 + pnpm 虚拟仓目录名长（~86 字符 hash 段）
- junction `C:\yx` → 仓库根（避 MAX_PATH）
- Windows LongPathsEnabled=1（注册表已开）

## 五道墙与解法

| # | 墙 | 解法 |
|---|---|---|
| 1 | expo `export:embed` 把 metro 入口解析到**仓库根**（找不到 index.js） | `apps/mobile/metro.config.js` 条件钉根：环境变量 `YANXI_GRADLE_BUNDLE=1` 时设 `config.projectRoot` 与 `config.server.unstable_serverRoot` 为应用目录（`__dirname`）。日常 dev/export 不受影响（expo 默认 serverRoot 是它们正常工作的前提） |
| 2 | metro symlink 解析只认**物理形态**路径；junction cwd 与物理 realpath 混拼成 `C:\D:\…` | `android/expo-cli-wrapper.cjs`（cliFile 指向它）：chdir 到 `path.resolve(__dirname, "..")` 后 spawn 真 CLI，并设 `YANXI_GRADLE_BUNDLE=1` |
| 3 | 中文路径在 cmake/ninja 工具链编码错乱（manifest dirty 死循环） | **ASCII 全量副本**：`robocopy D:\… C:\yx2 /E /XD node_modules .git .next dist .mimosa target .cxx build .gradle /XF *.jar`（记得补拷 `android/gradle/wrapper/gradle-wrapper.jar`，被 /XF 误伤） |
| 4 | pnpm `.pnpm/<pkg>@<hash>` 长 hash 目录使 CMake 对象路径（源绝对路径编码进 obj 目录名）超 Windows 260 | 副本里 `pnpm-workspace.yaml` 加 `nodeLinker: hoisted`（**pnpm 11 不再读 .npmrc 的 node-linker**）+ `rm -rf node_modules && pnpm install`；expo-modules-core 的 `android/build.gradle` cmake arguments 追加 `-DCMAKE_SUPPRESS_REGENERATION=TRUE -DCMAKE_OBJECT_PATH_MAX=200` |
| 5 | Kotlin daemon 对中文路径 unicode 转义丢文件 | `android/gradle.properties` 加 `kotlin.compiler.execution.strategy=in-process` |
| 6 | **hoisted 双 React 实例**：root react 19.x（web 用）与 apps/mobile react 19.1 并存，库从 root 解析到第二个 React → 启动即崩 `useContext of null` | `metro.config.js` 的 `resolver.resolveRequest` 拦截 `react`/`react/*` 强制单例（**extraNodeModules 会被 react 19 的 exports 解析绕过，必须 resolveRequest 级**）；其余请求透传 expo 原解析器 |
| 7 | **release 禁明文 HTTP**（targetSdk≥28 默认），连 `http://10.0.2.2` 报 Network request failed | `app.json` 的 `expo.android.usesCleartextTraffic: true`（HTTPS 上线后应移除）；直接改副本 manifest 时注意 `<application …>` 是**单行带属性**（按 `android:name` 前缀注入）；**验证 APK manifest 要按 UTF-16 解码再搜**（binary XML 字符串池非 ASCII） |

## 构建步骤（每次出包）

```bash
# 1) 同步源码到副本（增量）
powershell -Command "robocopy 'D:\AIProjects\研析考研真题训练平台' 'C:\yx2' /E /XD node_modules .git .next dist .mimosa target .cxx build .gradle /XF *.jar *.apk *.bundle; exit 0"
cp "D:\…\apps\mobile\android\gradle\wrapper\gradle-wrapper.jar" "C:\yx2\apps\mobile\android\gradle\wrapper\"

# 2) 签名密钥（首次已生成；密码在 ~/.yanxi-keystore-pass.txt，keystore 在
#    apps/mobile/android/app/yanxi-release.keystore——不入库，丢失即无法续签升级）
cd C:\yx2\apps\mobile\android
PASS=$(cat ~/.yanxi-keystore-pass.txt)
cmd //c "set YANXI_STORE_PASSWORD=$PASS&& set YANXI_KEY_PASSWORD=$PASS&& gradlew.bat assembleRelease --no-daemon -x lint"

# 3) 取产物 → 网页下载目录 → 重建生产 Web
cp C:\yx2\apps\mobile\android\app\build\outputs\apk\release\app-release.apk \
   D:\…\apps\web\public\download\yanxi-latest.apk
cd D:\… && bash scripts/start-web-prod.sh --rebuild
```

## 关键文件（android/ 被 gitignore，改动会丢——以本文为准）

- `android/app/build.gradle`：
  - `react {}` 块内——Windows 用 `cliFile = new File(rootDir, "expo-cli-wrapper.cjs")`，
    Linux CI 保持 expo 默认（`org.gradle.internal.os.OperatingSystem.current().isWindows()` 分支）
  - `signingConfigs.release`——`yanxi-release.keystore` 存在则用之（store/key 密码经
    `YANXI_STORE_PASSWORD`/`YANXI_KEY_PASSWORD` 注入），否则回落 debug
- `android/expo-cli-wrapper.cjs`：见墙 2（约 25 行，chdir+标记+spawn）
- `android/gradle.properties`：`kotlin.compiler.execution.strategy=in-process`
- 副本专属（C:\yx2，不入库）：`pnpm-workspace.yaml` 的 `nodeLinker: hoisted`、
  `node_modules/expo-modules-core/android/build.gradle` 的两个 cmake 参数

## 网页端分发

- 下载页 `/app`（apps/web/app/app/page.tsx）：QR 码（qrcode.react，指向当前站点
  `/download/yanxi-latest.apk`）+ 直下按钮（HEAD 探测缺包时降级提示）
- APK 在 `apps/web/public/download/`（gitignore——部署时放置，不入库）
- 页脚「手机端 App」入口常驻

## CI（.github/workflows/android-release.yml）

Linux 无中文/路径/编码墙，无需上述任何 workaround；wrapper 与条件钉根在 Linux 分支
自动旁路。接入 GitHub 后 CI 出包仍是正式渠道，本地方案用于内网分发与应急。
