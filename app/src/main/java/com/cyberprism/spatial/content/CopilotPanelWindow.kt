package com.cyberprism.spatial.content

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.text.font.FontFamily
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
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CopilotPanelWindow() {
    val context = LocalContext.current
    val audio = LocalAudioEffectPlayer.current
    val uiState by CyberPrismStore.uiState.collectAsState()

    LaunchedEffect(Unit) {
        CyberPrismStore.ensureInitialized(context)
    }

    val snapshot = uiState.snapshot
    val nodes = snapshot?.nodes.orEmpty()
    val selectedNode = nodes.firstOrNull { it.id == snapshot?.selectedNodeId }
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
                    text = "哨兵助手 · 攻防解说",
                    color = Color(0xFFA855F7),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "基于 ATT&CK 剧本的规则研判引擎 · HRTF 空间声场",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp,
                )
            }
            val compromisedCount = nodes.count { it.state == NodeState.COMPROMISED }
            val alertCount = nodes.count { it.state == NodeState.ALERT }
            val isolatedCount = nodes.count { it.state == NodeState.ISOLATED }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF17253B))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    text = "危${compromisedCount} · 警${alertCount} · 隔${isolatedCount}",
                    color = Color(0xFFE2E8F0),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        // Sentinel Assistant Recommended Countermeasure Card
        val rec = snapshot?.recommendedCountermeasure
        if (rec != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF17223B))
                    .border(1.dp, Color(0xFFA855F7).copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "助手建议 · ${rec.labelZh}",
                    color = Color(0xFFD8B4FE),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "目标节点: ${rec.targetNodeIds.joinToString(", ")} · 恢复健康度 +${rec.healthRestore}%",
                    color = Color(0xFF94A3B8),
                    fontSize = 11.sp,
                )
                Button(
                    onClick = {
                        audio.playSystem(SpatialSoundEffect.StateSuccess)
                        CyberPrismStore.applyCountermeasure(rec.id)
                    },
                    size = ButtonDefaults.Small,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF7E22CE),
                        contentColor = Color.White,
                    ),
                ) {
                    Text("⚡ 一键执行推荐防御", fontSize = 12.sp)
                }
            }
        }

        // Native ObjectAudioComponent Spatial Telemetry Card
        val audioCue = snapshot?.lastAudioCue
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF111C30))
                .border(1.dp, Color(0xFF283B5E), RoundedCornerShape(14.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "3D 空间声源遥测",
                    color = Color(0xFF38BDF8),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (uiState.spatialAudioEnabled) Color(0xFF0E7490).copy(alpha = 0.3f)
                            else Color(0xFF334155)
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = if (uiState.spatialAudioEnabled) "ObjectAudio HRTF 激活" else "声场已静音",
                        color = if (uiState.spatialAudioEnabled) Color(0xFF67E8F9) else Color(0xFF94A3B8),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            if (audioCue != null) {
                val coord = String.format(
                    Locale.US,
                    "(%.2f, %.2f, %.2f)",
                    audioCue.emitterPos.x,
                    audioCue.emitterPos.y,
                    audioCue.emitterPos.z,
                )
                val targetPart = if (audioCue.targetNodeId.isNotBlank()) " · 节点 ${audioCue.targetNodeId}" else ""
                Text(
                    text = "信标: ${audioCue.cueType}$targetPart · 坐标 $coord · 强度 ${(audioCue.intensity * 100).toInt()}%",
                    color = Color(0xFFE2E8F0),
                    fontSize = 12.sp,
                )
            } else {
                Text(
                    text = "等待攻击脉冲触发 PICO 3D 空间声源信标...",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp,
                )
            }
        }

        // Selected Node Detail Card
        if (selectedNode != null) {
            val stateColor = nodeStateColor(selectedNode.state)
            val portPart = if (selectedNode.servicePort.isNotBlank()) " · 端口 ${selectedNode.servicePort}" else ""
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF132038))
                    .border(1.dp, stateColor.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedNode.label,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = if (uiState.expertMode) {
                                "ID: ${selectedNode.id} · ${selectedNode.role}$portPart · 关键度 ${selectedNode.criticality}/5"
                            } else {
                                selectedNode.descZh.ifBlank { nodeStateLabel(selectedNode.state) }
                            },
                            color = Color(0xFF94A3B8),
                            fontSize = 11.sp,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(stateColor.copy(alpha = 0.18f))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = nodeStateLabel(selectedNode.state),
                            color = stateColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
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
                        text = if (selectedNode.state == NodeState.ISOLATED) {
                            "解除节点隔离盾"
                        } else {
                            "为 ${selectedNode.label} 开启隔离盾"
                        },
                        fontSize = 12.sp,
                    )
                }
            }
        }

        // Topology node quick switcher
        Text(
            text = "拓扑节点速览（点选切换焦点）",
            color = Color(0xFFE2E8F0),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (node in nodes) {
                val active = node.id == selectedNode?.id
                val col = nodeStateColor(node.state)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) col.copy(alpha = 0.25f) else Color(0xFF111B2E))
                        .border(
                            width = if (active) 1.5.dp else 1.dp,
                            color = if (active) col else Color(0xFF283752),
                            shape = RoundedCornerShape(10.dp),
                        )
                        .clickable {
                            audio.playSystem(SpatialSoundEffect.StateSelected)
                            CyberPrismStore.selectNode(node.id)
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = node.label,
                        color = if (active) Color.White else col,
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Incident Intelligence Feed with MITRE ATT&CK & Forensic Logs
        Text(
            text = "实时态势研判流",
            color = Color(0xFFE2E8F0),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val insights = snapshot?.insights.orEmpty().asReversed()
            for (insight in insights) {
                val sevColor = when (insight.severity) {
                    "HIGH" -> Color(0xFFFF3B5C)
                    "WARN" -> Color(0xFFFFB020)
                    "DEFENSE" -> Color(0xFF1EE3CF)
                    else -> Color(0xFF38BDF8)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF10192A))
                        .border(1.dp, sevColor.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(sevColor.copy(alpha = 0.18f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = if (uiState.expertMode) {
                                    "${insight.severity} · S${insight.step}"
                                } else if (insight.step == 0) {
                                    "开场"
                                } else {
                                    "第 ${insight.step} 步"
                                },
                                color = sevColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        if (uiState.expertMode && insight.mitreId.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFF1E293B))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = insight.mitreId,
                                    color = Color(0xFFFDE68A),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                    if (uiState.expertMode) {
                        Text(
                            text = insight.messageZh,
                            color = Color(0xFFF1F5F9),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        if (insight.forensicLog.isNotBlank()) {
                            Text(
                                text = insight.forensicLog,
                                color = Color(0xFF67E8F9),
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                        Text(
                            text = insight.messageEn,
                            color = Color(0xFF94A3B8),
                            fontSize = 11.sp,
                        )
                    } else {
                        Text(
                            text = insight.plainZh.ifBlank { insight.messageZh },
                            color = Color(0xFFF1F5F9),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        if (insight.tipZh.isNotBlank()) {
                            Text(
                                text = "💡 ${insight.tipZh}",
                                color = Color(0xFF93C5FD),
                                fontSize = 11.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

fun nodeStateColor(state: NodeState): Color = when (state) {
    NodeState.HEALTHY -> Color(0xFF1EE3CF)
    NodeState.ALERT -> Color(0xFFFFB020)
    NodeState.COMPROMISED -> Color(0xFFFF3B5C)
    NodeState.ISOLATED -> Color(0xFF3B82F6)
}

fun nodeStateLabel(state: NodeState): String = when (state) {
    NodeState.HEALTHY -> "安全运行"
    NodeState.ALERT -> "异常告警"
    NodeState.COMPROMISED -> "已被渗透"
    NodeState.ISOLATED -> "零信任隔离"
}
