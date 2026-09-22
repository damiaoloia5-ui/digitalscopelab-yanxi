"""Circuit Breaker（按 Provider 维度；用户指令 §二必备能力）。

状态机：CLOSED →（连续失败 ≥ threshold）→ OPEN（冷静期 fast-fail）→ 冷静期满放行探测
→ 成功回 CLOSED / 失败立刻回 OPEN。内存实现（Worker 单进程语义足够；多副本部署时换 Redis 计数）。
"""

from __future__ import annotations

import time


class CircuitBreaker:
    def __init__(self, failure_threshold: int = 5, open_seconds: float = 30.0) -> None:
        self.failure_threshold = failure_threshold
        self.open_seconds = open_seconds
        self._failures: dict[str, int] = {}
        self._opened_at: dict[str, float] = {}

    def allow(self, provider: str) -> bool:
        opened = self._opened_at.get(provider)
        if opened is None:
            return True
        # 冷静期内 fast-fail；期满放行探测（成功闭合 / 失败重新计时）
        return time.monotonic() - opened >= self.open_seconds

    def record_success(self, provider: str) -> None:
        self._failures[provider] = 0
        self._opened_at.pop(provider, None)

    def record_failure(self, provider: str) -> None:
        count = self._failures.get(provider, 0) + 1
        self._failures[provider] = count
        if count >= self.failure_threshold:
            self._opened_at[provider] = time.monotonic()

    def state(self, provider: str) -> str:
        opened = self._opened_at.get(provider)
        if opened is not None:
            elapsed = time.monotonic() - opened
            if elapsed < self.open_seconds:
                return "OPEN"
            if self._failures.get(provider, 0) >= self.failure_threshold:
                return "HALF_OPEN"
            return "CLOSED"
        return "CLOSED"
