# apps/mobile（YanXi Android v1）

React Native (Expo) 端（计划书 48.P12 / 26.2 信息架构）。

## 结构
- `App.js`：底部 Tab（首页/训练/错题/数据/我的）+ 单题流做题（选项选择/自动保存/交卷）；
  公式块显示 LaTeX 源码（保真不丢内容；KaTeX WebView 渲染随后续迭代——48.P12 风险条目）
- `api.js`：API 客户端（AsyncStorage 存 base/token；默认 `http://10.0.2.2:8080` 模拟器回环；
  真机改为局域网 API 地址）
- 在线模式（离线与同步协议属 P13）

## 真机验证路径（无需 Android Studio）
1. 本机起 API（boot）与 `pnpm --filter @yanxi/mobile start`
2. 手机安装 **Expo Go**（应用商店），同一局域网扫码
3. 设置 API base 为电脑局域网 IP

## 构建验证
`pnpm --filter @yanxi/mobile exec expo export --platform android`
（Metro/Hermes bundle 编译通过即代码正确性验证——产物 .export/ 不入库）
