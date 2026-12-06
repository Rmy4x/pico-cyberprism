package com.cyberprism.spatial.state

import android.content.Context
import com.cyberprism.spatial.engine.CyberPrismEngine
import com.cyberprism.spatial.engine.ScenarioLoader
import com.cyberprism.spatial.engine.ScenarioSpec
import com.cyberprism.spatial.engine.SimulationSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CyberPrismUiState(
    val initialized: Boolean = false,
    val scenarios: List<ScenarioSpec> = emptyList(),
    val activeScenario: ScenarioSpec? = null,
    val snapshot: SimulationSnapshot? = null,
    val yawRadians: Float = -0.22f,
    val pitchRadians: Float = 0.06f,
    val zoomScale: Float = 1.0f,
    val autoPlay: Boolean = false,
    val showLabels: Boolean = true,
    val animPhase: Float = 0f,
)

/**
 * Shared reactive state store coordinating the 3D Volumetric Topology View
 * with the Left Control Deck and Right AI Copilot Planar Windows.
 */
object CyberPrismStore {
    private var engine: CyberPrismEngine? = null
    private val _uiState = MutableStateFlow(CyberPrismUiState())
    val uiState: StateFlow<CyberPrismUiState> = _uiState.asStateFlow()

    @Synchronized
    fun ensureInitialized(context: Context) {
        if (engine != null) return
        val loaded = ScenarioLoader.loadFromAssets(context)
        val instance = CyberPrismEngine(loaded)
        engine = instance
        _uiState.value = CyberPrismUiState(
            initialized = true,
            scenarios = instance.listScenarios(),
            activeScenario = instance.getActiveScenario(),
            snapshot = instance.snapshot(),
        )
    }

    @Synchronized
    fun selectScenario(scenarioId: String) {
        val instance = engine ?: return
        val snap = instance.loadScenario(scenarioId)
        _uiState.value = _uiState.value.copy(
            activeScenario = instance.getActiveScenario(),
            snapshot = snap,
            autoPlay = false,
        )
    }

    @Synchronized
    fun selectNode(nodeId: String) {
        val instance = engine ?: return
        val snap = instance.selectNode(nodeId)
        _uiState.value = _uiState.value.copy(snapshot = snap)
    }

    @Synchronized
    fun stepForward() {
        val instance = engine ?: return
        val snap = instance.stepForward()
        val reachedEnd = snap.currentStep >= snap.totalSteps
        _uiState.value = _uiState.value.copy(
            snapshot = snap,
            autoPlay = if (reachedEnd) false else _uiState.value.autoPlay,
        )
    }

    @Synchronized
    fun resetSimulation() {
        val instance = engine ?: return
        val snap = instance.reset()
        _uiState.value = _uiState.value.copy(
            snapshot = snap,
            autoPlay = false,
        )
    }

    @Synchronized
    fun applyCountermeasure(countermeasureId: String) {
        val instance = engine ?: return
        val snap = instance.applyCountermeasure(countermeasureId)
        _uiState.value = _uiState.value.copy(snapshot = snap)
    }

    @Synchronized
    fun isolateOrRestoreSelected() {
        val instance = engine ?: return
        val snap = instance.isolateOrRestoreSelected()
        _uiState.value = _uiState.value.copy(snapshot = snap)
    }

    @Synchronized
    fun toggleAutoPlay() {
        val current = _uiState.value
        val snap = current.snapshot
        if (snap != null && !current.autoPlay && snap.currentStep >= snap.totalSteps) {
            resetSimulation()
        }
        _uiState.value = _uiState.value.copy(autoPlay = !_uiState.value.autoPlay)
    }

    @Synchronized
    fun toggleLabels() {
        _uiState.value = _uiState.value.copy(showLabels = !_uiState.value.showLabels)
    }

    @Synchronized
    fun rotateBy(deltaYawRadians: Float, deltaPitchRadians: Float) {
        val cur = _uiState.value
        val nextPitch = (cur.pitchRadians + deltaPitchRadians).coerceIn(-0.65f, 0.65f)
        _uiState.value = cur.copy(
            yawRadians = cur.yawRadians + deltaYawRadians,
            pitchRadians = nextPitch,
        )
    }

    @Synchronized
    fun scaleBy(factor: Float) {
        val cur = _uiState.value
        val nextScale = (cur.zoomScale * factor).coerceIn(0.6f, 1.8f)
        _uiState.value = cur.copy(zoomScale = nextScale)
    }

    @Synchronized
    fun resetCamera() {
        _uiState.value = _uiState.value.copy(
            yawRadians = -0.22f,
            pitchRadians = 0.06f,
            zoomScale = 1.0f,
        )
    }

    @Synchronized
    fun advanceAnimation(delta: Float) {
        val nextPhase = (_uiState.value.animPhase + delta) % 1000f
        _uiState.value = _uiState.value.copy(animPhase = nextPhase)
    }
}
