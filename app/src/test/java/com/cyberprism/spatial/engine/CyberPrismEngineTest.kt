package com.cyberprism.spatial.engine

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CyberPrismEngineTest {
    private fun fixtureScenarios(shieldBudget: Int = DEFAULT_SHIELD_BUDGET): List<ScenarioSpec> = listOf(
        ScenarioSpec(
            id = "s1",
            titleZh = "零信任测试场景",
            titleEn = "Zero Trust Test",
            descriptionZh = "Unit test scenario",
            initialHealth = 100,
            nodes = listOf(
                TopologyNode("edge", "Edge", "perimeter", Vec3(0f, 0.5f, 0f), 2, servicePort = "TCP/443"),
                TopologyNode("web", "Web", "workload", Vec3(-0.3f, 0f, 0f), 3, servicePort = "HTTPS/8443"),
                TopologyNode("db", "DB", "crown_jewel", Vec3(0.3f, -0.4f, 0f), 5, servicePort = "PgSQL/5432"),
            ),
            edges = listOf(
                TopologyEdge("edge", "web"),
                TopologyEdge("web", "db"),
            ),
            incidentSteps = listOf(
                IncidentStep(
                    step = 1,
                    sourceId = "edge",
                    targetId = "web",
                    newState = NodeState.ALERT,
                    healthDelta = -15,
                    audioCue = "PING",
                    copilotZh = "告警",
                    copilotEn = "Alert",
                    mitreId = "T1190",
                    forensicLog = "GET /actuator",
                ),
                IncidentStep(
                    step = 2,
                    sourceId = "web",
                    targetId = "db",
                    newState = NodeState.COMPROMISED,
                    healthDelta = -25,
                    audioCue = "SIREN",
                    copilotZh = "高危",
                    copilotEn = "Crit",
                    mitreId = "T1486",
                    forensicLog = "COPY db TO STDOUT",
                ),
            ),
            countermeasures = listOf(
                Countermeasure(
                    id = "lock_db",
                    labelZh = "锁定数据库",
                    labelEn = "Lock DB",
                    targetNodeIds = listOf("db"),
                    effectState = NodeState.ISOLATED,
                    healthRestore = 20,
                    cooldownSteps = 2,
                    audioCue = "VAULT_SEAL",
                ),
                Countermeasure(
                    id = "patch_web",
                    labelZh = "修补 Web",
                    labelEn = "Patch Web",
                    targetNodeIds = listOf("web"),
                    effectState = NodeState.HEALTHY,
                    healthRestore = 10,
                    cooldownSteps = 1,
                    audioCue = "SHIELD_LOCK",
                ),
            ),
            shieldBudget = shieldBudget,
        )
    )

    private fun stateOf(snap: SimulationSnapshot, id: String) = snap.nodes.first { it.id == id }.state

    @Test
    fun shieldBudgetCapsSimultaneousManualIsolation() {
        val engine = CyberPrismEngine(fixtureScenarios(shieldBudget = 2))
        engine.isolateNode("edge")
        val two = engine.isolateNode("web")
        assertEquals(2, two.activeShields)
        assertEquals(2, two.shieldBudget)

        val rejected = engine.isolateNode("db")
        assertEquals(NodeState.HEALTHY, stateOf(rejected, "db"))
        assertEquals(2, rejected.activeShields)
        assertEquals("WARN", rejected.insights.last().severity)

        engine.selectNode("edge")
        engine.isolateOrRestoreSelected()
        val moved = engine.isolateNode("db")
        assertEquals(NodeState.ISOLATED, stateOf(moved, "db"))
        assertEquals(2, moved.activeShields)
    }

    @Test
    fun isolateRestoreToggleCannotHealOrFarmHealth() {
        val engine = CyberPrismEngine(fixtureScenarios())
        engine.stepForward()
        engine.stepForward()
        assertEquals(60, engine.snapshot().healthScore)

        val contained = engine.isolateNode("db")
        assertEquals(66, contained.healthScore)
        val mitigatedAfterFirst = contained.defenseReport?.threatsMitigated ?: 0

        val restored = engine.isolateOrRestoreSelected()
        assertEquals(NodeState.COMPROMISED, stateOf(restored, "db"))
        assertEquals(66, restored.healthScore)

        val again = engine.isolateNode("db")
        assertEquals(66, again.healthScore)
        assertEquals(mitigatedAfterFirst, again.defenseReport?.threatsMitigated ?: 0)
    }

    @Test
    fun isolatingAttackSourceBlocksNextHop() {
        val engine = CyberPrismEngine(fixtureScenarios())
        engine.stepForward()
        engine.isolateNode("web")
        val step2 = engine.stepForward()
        assertEquals(NodeState.HEALTHY, stateOf(step2, "db"))
        assertEquals(1, step2.proactiveInterceptions)
        assertEquals("web", step2.lastAudioCue?.targetNodeId)
    }

    @Test
    fun preventiveCountermeasureDoesNotRestoreHealth() {
        val engine = CyberPrismEngine(fixtureScenarios())
        engine.stepForward()
        val snap = engine.applyCountermeasure("lock_db")
        assertEquals(85, snap.healthScore)
        assertEquals(NodeState.ISOLATED, stateOf(snap, "db"))
        assertEquals(2, snap.cooldowns["lock_db"])
        assertEquals(0, snap.activeShields)
    }

    @Test
    fun healingCountermeasureKeepsShieldAndCleansStateBehindIt() {
        val engine = CyberPrismEngine(fixtureScenarios())
        engine.stepForward()
        engine.isolateNode("web")
        val healed = engine.applyCountermeasure("patch_web")
        assertEquals(NodeState.ISOLATED, stateOf(healed, "web"))

        val released = engine.isolateOrRestoreSelected()
        assertEquals(NodeState.HEALTHY, stateOf(released, "web"))
    }

    @Test
    fun autopilotRemediatesThenPreShieldsAndFinishesWithSGrade() {
        val engine = CyberPrismEngine(fixtureScenarios())
        var snap = engine.snapshot()
        var guard = 0
        while (snap.defenseReport == null && guard++ < 20) {
            snap = engine.autopilotStep()
        }
        val report = requireNotNull(snap.defenseReport)
        assertEquals("S", report.grade)
        assertEquals(0, report.compromisedCount)
        assertEquals(1, report.proactiveInterceptions)
        assertEquals(95, report.finalHealth)
        assertTrue(snap.activeShields <= snap.shieldBudget)
        assertEquals(snap, engine.autopilotStep())
    }

    @Test
    fun isolatedNodeBlocksCompromiseAndTracksProactiveForecast() {
        val engine = CyberPrismEngine(fixtureScenarios())
        assertEquals(1, engine.snapshot().nextStepForecast?.step)
        assertEquals("web", engine.snapshot().nextStepForecast?.targetId)

        val step1 = engine.stepForward()
        assertEquals(NodeState.ALERT, step1.nodes.first { it.id == "web" }.state)
        assertEquals(85, step1.healthScore)
        assertEquals(2, step1.nextStepForecast?.step)
        assertEquals("db", step1.nextStepForecast?.targetId)

        val seqBefore = step1.lastAudioCue?.seq ?: 0L
        val afterIsolate = engine.isolateNode("db")
        assertEquals(NodeState.ISOLATED, afterIsolate.nodes.first { it.id == "db" }.state)
        assertTrue((afterIsolate.lastAudioCue?.seq ?: 0L) > seqBefore)

        val step2 = engine.stepForward()
        assertEquals(NodeState.ISOLATED, step2.nodes.first { it.id == "db" }.state)
        assertNull(step2.nextStepForecast)
        assertEquals(1, step2.proactiveInterceptions)
        assertEquals("SHIELD_LOCK", step2.lastAudioCue?.cueType)
        assertTrue(step2.healthScore >= 85)
    }

    @Test
    fun countermeasureRestoresHealthAndEnforcesCooldown() {
        val engine = CyberPrismEngine(fixtureScenarios())
        engine.stepForward() // -15 -> 85
        engine.stepForward() // -25 -> 60
        assertEquals(60, engine.snapshot().healthScore)

        val defended = engine.applyCountermeasure("lock_db")
        assertEquals(80, defended.healthScore)
        assertEquals(2, defended.cooldowns["lock_db"])
        assertFalse(defended.edges.any { it.to == "db" && it.activeThreat })

        val resetSnap = engine.reset()
        assertEquals(100, resetSnap.healthScore)
        assertEquals(0, resetSnap.currentStep)
        assertEquals(0, resetSnap.proactiveInterceptions)
        assertTrue(resetSnap.cooldowns.isEmpty())
    }

    @Test
    fun defenseReportGradesScenarioOutcomeAccurately() {
        val engine = CyberPrismEngine(fixtureScenarios())
        engine.isolateNode("web")
        engine.isolateNode("db")
        engine.stepForward()
        val finalSnap = engine.stepForward()

        val report = finalSnap.defenseReport
        assertEquals("S", report?.grade)
        assertEquals(0, report?.compromisedCount)
        assertEquals(2, report?.proactiveInterceptions)
        assertTrue((report?.threatsMitigated ?: 0) >= 2)
    }

    @Test
    fun stepOutcomesRecordLandedAndBlockedSteps() {
        val engine = CyberPrismEngine(fixtureScenarios())
        val step1 = engine.stepForward()
        assertEquals(1, step1.stepOutcomes.size)
        assertTrue(step1.stepOutcomes[0].landed)
        assertNull(step1.stepOutcomes[0].blockedAtId)
        assertEquals("web", step1.stepOutcomes[0].targetId)

        engine.isolateNode("db")
        val step2 = engine.stepForward()
        assertEquals(2, step2.stepOutcomes.size)
        assertFalse(step2.stepOutcomes[1].landed)
        assertEquals("db", step2.stepOutcomes[1].blockedAtId)

        val reset = engine.reset()
        assertTrue(reset.stepOutcomes.isEmpty())
    }

    @Test
    fun starsForMapsGrades() {
        assertEquals(3, starsFor(DefenseReport("S", 95, 0, 1, 2, "s", "s")))
        assertEquals(2, starsFor(DefenseReport("A", 75, 1, 1, 1, "a", "a")))
        assertEquals(1, starsFor(DefenseReport("B", 50, 1, 0, 1, "b", "b")))
        assertEquals(1, starsFor(DefenseReport("C", 20, 2, 0, 0, "c", "c")))
    }

    @Test
    fun listScenariosSortedByLevel() {
        val base = fixtureScenarios().first()
        val sLevel2 = base.copy(id = "late", level = 2)
        val sLevel1 = base.copy(id = "early", level = 1)
        val engine = CyberPrismEngine(listOf(sLevel2, sLevel1))
        assertEquals(listOf("early", "late"), engine.listScenarios().map { it.id })
    }

    @Test
    fun insightsCarryPlainAndTip() {
        val base = fixtureScenarios().first()
        val enriched = base.copy(
            incidentSteps = base.incidentSteps.map { step ->
                step.copy(plainZh = "大白话第${step.step}步", tipZh = "小贴士第${step.step}步")
            }
        )
        val engine = CyberPrismEngine(listOf(enriched))
        val snap = engine.stepForward()
        val last = snap.insights.last()
        assertEquals("大白话第1步", last.plainZh)
        assertEquals("小贴士第1步", last.tipZh)
    }

    @Test
    fun realScenariosAssetIsCompleteForAllLevels() {
        val candidates = listOf(
            File("src/main/assets/scenarios.json"),
            File("app/src/main/assets/scenarios.json"),
        )
        val assetFile = candidates.firstOrNull { it.exists() }
        assertNotNull("scenarios.json asset should exist relative to test cwd", assetFile)
        val raw = assetFile!!.readText(Charsets.UTF_8)

        assertTrue(raw.contains("\"schema_version\": 3"))
        listOf(
            "home_network_defense",
            "ai_agent_sandbox",
            "enterprise_zero_trust",
            "microservice_cascade",
        ).forEach { id ->
            assertTrue("Missing scenario $id", raw.contains("\"$id\""))
        }
        val tipCount = Regex("\"tip_zh\"\\s*:\\s*\"[^\"]+\"").findAll(raw).count()
        val plainCount = Regex("\"plain_zh\"\\s*:\\s*\"[^\"]+\"").findAll(raw).count()
        val quizCount = Regex("\"quiz\"\\s*:\\s*\\{").findAll(raw).count()
        assertEquals(21, tipCount)
        assertEquals(37, plainCount)
        assertEquals(4, quizCount)
    }

    @Test
    fun scoreRewardsPrecisionOverShieldSpam() {
        val preciseEngine = CyberPrismEngine(fixtureScenarios())
        preciseEngine.isolateNode("web")
        preciseEngine.isolateNode("db")
        preciseEngine.stepForward()
        val preciseReport = requireNotNull(preciseEngine.stepForward().defenseReport)

        val spamEngine = CyberPrismEngine(fixtureScenarios())
        spamEngine.isolateNode("edge")
        spamEngine.isolateNode("web")
        spamEngine.isolateNode("db")
        spamEngine.stepForward()
        val spamReport = requireNotNull(spamEngine.stepForward().defenseReport)

        assertEquals(2, preciseReport.shieldsPlaced)
        assertEquals(3, spamReport.shieldsPlaced)
        assertEquals(1420, preciseReport.score)
        assertEquals(1380, spamReport.score)
        assertTrue(preciseReport.score > spamReport.score)
    }

    @Test
    fun comboResetsOnLandedStep() {
        val engine = CyberPrismEngine(fixtureScenarios())
        engine.isolateNode("web")
        val step1 = engine.stepForward()
        assertEquals(1, step1.combo)
        assertEquals(1, step1.maxCombo)

        // Release shield on web so step 2 lands from web -> db
        engine.isolateOrRestoreSelected()
        val step2 = engine.stepForward()
        assertEquals(0, step2.combo)
        assertEquals(1, step2.maxCombo)
        assertEquals(1, step2.defenseReport?.maxCombo)
    }

    @Test
    fun maxComboTracksLongestStreak() {
        val base = fixtureScenarios().first()
        val step3 = IncidentStep(3, "edge", "web", NodeState.ALERT, -10, "PING", "w", "w")
        val step4 = IncidentStep(4, "web", "db", NodeState.COMPROMISED, -15, "SIREN", "c", "c")
        val fourStep = base.copy(incidentSteps = base.incidentSteps + listOf(step3, step4))
        val engine = CyberPrismEngine(listOf(fourStep))

        // Block step 1 & step 2 (streak = 2)
        engine.isolateNode("web")
        engine.stepForward()
        val s2 = engine.stepForward()
        assertEquals(2, s2.combo)
        assertEquals(2, s2.maxCombo)

        // Let step 3 land (combo resets to 0, maxCombo stays 2)
        engine.isolateOrRestoreSelected()
        val s3 = engine.stepForward()
        assertEquals(0, s3.combo)
        assertEquals(2, s3.maxCombo)

        // Block step 4 (combo = 1, maxCombo still 2)
        engine.isolateNode("db")
        val s4 = engine.stepForward()
        assertEquals(1, s4.combo)
        assertEquals(2, s4.maxCombo)
        assertEquals(2, s4.defenseReport?.maxCombo)
    }

    private fun fallbackFixture(): ScenarioSpec {
        val base = fixtureScenarios().first()
        val extraNodes = base.nodes + TopologyNode("decoy", "Decoy", "decoy", Vec3(0f, 0.2f, 0.2f), 2)
        val fb = FallbackStep(
            sourceId = "edge",
            targetId = "decoy",
            newState = NodeState.ALERT,
            healthDelta = -10,
            audioCue = "BREACH_PULSE",
            copilotZh = "主路被挡，转攻 Decoy！",
            copilotEn = "Rerouted to Decoy!",
            plainZh = "换路钻进 Decoy",
            tipZh = "备用路径也需要设防",
        )
        val step1WithFb = base.incidentSteps[0].copy(fallback = fb)
        return base.copy(
            nodes = extraNodes,
            incidentSteps = listOf(step1WithFb, base.incidentSteps[1]),
        )
    }

    @Test
    fun fallbackLandsWhenPrimaryBlocked() {
        val engine = CyberPrismEngine(listOf(fallbackFixture()))
        engine.isolateNode("web")
        val snap = engine.stepForward()

        assertEquals(NodeState.ALERT, stateOf(snap, "decoy"))
        assertEquals(90, snap.healthScore)
        assertEquals(1, snap.proactiveInterceptions)
        assertEquals(0, snap.combo)
        assertEquals(1, snap.maxCombo)
        assertEquals(1, snap.stepOutcomes.size)
        val outcome = snap.stepOutcomes[0]
        assertTrue(outcome.landed)
        assertTrue(outcome.rerouted)
        assertEquals("decoy", outcome.finalTargetId)
        assertEquals("web", outcome.blockedAtId)
    }

    @Test
    fun fallbackBlockedCountsTwoInterceptions() {
        val engine = CyberPrismEngine(listOf(fallbackFixture()))
        engine.isolateNode("web")
        engine.isolateNode("decoy")
        val snap = engine.stepForward()

        assertEquals(NodeState.ISOLATED, stateOf(snap, "decoy"))
        assertEquals(100, snap.healthScore)
        assertEquals(2, snap.proactiveInterceptions)
        assertEquals(2, snap.combo)
        assertEquals(2, snap.maxCombo)
        val outcome = snap.stepOutcomes[0]
        assertFalse(outcome.landed)
        assertTrue(outcome.rerouted)
        assertEquals("decoy", outcome.finalTargetId)
    }

    @Test
    fun noFallbackKeepsOldBehaviour() {
        val engine = CyberPrismEngine(fixtureScenarios())
        engine.isolateNode("web")
        val snap = engine.stepForward()

        assertEquals(100, snap.healthScore)
        assertEquals(1, snap.proactiveInterceptions)
        assertEquals(1, snap.combo)
        val outcome = snap.stepOutcomes[0]
        assertFalse(outcome.landed)
        assertFalse(outcome.rerouted)
        assertEquals("web", outcome.finalTargetId)
    }
}
