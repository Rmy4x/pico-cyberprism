package com.cyberprism.spatial.engine

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CyberPrismEngineTest {
    private fun fixtureScenarios(): List<ScenarioSpec> = listOf(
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
                )
            ),
        )
    )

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
    fun realScenariosAssetContainsAllThreeScenariosAndMitreTelemetry() {
        val candidates = listOf(
            File("src/main/assets/scenarios.json"),
            File("app/src/main/assets/scenarios.json"),
        )
        val assetFile = candidates.firstOrNull { it.exists() }
        assertNotNull("scenarios.json asset should exist relative to test cwd", assetFile)
        val raw = assetFile!!.readText(Charsets.UTF_8)

        assertTrue(raw.contains("\"schema_version\": 2"))
        listOf("enterprise_zero_trust", "ai_agent_sandbox", "microservice_cascade").forEach { id ->
            assertTrue("Missing scenario $id", raw.contains("\"$id\""))
        }
        val servicePortCount = Regex("\"service_port\"\\s*:\\s*\"[^\"]+\"").findAll(raw).count()
        val mitreCount = Regex("\"mitre_id\"\\s*:\\s*\"[^\"]+\"").findAll(raw).count()
        val forensicCount = Regex("\"forensic_log\"\\s*:\\s*\"[^\"]+\"").findAll(raw).count()
        assertEquals(32, servicePortCount)
        assertEquals(13, mitreCount)
        assertEquals(13, forensicCount)
    }
}
