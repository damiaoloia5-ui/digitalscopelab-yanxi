"""D1-LIVE Harness 自检（§七：Harness 现在就绪；真实收费测试 DEFERRED）。"""

from __future__ import annotations

from eval.d1_live import CAPABILITIES, run


def test_mock_mode_all_capabilities_pass() -> None:
    report = run("mock")
    assert report["status"] == "OK"
    assert set(report["capabilities"]) == set(CAPABILITIES)
    for cap, m in report["capabilities"].items():
        assert m["samples"] > 0, cap
        assert m["schema_success_rate"] == 1.0, (cap, m)
        assert m["cost_cents_total"] == 0  # 成本红线：mock 模式零成本


def test_live_mode_refuses_without_provider() -> None:
    report = run("live")
    assert report["status"] == "PROVIDER_NOT_CONFIGURED"
    assert "成本 0" in report["message"]
