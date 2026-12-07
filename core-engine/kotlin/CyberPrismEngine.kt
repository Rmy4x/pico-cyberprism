package com.cyberprism.spatial.engine

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Core 3D security topology and incident-response simulation engine for CyberPrism.
 * Adapted from the Apache-2.0 CyberPrism core module.
 */
data class Vec3(val x: Float, val y: Float, val z: Float)

enum class NodeState {
    HEALTHY,
    ALERT,
    COMPROMISED,
    ISOLATED,
}

data class TopologyNode(
    val id: String,
    val label: String,
    val role: String,
    val pos: Vec3,
    val criticality: Int,
    val state: NodeState = NodeState.HEALTHY,
    val servicePort: String = "",
    val descZh: String = "",
)

data class TopologyEdge(
    val from: String,
    val to: String,
    val activeThreat: Boolean = false,
)

data class FallbackStep(
    val sourceId: String,
    val targetId: String,
    val newState: NodeState,
    val healthDelta: Int,
    val audioCue: String,
    val copilotZh: String,
    val copilotEn: String,
    val mitreId: String = "",
    val forensicLog: String = "",
    val plainZh: String = "",
    val tipZh: String = "",
)

data class IncidentStep(
    val step: Int,
    val sourceId: String,
    val targetId: String,
    val newState: NodeState,
    val healthDelta: Int,
    val audioCue: String,
    val copilotZh: String,
    val copilotEn: String,
    val mitreId: String = "",
    val forensicLog: String = "",
    val plainZh: String = "",
    val tipZh: String = "",
    val fallback: FallbackStep? = null,
)

data class Countermeasure(
    val id: String,
    val labelZh: String,
    val labelEn: String,
    val targetNodeIds: List<String>,
    val effectState: NodeState,
    val healthRestore: Int,
    val cooldownSteps: Int,
    val audioCue: String,
    val plainZh: String = "",
)

data class QuizSpec(
    val questionZh: String,
    val optionsZh: List<String>,
    val answerIndex: Int,
    val explainZh: String,
)

data class StepOutcome(
    val step: Int,
    val sourceId: String,
    val targetId: String,
    val landed: Boolean,
    val blockedAtId: String?,
    val plainZh: String,
    val tipZh: String,
    val rerouted: Boolean = false,
    val finalTargetId: String = targetId,
)

data class SpatialAudioCue(
    val cueType: String,
    val emitterPos: Vec3,
    val intensity: Float,
    val seq: Long = 0L,
    val targetNodeId: String = "",
)

data class CopilotInsight(
    val step: Int,
    val severity: String,
    val messageZh: String,
    val messageEn: String,
    val mitreId: String = "",
    val forensicLog: String = "",
    val plainZh: String = "",
    val tipZh: String = "",
)

data class ScenarioSpec(
    val id: String,
    val titleZh: String,
    val titleEn: String,
    val descriptionZh: String,
    val initialHealth: Int,
    val nodes: List<TopologyNode>,
    val edges: List<TopologyEdge>,
    val incidentSteps: List<IncidentStep>,
    val countermeasures: List<Countermeasure>,
    val shieldBudget: Int = DEFAULT_SHIELD_BUDGET,
    val level: Int = 99,
    val difficultyZh: String = "",
    val introZh: String = "",
    val quiz: QuizSpec? = null,
)

const val DEFAULT_SHIELD_BUDGET = 3

data class DefenseReport(
    val grade: String,
    val finalHealth: Int,
    val compromisedCount: Int,
    val isolatedCount: Int,
    val threatsMitigated: Int,
    val summaryZh: String,
    val summaryEn: String,
    val proactiveInterceptions: Int = 0,
    val score: Int = 0,
    val maxCombo: Int = 0,
    val shieldsPlaced: Int = 0,
)

fun starsFor(report: DefenseReport): Int = when (report.grade) {
    "S" -> 3
    "A" -> 2
    else -> 1
}

