package com.cyberprism.spatial.state

import android.content.Context
import com.cyberprism.spatial.engine.CyberPrismEngine
import com.cyberprism.spatial.engine.ScenarioLoader
import com.cyberprism.spatial.engine.ScenarioSpec
import com.cyberprism.spatial.engine.SimulationSnapshot
import com.cyberprism.spatial.engine.starsFor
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
    val spatialAudioEnabled: Boolean = true,
    val challengeMode: Boolean = false,
    val waveCountdownSec: Int = 6,
    val demoMode: Boolean = false,
    val expertMode: Boolean = false,
    val tutorialStep: Int = 0,
    val quizAnswer: Int? = null,
    val progress: Map<String, LevelProgress> = emptyMap(),
    val lastRunNewRecord: Boolean = false,
    val lastRunFromDemo: Boolean = false,
    val lastRunRankIndex: Int = -1,
)

/**
 * Shared reactive state store coordinating the 3D Volumetric Topology View
 * with the Left Control Deck and Right Sentinel Assistant Planar Windows.
 */
object CyberPrismStore {
    private const val CHALLENGE_WAVE_SECONDS = 6
    private var engine: CyberPrismEngine? = null
    private var progressRepo: ProgressRepository? = null
    private var usedDemoInCurrentRun: Boolean = false
    private val _uiState = MutableStateFlow(CyberPrismUiState())
    val uiState: StateFlow<CyberPrismUiState> = _uiState.asStateFlow()

    @Synchronized
    fun ensureInitialized(context: Context) {
        if (engine != null) return
        val repo = ProgressRepository(context.applicationContext)
        progressRepo = repo
        val loaded = ScenarioLoader.loadFromAssets(context)
        val instance = CyberPrismEngine(loaded)
        engine = instance
        val sortedScenarios = instance.listScenarios()
        val initialProgress = repo.loadProgress(sortedScenarios.map { it.id })
        _uiState.value = CyberPrismUiState(
            initialized = true,
            scenarios = sortedScenarios,
            activeScenario = instance.getActiveScenario(),
            snapshot = instance.snapshot(),
            progress = initialProgress,
        )
        if (!repo.isTutorialDone()) {
            startTutorial()
        }
    }

    private fun maybeAdvanceTutorial(currentTutorialStep: Int, snap: SimulationSnapshot): Int {
        var next = currentTutorialStep
        if (next == 2 && snap.currentStep >= 1) next = 3
        if (next == 3 && snap.activeShields >= 1) next = 4
        if (next == 4 && snap.proactiveInterceptions >= 1) next = 5
        return next
    }

    private fun recordBestStarsIfNeeded(
        snap: SimulationSnapshot,
        currentProgress: Map<String, LevelProgress>,
    ): Map<String, LevelProgress> {
        val report = snap.defenseReport ?: return currentProgress
        val stars = starsFor(report)
        val existing = currentProgress[snap.scenarioId] ?: LevelProgress()
        if (stars <= existing.bestStars) return currentProgress
        progressRepo?.saveBestStarsIfHigher(snap.scenarioId, stars)
        return currentProgress + (snap.scenarioId to existing.copy(bestStars = stars))
    }

    private fun recordClosingIfJustFinished(
        prevSnap: SimulationSnapshot?,
        nextSnap: SimulationSnapshot,
        curState: CyberPrismUiState,
        isDemo: Boolean,
    ): CyberPrismUiState {
        val updatedProgress = recordBestStarsIfNeeded(nextSnap, curState.progress)
        val report = nextSnap.defenseReport
        val justFinished = prevSnap?.defenseReport == null && report != null
        if (!justFinished) {
            return curState.copy(progress = updatedProgress)
        }
        if (isDemo || usedDemoInCurrentRun) {
            return curState.copy(
                progress = updatedProgress,
                lastRunNewRecord = false,
                lastRunFromDemo = true,
                lastRunRankIndex = -1,
            )
        }
        val repoResult = progressRepo?.recordScore(nextSnap.scenarioId, report.score, report.grade)
            ?: return curState.copy(progress = updatedProgress, lastRunFromDemo = false)
        val (top5, isNewRecord, rankIndex) = repoResult
        val existing = updatedProgress[nextSnap.scenarioId] ?: LevelProgress()
        val nextLevelProgress = existing.copy(
            bestScore = maxOf(existing.bestScore, top5.maxOfOrNull { it.score } ?: 0),
            leaderboard = top5,
        )
        return curState.copy(
            progress = updatedProgress + (nextSnap.scenarioId to nextLevelProgress),
            lastRunNewRecord = isNewRecord,
            lastRunFromDemo = false,
            lastRunRankIndex = rankIndex,
        )
    }

