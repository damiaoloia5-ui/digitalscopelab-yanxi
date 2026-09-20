"""研析 YanXi · AI Worker 应用包（Phase 0 骨架）。"""

APP_DESCRIPTION = """
研析 YanXi AI Worker（计划书 33 章）：
- 不面向公网，仅由后端（ai-bridge 模块）经内网调用；
- AI Model Gateway：多厂商适配、按用途路由、预算/缓存/调用日志（Phase 8 落地）；
- 采集流水线 / OCR / 公式识别 / 批改执行器：Phase 2/7/9 起；
- 红线：密钥仅环境变量注入；业务侧（Java）禁止直连模型厂商。
"""