data class SimulationSnapshot(
    val scenarioId: String,
    val currentStep: Int,
    val totalSteps: Int,
    val healthScore: Int,
    val selectedNodeId: String?,
    val nodes: List<TopologyNode>,
    val edges: List<TopologyEdge>,
    val cooldowns: Map<String, Int>,
    val lastAudioCue: SpatialAudioCue?,
    val insights: List<CopilotInsight>,
    val defenseReport: DefenseReport? = null,
    val recommendedCountermeasure: Countermeasure? = null,
    val nextStepForecast: IncidentStep? = null,
    val proactiveInterceptions: Int = 0,
    val shieldBudget: Int = DEFAULT_SHIELD_BUDGET,
    val activeShields: Int = 0,
    val stepOutcomes: List<StepOutcome> = emptyList(),
    val combo: Int = 0,
    val maxCombo: Int = 0,
    val shieldsPlaced: Int = 0,
)

class CyberPrismEngine(private val scenarios: List<ScenarioSpec>) {
    private val scenarioMap: Map<String, ScenarioSpec> = scenarios.associateBy { it.id }
    private var activeScenario: ScenarioSpec = scenarios.first()
    private var currentStep: Int = 0
    private var healthScore: Int = activeScenario.initialHealth
    private var selectedNodeId: String? = null
    private val nodeStates: MutableMap<String, NodeState> = mutableMapOf()
    private val activeThreatEdges: MutableSet<Pair<String, String>> = mutableSetOf()
    private val cooldowns: MutableMap<String, Int> = mutableMapOf()
    private val insights: MutableList<CopilotInsight> = mutableListOf()
    private val stepOutcomes: MutableList<StepOutcome> = mutableListOf()
    private var lastAudioCue: SpatialAudioCue? = null
    private var threatsMitigated: Int = 0
    private var proactiveInterceptions: Int = 0
    private var combo: Int = 0
    private var maxCombo: Int = 0
    private var shieldsPlaced: Int = 0
    private var audioCueSeq: Long = 0L
    private val manualShields: MutableSet<String> = mutableSetOf()
    private val preIsolationStates: MutableMap<String, NodeState> = mutableMapOf()

    init {
        reset()
    }

    fun listScenarios(): List<ScenarioSpec> = scenarios.sortedBy { it.level }

    fun getActiveScenario(): ScenarioSpec = activeScenario

    fun listScenarioIds(): List<String> = scenarioMap.keys.toList()

    fun loadScenario(scenarioId: String): SimulationSnapshot {
        val spec = requireNotNull(scenarioMap[scenarioId]) { "Unknown scenario: $scenarioId" }
        activeScenario = spec
        return reset()
    }

    fun reset(): SimulationSnapshot {
        currentStep = 0
        healthScore = activeScenario.initialHealth.coerceIn(0, 100)
        selectedNodeId = activeScenario.nodes.firstOrNull()?.id
        nodeStates.clear()
        activeScenario.nodes.forEach { nodeStates[it.id] = NodeState.HEALTHY }
        activeThreatEdges.clear()
        cooldowns.clear()
        insights.clear()
        stepOutcomes.clear()
        lastAudioCue = null
        threatsMitigated = 0
        proactiveInterceptions = 0
        combo = 0
        maxCombo = 0
        shieldsPlaced = 0
        manualShields.clear()
        preIsolationStates.clear()
        val readyPlain = activeScenario.introZh.ifBlank {
            "已加载场景「${activeScenario.titleZh}」，等待推演。"
        }
        insights += CopilotInsight(
            step = 0,
            severity = "INFO",
            messageZh = "已加载场景「${activeScenario.titleZh}」，等待推演。",
            messageEn = "Loaded scenario '${activeScenario.titleEn}'. Ready.",
            plainZh = readyPlain,
        )
        return snapshot()
    }

    fun selectNode(nodeId: String): SimulationSnapshot {
        if (nodeStates.containsKey(nodeId)) {
            selectedNodeId = nodeId
        }
        return snapshot()
    }

