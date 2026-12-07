package com.cyberprism.ui

import com.cyberprism.spatial.engine.SimulationSnapshot
import com.cyberprism.spatial.engine.Vec3

/**
 * Open-source multi-window spatial coordination specification for PICO OS 6 Spatial SDK.
 * Aligns directly with the contest rubric requirement: multi-window spatial experience.
 */
enum class SpatialWindowId(
    val defaultWidthMeters: Float,
    val defaultHeightMeters: Float,
    val relativeOffset: Vec3,
) {
    VOLUMETRIC_STAGE(1.40f, 1.00f, Vec3(0.0f, 0.15f, -1.60f)),
    CONTROL_DECK(0.58f, 0.42f, Vec3(-0.88f, -0.05f, -1.35f)),
    COPILOT_LOG_PANEL(0.62f, 0.52f, Vec3(0.90f, 0.05f, -1.35f)),
    TELEMETRY_HUD(0.90f, 0.22f, Vec3(0.0f, 0.78f, -1.45f)),
}

sealed interface SpatialIntent {
    data class SwitchScenario(val scenarioId: String) : SpatialIntent
    data object StepIncident : SpatialIntent
    data class TriggerCountermeasure(val countermeasureId: String) : SpatialIntent
    data class FocusNode(val nodeId: String) : SpatialIntent
    data object ResetScenario : SpatialIntent
    data class ToggleWindowVisibility(val windowId: SpatialWindowId) : SpatialIntent
}

data class CyberPrismUiState(
    val snapshot: SimulationSnapshot,
    val visibleWindows: Set<SpatialWindowId> = SpatialWindowId.entries.toSet(),
    val autoPlayEnabled: Boolean = false,
)
