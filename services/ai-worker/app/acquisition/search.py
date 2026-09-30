"""真题 PDF 搜索（Bing RSS 输出；网络请求统一走 fetch.fetch_bytes 受控下载）。

实测（2026-09）：
- 查询词必须纯中文连写（"2023考研数学一真题"）——混入 pdf/下载 等 latin 词
  会被降级为只匹配年份的泛化结果；
- `format=rss` 对程序客户端友好，返回真实自然结果（HTML 端点对无浏览器
  指纹一律泛化）；
- XML 按不可信输入处理：defusedxml 拒绝实体扩展，响应体 ≤2MB。
"""

from __future__ import annotations

import re
import urllib.parse

import defusedxml.ElementTree as SafeET

from .fetch import fetch_bytes

_BING = "https://cn.bing.com/search"
_BING_HEADERS = {
    "Cookie": "SRCHHPGUSR=SRCHLANG=zh-Hans",
    "Accept-Language": "zh-CN,zh;q=0.9",
}

# exam key → 中文科目词（与前端方案下拉一致）
EXAM_WORDS = {
    "MATH_1": "考研数学一",
    "MATH_2": "考研数学二",
    "MATH_3": "考研数学三",
    "CS_408": "考研408计算机",
}


def build_query(exam: str, year: int, extra: str | None = None) -> str:
    """纯中文连写查询（红线：不加 pdf/下载 等 latin 后缀，见模块注释）。"""
    word = EXAM_WORDS.get(exam, exam)
    q = f"{year}{word}真题"
    if extra:
        q = f"{q}{extra.strip()}"
    return q


def search_pdf(query: str, limit: int = 10) -> list[dict]:
    """Bing RSS 自然结果 → 候选列表 [{title,url,host,pdf,relevant}]。网络失败抛 FetchError。"""
    url = _BING + "?" + urllib.parse.urlencode(
        {"q": query, "format": "rss", "mkt": "zh-CN", "count": "20"}
    )
    raw = fetch_bytes(
        url, timeout=12, max_bytes=2 * 1024 * 1024, extra_headers=_BING_HEADERS
    ).decode("utf-8", "ignore")

    items: list[tuple[str, str]] = []
    try:
        root = SafeET.fromstring(raw)  # defusedxml：拒绝 DTD/实体扩展（不可信输入）
        for item in root.iter("item"):
            t = (item.findtext("title") or "").strip()
            link = (item.findtext("link") or "").strip()
            if t and link:
                items.append((t, link))
    except Exception:  # noqa: BLE001（树解析失败走正则兜底）
        items = []
    if not items:
        for m in re.finditer(r"<item>\s*<title>(.*?)</title>\s*<link>(.*?)</link>", raw, re.S):
            items.append((m.group(1).strip(), m.group(2).strip()))

    out: list[dict] = []
    seen: set[str] = set()
    for title, link in items:
        if not link.startswith(("http://", "https://")) or link in seen:
            continue
        seen.add(link)
        host = urllib.parse.urlsplit(link).netloc
        blob = (title + " " + link).lower()
        out.append(
            {
                "title": title[:140],
                "url": link,
                "host": host,
                "pdf": link.lower().split("?")[0].endswith(".pdf"),
                "relevant": any(k in blob for k in ("真题", "试题", "试卷", "答案", "解析", "pdf")),
            }
        )
        if len(out) >= limit:
            break
    return out