    fun stepForward(): SimulationSnapshot {
        for (key in cooldowns.keys.toList()) {
            cooldowns[key] = ((cooldowns[key] ?: 0) - 1).coerceAtLeast(0)
        }
        val nextStepNum = currentStep + 1
        val stepSpec = activeScenario.incidentSteps.firstOrNull { it.step == nextStepNum }
            ?: return snapshot()

        currentStep = nextStepNum
        val blockedAtId = when {
            nodeStates[stepSpec.targetId] == NodeState.ISOLATED -> stepSpec.targetId
            nodeStates[stepSpec.sourceId] == NodeState.ISOLATED -> stepSpec.sourceId
            else -> null
        }
        val targetPos = activeScenario.nodes.firstOrNull { it.id == stepSpec.targetId }?.pos
            ?: Vec3(0f, 0f, 0f)

        if (blockedAtId == null) {
            combo = 0
            nodeStates[stepSpec.targetId] = stepSpec.newState
            activeThreatEdges += (stepSpec.sourceId to stepSpec.targetId)
            healthScore = (healthScore + stepSpec.healthDelta).coerceIn(0, 100)
            lastAudioCue = SpatialAudioCue(
                cueType = stepSpec.audioCue,
                emitterPos = targetPos,
                intensity = if (stepSpec.newState == NodeState.COMPROMISED) 1.0f else 0.72f,
                seq = ++audioCueSeq,
                targetNodeId = stepSpec.targetId,
            )
            insights += CopilotInsight(
                step = currentStep,
                severity = if (stepSpec.newState == NodeState.COMPROMISED) "HIGH" else "WARN",
                messageZh = stepSpec.copilotZh,
                messageEn = stepSpec.copilotEn,
                mitreId = stepSpec.mitreId,
                forensicLog = stepSpec.forensicLog,
                plainZh = stepSpec.plainZh,
                tipZh = stepSpec.tipZh,
            )
            stepOutcomes += StepOutcome(
                step = currentStep,
                sourceId = stepSpec.sourceId,
                targetId = stepSpec.targetId,
                landed = true,
                blockedAtId = null,
                plainZh = stepSpec.plainZh.ifBlank { stepSpec.copilotZh },
                tipZh = stepSpec.tipZh,
            )
        } else {
            threatsMitigated += 1
            proactiveInterceptions += 1
            combo += 1
            if (combo > maxCombo) maxCombo = combo
            val mitreSuffix = if (stepSpec.mitreId.isNotBlank()) " (${stepSpec.mitreId})" else ""
            val blockedAtSource = blockedAtId != stepSpec.targetId
            val targetLabel = activeScenario.nodes.firstOrNull { it.id == stepSpec.targetId }?.label ?: stepSpec.targetId
            val fb = stepSpec.fallback
            if (fb == null) {
                lastAudioCue = SpatialAudioCue(
                    cueType = "SHIELD_LOCK",
                    emitterPos = activeScenario.nodes.firstOrNull { it.id == blockedAtId }?.pos ?: targetPos,
                    intensity = 0.88f,
                    seq = ++audioCueSeq,
                    targetNodeId = blockedAtId,
                )
                insights += CopilotInsight(
                    step = currentStep,
                    severity = "DEFENSE",
                    messageZh = if (blockedAtSource) {
                        "源头封堵成功！节点 [$blockedAtId] 隔离盾切断了发往 [${stepSpec.targetId}] 的横向移动$mitreSuffix。"
                    } else {
                        "预判拦截成功！节点 [${stepSpec.targetId}] 隔离盾提前阻断了针对下一跳的攻击$mitreSuffix。"
                    },
                    messageEn = if (blockedAtSource) {
                        "Source contained! Shield on [$blockedAtId] cut lateral movement toward [${stepSpec.targetId}]$mitreSuffix."
                    } else {
                        "Proactive interception! Shield on [${stepSpec.targetId}] blocked incoming attack$mitreSuffix."
                    },
                    mitreId = stepSpec.mitreId,
                    forensicLog = "BLOCKED ${stepSpec.sourceId} -> ${stepSpec.targetId} by ZERO_TRUST_SHIELD@$blockedAtId",
                    plainZh = "拦住了！[$targetLabel] 的隔离盾挡下了这一步。",
                    tipZh = stepSpec.tipZh,
                )
                stepOutcomes += StepOutcome(
                    step = currentStep,
                    sourceId = stepSpec.sourceId,
                    targetId = stepSpec.targetId,
                    landed = false,
                    blockedAtId = blockedAtId,
                    plainZh = stepSpec.plainZh.ifBlank { stepSpec.copilotZh },
                    tipZh = stepSpec.tipZh,
                )
            } else {
                val fbBlockedAtId = when {
                    nodeStates[fb.targetId] == NodeState.ISOLATED -> fb.targetId
                    nodeStates[fb.sourceId] == NodeState.ISOLATED -> fb.sourceId
                    else -> null
                }
                val fbTargetPos = activeScenario.nodes.firstOrNull { it.id == fb.targetId }?.pos ?: targetPos
                val fbTargetLabel = activeScenario.nodes.firstOrNull { it.id == fb.targetId }?.label ?: fb.targetId
                if (fbBlockedAtId == null) {
                    combo = 0
                    nodeStates[fb.targetId] = fb.newState
                    activeThreatEdges += (fb.sourceId to fb.targetId)
                    healthScore = (healthScore + fb.healthDelta).coerceIn(0, 100)
                    lastAudioCue = SpatialAudioCue(
                        cueType = fb.audioCue,
                        emitterPos = fbTargetPos,
                        intensity = if (fb.newState == NodeState.COMPROMISED) 1.0f else 0.78f,
                        seq = ++audioCueSeq,
                        targetNodeId = fb.targetId,
                    )
                    insights += CopilotInsight(
                        step = currentStep,
                        severity = if (fb.newState == NodeState.COMPROMISED) "HIGH" else "WARN",
                        messageZh = fb.copilotZh.ifBlank { "黑客被挡住了，转攻 $fbTargetLabel！" },
                        messageEn = fb.copilotEn.ifBlank { "Primary blocked! Attacker rerouted to ${fb.targetId}." },
                        mitreId = fb.mitreId.ifBlank { stepSpec.mitreId },
                        forensicLog = fb.forensicLog,
                        plainZh = fb.plainZh.ifBlank { "黑客被挡住了，转攻 $fbTargetLabel！" },
                        tipZh = fb.tipZh.ifBlank { stepSpec.tipZh },
                    )
                    stepOutcomes += StepOutcome(
                        step = currentStep,
                        sourceId = stepSpec.sourceId,
                        targetId = stepSpec.targetId,
                        landed = true,
                        blockedAtId = blockedAtId,
                        plainZh = fb.plainZh.ifBlank { fb.copilotZh },
                        tipZh = fb.tipZh.ifBlank { stepSpec.tipZh },
                        rerouted = true,
                        finalTargetId = fb.targetId,
                    )
                } else {
                    threatsMitigated += 1
                    proactiveInterceptions += 1
                    combo += 1
                    if (combo > maxCombo) maxCombo = combo
                    val fbEmitPos = activeScenario.nodes.firstOrNull { it.id == fbBlockedAtId }?.pos ?: fbTargetPos
                    lastAudioCue = SpatialAudioCue(
                        cueType = "SHIELD_LOCK",
                        emitterPos = fbEmitPos,
                        intensity = 0.92f,
                        seq = ++audioCueSeq,
                        targetNodeId = fbBlockedAtId,
                    )
                    insights += CopilotInsight(
                        step = currentStep,
                        severity = "DEFENSE",
                        messageZh = "双重预判拦截！主路线 [$targetLabel] 与备用路线 [$fbTargetLabel] 均被零信任隔离盾封堵$mitreSuffix。",
                        messageEn = "Double interception! Both [${stepSpec.targetId}] and fallback [${fb.targetId}] cut off$mitreSuffix.",
                        mitreId = fb.mitreId.ifBlank { stepSpec.mitreId },
                        forensicLog = "BLOCKED_DOUBLE ${stepSpec.targetId} & ${fb.targetId} by ZERO_TRUST_SHIELD",
                        plainZh = "双重拦住！[$targetLabel] 和 [$fbTargetLabel] 的隔离盾彻底挡死了黑客的反击！",
                        tipZh = fb.tipZh.ifBlank { stepSpec.tipZh },
                    )
                    stepOutcomes += StepOutcome(
                        step = currentStep,
                        sourceId = stepSpec.sourceId,
                        targetId = stepSpec.targetId,
                        landed = false,
                        blockedAtId = fbBlockedAtId,
                        plainZh = fb.plainZh.ifBlank { stepSpec.plainZh },
                        tipZh = fb.tipZh.ifBlank { stepSpec.tipZh },
                        rerouted = true,
                        finalTargetId = fb.targetId,
                    )
                }
            }
        }
        return snapshot()
    }

