package com.cyberprism.spatial.content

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
import androidx.compose.runtime.remember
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
import kotlinx.coroutines.delay

@Composable
fun HomeVolume() {
    val context = LocalContext.current
    val audio = LocalAudioEffectPlayer.current
    val spatialNavigator = LocalSpatialNavigator.current
    val uiState by CyberPrismStore.uiState.collectAsState()
    val sceneController = remember { TopologySceneController() }

    LaunchedEffect(Unit) {
        CyberPrismStore.ensureInitialized(context)
        runCatching {
            spatialNavigator.openWindowContainer("cyberprism_control", "control-main")
            spatialNavigator.openWindowContainer("cyberprism_copilot", "copilot-main")
        }
    }

    LaunchedEffect(uiState.autoPlay, uiState.snapshot?.scenarioId) {
        while (uiState.autoPlay) {
            delay(2200L)
            CyberPrismStore.stepForward()
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(33L)
            CyberPrismStore.advanceAnimation(0.025f)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            sceneController.dispose()
        }
    }

    val snapshot = uiState.snapshot
    val selectedNode = snapshot?.nodes?.firstOrNull { it.id == snapshot.selectedNodeId }
    val activeScenario = uiState.activeScenario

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
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xEE0F172A))
                                .border(1.5.dp, badgeColor, RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = selectedNode.label,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "${selectedNode.role} · ${nodeStateLabel(selectedNode.state)}",
                                color = badgeColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            },
            initial = { content, attachments ->
                sceneController.sync(content, uiState, attachments.entity("selected_callout"))
            },
            update = { content, attachments ->
                sceneController.sync(content, uiState, attachments.entity("selected_callout"))
            },
        )

        // Top HUD Banner anchored at the upper front of the volumetric container
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xD80A1220))
                .border(1.dp, Color(0xFF1E3A5F), RoundedCornerShape(18.dp))
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "CyberPrism 灵境哨兵 · 全息网络战靶场",
                    color = Color(0xFF38BDF8),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = activeScenario?.titleZh ?: "正在载入空间推演剧本...",
                    color = Color(0xFFE2E8F0),
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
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
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = "健康度 $health%",
                        color = healthColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF17253B))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = "步 ${snapshot?.currentStep ?: 0}/${snapshot?.totalSteps ?: 0}",
                        color = Color(0xFFE2E8F0),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        // Bottom Tactical Quick Action Bar
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 20.dp, vertical = 18.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xD80A1220))
                .border(1.dp, Color(0xFF1E3A5F), RoundedCornerShape(18.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                Text("右Copilot", fontSize = 12.sp)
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
