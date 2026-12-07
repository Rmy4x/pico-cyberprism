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


AT_RISK = {"ALERT", "COMPROMISED"}
DEFAULT_SHIELD_BUDGET = 3


def _simulate_scenario(sc: dict, strategy: str) -> int:
    """Mirror CyberPrismEngine rules in Python to verify scenario balance & win paths.

    strategy: "none" (no defense), "countermeasures" (apply the engine's recommended
    countermeasure after each step), "shields" (pre-isolate each forecast target within budget).
    """
    health = int(sc["initial_health"])
    states = {n["id"]: "HEALTHY" for n in sc["nodes"]}
    pre_isolation: dict[str, str] = {}
    threat_edges: set[tuple[str, str]] = set()
    manual_shields: set[str] = set()
    budget = int(sc.get("shield_budget", DEFAULT_SHIELD_BUDGET))
    cm_list = sc["countermeasures"]
    cooldowns = {cm["id"]: 0 for cm in cm_list}

    def clamp(v: int) -> int:
        return max(0, min(100, v))

    def drop_edges(nid: str) -> int:
        before = len(threat_edges)
        threat_edges.difference_update({e for e in threat_edges if nid in e})
        return before - len(threat_edges)

    def apply_cm(cm: dict) -> None:
        nonlocal health
        remediated = False
        for nid in cm["target_node_ids"]:
            cur = states[nid]
            remediated |= cur in AT_RISK
            if cur == "ISOLATED" and cm["effect_state"] == "HEALTHY":
                pre_isolation[nid] = "HEALTHY"
            elif cur != "ISOLATED" and cm["effect_state"] == "ISOLATED":
                pre_isolation[nid] = cur
                states[nid] = "ISOLATED"
            elif cur != "ISOLATED":
                states[nid] = cm["effect_state"]
            remediated |= drop_edges(nid) > 0
        if remediated:
            health = clamp(health + int(cm["health_restore"]))
        cooldowns[cm["id"]] = int(cm["cooldown_steps"])

    steps = sorted(sc["incident_steps"], key=lambda s: s["step"])
    for step in steps:
        src, target = step["source_id"], step["target_id"]
        if strategy == "shields" and states[target] != "ISOLATED" and states[src] != "ISOLATED" \
                and len(manual_shields) < budget:
            pre_isolation[target] = states[target]
            states[target] = "ISOLATED"
            manual_shields.add(target)
            if drop_edges(target) > 0:
                health = clamp(health + 6)

        for k in cooldowns:
            cooldowns[k] = max(0, cooldowns[k] - 1)
        if states[target] != "ISOLATED" and states[src] != "ISOLATED":
            states[target] = step["new_state"]
            threat_edges.add((src, target))
            health = clamp(health + int(step["health_delta"]))
        elif step.get("fallback"):
            fb = step["fallback"]
            fb_src, fb_tgt = fb["source_id"], fb["target_id"]
            if states[fb_tgt] != "ISOLATED" and states[fb_src] != "ISOLATED":
                states[fb_tgt] = fb["new_state"]
                threat_edges.add((fb_src, fb_tgt))
                health = clamp(health + int(fb["health_delta"]))

        if strategy == "countermeasures":
            at_risk = {nid for nid, st in states.items() if st in AT_RISK}
            ready = [cm for cm in cm_list if cooldowns[cm["id"]] <= 0]
            pick = next((cm for cm in ready if any(t in at_risk for t in cm["target_node_ids"])), None)
            if pick:
                apply_cm(pick)

    return health