    fun applyCountermeasure(countermeasureId: String): SimulationSnapshot {
        val cm = activeScenario.countermeasures.firstOrNull { it.id == countermeasureId }
            ?: return snapshot()
        if ((cooldowns[cm.id] ?: 0) > 0) {
            return snapshot()
        }

        var remediated = false
        cm.targetNodeIds.forEach { nid ->
            val current = nodeStates[nid] ?: return@forEach
            if (current == NodeState.ALERT || current == NodeState.COMPROMISED) remediated = true
            when {
                current == NodeState.ISOLATED && cm.effectState == NodeState.HEALTHY ->
                    preIsolationStates[nid] = NodeState.HEALTHY
                current != NodeState.ISOLATED && cm.effectState == NodeState.ISOLATED -> {
                    preIsolationStates[nid] = current
                    nodeStates[nid] = NodeState.ISOLATED
                }
                current != NodeState.ISOLATED -> nodeStates[nid] = cm.effectState
            }
            val removed = removeThreatEdgesTouching(nid)
            if (removed > 0) {
                remediated = true
                threatsMitigated += removed
            }
        }
        if (remediated) {
            healthScore = (healthScore + cm.healthRestore).coerceIn(0, 100)
        }
        cooldowns[cm.id] = cm.cooldownSteps

        val firstTargetNode = activeScenario.nodes.firstOrNull { it.id in cm.targetNodeIds }
        lastAudioCue = SpatialAudioCue(
            cueType = cm.audioCue,
            emitterPos = firstTargetNode?.pos ?: Vec3(0f, 0f, 0f),
            intensity = 0.85f,
            seq = ++audioCueSeq,
            targetNodeId = firstTargetNode?.id.orEmpty(),
        )
        insights += CopilotInsight(
            step = currentStep,
            severity = "DEFENSE",
            messageZh = if (remediated) {
                "已执行对策「${cm.labelZh}」，系统健康度恢复至 $healthScore%。"
            } else {
                "已执行预防性对策「${cm.labelZh}」，目标暂无失陷，不计入健康度恢复。"
            },
            messageEn = if (remediated) {
                "Applied '${cm.labelEn}'; health restored to $healthScore%."
            } else {
                "Applied preventive '${cm.labelEn}'; no active threat, health unchanged."
            },
        )
        return snapshot()
    }

