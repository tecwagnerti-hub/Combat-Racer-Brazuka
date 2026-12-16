package com.example.game.model

enum class RaceMode(val title: String, val subtitle: String) {
    QUICK_RACE("CORRIDA RÁPIDA", "12 carros na pista • Teste e combate arcade")
}

enum class ControlScheme(val label: String) {
    BUTTONS("Botões Virtuais"),
    GYROSCOPE("Giroscópio")
}

enum class SplitLayout(val label: String) {
    SIDE_BY_SIDE("Lado a Lado"),
    TOP_BOTTOM("Superior / Inferior")
}

enum class AiDifficulty(val label: String, val speedMultiplier: Float, val aggression: Float) {
    AMATEUR("Amador", 0.88f, 0.45f),
    PRO("Profissional", 0.96f, 0.72f),
    BLUR_MASTER("Lenda Blur", 1.04f, 0.92f)
}

enum class RacePhase {
    COUNTDOWN,
    RACING,
    FINISHED
}

data class RacerState(
    val index: Int,
    val name: String,
    val car: CarSpec,
    val liveryIndex: Int,
    val isPlayer: Boolean,
    val playerNumber: Int, // 0 = AI, 1 = P1
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f,
    val vx: Float = 0f,
    val vz: Float = 0f,
    val yawRate: Float = 0f,
    val headingRad: Float = 0f,
    val splineHeadingRad: Float = 0f,
    val pitchRad: Float = 0f,
    val rollRad: Float = 0f,
    val steerInput: Float = 0f,
    val wheelSpinRad: Float = 0f,
    val speedKmh: Float = 0f,
    val speedMps: Float = 0f,
    val trackS: Float = 0f,
    val lateralOffset: Float = 0f,
    val driftAngle: Float = 0f,
    val lap: Int = 1,
    val internalLapIndex: Int = 0,
    val totalProgress: Float = 0f,
    val rank: Int = 1,
    val health: Float = 100f,
    val maxHealth: Float = 100f,
    val slots: List<PowerUpType?> = listOf(null, null, null),
    val slotCharges: List<Int> = listOf(0, 0, 0),
    val activeSlot: Int = 0,
    val nitroTimer: Float = 0f,
    val shieldTimer: Float = 0f,
    val stunTimer: Float = 0f,
    val spinTimer: Float = 0f,
    val rolloverTimer: Float = 0f,
    val rolloverDuration: Float = 0.85f,
    val rolloverDir: Float = 1f,
    val boltUnbalanceStacks: Int = 0,
    val boltStackDecayTimer: Float = 0f,
    val hitFlashTimer: Float = 0f,
    val invulnTimer: Float = 0f,
    val wreckRespawnTimer: Float = 0f,
    val fansEarned: Int = 0,
    val wrecksScored: Int = 0,
    val finished: Boolean = false,
    val finishTimeMs: Long = 0L,
    val bestLapMs: Long = 0L,
    val currentLapStartMs: Long = 0L,
    val aiTargetLane: Float = 0f,
    val aiDecisionTimer: Float = 0f,
    val lockedTargetIndex: Int = -1
) {
    val activePowerUp: PowerUpType?
        get() = slots.getOrNull(activeSlot)

    val activeSlotCharge: Int
        get() = slotCharges.getOrNull(activeSlot) ?: 0

    val isWrecked: Boolean
        get() = wreckRespawnTimer > 0f

    val isFlipping: Boolean
        get() = rolloverTimer > 0f

    val isIntangible: Boolean
        get() = invulnTimer > 0f || rolloverTimer > 0f
}

data class ProjectileEntity(
    val id: Int,
    val ownerIndex: Int,
    val type: PowerUpType,
    val x: Float,
    val y: Float,
    val z: Float,
    val vx: Float,
    val vz: Float,
    val trackS: Float,
    val lateralOffset: Float,
    val forwardDirection: Boolean,
    val targetRacerIndex: Int,
    val lifeTimer: Float,
    val headingRad: Float = 0f
)

data class MineTrap(
    val id: Int,
    val ownerIndex: Int,
    val x: Float,
    val y: Float,
    val z: Float,
    val trackS: Float,
    val lateralOffset: Float,
    val lifeTimer: Float
)

data class ShockDome(
    val id: Int,
    val ownerIndex: Int,
    val x: Float,
    val y: Float,
    val z: Float,
    val trackS: Float,
    val lateralOffset: Float,
    val radius: Float,
    val lifeTimer: Float,
    val maxLife: Float = 10f
)

data class PowerUpOrb(
    val id: Int,
    val trackS: Float,
    val lateralOffset: Float,
    val x: Float,
    val y: Float,
    val z: Float,
    val type: PowerUpType,
    val respawnTimer: Float = 0f
)

enum class BurstStyle {
    EXPLOSION,
    SHOCKWAVE_RING,
    BARGE_FIELD,
    NITRO_PULSE,
    SHIELD_DEFLECT,
    REPAIR_HALO,
    ELECTRIC_ZAP,
    BLIZZARD_BEAM
}

data class ParticleBurst(
    val id: Int,
    val x: Float,
    val y: Float,
    val z: Float,
    val colorHex: Int,
    val radius: Float,
    val age: Float,
    val maxAge: Float,
    val style: BurstStyle = BurstStyle.EXPLOSION,
    val yawRad: Float = 0f
)

data class IncomingThreat(
    val type: PowerUpType,
    val distanceMeters: Float
)

data class RaceFeedEvent(
    val id: Long,
    val message: String,
    val accentHex: Int
)

data class RaceSnapshot(
    val phase: RacePhase = RacePhase.COUNTDOWN,
    val countdownSeconds: Int = 3,
    val elapsedRaceMs: Long = 0L,
    val track: TrackSpec = GameCatalog.tracks.first(),
    val mode: RaceMode = RaceMode.QUICK_RACE,
    val racers: List<RacerState> = emptyList(),
    val orbs: List<PowerUpOrb> = emptyList(),
    val projectiles: List<ProjectileEntity> = emptyList(),
    val mines: List<MineTrap> = emptyList(),
    val shockDomes: List<ShockDome> = emptyList(),
    val bursts: List<ParticleBurst> = emptyList(),
    val p1Threat: IncomingThreat? = null,
    val p1CameraShake: Float = 0f,
    val feedEvents: List<RaceFeedEvent> = emptyList(),
    val isPaused: Boolean = false
)

data class PlayerInputState(
    val steer: Float = 0f,
    val accelerate: Boolean = true,
    val brakeOrDrift: Boolean = false,
    val fireForwardPressed: Boolean = false,
    val fireBackwardPressed: Boolean = false,
    val swapSlotPressed: Boolean = false,
    val dropSlotPressed: Boolean = false
)

data class RaceSetupConfig(
    val mode: RaceMode = RaceMode.QUICK_RACE,
    val trackId: String = "sunset_coast",
    val player1CarId: String = "viper_blur_gt",
    val player1LiveryIndex: Int = 0,
    val difficulty: AiDifficulty = AiDifficulty.PRO
)
