package com.cyberprism.spatial.content

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cyberprism.spatial.engine.NodeState
import com.cyberprism.spatial.state.CyberPrismStore
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.platform.LocalAudioEffectPlayer
import com.pico.spatial.ui.platform.SpatialSoundEffect

@Composable
fun ControlDeckWindow() {
    val context = LocalContext.current
    val audio = LocalAudioEffectPlayer.current
    val uiState by CyberPrismStore.uiState.collectAsState()

    LaunchedEffect(Unit) {
        CyberPrismStore.ensureInitialized(context)
    }

    val snapshot = uiState.snapshot
    val activeScenario = uiState.activeScenario
    val selectedNode = snapshot?.nodes?.firstOrNull { it.id == snapshot.selectedNodeId }
    val scroll = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xEE0B1220), RoundedCornerShape(24.dp))
            .padding(20.dp)
            .verticalScroll(scroll),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "CyberPrism 控制台 V3",
                    color = Color(0xFF38BDF8),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "场景推演 · 下一跳预测拦截",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp,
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
                    .clip(RoundedCornerShape(12.dp))
                    .background(healthColor.copy(alpha = 0.16f))
                    .border(1.dp, healthColor.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = "健康度 $health%",
                    color = healthColor,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        // Visual Health Meter Bar & Step Timeline
        val currentHealth = snapshot?.healthScore ?: 100
        val meterColor = when {
            currentHealth >= 75 -> Color(0xFF1EE3CF)
            currentHealth >= 45 -> Color(0xFFFFB020)
            else -> Color(0xFFFF3B5C)
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFF17253B)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth((currentHealth / 100f).coerceIn(0.03f, 1f))
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(meterColor),
                )
            }
            if (snapshot != null && snapshot.totalSteps > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (stepNum in 1..snapshot.totalSteps) {
                        val reached = stepNum <= snapshot.currentStep
                        val active = stepNum == snapshot.currentStep
                        val pillCol = when {
                            active -> Color(0xFFFF3B5C)
                            reached -> Color(0xFFFFB020)
                            else -> Color(0xFF1E293B)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(pillCol.copy(alpha = if (reached) 0.25f else 0.7f))
                                .border(
                                    1.dp,
                                    if (active) Color(0xFFFF3B5C) else Color(0xFF283752),
                                    RoundedCornerShape(6.dp),
                                )
                                .padding(vertical = 3.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "S$stepNum",
                                color = if (reached) Color.White else Color(0xFF64748B),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }

        // Next-Hop Predictive Threat Forecast Card
        val forecast = snapshot?.nextStepForecast
        if (forecast != null) {
            val targetNode = snapshot.nodes.firstOrNull { it.id == forecast.targetId }
            val sourceNode = snapshot.nodes.firstOrNull { it.id == forecast.sourceId }
            val sourceShielded = sourceNode?.state == NodeState.ISOLATED
            val alreadyShielded = targetNode?.state == NodeState.ISOLATED || sourceShielded
            val shieldsFull = snapshot.activeShields >= snapshot.shieldBudget
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (alreadyShielded) Color(0xFF0F2928) else Color(0xFF261A0A))
                    .border(
                        1.dp,
                        if (alreadyShielded) Color(0xFF1EE3CF) else Color(0xFFFFB020),
                        RoundedCornerShape(14.dp),
                    )
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (alreadyShielded) "下一跳已设防 · Step ${forecast.step}" else "下一跳攻击预警 · Step ${forecast.step}",
                        color = if (alreadyShielded) Color(0xFF1EE3CF) else Color(0xFFFFB020),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    if (forecast.mitreId.isNotBlank()) {
                        Text(
                            text = forecast.mitreId,
                            color = Color(0xFFFDE68A),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Text(
                    text = "${sourceNode?.label ?: forecast.sourceId} ➔ ${targetNode?.label ?: forecast.targetId} (预计 ${forecast.healthDelta}%)",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                if (!alreadyShielded && shieldsFull) {
                    Text(
                        text = "隔离盾配额已满（${snapshot.activeShields}/${snapshot.shieldBudget}），请先解隔其他节点或执行对策。",
                        color = Color(0xFFFCA5A5),
                        fontSize = 11.sp,
                    )
                } else if (!alreadyShielded) {
                    Button(
                        onClick = {
                            audio.playSystem(SpatialSoundEffect.StateSuccess)
                            CyberPrismStore.isolateNode(forecast.targetId)
                        },
                        size = ButtonDefaults.Small,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFD97706),
                            contentColor = Color.White,
                        ),
                    ) {
                        Text(
                            "🛡 预判隔离 ${targetNode?.label ?: forecast.targetId} (${snapshot.activeShields}/${snapshot.shieldBudget})",
                            fontSize = 12.sp,
                        )
                    }
                } else {
                    Text(
                        text = if (sourceShielded) {
                            "攻击源节点已被隔离，下一跳横向移动将在源头被封堵。"
                        } else {
                            "目标节点已开启零信任隔离盾，下一跳将触发自动预判拦截。"
                        },
                        color = Color(0xFF99F6E4),
                        fontSize = 11.sp,
                    )
                }
            }
        }

        // Defense After-Action Report Card when scenario completes
        val report = snapshot?.defenseReport
        if (report != null) {
            val gradeColor = when (report.grade) {
                "S" -> Color(0xFF1EE3CF)
                "A" -> Color(0xFF38BDF8)
                "B" -> Color(0xFFFFB020)
                else -> Color(0xFFFF3B5C)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(gradeColor.copy(alpha = 0.12f))
                    .border(1.5.dp, gradeColor.copy(alpha = 0.75f), RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "演练结案战报 · 评级 ${report.grade}",
                        color = gradeColor,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "预判 ${report.proactiveInterceptions} · 总拦截 ${report.threatsMitigated}",
                        color = Color(0xFFE2E8F0),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text(
                    text = report.summaryZh,
                    color = Color(0xFFF1F5F9),
                    fontSize = 12.sp,
                )
            }
        }

        // Scenario selector
        Text(
            text = "实战推演剧本 (${uiState.scenarios.size})",
            color = Color(0xFFE2E8F0),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (sc in uiState.scenarios) {
                val isSelected = sc.id == activeScenario?.id
                val cardBg = if (isSelected) Color(0xFF162A45) else Color(0xFF111B2E)
                val borderCol = if (isSelected) Color(0xFF38BDF8) else Color(0xFF24334D)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(cardBg)
                        .border(1.dp, borderCol, RoundedCornerShape(14.dp))
                        .clickable {
                            audio.playSystem(SpatialSoundEffect.StateSelected)
                            CyberPrismStore.selectScenario(sc.id)
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = sc.titleZh,
                            color = if (isSelected) Color(0xFF7DD3FC) else Color(0xFFF1F5F9),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "${sc.nodes.size}节点",
                            color = Color(0xFF94A3B8),
                            fontSize = 11.sp,
                        )
                    }
                    Text(
                        text = sc.descriptionZh,
                        color = Color(0xFF94A3B8),
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Playback & Challenge Controls
        val stepText = if (snapshot != null) {
            "步骤 ${snapshot.currentStep} / ${snapshot.totalSteps}"
        } else {
            "初始化中"
        }
        Text(
            text = "推演控制 · $stepText",
            color = Color(0xFFE2E8F0),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Button(
            onClick = {
                audio.playSystem(SpatialSoundEffect.OpClick)
                CyberPrismStore.toggleDemoMode()
            },
            size = ButtonDefaults.Small,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (uiState.demoMode) Color(0xFF6D28D9) else Color(0xFF312E81),
                contentColor = Color.White,
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                if (uiState.demoMode) "⏹ 停止路演演示" else "🎬 一键路演：AI 自动处置 → 预判布防 → 结案战报",
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                modifier = Modifier.weight(1f),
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
                modifier = Modifier.weight(1.1f),
            ) {
                Text(
                    if (uiState.challengeMode) "迎战 ${uiState.waveCountdownSec}s" else "限时迎战(6s)",
                    fontSize = 12.sp,
                )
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

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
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
                modifier = Modifier.weight(1.2f),
            ) {
                val actionLabel = if (selectedNode?.state == NodeState.ISOLATED) {
                    "解隔 ${selectedNode.label}"
                } else {
                    "隔离选中节点 (${snapshot?.activeShields ?: 0}/${snapshot?.shieldBudget ?: 0})"
                }
                Text(actionLabel, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Button(
                onClick = {
                    audio.playSystem(SpatialSoundEffect.OpClick)
                    CyberPrismStore.toggleSpatialAudio()
                },
                size = ButtonDefaults.Small,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (uiState.spatialAudioEnabled) Color(0xFF0E7490) else Color(0xFF1E293B),
                    contentColor = Color.White,
                ),
            ) {
                Text(if (uiState.spatialAudioEnabled) "3D声场开" else "3D声场关", fontSize = 12.sp)
            }
            Button(
                onClick = {
                    audio.playSystem(SpatialSoundEffect.OpClick)
                    CyberPrismStore.resetCamera()
                },
                size = ButtonDefaults.Small,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF1E293B),
                    contentColor = Color(0xFFE2E8F0),
                ),
            ) {
                Text("正视角", fontSize = 12.sp)
            }
        }

        // Countermeasures
        val countermeasures = activeScenario?.countermeasures.orEmpty()
        Text(
            text = "零信任战术对策",
            color = Color(0xFFE2E8F0),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (cm in countermeasures) {
                val cd = snapshot?.cooldowns?.get(cm.id) ?: 0
                val ready = cd <= 0
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (ready) Color(0xFF132238) else Color(0xFF111827))
                        .border(
                            1.dp,
                            if (ready) Color(0xFF2563EB) else Color(0xFF334155),
                            RoundedCornerShape(12.dp),
                        )
                        .clickable {
                            if (ready) {
                                audio.playSystem(SpatialSoundEffect.StateSuccess)
                                CyberPrismStore.applyCountermeasure(cm.id)
                            } else {
                                audio.playSystem(SpatialSoundEffect.StateFailure)
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = cm.labelZh,
                            color = if (ready) Color.White else Color(0xFF64748B),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "${cm.labelEn} · 恢复 +${cm.healthRestore}%",
                            color = Color(0xFF94A3B8),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (ready) Color(0xFF1EE3CF).copy(alpha = 0.15f) else Color(0xFF334155))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = if (ready) "就绪" else "冷却 ${cd}步",
                            color = if (ready) Color(0xFF1EE3CF) else Color(0xFF94A3B8),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
        Text(
            text = "3D 模型致谢（Poly.pizza）：server rack · Jeremy Eyring｜Mainframe · sirkitree｜Modern Router · J-Toastie｜" +
                "Satellite dish · Poly by Google｜Drone · NateGazzard（CC-BY 3.0）；Padlock / Computer · Quaternius（CC0）",
            color = Color(0xFF64748B),
            fontSize = 10.sp,
            lineHeight = 14.sp,
        )
        Spacer(modifier = Modifier.height(4.dp))
    }
}