    fun isolateOrRestoreSelected(): SimulationSnapshot {
        val targetId = selectedNodeId ?: return snapshot()
        val current = nodeStates[targetId] ?: return snapshot()
        val pos = activeScenario.nodes.firstOrNull { it.id == targetId }?.pos ?: Vec3(0f, 0f, 0f)
        if (current == NodeState.ISOLATED) {
            val restored = preIsolationStates.remove(targetId) ?: NodeState.HEALTHY
            nodeStates[targetId] = restored
            manualShields.remove(targetId)
            insights += CopilotInsight(
                step = currentStep,
                severity = if (restored == NodeState.HEALTHY) "INFO" else "WARN",
                messageZh = "已解除节点 [$targetId] 隔离状态，恢复为 ${restored.name}，恢复流量观测。",
                messageEn = "Restored node [$targetId] to ${restored.name} for normal inspection.",
            )
            lastAudioCue = SpatialAudioCue("PING_PERIMETER", pos, 0.82f, ++audioCueSeq, targetId)
            return snapshot()
        }
        val budget = activeScenario.shieldBudget
        if (manualShields.size >= budget) {
            insights += CopilotInsight(
                step = currentStep,
                severity = "WARN",
                messageZh = "隔离盾配额已用尽（${manualShields.size}/$budget），请先解除其他节点隔离或改用对策处置。",
                messageEn = "Shield budget exhausted (${manualShields.size}/$budget). Release a shield or use a countermeasure.",
            )
            return snapshot()
        }
        preIsolationStates[targetId] = current
        manualShields += targetId
        shieldsPlaced += 1
        nodeStates[targetId] = NodeState.ISOLATED
        val removed = removeThreatEdgesTouching(targetId)
        if (removed > 0) {
            threatsMitigated += removed
            healthScore = (healthScore + 6).coerceIn(0, 100)
        }
        insights += CopilotInsight(
            step = currentStep,
            severity = "DEFENSE",
            messageZh = "已手动为节点 [$targetId] 启用空间零信任隔离盾（${manualShields.size}/$budget）。",
            messageEn = "Isolated node [$targetId] with manual zero-trust shield (${manualShields.size}/$budget).",
        )
        lastAudioCue = SpatialAudioCue("SHIELD_LOCK", pos, 0.82f, ++audioCueSeq, targetId)
        return snapshot()
    }

