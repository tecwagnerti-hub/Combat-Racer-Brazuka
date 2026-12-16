package com.example.ui

import android.app.Application
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.GameRepository
import com.example.data.db.AppDatabase
import com.example.data.db.EventProgressEntity
import com.example.data.db.PlayerProfileEntity
import com.example.game.engine.RaceSimulation
import com.example.game.hardware.ArcadeSoundEngine
import com.example.game.hardware.ConnectedInputStatus
import com.example.game.hardware.ExternalInputManager
import com.example.game.hardware.GameHaptics
import com.example.game.hardware.GyroSteeringTracker
import com.example.game.model.AiDifficulty
import com.example.game.model.ControlScheme
import com.example.game.model.PlayerInputState
import com.example.game.model.RaceMode
import com.example.game.model.RacePhase
import com.example.game.model.RaceSetupConfig
import com.example.game.model.RaceSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.abs

class GameViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = GameRepository(AppDatabase.getInstance(application).gameDao())
    val soundEngine = ArcadeSoundEngine()
    val haptics = GameHaptics(application)
    val gyroTracker = GyroSteeringTracker(application)

    private val externalInputManager = ExternalInputManager(
        context = application,
        onFireForward = ::triggerP1FireForward,
        onFireBackward = ::triggerP1FireBackward,
        onSwapSlot = ::triggerP1SwapSlot,
        onDropSlot = ::triggerP1DropSlot,
        onTogglePause = {
            if (activeSimulation != null && _raceSnapshot.value?.phase != RacePhase.FINISHED) {
                setPaused(!(_raceSnapshot.value?.isPaused ?: false))
            }
        }
    )

    val connectedInputStatus: StateFlow<ConnectedInputStatus> = externalInputManager.status

    val profile: StateFlow<PlayerProfileEntity> = repository.profileFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PlayerProfileEntity())

    val eventProgress: StateFlow<Map<String, EventProgressEntity>> = repository.eventProgressFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private val _raceConfig = MutableStateFlow(RaceSetupConfig())
    val raceConfig: StateFlow<RaceSetupConfig> = _raceConfig.asStateFlow()

    private val _raceSnapshot = MutableStateFlow<RaceSnapshot?>(null)
    val raceSnapshot: StateFlow<RaceSnapshot?> = _raceSnapshot.asStateFlow()

    @Volatile
    private var activeSimulation: RaceSimulation? = null

    @Volatile
    private var activeConfig: RaceSetupConfig? = null

    @Volatile
    private var resultRecorded = false

    @Volatile
    private var lastHudEmitNs = 0L

    @Volatile
    private var prevHudSnap: RaceSnapshot? = null

    @Volatile
    private var p1ButtonInput = PlayerInputState()

    @Volatile
    private var p1PendingFireForward = false

    @Volatile
    private var p1PendingFireBackward = false

    @Volatile
    private var p1PendingSwap = false

    @Volatile
    private var p1PendingDrop = false

    init {
        viewModelScope.launch {
            repository.ensureInitialized()
        }
    }

    fun selectCar(carId: String, liveryIndex: Int) {
        _raceConfig.value = _raceConfig.value.copy(
            player1CarId = carId,
            player1LiveryIndex = liveryIndex
        )
        viewModelScope.launch {
            repository.selectCar(carId, liveryIndex)
        }
    }

    fun updateDifficulty(difficulty: AiDifficulty) {
        _raceConfig.value = _raceConfig.value.copy(difficulty = difficulty)
    }

    fun setControlScheme(scheme: ControlScheme) {
        viewModelScope.launch { repository.setControlScheme(scheme) }
        if (scheme == ControlScheme.GYROSCOPE && activeSimulation != null) {
            gyroTracker.start()
        } else if (scheme == ControlScheme.BUTTONS) {
            gyroTracker.stop()
        }
    }

    fun setGyroSensitivity(sensitivity: Float) {
        viewModelScope.launch { repository.setGyroSensitivity(sensitivity) }
    }

    fun recalibrateGyro() {
        gyroTracker.recalibrate()
    }

    fun toggleSound(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAudioVibration(enabled, profile.value.vibrationEnabled)
        }
    }

    fun toggleVibration(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAudioVibration(profile.value.soundEnabled, enabled)
        }
    }

    fun setAutoAccelerate(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoAccelerate(enabled)
        }
    }

    fun startQuickRace(trackId: String) {
        val p = profile.value
        val cfg = _raceConfig.value.copy(
            mode = RaceMode.QUICK_RACE,
            trackId = trackId,
            player1CarId = p.selectedCarId,
            player1LiveryIndex = p.selectedLiveryIndex
        )
        launchRace(cfg)
    }

    fun getActiveSimulation(): RaceSimulation? = activeSimulation

    private fun launchRace(cfg: RaceSetupConfig) {
        stopRace()
        _raceConfig.value = cfg
        activeConfig = cfg
        resultRecorded = false
        lastHudEmitNs = 0L
        p1ButtonInput = PlayerInputState(accelerate = profile.value.autoAccelerate)

        val sim = RaceSimulation(
            config = cfg,
            onSoundCue = { cue -> soundEngine.play(cue, profile.value.soundEnabled) },
            onHapticPulse = { ms -> haptics.pulse(ms, profile.value.vibrationEnabled) }
        )
        activeSimulation = sim
        val initialSnap = sim.step(0.001f, PlayerInputState())
        prevHudSnap = initialSnap
        _raceSnapshot.value = initialSnap

        if (profile.value.controlScheme == ControlScheme.GYROSCOPE.name) {
            gyroTracker.start()
            gyroTracker.recalibrate()
        } else {
            gyroTracker.stop()
        }
    }

    /**
     * Invoked 1:1 from RaceGLRenderer.onDrawFrame so physics and camera are phase-locked
     * with zero forward/backward jitter.
     */
    fun stepSimulationFrame(dt: Float): RaceSnapshot? {
        val sim = activeSimulation ?: return null
        val prof = profile.value
        val useGyro = prof.controlScheme == ControlScheme.GYROSCOPE.name
        val extSteer = externalInputManager.state.currentSteer()
        val extAccel = externalInputManager.state.isAccelerating()
        val extBrake = externalInputManager.state.isBrakingOrDrifting()

        val steerP1 = when {
            abs(extSteer) > 0.02f -> extSteer
            useGyro -> gyroTracker.currentSteer(prof.gyroSensitivity)
            else -> p1ButtonInput.steer
        }

        val in1 = PlayerInputState(
            steer = steerP1,
            accelerate = if (prof.autoAccelerate) true else (p1ButtonInput.accelerate || extAccel),
            brakeOrDrift = p1ButtonInput.brakeOrDrift || extBrake,
            fireForwardPressed = p1PendingFireForward,
            fireBackwardPressed = p1PendingFireBackward,
            swapSlotPressed = p1PendingSwap,
            dropSlotPressed = p1PendingDrop
        )
        p1PendingFireForward = false
        p1PendingFireBackward = false
        p1PendingSwap = false
        p1PendingDrop = false

        val snap = sim.step(dt, in1)
        val now = System.nanoTime()
        val prev = prevHudSnap
        val p1Now = snap.racers.firstOrNull { it.playerNumber == 1 }
        val p1Prev = prev?.racers?.firstOrNull { it.playerNumber == 1 }
        val urgentChange = prev == null ||
            snap.phase != prev.phase ||
            snap.countdownSeconds != prev.countdownSeconds ||
            snap.isPaused != prev.isPaused ||
            p1Now?.activeSlot != p1Prev?.activeSlot ||
            p1Now?.slots != p1Prev?.slots ||
            p1Now?.lap != p1Prev?.lap ||
            p1Now?.rank != p1Prev?.rank ||
            p1Now?.isWrecked != p1Prev?.isWrecked

        if (urgentChange || (now - lastHudEmitNs) >= 65_000_000L) {
            lastHudEmitNs = now
            prevHudSnap = snap
            _raceSnapshot.value = snap
        }

        if (snap.phase == RacePhase.FINISHED && !resultRecorded) {
            resultRecorded = true
            _raceSnapshot.value = snap
            val cfg = activeConfig ?: _raceConfig.value
            viewModelScope.launch {
                recordFinishedRace(snap, cfg)
            }
        }

        return snap
    }

    private suspend fun recordFinishedRace(snap: RaceSnapshot, cfg: RaceSetupConfig) {
        val p1 = snap.racers.firstOrNull { it.playerNumber == 1 } ?: return
        repository.recordRaceResult(
            eventKey = "quick_${cfg.trackId}",
            carId = p1.car.id,
            rank = p1.rank,
            bestLapMs = p1.bestLapMs,
            fansEarned = p1.fansEarned,
            wrecksScored = p1.wrecksScored
        )
    }

    fun setPaused(paused: Boolean) {
        if (paused) {
            externalInputManager.resetHeldStates()
        }
        activeSimulation?.setPaused(paused)
        _raceSnapshot.value = _raceSnapshot.value?.copy(isPaused = paused)
    }

    fun restartRace() {
        launchRace(_raceConfig.value)
    }

    fun stopRace() {
        activeSimulation = null
        activeConfig = null
        prevHudSnap = null
        gyroTracker.stop()
        externalInputManager.resetHeldStates()
        _raceSnapshot.value = null
    }

    fun handleExternalKeyEvent(event: KeyEvent): Boolean {
        val snap = _raceSnapshot.value
        val inRace = activeSimulation != null && snap != null && snap.phase != RacePhase.FINISHED
        val paused = snap?.isPaused == true
        return externalInputManager.onKeyEvent(event, inRace = inRace, isPaused = paused)
    }

    fun handleExternalMotionEvent(event: MotionEvent): Boolean {
        val snap = _raceSnapshot.value
        val inRace = activeSimulation != null && snap != null && snap.phase != RacePhase.FINISHED
        val paused = snap?.isPaused == true
        return externalInputManager.onGenericMotionEvent(event, inRace = inRace, isPaused = paused)
    }

    fun setP1Steer(steer: Float) {
        p1ButtonInput = p1ButtonInput.copy(steer = steer.coerceIn(-1f, 1f))
    }

    fun setP1Accelerate(active: Boolean) {
        p1ButtonInput = p1ButtonInput.copy(accelerate = active)
    }

    fun setP1BrakeDrift(active: Boolean) {
        p1ButtonInput = p1ButtonInput.copy(brakeOrDrift = active)
    }

    fun triggerP1FireForward() {
        p1PendingFireForward = true
    }

    fun triggerP1FireBackward() {
        p1PendingFireBackward = true
    }

    fun triggerP1SwapSlot() {
        p1PendingSwap = true
    }

    fun triggerP1DropSlot() {
        p1PendingDrop = true
    }

    override fun onCleared() {
        super.onCleared()
        stopRace()
        externalInputManager.release()
    }
}