    @Synchronized
    fun toggleExpertMode() {
        _uiState.value = _uiState.value.copy(expertMode = !_uiState.value.expertMode)
    }

    @Synchronized
    fun startTutorial() {
        val instance = engine ?: return
        val homeId = instance.listScenarios().firstOrNull { it.id == "home_network_defense" }?.id
            ?: instance.listScenarios().firstOrNull()?.id
            ?: return
        usedDemoInCurrentRun = false
        val snap = instance.loadScenario(homeId)
        _uiState.value = _uiState.value.copy(
            activeScenario = instance.getActiveScenario(),
            snapshot = snap,
            tutorialStep = 1,
            quizAnswer = null,
            autoPlay = false,
            challengeMode = false,
            demoMode = false,
            waveCountdownSec = CHALLENGE_WAVE_SECONDS,
            lastRunNewRecord = false,
            lastRunFromDemo = false,
            lastRunRankIndex = -1,
        )
    }

    @Synchronized
    fun advanceTutorial() {
        val cur = _uiState.value
        if (cur.tutorialStep == 1) {
            _uiState.value = cur.copy(tutorialStep = 2)
        }
    }

    @Synchronized
    fun skipTutorial() {
        progressRepo?.setTutorialDone(true)
        _uiState.value = _uiState.value.copy(tutorialStep = 0)
    }

    @Synchronized
    fun answerQuiz(index: Int) {
        val cur = _uiState.value
        val active = cur.activeScenario ?: return
        val quiz = active.quiz ?: return
        var nextProgress = cur.progress
        if (index == quiz.answerIndex) {
            progressRepo?.markQuizPassed(active.id)
            val prev = nextProgress[active.id] ?: LevelProgress()
            if (!prev.quizPassed) {
                nextProgress = nextProgress + (active.id to prev.copy(quizPassed = true))
            }
        }
        _uiState.value = cur.copy(
            quizAnswer = index,
            progress = nextProgress,
        )
    }