    private fun removeThreatEdgesTouching(nodeId: String): Int {
        val before = activeThreatEdges.size
        activeThreatEdges.removeIf { it.first == nodeId || it.second == nodeId }
        return before - activeThreatEdges.size
    }

    /**
     * Roadshow autopilot: performs exactly one defender decision per call, in priority order:
     * remediate an at-risk node with a ready countermeasure, pre-shield the forecast target
     * (after the first breach lands, within budget), otherwise advance the attack by one step.
     */
    fun autopilotStep(): SimulationSnapshot {
        if (currentStep >= activeScenario.incidentSteps.size) return snapshot()
        val atRisk = nodeStates.filterValues { it == NodeState.ALERT || it == NodeState.COMPROMISED }.keys
        if (atRisk.isNotEmpty()) {
            activeScenario.countermeasures
                .firstOrNull { cm -> (cooldowns[cm.id] ?: 0) <= 0 && cm.targetNodeIds.any { it in atRisk } }
                ?.let { return applyCountermeasure(it.id) }
        }
        val next = activeScenario.incidentSteps.firstOrNull { it.step == currentStep + 1 }
        if (next != null && currentStep >= 1) {
            val primaryBlocked = nodeStates[next.targetId] == NodeState.ISOLATED ||
                nodeStates[next.sourceId] == NodeState.ISOLATED
            val fb = next.fallback
            val fbUnblocked = fb != null &&
                nodeStates[fb.targetId] != NodeState.ISOLATED &&
                nodeStates[fb.sourceId] != NodeState.ISOLATED
            val neededTarget = when {
                !primaryBlocked -> next.targetId
                fbUnblocked -> fb!!.targetId
                else -> null
            }
            if (neededTarget != null) {
                if (manualShields.size < activeScenario.shieldBudget) {
                    return isolateNode(neededTarget)
                }
                val futureNodes = buildSet {
                    activeScenario.incidentSteps.filter { it.step > currentStep }.forEach { st ->
                        add(st.sourceId)
                        add(st.targetId)
                        st.fallback?.let {
                            add(it.sourceId)
                            add(it.targetId)
                        }
                    }
                }
                val stale = manualShields.firstOrNull { nid ->
                    nid !in futureNodes && preIsolationStates[nid] == NodeState.HEALTHY
                }
                if (stale != null) {
                    selectedNodeId = stale
                    return isolateOrRestoreSelected()
                }
            }
        }
        return stepForward()
    }

    fun isolateNode(nodeId: String): SimulationSnapshot {
        if (!nodeStates.containsKey(nodeId)) return snapshot()
        selectedNodeId = nodeId
        if (nodeStates[nodeId] == NodeState.ISOLATED) return snapshot()
        return isolateOrRestoreSelected()
    }

    fun snapshot(): SimulationSnapshot {
        val updatedNodes = activeScenario.nodes.map { n ->
            n.copy(state = nodeStates[n.id] ?: NodeState.HEALTHY)
        }
        val updatedEdges = activeScenario.edges.map { e ->
            e.copy(activeThreat = (e.from to e.to) in activeThreatEdges)
        }
        val nextForecast = activeScenario.incidentSteps.firstOrNull { it.step == currentStep + 1 }
        return SimulationSnapshot(
            scenarioId = activeScenario.id,
            currentStep = currentStep,
            totalSteps = activeScenario.incidentSteps.size,
            healthScore = healthScore,
            selectedNodeId = selectedNodeId,
            nodes = updatedNodes,
            edges = updatedEdges,
            cooldowns = cooldowns.toMap(),
            lastAudioCue = lastAudioCue,
            insights = insights.toList(),
            defenseReport = computeDefenseReport(updatedNodes),
            recommendedCountermeasure = recommendedCountermeasureFor(updatedNodes),
            nextStepForecast = nextForecast,
            proactiveInterceptions = proactiveInterceptions,
            shieldBudget = activeScenario.shieldBudget,
            activeShields = manualShields.size,
            stepOutcomes = stepOutcomes.toList(),
            combo = combo,
            maxCombo = maxCombo,
            shieldsPlaced = shieldsPlaced,
        )
    }

