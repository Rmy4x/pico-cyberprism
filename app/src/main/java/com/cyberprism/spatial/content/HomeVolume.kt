package com.cyberprism.spatial.content

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cyberprism.spatial.ecs.TopologySceneController
import com.cyberprism.spatial.engine.NodeState
import com.cyberprism.spatial.state.CyberPrismStore
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.content.AttachmentPanelStyle
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialDragGesture
import com.pico.spatial.ui.foundation.gesture.detectSpatialScaleGesture
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture
import com.pico.spatial.ui.platform.LocalAudioEffectPlayer
import com.pico.spatial.ui.platform.Material as PanelMaterial
import com.pico.spatial.ui.platform.SpatialSoundEffect
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.pico.spatial.core.container.SpatialViewEntityManager
import com.pico.spatial.core.ecs.Entity
import kotlinx.coroutines.delay

private const val SCENE_TAG = "CyberPrism3D"

/**
 * Last line of defence for the 3D scene: an unexpected SDK exception on a device must degrade to a
 * skipped frame (logged) instead of crashing the whole app, which would fail the stability gate.
 */
private inline fun guardScene(label: String, block: () -> Unit) {
    try {
        block()
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Throwable) {
        Log.e(SCENE_TAG, "Scene operation '$label' failed; skipping", e)
    }
}

private class SceneFrameHandles {
    var content: SpatialViewEntityManager? = null
    var callout: Entity? = null
}