    @Synchronized
    fun selectScenario(scenarioId: String) {
        val instance = engine ?: return
        usedDemoInCurrentRun = false
        val snap = instance.loadScenario(scenarioId)
        _uiState.value = _uiState.value.copy(
            activeScenario = instance.getActiveScenario(),
            snapshot = snap,
            autoPlay = false,
            challengeMode = false,
            demoMode = false,
            quizAnswer = null,
            waveCountdownSec = CHALLENGE_WAVE_SECONDS,
            lastRunNewRecord = false,
            lastRunFromDemo = false,
            lastRunRankIndex = -1,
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
        val cur = _uiState.value
        val prevSnap = cur.snapshot
        val snap = instance.stepForward()
        val reachedEnd = snap.currentStep >= snap.totalSteps
        val baseNext = cur.copy(
            snapshot = snap,
            autoPlay = if (reachedEnd) false else cur.autoPlay,
            challengeMode = if (reachedEnd) false else cur.challengeMode,
            tutorialStep = maybeAdvanceTutorial(cur.tutorialStep, snap),
        )
        _uiState.value = recordClosingIfJustFinished(prevSnap, snap, baseNext, isDemo = false)
    }

    @Synchronized
    fun resetSimulation() {
        val instance = engine ?: return
        usedDemoInCurrentRun = false
        val snap = instance.reset()
        _uiState.value = _uiState.value.copy(
            snapshot = snap,
            autoPlay = false,
            challengeMode = false,
            demoMode = false,
            quizAnswer = null,
            waveCountdownSec = CHALLENGE_WAVE_SECONDS,
            lastRunNewRecord = false,
            lastRunFromDemo = false,
            lastRunRankIndex = -1,
        )
    }

    @Synchronized
    fun applyCountermeasure(countermeasureId: String) {
        val instance = engine ?: return
        val snap = instance.applyCountermeasure(countermeasureId)
        val cur = _uiState.value
        _uiState.value = cur.copy(
            snapshot = snap,
            tutorialStep = maybeAdvanceTutorial(cur.tutorialStep, snap),
            progress = recordBestStarsIfNeeded(snap, cur.progress),
        )
    }

    @Synchronized
    fun isolateOrRestoreSelected() {
        val instance = engine ?: return
        val snap = instance.isolateOrRestoreSelected()
        val cur = _uiState.value
        _uiState.value = cur.copy(
            snapshot = snap,
            tutorialStep = maybeAdvanceTutorial(cur.tutorialStep, snap),
            progress = recordBestStarsIfNeeded(snap, cur.progress),
        )
    }

    @Synchronized
    fun isolateNode(nodeId: String) {
        val instance = engine ?: return
        val snap = instance.isolateNode(nodeId)
        val cur = _uiState.value
        _uiState.value = cur.copy(
            snapshot = snap,
            tutorialStep = maybeAdvanceTutorial(cur.tutorialStep, snap),
            progress = recordBestStarsIfNeeded(snap, cur.progress),
        )
    }

    @Synchronized
    fun toggleAutoPlay() {
        val current = _uiState.value
        val snap = current.snapshot
        if (snap != null && !current.autoPlay && snap.currentStep >= snap.totalSteps) {
            resetSimulation()
        }
        val nextAuto = !current.autoPlay
        _uiState.value = _uiState.value.copy(
            autoPlay = nextAuto,
            challengeMode = if (nextAuto) false else _uiState.value.challengeMode,
            demoMode = if (nextAuto) false else _uiState.value.demoMode,
        )
    }

    @Synchronized
    fun toggleSpatialAudio() {
        _uiState.value = _uiState.value.copy(spatialAudioEnabled = !_uiState.value.spatialAudioEnabled)
    }

    @Synchronized
    fun toggleChallengeMode() {
        val instance = engine ?: return
        val current = _uiState.value
        if (current.challengeMode) {
            _uiState.value = current.copy(
                challengeMode = false,
                waveCountdownSec = CHALLENGE_WAVE_SECONDS,
            )
            return
        }
        usedDemoInCurrentRun = false
        val snap = instance.reset()
        _uiState.value = current.copy(
            snapshot = snap,
            autoPlay = false,
            demoMode = false,
            quizAnswer = null,
            challengeMode = true,
            waveCountdownSec = CHALLENGE_WAVE_SECONDS,
            lastRunNewRecord = false,
            lastRunFromDemo = false,
            lastRunRankIndex = -1,
        )
    }

    @Synchronized
    fun tickChallengeSecond() {
        val current = _uiState.value
        val snap = current.snapshot ?: return
        if (!current.challengeMode) return
        if (snap.currentStep >= snap.totalSteps) {
            _uiState.value = current.copy(
                challengeMode = false,
                waveCountdownSec = CHALLENGE_WAVE_SECONDS,
            )
            return
        }
        val remaining = current.waveCountdownSec - 1
        if (remaining > 0) {
            _uiState.value = current.copy(waveCountdownSec = remaining)
        } else {
            val instance = engine ?: return
            val nextSnap = instance.stepForward()
            val cur = _uiState.value
            val finished = nextSnap.currentStep >= nextSnap.totalSteps
            val baseNext = cur.copy(
                snapshot = nextSnap,
                challengeMode = !finished,
                waveCountdownSec = CHALLENGE_WAVE_SECONDS,
                tutorialStep = maybeAdvanceTutorial(cur.tutorialStep, nextSnap),
            )
            _uiState.value = recordClosingIfJustFinished(snap, nextSnap, baseNext, isDemo = false)
        }
    }

    @Synchronized
    fun toggleDemoMode() {
        val instance = engine ?: return
        val current = _uiState.value
        if (current.demoMode) {
            _uiState.value = current.copy(demoMode = false)
            return
        }
        if (current.tutorialStep > 0) {
            progressRepo?.setTutorialDone(true)
        }
        usedDemoInCurrentRun = true
        _uiState.value = current.copy(
            snapshot = instance.reset(),
            autoPlay = false,
            challengeMode = false,
            demoMode = true,
            tutorialStep = 0,
            quizAnswer = null,
            waveCountdownSec = CHALLENGE_WAVE_SECONDS,
            lastRunNewRecord = false,
            lastRunFromDemo = false,
            lastRunRankIndex = -1,
        )
    }

    @Synchronized
    fun demoTick() {
        val instance = engine ?: return
        val cur = _uiState.value
        if (!cur.demoMode) return
        usedDemoInCurrentRun = true
        val prevSnap = cur.snapshot
        val snap = instance.autopilotStep()
        val baseNext = cur.copy(
            snapshot = snap,
            demoMode = snap.defenseReport == null,
        )
        _uiState.value = recordClosingIfJustFinished(prevSnap, snap, baseNext, isDemo = true)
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
        val nextScale = (cur.zoomScale * factor).coerceIn(0.6f, 1.6f)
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