    private fun computeDefenseReport(updatedNodes: List<TopologyNode>): DefenseReport? {
        if (currentStep < activeScenario.incidentSteps.size || activeScenario.incidentSteps.isEmpty()) {
            return null
        }
        val compromised = updatedNodes.count { it.state == NodeState.COMPROMISED }
        val isolated = updatedNodes.count { it.state == NodeState.ISOLATED }
        val grade = when {
            healthScore >= 85 && compromised == 0 -> "S"
            healthScore >= 70 -> "A"
            healthScore >= 45 -> "B"
            else -> "C"
        }
        val score = (
            healthScore * 10 +
                proactiveInterceptions * 150 +
                maxCombo * 100 -
                shieldsPlaced * 40
            ).coerceAtLeast(0)
        val summaryZh = when (grade) {
            "S" -> "完美零信任防线！全部关键资产零失陷，成功拦截 $threatsMitigated 次渗透（含 $proactiveInterceptions 次预判拦截）。"
            "A" -> "防线稳固！快速止损并将健康度保持在 $healthScore%，累计拦截 $threatsMitigated 次。"
            "B" -> "核心资产基本保全，建议配合下一跳预警更早启用微隔离与诱饵蜜罐。"
            else -> "防线被多点突破，请优先隔离关键身份与数据库节点后重演。"
        }
        val summaryEn =
            "Grade $grade · Score $score · Health $healthScore% · Compromised $compromised · Mitigated $threatsMitigated (Proactive $proactiveInterceptions)"
        return DefenseReport(
            grade = grade,
            finalHealth = healthScore,
            compromisedCount = compromised,
            isolatedCount = isolated,
            threatsMitigated = threatsMitigated,
            summaryZh = summaryZh,
            summaryEn = summaryEn,
            proactiveInterceptions = proactiveInterceptions,
            score = score,
            maxCombo = maxCombo,
            shieldsPlaced = shieldsPlaced,
        )
    }

    private fun recommendedCountermeasureFor(updatedNodes: List<TopologyNode>): Countermeasure? {
        val readyList = activeScenario.countermeasures.filter { (cooldowns[it.id] ?: 0) <= 0 }
        if (readyList.isEmpty()) return null
        val selected = selectedNodeId
        if (selected != null) {
            readyList.firstOrNull { selected in it.targetNodeIds }?.let { return it }
        }
        val atRiskIds = updatedNodes
            .filter { it.state == NodeState.COMPROMISED || it.state == NodeState.ALERT }
            .map { it.id }
            .toSet()
        if (atRiskIds.isNotEmpty()) {
            readyList.firstOrNull { cm -> cm.targetNodeIds.any { it in atRiskIds } }?.let { return it }
        }
        return null
    }
}

object ScenarioLoader {
    fun loadFromAssets(context: Context, assetName: String = "scenarios.json"): List<ScenarioSpec> {
        val raw = context.assets.open(assetName).bufferedReader(Charsets.UTF_8).use { it.readText() }
        return loadFromJson(raw)
    }

    fun loadFromJson(rawJson: String): List<ScenarioSpec> {
        val root = JSONObject(rawJson)
        val arr = root.getJSONArray("scenarios")
        val result = mutableListOf<ScenarioSpec>()
        for (i in 0 until arr.length()) {
            val s = arr.getJSONObject(i)
            result += ScenarioSpec(
                id = s.getString("id"),
                titleZh = s.getString("title_zh"),
                titleEn = s.getString("title_en"),
                descriptionZh = s.getString("description_zh"),
                initialHealth = s.getInt("initial_health"),
                nodes = parseNodes(s.getJSONArray("nodes")),
                edges = parseEdges(s.getJSONArray("edges")),
                incidentSteps = parseSteps(s.getJSONArray("incident_steps")),
                countermeasures = parseCountermeasures(s.getJSONArray("countermeasures")),
                shieldBudget = s.optInt("shield_budget", DEFAULT_SHIELD_BUDGET),
                level = s.optInt("level", 99),
                difficultyZh = s.optString("difficulty_zh", ""),
                introZh = s.optString("intro_zh", ""),
                quiz = parseQuiz(s.optJSONObject("quiz")),
            )
        }
        return result
    }

