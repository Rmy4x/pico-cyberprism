package com.cyberprism.spatial.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
                TopologyNode("edge", "Edge", "perimeter", Vec3(0f, 0.5f, 0f), 2),
                TopologyNode("web", "Web", "workload", Vec3(-0.3f, 0f, 0f), 3),
                TopologyNode("db", "DB", "crown_jewel", Vec3(0.3f, -0.4f, 0f), 5),
            ),
            edges = listOf(
                TopologyEdge("edge", "web"),
                TopologyEdge("web", "db"),
            ),
            incidentSteps = listOf(
                IncidentStep(1, "edge", "web", NodeState.ALERT, -15, "PING", "告警", "Alert"),
                IncidentStep(2, "web", "db", NodeState.COMPROMISED, -25, "SIREN", "高危", "Crit"),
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
    fun isolatedNodeBlocksCompromiseAndCooldownTicksDown() {
        val engine = CyberPrismEngine(fixtureScenarios())
        engine.selectNode("db")
        val afterIsolate = engine.isolateOrRestoreSelected()
        assertEquals(NodeState.ISOLATED, afterIsolate.nodes.first { it.id == "db" }.state)

        val step1 = engine.stepForward()
        assertEquals(NodeState.ALERT, step1.nodes.first { it.id == "web" }.state)
        assertEquals(85, step1.healthScore)

        val step2 = engine.stepForward()
        // db remained isolated so healthScore was not degraded by step 2
        assertEquals(NodeState.ISOLATED, step2.nodes.first { it.id == "db" }.state)
        assertEquals(85, step2.healthScore)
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
        assertTrue(resetSnap.cooldowns.isEmpty())
    }

    @Test
    fun defenseReportGradesScenarioOutcomeAccurately() {
        val engine = CyberPrismEngine(fixtureScenarios())
        engine.selectNode("web")
        engine.isolateOrRestoreSelected()
        engine.selectNode("db")
        engine.isolateOrRestoreSelected()
        engine.stepForward()
        val finalSnap = engine.stepForward()

        val report = finalSnap.defenseReport
        assertEquals("S", report?.grade)
        assertEquals(0, report?.compromisedCount)
        assertTrue((report?.threatsMitigated ?: 0) >= 2)
    }
}
