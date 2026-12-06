package com.cyberprism.engine

/**
 * Reusable spatial topology & incident-response simulation engine.
 * Licensed under Apache-2.0 as an open-source spatial workbench module.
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
)

data class CopilotInsight(
    val step: Int,
    val severity: String,
    val messageZh: String,
    val messageEn: String,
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
)

class CyberPrismEngine(scenarios: List<ScenarioSpec>) {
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

    init {
        reset()
    }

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
        cooldowns.replaceAll { _, rem -> (rem - 1).coerceAtLeast(0) }
        val nextStepNum = currentStep + 1
        val stepSpec = activeScenario.incidentSteps.firstOrNull { it.step == nextStepNum }
            ?: return snapshot()

        currentStep = nextStepNum
        val currentTargetState = nodeStates[stepSpec.targetId]
        if (currentTargetState != NodeState.ISOLATED) {
            nodeStates[stepSpec.targetId] = stepSpec.newState
            activeThreatEdges += (stepSpec.sourceId to stepSpec.targetId)
            healthScore = (healthScore + stepSpec.healthDelta).coerceIn(0, 100)
        }

        val targetPos = activeScenario.nodes.firstOrNull { it.id == stepSpec.targetId }?.pos
            ?: Vec3(0f, 0f, 0f)
        lastAudioCue = SpatialAudioCue(
            cueType = stepSpec.audioCue,
            emitterPos = targetPos,
            intensity = if (stepSpec.newState == NodeState.COMPROMISED) 1.0f else 0.7f,
        )
        insights += CopilotInsight(
            step = currentStep,
            severity = if (stepSpec.newState == NodeState.COMPROMISED) "HIGH" else "WARN",
            messageZh = stepSpec.copilotZh,
            messageEn = stepSpec.copilotEn,
        )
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
            activeThreatEdges.removeIf { it.first == nid || it.second == nid }
        }
        healthScore = (healthScore + cm.healthRestore).coerceIn(0, 100)
        cooldowns[cm.id] = cm.cooldownSteps

        val firstNodePos = activeScenario.nodes.firstOrNull { it.id in cm.targetNodeIds }?.pos
            ?: Vec3(0f, 0f, 0f)
        lastAudioCue = SpatialAudioCue(
            cueType = cm.audioCue,
            emitterPos = firstNodePos,
            intensity = 0.85f,
        )
        insights += CopilotInsight(
            step = currentStep,
            severity = "DEFENSE",
            messageZh = "已执行对策「${cm.labelZh}」，系统健康度恢复至 $healthScore%。",
            messageEn = "Applied '${cm.labelEn}'; health restored to $healthScore%.",
        )
        return snapshot()
    }

    fun snapshot(): SimulationSnapshot {
        val updatedNodes = activeScenario.nodes.map { n ->
            n.copy(state = nodeStates[n.id] ?: NodeState.HEALTHY)
        }
        val updatedEdges = activeScenario.edges.map { e ->
            e.copy(activeThreat = (e.from to e.to) in activeThreatEdges)
        }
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
        )
    }
}