    private fun parseQuiz(obj: JSONObject?): QuizSpec? {
        if (obj == null) return null
        val optsArr = obj.optJSONArray("options_zh") ?: return null
        val options = buildList {
            for (i in 0 until optsArr.length()) {
                add(optsArr.getString(i))
            }
        }
        return QuizSpec(
            questionZh = obj.optString("question_zh", ""),
            optionsZh = options,
            answerIndex = obj.optInt("answer_index", 0),
            explainZh = obj.optString("explain_zh", ""),
        )
    }

    private fun parseNodes(arr: JSONArray): List<TopologyNode> = buildList {
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val p = o.getJSONArray("pos")
            add(
                TopologyNode(
                    id = o.getString("id"),
                    label = o.getString("label"),
                    role = o.getString("role"),
                    pos = Vec3(
                        p.getDouble(0).toFloat(),
                        p.getDouble(1).toFloat(),
                        p.getDouble(2).toFloat(),
                    ),
                    criticality = o.getInt("criticality"),
                    servicePort = o.optString("service_port", ""),
                    descZh = o.optString("desc_zh", ""),
                )
            )
        }
    }

    private fun parseEdges(arr: JSONArray): List<TopologyEdge> = buildList {
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            add(TopologyEdge(from = o.getString("from"), to = o.getString("to")))
        }
    }

    private fun parseFallback(obj: JSONObject?): FallbackStep? {
        if (obj == null) return null
        return FallbackStep(
            sourceId = obj.getString("source_id"),
            targetId = obj.getString("target_id"),
            newState = NodeState.valueOf(obj.getString("new_state")),
            healthDelta = obj.getInt("health_delta"),
            audioCue = obj.getString("audio_cue"),
            copilotZh = obj.getString("copilot_zh"),
            copilotEn = obj.getString("copilot_en"),
            mitreId = obj.optString("mitre_id", ""),
            forensicLog = obj.optString("forensic_log", ""),
            plainZh = obj.optString("plain_zh", ""),
            tipZh = obj.optString("tip_zh", ""),
        )
    }

    private fun parseSteps(arr: JSONArray): List<IncidentStep> = buildList {
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            add(
                IncidentStep(
                    step = o.getInt("step"),
                    sourceId = o.getString("source_id"),
                    targetId = o.getString("target_id"),
                    newState = NodeState.valueOf(o.getString("new_state")),
                    healthDelta = o.getInt("health_delta"),
                    audioCue = o.getString("audio_cue"),
                    copilotZh = o.getString("copilot_zh"),
                    copilotEn = o.getString("copilot_en"),
                    mitreId = o.optString("mitre_id", ""),
                    forensicLog = o.optString("forensic_log", ""),
                    plainZh = o.optString("plain_zh", ""),
                    tipZh = o.optString("tip_zh", ""),
                    fallback = parseFallback(o.optJSONObject("fallback")),
                )
            )
        }
    }

    private fun parseCountermeasures(arr: JSONArray): List<Countermeasure> = buildList {
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val targetsArr = o.getJSONArray("target_node_ids")
            val targets = buildList {
                for (j in 0 until targetsArr.length()) {
                    add(targetsArr.getString(j))
                }
            }
            add(
                Countermeasure(
                    id = o.getString("id"),
                    labelZh = o.getString("label_zh"),
                    labelEn = o.getString("label_en"),
                    targetNodeIds = targets,
                    effectState = NodeState.valueOf(o.getString("effect_state")),
                    healthRestore = o.getInt("health_restore"),
                    cooldownSteps = o.getInt("cooldown_steps"),
                    audioCue = o.getString("audio_cue"),
                    plainZh = o.optString("plain_zh", ""),
                )
            )
        }
    }
}
