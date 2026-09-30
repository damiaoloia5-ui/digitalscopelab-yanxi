"""候选下载（httpx + 公网边界校验：SSRF 防护唯一入口）。

防护三件套（Mimosa SSRF 建议）：
1. 协议白名单 http/https；
2. DNS 解析后阻断私网/环回/链路本地/保留地址（重定向目标同样过校验）；
3. 大小上限 + PDF 魔数校验。
"""

from __future__ import annotations

import ipaddress
import socket
import urllib.parse

import httpx

MAX_BYTES = 40 * 1024 * 1024  # 40MB：整卷扫描件上限
UA = (
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
    "(KHTML, like Gecko) Chrome/126 Safari/537.36"
)

_HEADERS = {"User-Agent": UA, "Accept": "*/*"}


class FetchError(Exception):
    pass


def assert_public_http_url(url: str) -> None:
    sp = urllib.parse.urlsplit(url)
    if sp.scheme not in ("http", "https"):
        raise FetchError("仅支持 http/https 链接")
    host = sp.hostname or ""
    try:
        port = sp.port or (443 if sp.scheme == "https" else 80)
        infos = socket.getaddrinfo(host, port, proto=socket.IPPROTO_TCP)
    except OSError as e:
        raise FetchError(f"域名解析失败：{host}") from e
    for info in infos:
        ip = ipaddress.ip_address(info[4][0])
        if ip.is_private or ip.is_loopback or ip.is_link_local or ip.is_reserved:
            raise FetchError("禁止访问内网/保留地址")


def _client() -> httpx.Client:
    # follow_redirects 由事件钩子逐跳复检目标，杜绝重定向进内网
    return httpx.Client(
        timeout=25.0,
        follow_redirects=True,
        event_hooks={"request": [_check_request_url]},
        headers=_HEADERS,
    )


def _check_request_url(request: httpx.Request) -> None:
    assert_public_http_url(str(request.url))


def fetch_bytes(
    url: str,
    timeout: float = 25.0,
    max_bytes: int = MAX_BYTES,
    extra_headers: dict[str, str] | None = None,
) -> bytes:
    """受控下载：公网校验（含每跳重定向）→ GET → 大小上限。"""
    assert_public_http_url(url)
    headers = dict(_HEADERS)
    if extra_headers:
        headers.update(extra_headers)
    try:
        with _client() as client:
            resp = client.get(url, timeout=timeout, headers=headers)
            resp.raise_for_status()
            data = resp.content
    except FetchError:
        raise
    except Exception as e:  # noqa: BLE001（统一转 FetchError 给 HTTP 层）
        raise FetchError(f"下载失败：{e}") from e
    if len(data) > max_bytes:
        raise FetchError(f"文件超过 {max_bytes // 1024 // 1024}MB 上限")
    return data


def fetch_pdf(url: str, timeout: float = 30.0) -> bytes:
    """下载并校验 PDF（魔数 %PDF-）。"""
    data = fetch_bytes(url, timeout=timeout)
    if not data[:1024].lstrip().startswith(b"%PDF-"):
        raise FetchError("不是 PDF 文件（魔数校验失败）——请选择直接指向 .pdf 的链接")
    return data
