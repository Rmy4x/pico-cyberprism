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
import com.cyberprism.spatial.engine.starsFor
import com.cyberprism.spatial.state.CyberPrismStore
import com.cyberprism.spatial.state.LevelProgress
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.platform.LocalAudioEffectPlayer
import com.pico.spatial.ui.platform.SpatialSoundEffect
import java.util.Locale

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
            .padding(16.dp)
            .verticalScroll(scroll),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "CyberPrism 控制台 V4.1",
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
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val combo = snapshot?.combo ?: 0
                if (combo >= 2) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFF59E0B).copy(alpha = 0.22f))
                            .border(1.dp, Color(0xFFFBBF24), RoundedCornerShape(10.dp))
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = "连击 ×$combo",
                            color = Color(0xFFFDE68A),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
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
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }

        // Tutorial Guide Card (steps 1..5)
        if (uiState.tutorialStep in 1..5) {
            val guideText = when (uiState.tutorialStep) {
                1 -> "欢迎来到灵境哨兵 👋 中间是你家的网络，每个发光的设备都是一个节点，黑客会一跳一跳地入侵。"
                2 -> "点「单步推演」，看看黑客的第一步。"
                3 -> "变红 / 变橙的设备被入侵了；琥珀色箭头是黑客的下一步。点下方卡片里的「🛡 预判隔离」，抢先给它上盾！"
                4 -> "再推进一步，看盾牌挡住攻击 ✨"
                else -> "干得漂亮！盾最多同时 3 个，用完可以「解隔」腾挪，也可以点右边助手推荐的对策。把这一关守到底吧！"
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF1E293B))
                    .border(2.dp, Color(0xFFFBBF24), RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "📖 新手引导 · 第 ${uiState.tutorialStep} / 5 步",
                    color = Color(0xFFFBBF24),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = guideText,
                    color = Color(0xFFF8FAFC),
                    fontSize = 12.sp,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (uiState.tutorialStep == 1) {
                        Button(
                            onClick = {
                                audio.playSystem(SpatialSoundEffect.OpClick)
                                CyberPrismStore.advanceTutorial()
                            },
                            size = ButtonDefaults.Small,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFD97706),
                                contentColor = Color.White,
                            ),
                        ) {
                            Text("下一步", fontSize = 12.sp)
                        }
                    }
                    if (uiState.tutorialStep == 5) {
                        Button(
                            onClick = {
                                audio.playSystem(SpatialSoundEffect.StateSuccess)
                                CyberPrismStore.skipTutorial()
                            },
                            size = ButtonDefaults.Small,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF0D9488),
                                contentColor = Color.White,
                            ),
                        ) {
                            Text("开始挑战", fontSize = 12.sp)
                        }
                    } else {
                        Button(
                            onClick = {
                                audio.playSystem(SpatialSoundEffect.OpClick)
                                CyberPrismStore.skipTutorial()
                            },
                            size = ButtonDefaults.Small,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF334155),
                                contentColor = Color(0xFFE2E8F0),
                            ),
                        ) {
                            Text("跳过教程", fontSize = 12.sp)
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
                    val forecastTitle = if (uiState.expertMode) {
                        if (alreadyShielded) "下一跳已设防 · Step ${forecast.step}" else "下一跳攻击预警 · Step ${forecast.step}"
                    } else {
                        if (alreadyShielded) "已设防 · 第 ${forecast.step} 步" else "黑客下一步 · 第 ${forecast.step} 步"
                    }
                    Text(
                        text = forecastTitle,
                        color = if (alreadyShielded) Color(0xFF1EE3CF) else Color(0xFFFFB020),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    if (uiState.expertMode && forecast.mitreId.isNotBlank()) {
                        Text(
                            text = forecast.mitreId,
                            color = Color(0xFFFDE68A),
                            fontSize = 11.sp,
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
                    val highlightIsolate = uiState.tutorialStep == 3
                    Box(
                        modifier = if (highlightIsolate) {
                            Modifier
                                .border(2.dp, Color(0xFFFBBF24), RoundedCornerShape(20.dp))
                                .padding(2.dp)
                        } else {
                            Modifier
                        },
                    ) {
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
                    val fbQuick = forecast.fallback
                    if (fbQuick != null) {
                        val fbSrc = snapshot.nodes.firstOrNull { it.id == fbQuick.sourceId }
                        val fbTgt = snapshot.nodes.firstOrNull { it.id == fbQuick.targetId }
                        val fbShielded = fbTgt?.state == NodeState.ISOLATED || fbSrc?.state == NodeState.ISOLATED
                        if (!fbShielded && !shieldsFull) {
                            Button(
                                onClick = {
                                    audio.playSystem(SpatialSoundEffect.StateSuccess)
                                    CyberPrismStore.isolateNode(fbQuick.targetId)
                                },
                                size = ButtonDefaults.Small,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF0F766E),
                                    contentColor = Color.White,
                                ),
                            ) {
                                Text(
                                    "🛡 补防备用目标 ${fbTgt?.label ?: fbQuick.targetId} (${snapshot.activeShields}/${snapshot.shieldBudget})",
                                    fontSize = 11.sp,
                                )
                            }
                        }
                    }
                }
                forecast.fallback?.let { fb ->
                    val fbTgtLabel = snapshot.nodes.firstOrNull { it.id == fb.targetId }?.label ?: fb.targetId
                    Text(
                        text = "⚠ 被挡住时，黑客可能改攻：$fbTgtLabel",
                        color = Color(0xFF94A3B8),
                        fontSize = 11.sp,
                    )
                }
            }
        }

        // Defense After-Action Report Card + Timeline + Quiz + Next Level
        val report = snapshot?.defenseReport
        if (report != null) {
            val gradeColor = when (report.grade) {
                "S" -> Color(0xFF1EE3CF)
                "A" -> Color(0xFF38BDF8)
                "B" -> Color(0xFFFFB020)
                else -> Color(0xFFFF3B5C)
            }
            val stars = starsFor(report)
            val starText = "★".repeat(stars) + "☆".repeat(3 - stars)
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
                        text = "演练结案战报 · 评级 ${report.grade} · $starText",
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "得分 ${String.format(Locale.US, "%,d", report.score)} · 最高连击 ${report.maxCombo} · 用盾 ${report.shieldsPlaced}",
                        color = Color(0xFFFEF08A),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    if (uiState.lastRunNewRecord) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFF78350F))
                                .border(1.dp, Color(0xFFFBBF24), RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = "🏆 新纪录！",
                                color = Color(0xFFFEF3C7),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    } else if (uiState.lastRunFromDemo) {
                        Text(
                            text = "路演参考分",
                            color = Color(0xFFA78BFA),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Text(
                    text = report.summaryZh,
                    color = Color(0xFFF1F5F9),
                    fontSize = 12.sp,
                )
            }

            // Local Top-5 Leaderboard Card for current level
            val board = activeScenario?.let { uiState.progress[it.id]?.leaderboard }.orEmpty()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF0E1729))
                    .border(1.dp, Color(0xFF283B5E), RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = "本关排行榜（前 5 名）",
                    color = Color(0xFFFBBF24),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
                if (board.isEmpty()) {
                    Text(
                        text = "手动通关后记录本关前 5 名（一键路演不入榜）",
                        color = Color(0xFF94A3B8),
                        fontSize = 11.sp,
                    )
                } else {
                    board.forEachIndexed { idx, entry ->
                        val isCurrent = !uiState.lastRunFromDemo && idx == uiState.lastRunRankIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isCurrent) Color(0xFF1F2A44) else Color(0xFF131E33))
                                .border(
                                    1.dp,
                                    if (isCurrent) Color(0xFFFBBF24) else Color(0xFF1E293B),
                                    RoundedCornerShape(8.dp),
                                )
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "#${idx + 1} · ${String.format(Locale.US, "%,d", entry.score)} 分 · 评级 ${entry.grade}",
                                color = if (isCurrent) Color(0xFFFEF08A) else Color(0xFFE2E8F0),
                                fontSize = 12.sp,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                            )
                            Text(
                                text = if (isCurrent) "${entry.date} · 本局" else entry.date,
                                color = if (isCurrent) Color(0xFFFBBF24) else Color(0xFF94A3B8),
                                fontSize = 11.sp,
                            )
                        }
                    }
                }
            }

            if (snapshot.stepOutcomes.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF101A2C))
                        .border(1.dp, Color(0xFF283B5E), RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "复盘时间线 (${snapshot.stepOutcomes.size}步)",
                        color = Color(0xFF7DD3FC),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    for (outcome in snapshot.stepOutcomes) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            val badge = when {
                                outcome.rerouted && outcome.landed -> "❌ 失守(换路)"
                                outcome.rerouted && !outcome.landed -> "✅ 双重拦住"
                                outcome.landed -> "❌ 失守"
                                else -> "✅ 拦住了"
                            }
                            val badgeColor = if (outcome.landed) Color(0xFFFCA5A5) else Color(0xFF5EEAD4)
                            Text(
                                text = "$badge · 第${outcome.step}步  ${outcome.plainZh}",
                                color = badgeColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (outcome.tipZh.isNotBlank()) {
                                Text(
                                    text = "💡 ${outcome.tipZh}",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 11.sp,
                                )
                            }
                        }
                    }
                }
            }

            val quiz = activeScenario?.quiz
            if (quiz != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF132038))
                        .border(1.dp, Color(0xFF3B82F6).copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "安全小测验",
                        color = Color(0xFF93C5FD),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = quiz.questionZh,
                        color = Color(0xFFF8FAFC),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    quiz.optionsZh.forEachIndexed { idx, option ->
                        val answered = uiState.quizAnswer
                        val isCorrect = idx == quiz.answerIndex
                        val isWrongPick = answered != null && answered == idx && !isCorrect
                        val optBg = when {
                            answered != null && isCorrect -> Color(0xFF0F2928)
                            isWrongPick -> Color(0xFF33141E)
                            else -> Color(0xFF1E293B)
                        }
                        val optBorder = when {
                            answered != null && isCorrect -> Color(0xFF1EE3CF)
                            isWrongPick -> Color(0xFFFF3B5C)
                            else -> Color(0xFF334155)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(optBg)
                                .border(1.5.dp, optBorder, RoundedCornerShape(10.dp))
                                .clickable {
                                    audio.playSystem(
                                        if (idx == quiz.answerIndex) SpatialSoundEffect.StateSuccess
                                        else SpatialSoundEffect.StateFailure
                                    )
                                    CyberPrismStore.answerQuiz(idx)
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = option,
                                color = Color.White,
                                fontSize = 12.sp,
                            )
                        }
                    }
                    if (uiState.quizAnswer != null && quiz.explainZh.isNotBlank()) {
                        Text(
                            text = "解析：${quiz.explainZh}",
                            color = Color(0xFF99F6E4),
                            fontSize = 11.sp,
                        )
                    }
                }
            }

            val currentIdx = uiState.scenarios.indexOfFirst { it.id == activeScenario?.id }
            val nextScenario = if (currentIdx >= 0 && currentIdx + 1 < uiState.scenarios.size) {
                uiState.scenarios[currentIdx + 1]
            } else {
                null
            }
            Button(
                onClick = {
                    audio.playSystem(SpatialSoundEffect.StateSelected)
                    if (nextScenario != null) {
                        CyberPrismStore.selectScenario(nextScenario.id)
                    } else {
                        CyberPrismStore.resetSimulation()
                    }
                },
                size = ButtonDefaults.Small,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF0284C7),
                    contentColor = Color.White,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = if (nextScenario != null) "下一关 ▶ ${nextScenario.titleZh}" else "再挑战一次",
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Playback & Challenge Controls (kept above level list so roadshow / step / expert toggle stay above fold)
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
            val highlightStep = uiState.tutorialStep == 2 || uiState.tutorialStep == 4
            Box(
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (highlightStep) {
                            Modifier
                                .border(2.dp, Color(0xFFFBBF24), RoundedCornerShape(20.dp))
                                .padding(2.dp)
                        } else {
                            Modifier
                        }
                    ),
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
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("单步推演", fontSize = 12.sp)
                }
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
            Button(
                onClick = {
                    audio.playSystem(SpatialSoundEffect.OpClick)
                    CyberPrismStore.toggleExpertMode()
                },
                size = ButtonDefaults.Small,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (uiState.expertMode) Color(0xFF6D28D9) else Color(0xFF1E293B),
                    contentColor = Color.White,
                ),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    if (uiState.expertMode) "🎓 专家模式：开" else "🎓 专家模式：关",
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Level Selector
        val recommendedId = uiState.scenarios.firstOrNull {
            (uiState.progress[it.id]?.bestStars ?: 0) == 0
        }?.id
        Text(
            text = "关卡 (${uiState.scenarios.size})",
            color = Color(0xFFE2E8F0),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (sc in uiState.scenarios) {
                val isSelected = sc.id == activeScenario?.id
                val isRecommended = sc.id == recommendedId
                val prog = uiState.progress[sc.id] ?: LevelProgress()
                val cardBg = if (isSelected) Color(0xFF162A45) else Color(0xFF111B2E)
                val borderCol = when {
                    isSelected -> Color(0xFF38BDF8)
                    isRecommended -> Color(0xFFFBBF24)
                    else -> Color(0xFF24334D)
                }
                val bestText = if (prog.bestStars > 0) {
                    val starsPart = "★".repeat(prog.bestStars) + "☆".repeat(3 - prog.bestStars) + " 最佳"
                    if (prog.bestScore > 0) {
                        "$starsPart · 最高 ${String.format(Locale.US, "%,d", prog.bestScore)} 分"
                    } else {
                        starsPart
                    }
                } else if (prog.bestScore > 0) {
                    "最高 ${String.format(Locale.US, "%,d", prog.bestScore)} 分"
                } else {
                    "未通关"
                }
                val quizBadge = if (prog.quizPassed) " · ✓ 测验" else ""
                val diffPart = if (sc.difficultyZh.isNotBlank()) " · ${sc.difficultyZh}" else ""
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(cardBg)
                        .border(if (isSelected || isRecommended) 1.5.dp else 1.dp, borderCol, RoundedCornerShape(12.dp))
                        .clickable {
                            audio.playSystem(SpatialSoundEffect.StateSelected)
                            CyberPrismStore.selectScenario(sc.id)
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "第 ${sc.level} 关 · ${sc.titleZh}",
                            color = if (isSelected) Color(0xFF7DD3FC) else Color(0xFFF1F5F9),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (isRecommended) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFF78350F))
                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                            ) {
                                Text(
                                    text = "推荐",
                                    color = Color(0xFFFDE68A),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                    Text(
                        text = "$bestText$quizBadge$diffPart · ${sc.nodes.size}节点",
                        color = Color(0xFFCBD5E1),
                        fontSize = 11.sp,
                    )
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
            modifier = Modifier.fillMaxWidth(),
        ) {
            val actionLabel = if (selectedNode?.state == NodeState.ISOLATED) {
                "解隔 ${selectedNode.label}"
            } else {
                "隔离选中节点 (${snapshot?.activeShields ?: 0}/${snapshot?.shieldBudget ?: 0})"
            }
            Text(actionLabel, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                            text = if (!uiState.expertMode && cm.plainZh.isNotBlank()) {
                                cm.plainZh
                            } else {
                                "${cm.labelEn} · 恢复 +${cm.healthRestore}%"
                            },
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
