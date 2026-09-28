# Windows 真机测试检查单（RP-3）

> 前置：`apps/desktop` 执行 `pnpm dist`（NSIS 安装器）或直接使用 `release/win-unpacked/研析.exe`；
> API 可达（本机 boot 或 Staging）。逐项打勾并贴截图到 `docs/release/evidence/windows/`。

## 构建产物状态（工程侧）

- [x] dir 打包产物冒烟（`release/win-unpacked/研析.exe`，启动 479ms，加载真实 API healthz）——2026-09-28
- [ ] NSIS 安装器构建 + 一键安装（`pnpm dist` 产物 .exe 安装到独立目录）

## 功能（内部测试允许 unsigned——D9 DEFERRED）

| # | 项 | 步骤 | 结果 | 备注 |
|---|---|---|---|---|
| W1 | 安装 | 运行 NSIS 安装器→选择目录→完成 | ☐ NOT TESTED | |
| W2 | 首次启动 | 桌面快捷方式→窗口 <3s 出现 | ☐ NOT TESTED | 工程冒烟 479ms |
| W3 | 登录 | 输入账号→进入首页 | ☐ NOT TESTED | |
| W4 | 关闭→托盘 | 点 X→进程驻留托盘 | ☐ NOT TESTED | |
| W5 | 托盘恢复/退出 | 双击托盘恢复；菜单退出 | ☐ NOT TESTED | |
| W6 | 单实例 | 二次启动→唤起已有窗口 | ☐ NOT TESTED | |
| W7 | 全局快捷键 | Ctrl+Alt+Y 显示/隐藏 | ☐ NOT TESTED | |
| W8 | 自动更新 | 本地源起 dev-update-server→发布 v1.0.1→客户端检测更新提示/安装 | ☐ NOT TESTED | 组件就绪未演练 |
| W9 | 公式显示 | 数学题 KaTeX 渲染+点击放大+降级原图 | ☐ NOT TESTED | |
| W10 | 图片 | 原题截图视图切换（现代排版/原图） | ☐ NOT TESTED | |
| W11 | 长题目 | 滚动/排版 | ☐ NOT TESTED | |
| W12 | 随机训练 | 完整一局（筛选→预览→生成→作答→交卷） | ☐ NOT TESTED | |
| W13 | 错题 | 做错→错题本→重练→SM-2 推进 | ☐ NOT TESTED | |
| W14 | 同步 | Web 端做题→Windows pull 数据一致；反向 | ☐ NOT TESTED | |
| W15 | 深色模式 | 系统 dark→界面无异常 | ☐ NOT TESTED | |
| W16 | 高 DPI 125% | 无模糊/裁切 | ☐ NOT TESTED | |
| W17 | 高 DPI 150% | 同上 | ☐ NOT TESTED | |
| W18 | 1920×1080 | — | ☐ NOT TESTED | |
| W19 | 2560×1440 | — | ☐ NOT TESTED | |
| W20 | 1366×768（小屏） | — | ☐ NOT TESTED | |

## 签名

- 当前：**unsigned**（D9 DEFERRED——内部测试允许；SmartScreen 可能提示「未知发布者」）。
- Public Release Gate：无代码签名**不得**标 Windows Public PASS（总指令 §八）。

## 记录模板

```
日期 / 系统版本 / 分辨率缩放 / 版本号 / 每项 PASS/FAIL+截图路径 / 异常与复现
```
