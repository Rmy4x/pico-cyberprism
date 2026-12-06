"""Verification suite for PICO CyberPrism 3D scenarios and Kotlin core files."""

from __future__ import annotations

import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent
SCENARIOS_PATH = ROOT / "scenarios.json"
KOTLIN_FILES = [
    ROOT / "kotlin" / "CyberPrismEngine.kt",
    ROOT / "kotlin" / "MultiWindowLayoutSpec.kt",
]


def _simulate_scenario(sc: dict, use_countermeasures: bool) -> int:
    """Mirror CyberPrismEngine logic in Python to verify scenario balance & win paths."""
    health = int(sc["initial_health"])
    states = {n["id"]: "HEALTHY" for n in sc["nodes"]}
    cm_list = sc["countermeasures"]
    cooldowns = {cm["id"]: 0 for cm in cm_list}

    steps = sorted(sc["incident_steps"], key=lambda s: s["step"])
    for idx, step in enumerate(steps):
        for k in cooldowns:
            cooldowns[k] = max(0, cooldowns[k] - 1)
        target = step["target_id"]
        if states[target] != "ISOLATED":
            states[target] = step["new_state"]
            health = max(0, min(100, health + int(step["health_delta"])))

        if use_countermeasures and idx < len(cm_list):
            cm = cm_list[idx]
            if cooldowns[cm["id"]] == 0:
                for nid in cm["target_node_ids"]:
                    states[nid] = cm["effect_state"]
                health = max(0, min(100, health + int(cm["health_restore"])))
                cooldowns[cm["id"]] = int(cm["cooldown_steps"])

    return health


def verify_scenarios() -> None:
    assert SCENARIOS_PATH.exists(), f"Missing {SCENARIOS_PATH}"
    data = json.loads(SCENARIOS_PATH.read_text(encoding="utf-8"))
    scenarios = data.get("scenarios") or []
    assert len(scenarios) == 3, f"Expected 3 scenarios, found {len(scenarios)}"

    for sc in scenarios:
        sid = sc["id"]
        nodes = sc["nodes"]
        assert len(nodes) >= 10, f"{sid}: expected >=10 nodes, got {len(nodes)}"
        node_ids = [n["id"] for n in nodes]
        assert len(node_ids) == len(set(node_ids)), f"{sid}: duplicate node IDs"
        node_set = set(node_ids)

        for n in nodes:
            pos = n["pos"]
            assert len(pos) == 3
            assert all(-1.5 <= float(v) <= 1.5 for v in pos), f"{sid}/{n['id']}: out-of-bounds pos {pos}"

        for edge in sc["edges"]:
            assert edge["from"] in node_set and edge["to"] in node_set, f"{sid}: invalid edge {edge}"

        for step in sc["incident_steps"]:
            assert step["source_id"] in node_set and step["target_id"] in node_set, f"{sid}: invalid step {step}"
            assert step["new_state"] in {"ALERT", "COMPROMISED", "ISOLATED", "HEALTHY"}
            assert step["copilot_zh"] and step["copilot_en"]

        for cm in sc["countermeasures"]:
            assert all(nid in node_set for nid in cm["target_node_ids"]), f"{sid}: invalid cm target {cm}"
            assert cm["effect_state"] in {"HEALTHY", "ISOLATED"}

        unmanaged_health = _simulate_scenario(sc, use_countermeasures=False)
        defended_health = _simulate_scenario(sc, use_countermeasures=True)
        assert unmanaged_health < 60, f"{sid}: unmanaged incident too mild ({unmanaged_health})"
        assert defended_health >= 80, f"{sid}: countermeasures insufficient ({defended_health})"
        print(
            f"[PASS] Scenario '{sid}': {len(nodes)} nodes, {len(sc['edges'])} edges | "
            f"unmanaged={unmanaged_health}% vs defended={defended_health}%"
        )


def verify_kotlin_sources() -> None:
    for kf in KOTLIN_FILES:
        assert kf.exists(), f"Missing Kotlin source: {kf}"
        text = kf.read_text(encoding="utf-8")
        assert text.lstrip().startswith("package com.cyberprism."), f"Missing package in {kf.name}"
        assert text.count("{") == text.count("}"), f"Unbalanced braces in {kf.name}"
        assert len(text) > 500, f"Unexpectedly small Kotlin file: {kf.name}"
    print(f"[PASS] Verified {len(KOTLIN_FILES)} Kotlin source files (package + balanced braces)")


def main() -> int:
    verify_scenarios()
    verify_kotlin_sources()
    print("ALL PICO CORE TESTS PASSED")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