def _simulate_autopilot(sc: dict) -> tuple[int, int, int]:
    """Mirror CyberPrismEngine.autopilotStep(): returns (final_health, compromised, actions)."""
    health = int(sc["initial_health"])
    states = {n["id"]: "HEALTHY" for n in sc["nodes"]}
    pre_isolation: dict[str, str] = {}
    threat_edges: set[tuple[str, str]] = set()
    manual_shields: set[str] = set()
    budget = int(sc.get("shield_budget", DEFAULT_SHIELD_BUDGET))
    cooldowns = {cm["id"]: 0 for cm in sc["countermeasures"]}
    steps = {s["step"]: s for s in sc["incident_steps"]}
    current, actions = 0, 0

    def drop_edges(nid: str) -> int:
        before = len(threat_edges)
        threat_edges.difference_update({e for e in threat_edges if nid in e})
        return before - len(threat_edges)

    while current < len(steps):
        actions += 1
        assert actions < 100, "autopilot did not terminate"
        at_risk = {nid for nid, st in states.items() if st in AT_RISK}
        cm = next((c for c in sc["countermeasures"]
                   if cooldowns[c["id"]] <= 0 and any(t in at_risk for t in c["target_node_ids"])), None) if at_risk else None
        if cm:
            remediated = False
            for nid in cm["target_node_ids"]:
                cur = states[nid]
                remediated |= cur in AT_RISK
                if cur == "ISOLATED" and cm["effect_state"] == "HEALTHY":
                    pre_isolation[nid] = "HEALTHY"
                elif cur != "ISOLATED" and cm["effect_state"] == "ISOLATED":
                    pre_isolation[nid] = cur
                    states[nid] = "ISOLATED"
                elif cur != "ISOLATED":
                    states[nid] = cm["effect_state"]
                remediated |= drop_edges(nid) > 0
            if remediated:
                health = max(0, min(100, health + int(cm["health_restore"])))
            cooldowns[cm["id"]] = int(cm["cooldown_steps"])
            continue
        nxt = steps.get(current + 1)
        if nxt and current >= 1:
            prim_blocked = states[nxt["target_id"]] == "ISOLATED" or states[nxt["source_id"]] == "ISOLATED"
            fb = nxt.get("fallback")
            fb_unblocked = fb is not None and states[fb["target_id"]] != "ISOLATED" and states[fb["source_id"]] != "ISOLATED"
            needed = nxt["target_id"] if not prim_blocked else (fb["target_id"] if fb_unblocked else None)
            if needed is not None:
                if len(manual_shields) < budget:
                    pre_isolation[needed] = states[needed]
                    manual_shields.add(needed)
                    states[needed] = "ISOLATED"
                    if drop_edges(needed) > 0:
                        health = max(0, min(100, health + 6))
                    continue
                future_nodes: set[str] = set()
                for snum, fst in steps.items():
                    if snum > current:
                        future_nodes.add(fst["source_id"])
                        future_nodes.add(fst["target_id"])
                        if fst.get("fallback"):
                            future_nodes.add(fst["fallback"]["source_id"])
                            future_nodes.add(fst["fallback"]["target_id"])
                stale = next((nid for nid in manual_shields if nid not in future_nodes and pre_isolation.get(nid) == "HEALTHY"), None)
                if stale is not None:
                    states[stale] = pre_isolation.pop(stale, "HEALTHY")
                    manual_shields.remove(stale)
                    continue
        for k in cooldowns:
            cooldowns[k] = max(0, cooldowns[k] - 1)
        current += 1
        st = steps[current]
        if states[st["target_id"]] != "ISOLATED" and states[st["source_id"]] != "ISOLATED":
            states[st["target_id"]] = st["new_state"]
            threat_edges.add((st["source_id"], st["target_id"]))
            health = max(0, min(100, health + int(st["health_delta"])))
        elif st.get("fallback"):
            fb = st["fallback"]
            if states[fb["target_id"]] != "ISOLATED" and states[fb["source_id"]] != "ISOLATED":
                states[fb["target_id"]] = fb["new_state"]
                threat_edges.add((fb["source_id"], fb["target_id"]))
                health = max(0, min(100, health + int(fb["health_delta"])))
    compromised = sum(1 for st in states.values() if st == "COMPROMISED")
    return health, compromised, actions


