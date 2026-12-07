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
)

data class TopologyEdge(
    val from: String,
    val to: String,
    val activeThreat: Boolean = false,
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
)

data class DefenseReport(
    val grade: String,
    val finalHealth: Int,
    val compromisedCount: Int,
    val isolatedCount: Int,
    val threatsMitigated: Int,
    val summaryZh: String,
    val summaryEn: String,
    val proactiveInterceptions: Int = 0,
)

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
    private var lastAudioCue: SpatialAudioCue? = null
    private var threatsMitigated: Int = 0
    private var proactiveInterceptions: Int = 0
    private var audioCueSeq: Long = 0L

    init {
        reset()
    }

    fun listScenarios(): List<ScenarioSpec> = scenarios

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
        lastAudioCue = null
        threatsMitigated = 0
        proactiveInterceptions = 0
        insights += CopilotInsight(
            step = 0,
            severity = "INFO",
            messageZh = "已加载场景「${activeScenario.titleZh}」，等待推演。",
            messageEn = "Loaded scenario '${activeScenario.titleEn}'. Ready.",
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
        val currentTargetState = nodeStates[stepSpec.targetId]
        val targetPos = activeScenario.nodes.firstOrNull { it.id == stepSpec.targetId }?.pos
            ?: Vec3(0f, 0f, 0f)

        if (currentTargetState != NodeState.ISOLATED) {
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
            )
        } else {
            threatsMitigated += 1
            proactiveInterceptions += 1
            val mitreSuffix = if (stepSpec.mitreId.isNotBlank()) " (${stepSpec.mitreId})" else ""
            lastAudioCue = SpatialAudioCue(
                cueType = "SHIELD_LOCK",
                emitterPos = targetPos,
                intensity = 0.88f,
                seq = ++audioCueSeq,
                targetNodeId = stepSpec.targetId,
            )
            insights += CopilotInsight(
                step = currentStep,
                severity = "DEFENSE",
                messageZh = "预判拦截成功！节点 [${stepSpec.targetId}] 隔离盾提前阻断了针对下一跳的攻击$mitreSuffix。",
                messageEn = "Proactive interception! Shield on [${stepSpec.targetId}] blocked incoming attack$mitreSuffix.",
                mitreId = stepSpec.mitreId,
                forensicLog = "BLOCKED ${stepSpec.sourceId} -> ${stepSpec.targetId} by ZERO_TRUST_SHIELD",
            )
        }
        return snapshot()
    }

    fun applyCountermeasure(countermeasureId: String): SimulationSnapshot {
        val cm = activeScenario.countermeasures.firstOrNull { it.id == countermeasureId }
            ?: return snapshot()
        if ((cooldowns[cm.id] ?: 0) > 0) {
            return snapshot()
        }

        cm.targetNodeIds.forEach { nid ->
            if (nodeStates.containsKey(nid)) {
                nodeStates[nid] = cm.effectState
            }
            val before = activeThreatEdges.size
            activeThreatEdges.removeIf { it.first == nid || it.second == nid }
            if (activeThreatEdges.size < before) {
                threatsMitigated += (before - activeThreatEdges.size)
            }
        }
        healthScore = (healthScore + cm.healthRestore).coerceIn(0, 100)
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
            messageZh = "已执行对策「${cm.labelZh}」，系统健康度恢复至 $healthScore%。",
            messageEn = "Applied '${cm.labelEn}'; health restored to $healthScore%.",
        )
        return snapshot()
    }

    fun isolateOrRestoreSelected(): SimulationSnapshot {
        val targetId = selectedNodeId ?: return snapshot()
        val current = nodeStates[targetId] ?: return snapshot()
        val next = if (current == NodeState.ISOLATED) NodeState.HEALTHY else NodeState.ISOLATED
        nodeStates[targetId] = next
        if (next == NodeState.ISOLATED) {
            val before = activeThreatEdges.size
            activeThreatEdges.removeIf { it.first == targetId || it.second == targetId }
            threatsMitigated += (before - activeThreatEdges.size).coerceAtLeast(1)
            healthScore = (healthScore + 6).coerceIn(0, 100)
            insights += CopilotInsight(
                step = currentStep,
                severity = "DEFENSE",
                messageZh = "已手动为节点 [$targetId] 启用空间零信任隔离盾。",
                messageEn = "Isolated node [$targetId] with manual zero-trust shield.",
            )
        } else {
            insights += CopilotInsight(
                step = currentStep,
                severity = "INFO",
                messageZh = "已解除节点 [$targetId] 隔离状态，恢复流量观测。",
                messageEn = "Restored node [$targetId] back to normal inspection.",
            )
        }
        val pos = activeScenario.nodes.firstOrNull { it.id == targetId }?.pos ?: Vec3(0f, 0f, 0f)
        lastAudioCue = SpatialAudioCue(
            cueType = if (next == NodeState.ISOLATED) "SHIELD_LOCK" else "PING_PERIMETER",
            emitterPos = pos,
            intensity = 0.82f,
            seq = ++audioCueSeq,
            targetNodeId = targetId,
        )
        return snapshot()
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
        val summaryZh = when (grade) {
            "S" -> "完美零信任防线！全部关键资产零失陷，成功拦截 $threatsMitigated 次渗透（含 $proactiveInterceptions 次预判拦截）。"
            "A" -> "防线稳固！快速止损并将健康度保持在 $healthScore%，累计拦截 $threatsMitigated 次。"
            "B" -> "核心资产基本保全，建议配合下一跳预警更早启用微隔离与诱饵蜜罐。"
            else -> "防线被多点突破，请优先隔离关键身份与数据库节点后重演。"
        }
        val summaryEn =
            "Grade $grade · Health $healthScore% · Compromised $compromised · Mitigated $threatsMitigated (Proactive $proactiveInterceptions)"
        return DefenseReport(
            grade = grade,
            finalHealth = healthScore,
            compromisedCount = compromised,
            isolatedCount = isolated,
            threatsMitigated = threatsMitigated,
            summaryZh = summaryZh,
            summaryEn = summaryEn,
            proactiveInterceptions = proactiveInterceptions,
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
            )
        }
        return result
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
                )
            )
        }
    }
}
