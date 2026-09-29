"""真题自动采集（搜索 + 下载 + 提取）。

设计（内容导入指南 通道零）：
- 搜索：Bing HTML（无 key；DDG 在目标网络实测不可达）。只做"找候选"，
  不绕过任何访问控制；下载是常规 HTTP GET。
- 下载：白名单 http/https + 私网拦截（SSRF 面=0）+ 大小上限 + %PDF- 魔数校验。
- 提取：文字版（嵌入文本直取 + 公式行切图保真）/ 扫描版（整题切图，100% 保真）。
"""

from .search import build_query, search_pdf
from .fetch import fetch_pdf
from .extract import extract_pdf

__all__ = ["build_query", "search_pdf", "fetch_pdf", "extract_pdf"]