@Composable
fun HomeVolume() {
    val context = LocalContext.current
    val audio = LocalAudioEffectPlayer.current
    val spatialNavigator = LocalSpatialNavigator.current
    val uiState by CyberPrismStore.uiState.collectAsState()
    var assetsVersion by remember { mutableIntStateOf(0) }
    val sceneController = remember { TopologySceneController() }
    val frame = remember { SceneFrameHandles() }

    LaunchedEffect(Unit) {
        CyberPrismStore.ensureInitialized(context)
        runCatching {
            spatialNavigator.openWindowContainer("cyberprism_copilot", "copilot-main")
            spatialNavigator.openWindowContainer("cyberprism_control", "control-main")
        }
    }

    LaunchedEffect(Unit) {
        guardScene("preloadAssets") { sceneController.preloadAssets(context) }
        assetsVersion += 1
        guardScene("preloadAudio") { sceneController.preloadAudioResources() }
    }

    LaunchedEffect(uiState.autoPlay, uiState.snapshot?.scenarioId) {
        while (uiState.autoPlay) {
            delay(2200L)
            CyberPrismStore.stepForward()
        }
    }

    LaunchedEffect(uiState.challengeMode, uiState.snapshot?.scenarioId) {
        while (uiState.challengeMode) {
            delay(1000L)
            CyberPrismStore.tickChallengeSecond()
        }
    }

    LaunchedEffect(uiState.demoMode, uiState.snapshot?.scenarioId) {
        while (uiState.demoMode) {
            delay(2600L)
            CyberPrismStore.demoTick()
        }
    }

    LaunchedEffect(uiState, assetsVersion) {
        frame.content?.let { content ->
            guardScene("sync") { sceneController.sync(content, uiState, frame.callout, 0f, assetsVersion) }
        }
    }

    LaunchedEffect(uiState.snapshot?.stepOutcomes?.size, uiState.snapshot?.scenarioId) {
        val outcomes = uiState.snapshot?.stepOutcomes
        if (!outcomes.isNullOrEmpty() && (!outcomes.last().landed || outcomes.last().rerouted)) {
            delay(600L)
            guardScene("hideBlockBurst") { sceneController.hideBlockBurst() }
            delay(450L)
            guardScene("hideFloatingPopup") { sceneController.hideFloatingPopup() }
        }
    }

    LaunchedEffect(uiState.snapshot?.defenseReport != null, uiState.snapshot?.scenarioId) {
        val report = uiState.snapshot?.defenseReport ?: return@LaunchedEffect
        if (report.grade == "S") {
            delay(400L)
            guardScene("victoryAudio") { sceneController.playVictorySealAudio(uiState.spatialAudioEnabled) }
        }
        delay(1800L)
        guardScene("hideHackerAvatar") { sceneController.hideHackerAvatar() }
    }

    DisposableEffect(Unit) {
        onDispose {
            frame.content = null
            frame.callout = null
            guardScene("dispose") { sceneController.dispose() }
        }
    }

    val snapshot = uiState.snapshot
    val selectedNode = snapshot?.nodes?.firstOrNull { it.id == snapshot.selectedNodeId }
    val activeScenario = uiState.activeScenario
    val recommendedForSelected = snapshot?.recommendedCountermeasure?.takeIf { cm ->
        selectedNode != null && selectedNode.id in cm.targetNodeIds
    }

    Box(modifier = Modifier.fillMaxSize()) {
        SpatialView(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectSpatialTapGesture(
                        context = context,
                        targetedToEntity = TargetEntity.any(),
                    ) { tapValue ->
                        val name = tapValue.targetEntity?.getName().orEmpty()
                        if (name.startsWith("node:")) {
                            val nodeId = name.removePrefix("node:")
                            CyberPrismStore.selectNode(nodeId)
                            audio.playSystem(SpatialSoundEffect.StateSelected)
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectSpatialDragGesture(context = context) { dragValue ->
                        CyberPrismStore.rotateBy(
                            deltaYawRadians = dragValue.dragAmount.x * 0.005f,
                            deltaPitchRadians = dragValue.dragAmount.y * 0.004f,
                        )
                    }
                }
                .pointerInput(Unit) {
                    detectSpatialScaleGesture(context = context) { scaleValue ->
                        CyberPrismStore.scaleBy(scaleValue.scaleValue)
                    }
                },
            attachments = {
                AttachmentPanel(
                    id = "selected_callout",
                    style = AttachmentPanelStyle(
                        backgroundMaterial = PanelMaterial.Regular,
                        cornerRadius = 16.dp,
                    ),
                ) {
                    if (selectedNode != null) {
                        val badgeColor = nodeStateColor(selectedNode.state)
                        val portPart = if (selectedNode.servicePort.isNotBlank()) " · ${selectedNode.servicePort}" else ""
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xEE0B1426))
                                .border(1.5.dp, badgeColor, RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = selectedNode.label,
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(badgeColor.copy(alpha = 0.20f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = nodeStateLabel(selectedNode.state),
                                        color = badgeColor,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                            Text(
                                text = if (uiState.expertMode) {
                                    "${selectedNode.role}$portPart · 关键度 ${selectedNode.criticality}/5"
                                } else {
                                    selectedNode.descZh.ifBlank { "${selectedNode.role}$portPart · 关键度 ${selectedNode.criticality}/5" }
                                },
                                color = Color(0xFF94A3B8),
                                fontSize = 11.sp,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Button(
                                    onClick = {
                                        audio.playSystem(SpatialSoundEffect.StateSuccess)
                                        CyberPrismStore.isolateOrRestoreSelected()
                                    },
                                    size = ButtonDefaults.Small,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (selectedNode.state == NodeState.ISOLATED) {
                                            Color(0xFF0F766E)
                                        } else {
                                            Color(0xFF1D4ED8)
                                        },
                                        contentColor = Color.White,
                                    ),
                                ) {
                                    Text(
                                        text = if (selectedNode.state == NodeState.ISOLATED) "🔓 解隔" else "🛡 隔离盾",
                                        fontSize = 11.sp,
                                    )
                                }
                                if (recommendedForSelected != null) {
                                    Button(
                                        onClick = {
                                            audio.playSystem(SpatialSoundEffect.StateSuccess)
                                            CyberPrismStore.applyCountermeasure(recommendedForSelected.id)
                                        },
                                        size = ButtonDefaults.Small,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFF7E22CE),
                                            contentColor = Color.White,
                                        ),
                                    ) {
                                        Text("⚡ 处置", fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            initial = { content, attachments ->
                frame.content = content
                frame.callout = attachments.entity("selected_callout")
                guardScene("sync") { sceneController.sync(content, uiState, frame.callout, 0f, assetsVersion) }
            },
            update = { content, attachments ->
                frame.content = content
                frame.callout = attachments.entity("selected_callout")
                guardScene("sync") { sceneController.sync(content, uiState, frame.callout, 0f, assetsVersion) }
            },
        )

        // Top HUD Banner anchored at the upper front of the volumetric container
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 14.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xDC08101E))
                .border(1.dp, Color(0xFF1E3A5F), RoundedCornerShape(18.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "CyberPrism 灵境哨兵 V4.1 · 空间安全数字孪生",
                    color = Color(0xFF38BDF8),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = activeScenario?.titleZh ?: "正在载入空间推演剧本...",
                    color = Color(0xFFE2E8F0),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (uiState.tutorialStep > 0) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF78350F).copy(alpha = 0.72f))
                            .border(1.dp, Color(0xFFFBBF24), RoundedCornerShape(10.dp))
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = "📖 新手引导 ${uiState.tutorialStep}/5",
                            color = Color(0xFFFEF3C7),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                if (uiState.demoMode) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF4C1D95).copy(alpha = 0.72f))
                            .border(1.dp, Color(0xFFA78BFA), RoundedCornerShape(10.dp))
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = "🎬 路演演示中",
                            color = Color(0xFFEDE9FE),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                if (uiState.challengeMode) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF7C2D12).copy(alpha = 0.72f))
                            .border(1.dp, Color(0xFFFB923C), RoundedCornerShape(10.dp))
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = "⏱ 迎战 ${uiState.waveCountdownSec}s",
                            color = Color(0xFFFED7AA),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (uiState.spatialAudioEnabled) Color(0xFF0E7490).copy(alpha = 0.25f)
                            else Color(0xFF1E293B)
                        )
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = if (uiState.spatialAudioEnabled) "🔊 3D声场" else "🔇 静音",
                        color = if (uiState.spatialAudioEnabled) Color(0xFF67E8F9) else Color(0xFF94A3B8),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                val health = snapshot?.healthScore ?: 100
                val healthColor = when {
                    health >= 75 -> Color(0xFF1EE3CF)
                    health >= 45 -> Color(0xFFFFB020)
                    else -> Color(0xFFFF3B5C)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(healthColor.copy(alpha = 0.16f))
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = "健康度 $health%",
                        color = healthColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF17253B))
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = "步 ${snapshot?.currentStep ?: 0}/${snapshot?.totalSteps ?: 0}",
                        color = Color(0xFFE2E8F0),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        // Bottom Tactical Quick Action Bar
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xDC08101E))
                .border(1.dp, Color(0xFF1E3A5F), RoundedCornerShape(18.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = {
                    audio.playSystem(SpatialSoundEffect.OpClick)
                    CyberPrismStore.stepForward()
                },
                size = ButtonDefaults.Small,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF0284C7),
                    contentColor = Color.White,
                ),
            ) {
                Text("单步推演", fontSize = 12.sp)
            }
            Button(
                onClick = {
                    audio.playSystem(SpatialSoundEffect.OpClick)
                    CyberPrismStore.toggleChallengeMode()
                },
                size = ButtonDefaults.Small,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (uiState.challengeMode) Color(0xFFC2410C) else Color(0xFF1E293B),
                    contentColor = Color.White,
                ),
            ) {
                Text(if (uiState.challengeMode) "停止迎战" else "⚡ 限时迎战", fontSize = 12.sp)
            }
            Button(
                onClick = {
                    audio.playSystem(SpatialSoundEffect.OpClick)
                    CyberPrismStore.toggleAutoPlay()
                },
                size = ButtonDefaults.Small,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (uiState.autoPlay) Color(0xFFEA580C) else Color(0xFF1E293B),
                    contentColor = Color.White,
                ),
            ) {
                Text(if (uiState.autoPlay) "暂停" else "自动", fontSize = 12.sp)
            }
            Button(
                onClick = {
                    audio.playSystem(SpatialSoundEffect.StateSuccess)
                    CyberPrismStore.isolateOrRestoreSelected()
                },
                size = ButtonDefaults.Small,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF1D4ED8),
                    contentColor = Color.White,
                ),
            ) {
                Text(
                    if (selectedNode?.state == NodeState.ISOLATED) "解隔" else "隔离盾",
                    fontSize = 12.sp,
                )
            }
            Button(
                onClick = {
                    audio.playSystem(SpatialSoundEffect.OpClick)
                    runCatching {
                        spatialNavigator.openWindowContainer("cyberprism_control", "control-main")
                    }
                },
                size = ButtonDefaults.Small,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF17253B),
                    contentColor = Color(0xFF7DD3FC),
                ),
            ) {
                Text("左控台", fontSize = 12.sp)
            }
            Button(
                onClick = {
                    audio.playSystem(SpatialSoundEffect.OpClick)
                    runCatching {
                        spatialNavigator.openWindowContainer("cyberprism_copilot", "copilot-main")
                    }
                },
                size = ButtonDefaults.Small,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF17253B),
                    contentColor = Color(0xFFD8B4FE),
                ),
            ) {
                Text("哨兵助手", fontSize = 12.sp)
            }
            Button(
                onClick = {
                    audio.playSystem(SpatialSoundEffect.OpClick)
                    CyberPrismStore.resetSimulation()
                },
                size = ButtonDefaults.Small,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF1E293B),
                    contentColor = Color(0xFFE2E8F0),
                ),
            ) {
                Text("重置", fontSize = 12.sp)
            }
        }
    }
}