def verify_scenarios() -> None:
    assert SCENARIOS_PATH.exists(), f"Missing {SCENARIOS_PATH}"
    data = json.loads(SCENARIOS_PATH.read_text(encoding="utf-8"))
    assert data.get("schema_version") == 3, f"Expected schema_version 3, got {data.get('schema_version')}"
    scenarios = data.get("scenarios") or []
    assert len(scenarios) == 4, f"Expected 4 scenarios, found {len(scenarios)}"
    levels = [int(sc.get("level", -1)) for sc in scenarios]
    assert sorted(levels) == [1, 2, 3, 4], f"Expected unique levels [1, 2, 3, 4], got {levels}"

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
            assert str(n.get("desc_zh", "")).strip(), f"{sid}/{n['id']}: missing desc_zh"

        for edge in sc["edges"]:
            assert edge["from"] in node_set and edge["to"] in node_set, f"{sid}: invalid edge {edge}"

        for step in sc["incident_steps"]:
            assert step["source_id"] in node_set and step["target_id"] in node_set, f"{sid}: invalid step {step}"
            assert step["new_state"] in {"ALERT", "COMPROMISED", "ISOLATED", "HEALTHY"}
            assert step["copilot_zh"] and step["copilot_en"]
            assert str(step.get("plain_zh", "")).strip(), f"{sid}/step {step['step']}: missing plain_zh"
            assert str(step.get("tip_zh", "")).strip(), f"{sid}/step {step['step']}: missing tip_zh"
            if "fallback" in step and step["fallback"] is not None:
                fb = step["fallback"]
                assert fb["source_id"] in node_set and fb["target_id"] in node_set, f"{sid}: invalid fallback {fb}"
                assert fb["new_state"] in {"ALERT", "COMPROMISED", "ISOLATED", "HEALTHY"}
                assert fb["copilot_zh"] and fb["copilot_en"]
                assert str(fb.get("plain_zh", "")).strip(), f"{sid}/step {step['step']} fallback: missing plain_zh"
                assert str(fb.get("tip_zh", "")).strip(), f"{sid}/step {step['step']} fallback: missing tip_zh"

        for cm in sc["countermeasures"]:
            assert all(nid in node_set for nid in cm["target_node_ids"]), f"{sid}: invalid cm target {cm}"
            assert cm["effect_state"] in {"HEALTHY", "ISOLATED"}
            assert str(cm.get("plain_zh", "")).strip(), f"{sid}/{cm['id']}: missing plain_zh"

        quiz = sc.get("quiz") or {}
        options = quiz.get("options_zh") or []
        ans_idx = quiz.get("answer_index", -1)
        assert str(quiz.get("question_zh", "")).strip(), f"{sid}: missing quiz.question_zh"
        assert str(quiz.get("explain_zh", "")).strip(), f"{sid}: missing quiz.explain_zh"
        assert len(options) == 3, f"{sid}: expected 3 quiz options, got {len(options)}"
        assert isinstance(ans_idx, int) and 0 <= ans_idx < len(options), f"{sid}: invalid quiz.answer_index {ans_idx}"

        unmanaged_health = _simulate_scenario(sc, "none")
        defended_health = _simulate_scenario(sc, "countermeasures")
        shielded_health = _simulate_scenario(sc, "shields")
        assert unmanaged_health < 60, f"{sid}: unmanaged incident too mild ({unmanaged_health})"
        assert defended_health >= 80, f"{sid}: countermeasures insufficient ({defended_health})"
        assert shielded_health >= 85, f"{sid}: perfect forecasting cannot reach S ({shielded_health})"
        demo_health, demo_compromised, demo_actions = _simulate_autopilot(sc)
        assert demo_health >= 85 and demo_compromised == 0, f"{sid}: roadshow autopilot misses S ({demo_health}%)"
        print(
            f"[PASS] Scenario '{sid}' (L{sc['level']}): {len(nodes)} nodes, {len(sc['edges'])} edges | "
            f"unmanaged={unmanaged_health}% vs countermeasures={defended_health}% vs shields={shielded_health}% | "
            f"roadshow S in {demo_actions} actions"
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
