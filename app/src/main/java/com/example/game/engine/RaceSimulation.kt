package com.example.game.engine

import com.example.game.model.BurstStyle
import com.example.game.model.CarCategory
import com.example.game.model.CarSpec
import com.example.game.model.GameCatalog
import com.example.game.model.IncomingThreat
import com.example.game.model.MineTrap
import com.example.game.model.ParticleBurst
import com.example.game.model.PlayerInputState
import com.example.game.model.PowerUpOrb
import com.example.game.model.PowerUpType
import com.example.game.model.ProjectileEntity
import com.example.game.model.RaceFeedEvent
import com.example.game.model.RacePhase
import com.example.game.model.RaceSetupConfig
import com.example.game.model.RaceSnapshot
import com.example.game.model.RacerState
import com.example.game.model.ShockDome
import com.example.game.model.TrackSpec
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

enum class SoundCue {
    COUNTDOWN_TICK,
    COUNTDOWN_GO,
    ORB_PICKUP,
    NITRO_BOOST,
    SHUNT_FIRE,
    BOLT_FIRE,
    BARGE_BLAST,
    MINE_DROP,
    SHOCK_CAST,
    SHIELD_ON,
    REPAIR_ON,
    HIT_IMPACT,
    CAR_WRECK,
    LAP_COMPLETE,
    RACE_FINISH
}

class RaceSimulation(
    val config: RaceSetupConfig,
    private val onSoundCue: (SoundCue) -> Unit = {},
    private val onHapticPulse: (Int) -> Unit = {}
) {
    val track: TrackSpec = GameCatalog.trackById(config.trackId)
    val spline: TrackSpline = TrackSpline(track)

    private val racers = mutableListOf<RacerState>()
    private val orbs = mutableListOf<PowerUpOrb>()
    private val projectiles = mutableListOf<ProjectileEntity>()
    private val mines = mutableListOf<MineTrap>()
    private val shockDomes = mutableListOf<ShockDome>()
    private val bursts = mutableListOf<ParticleBurst>()
    private val feedEvents = mutableListOf<RaceFeedEvent>()

    private var phase = RacePhase.COUNTDOWN
    private var countdownTimer = 3.2f
    private var lastBeepSecond = 4
    private var elapsedRaceMs = 0L
    private var nextEntityId = 1
    private var nextFeedId = 1L
    @Volatile
    private var isPaused = false
    private var p1Shake = 0f
    private val satScratch = FloatArray(3) // [nx, nz, penetration] zero-alloc SAT output

    private val aiNames = listOf(
        "KIRA", "REX", "VORTEX", "NOVA", "BLAZE", "SPECTRE",
        "DRIFT", "APEX", "LYNX", "VOLT", "TITAN", "ZERO"
    )

    init {
        setupGrid()
        setupOrbs()
    }

    fun setPaused(paused: Boolean) {
        isPaused = paused
    }

    internal fun grantPowerUpForTest(racerIndex: Int, type: PowerUpType) {
        if (racerIndex !in racers.indices) return
        val r = racers[racerIndex]
        val slots = r.slots.toMutableList()
        val charges = r.slotCharges.toMutableList()
        slots[0] = type
        charges[0] = if (type == PowerUpType.BOLT) 3 else 1
        racers[racerIndex] = r.copy(slots = slots, slotCharges = charges, activeSlot = 0)
    }

    internal fun setRacerConditionForTest(
        racerIndex: Int,
        health: Float? = null,
        stunTimer: Float? = null,
        invulnTimer: Float? = null,
        shieldTimer: Float? = null
    ) {
        if (racerIndex !in racers.indices) return
        val r = racers[racerIndex]
        racers[racerIndex] = r.copy(
            health = health ?: r.health,
            stunTimer = stunTimer ?: r.stunTimer,
            invulnTimer = invulnTimer ?: r.invulnTimer,
            shieldTimer = shieldTimer ?: r.shieldTimer
        )
    }

    internal fun setRacerKinematicsForTest(
        racerIndex: Int,
        trackS: Float,
        lateralOffset: Float,
        speedMps: Float,
        headingOffsetRad: Float = 0f
    ) {
        if (racerIndex !in racers.indices) return
        val s = spline.wrapS(trackS)
        val smp = spline.sampleAt(s)
        val pos = spline.worldPosition(s, lateralOffset, 0f)
        val heading = wrapAngle(atan2(smp.tx, smp.tz) + headingOffsetRad)
        val vx = sin(heading) * speedMps
        val vz = cos(heading) * speedMps
        racers[racerIndex] = racers[racerIndex].copy(
            x = pos[0],
            y = pos[1],
            z = pos[2],
            vx = vx,
            vz = vz,
            speedMps = speedMps,
            speedKmh = speedMps * 3.6f,
            headingRad = heading,
            splineHeadingRad = atan2(smp.tx, smp.tz),
            trackS = s,
            lateralOffset = lateralOffset,
            yawRate = 0f,
            spinTimer = 0f,
            rolloverTimer = 0f,
            invulnTimer = 0f
        )
    }

    private fun setupGrid() {
        racers.clear()
        val p1Car = GameCatalog.carById(config.player1CarId)
        val allCars = GameCatalog.cars

        val totalCars = 12
        for (idx in 0 until totalCars) {
            val isP1 = idx == 0
            val gridRow = (totalCars - 1 - idx) / 2
            val gridCol = if (idx % 2 == 0) -1 else 1
            val startS = 14f + gridRow * 10.5f
            val lateral = gridCol * 3.8f

            val carSpec: CarSpec = if (isP1) p1Car else allCars[idx % allCars.size]
            val liveryIdx = if (isP1) {
                config.player1LiveryIndex % carSpec.liveries.size
            } else {
                (idx + 1) % carSpec.liveries.size
            }
            val name = if (isP1) "VOCÊ" else aiNames[idx % aiNames.size]

            val smp = spline.sampleAt(startS)
            val pos = spline.worldPosition(startS, lateral, 0f)
            val heading = atan2(smp.tx, smp.tz)
            val maxHp = 85f + carSpec.armor * 0.45f

            racers.add(
                RacerState(
                    index = idx,
                    name = name,
                    car = carSpec,
                    liveryIndex = liveryIdx,
                    isPlayer = isP1,
                    playerNumber = if (isP1) 1 else 0,
                    x = pos[0],
                    y = pos[1],
                    z = pos[2],
                    vx = 0f,
                    vz = 0f,
                    yawRate = 0f,
                    headingRad = heading,
                    splineHeadingRad = heading,
                    pitchRad = -smp.ty,
                    rollRad = -smp.bankRad,
                    trackS = startS,
                    lateralOffset = lateral,
                    lap = 1,
                    internalLapIndex = 0,
                    totalProgress = startS,
                    rank = totalCars - idx,
                    health = maxHp,
                    maxHealth = maxHp,
                    aiTargetLane = lateral
                )
            )
        }
        updateRanks()
    }

    private fun setupOrbs() {
        orbs.clear()
        val spacing = 145f
        val count = (spline.totalLength / spacing).toInt().coerceAtLeast(8)
        val types = PowerUpType.entries
        for (i in 0 until count) {
            val s = (i * spacing + 85f) % spline.totalLength
            val lanes = listOf(-track.roadHalfWidth * 0.56f, 0f, track.roadHalfWidth * 0.56f)
            lanes.forEachIndexed { laneIdx, lat ->
                val pType = types[(i * 3 + laneIdx) % types.size]
                val pos = spline.worldPosition(s, lat, 1.35f)
                orbs.add(
                    PowerUpOrb(
                        id = nextEntityId++,
                        trackS = s,
                        lateralOffset = lat,
                        x = pos[0],
                        y = pos[1],
                        z = pos[2],
                        type = pType
                    )
                )
            }
        }
    }

    fun step(dtRaw: Float, p1Input: PlayerInputState): RaceSnapshot {
        if (isPaused) {
            return buildSnapshot()
        }
        val dt = dtRaw.coerceIn(0.001f, 0.040f)

        p1Shake = (p1Shake - dt * 2.8f).coerceAtLeast(0f)

        if (phase == RacePhase.COUNTDOWN) {
            countdownTimer -= dt
            val sec = kotlin.math.ceil(countdownTimer.toDouble()).toInt().coerceAtLeast(0)
            if (sec in 1..3 && sec != lastBeepSecond) {
                lastBeepSecond = sec
                onSoundCue(SoundCue.COUNTDOWN_TICK)
            }
            if (countdownTimer <= 0f) {
                phase = RacePhase.RACING
                onSoundCue(SoundCue.COUNTDOWN_GO)
                onHapticPulse(70)
                pushFeed("LARGADA! USE OS POWER-UPS!", 0xFF00F0FF.toInt())
            }
            return buildSnapshot()
        }

        if (phase == RacePhase.RACING) {
            elapsedRaceMs += (dt * 1000f).toLong()
        }

        for (i in orbs.indices) {
            val orb = orbs[i]
            if (orb.respawnTimer > 0f) {
                orbs[i] = orb.copy(respawnTimer = (orb.respawnTimer - dt).coerceAtLeast(0f))
            }
        }

        for (i in racers.indices) {
            val racer = racers[i]
            val input = if (racer.playerNumber == 1) p1Input else computeAiInput(racer, dt)
            updateRacer(i, input, dt)
        }

        resolveCarCollisions()
        checkOrbPickups()
        updateProjectiles(dt)
        updateMines(dt)
        updateShockDomes(dt)
        updateParticles(dt)
        updateRanks()
        updateLockOnTargets()

        val p1 = racers.firstOrNull { it.playerNumber == 1 }
        if (phase == RacePhase.RACING && p1?.finished == true) {
            phase = RacePhase.FINISHED
            onSoundCue(SoundCue.RACE_FINISH)
        }

        return buildSnapshot()
    }

    private fun updateRacer(index: Int, input: PlayerInputState, dt: Float) {
        var r = racers[index]
        val prevNitro = r.nitroTimer
        val prevStun = r.stunTimer
        val nextNitro = (prevNitro - dt).coerceAtLeast(0f)
        val nextStun = (prevStun - dt).coerceAtLeast(0f)

        if (nextNitro > 0f && !r.isWrecked && (prevNitro * 6.5f).toInt() != (nextNitro * 6.5f).toInt()) {
            spawnBurst(
                x = r.x - sin(r.headingRad) * 2.2f,
                y = r.y + 0.45f,
                z = r.z - cos(r.headingRad) * 2.2f,
                colorHex = PowerUpType.NITRO.colorHex,
                radius = 1.35f,
                style = BurstStyle.NITRO_PULSE,
                maxAge = 0.34f,
                yawRad = r.headingRad
            )
        }
        if (nextStun > 0f && !r.isWrecked && (prevStun * 6f).toInt() != (nextStun * 6f).toInt()) {
            spawnBurst(
                x = r.x,
                y = r.y + 0.95f,
                z = r.z,
                colorHex = PowerUpType.SNOWBALL.colorHex,
                radius = 2.6f,
                style = BurstStyle.ELECTRIC_ZAP,
                maxAge = 0.28f
            )
        }

        val nextBoltDecay = (r.boltStackDecayTimer - dt).coerceAtLeast(0f)
        val nextBoltStacks = if (nextBoltDecay > 0f) r.boltUnbalanceStacks else 0
        val nextSpin = (r.spinTimer - dt).coerceAtLeast(0f)

        r = r.copy(
            nitroTimer = nextNitro,
            shieldTimer = (r.shieldTimer - dt).coerceAtLeast(0f),
            stunTimer = nextStun,
            spinTimer = nextSpin,
            boltUnbalanceStacks = nextBoltStacks,
            boltStackDecayTimer = nextBoltDecay,
            hitFlashTimer = (r.hitFlashTimer - dt).coerceAtLeast(0f),
            invulnTimer = (r.invulnTimer - dt).coerceAtLeast(0f)
        )

        if (r.rolloverTimer > 0f) {
            val rem = (r.rolloverTimer - dt).coerceAtLeast(0f)
            val airDrag = 1f - dt * 0.45f
            val airVx = r.vx * airDrag
            val airVz = r.vz * airDrag
            var nextX = r.x + airVx * dt
            var nextZ = r.z + airVz * dt
            var nextProj = spline.projectPoint(nextX, nextZ, r.trackS)
            val wallLimit = track.roadHalfWidth + 0.85f
            if (abs(nextProj.lateral) > wallLimit) {
                val clamped = nextProj.lateral.coerceIn(-wallLimit, wallLimit)
                val exc = nextProj.lateral - clamped
                nextX -= nextProj.rx * exc
                nextZ -= nextProj.rz * exc
                nextProj = spline.projectPoint(nextX, nextZ, nextProj.s)
            }
            val airSpd = sqrt(airVx * airVx + airVz * airVz)
            val trackHeading = atan2(nextProj.tx, nextProj.tz)
            r = if (rem <= 0f) {
                // Lands upright on wheels and becomes intangible for 1.5s
                spawnBurst(nextX, nextProj.surfaceY + 0.35f, nextZ, 0xFF00E5FF.toInt(), 4.2f, BurstStyle.SHOCKWAVE_RING, 0.42f)
                if (r.isPlayer) {
                    onHapticPulse(55)
                    pushFeed("CAPOTOU! INTANGÍVEL POR 1,5s", 0xFF00E5FF.toInt())
                }
                r.copy(
                    rolloverTimer = 0f,
                    invulnTimer = maxOf(r.invulnTimer, 1.5f),
                    spinTimer = 0f,
                    yawRate = 0f,
                    rollRad = -nextProj.bankRad,
                    pitchRad = -nextProj.ty,
                    headingRad = lerpAngle(r.headingRad, trackHeading, 0.78f),
                    splineHeadingRad = trackHeading,
                    x = nextX,
                    y = nextProj.surfaceY,
                    z = nextZ,
                    vx = nextProj.tx * maxOf(airSpd, 16f),
                    vz = nextProj.tz * maxOf(airSpd, 16f),
                    speedMps = maxOf(airSpd, 16f),
                    speedKmh = maxOf(airSpd, 16f) * 3.6f,
                    trackS = nextProj.s,
                    lateralOffset = nextProj.lateral
                )
            } else {
                r.copy(
                    rolloverTimer = rem,
                    x = nextX,
                    y = nextProj.surfaceY,
                    z = nextZ,
                    vx = airVx,
                    vz = airVz,
                    speedMps = airSpd,
                    speedKmh = airSpd * 3.6f,
                    trackS = nextProj.s,
                    lateralOffset = nextProj.lateral
                )
            }
            racers[index] = r
            return
        }

        if (r.wreckRespawnTimer > 0f) {
            val rem = (r.wreckRespawnTimer - dt).coerceAtLeast(0f)
            r = if (rem <= 0f) {
                val safeLat = r.lateralOffset.coerceIn(-track.roadHalfWidth * 0.45f, track.roadHalfWidth * 0.45f)
                val smp = spline.sampleAt(r.trackS)
                val pos = spline.worldPosition(r.trackS, safeLat, 0f)
                val h = atan2(smp.tx, smp.tz)
                r.copy(
                    wreckRespawnTimer = 0f,
                    health = r.maxHealth,
                    invulnTimer = 2.4f,
                    boltUnbalanceStacks = 0,
                    boltStackDecayTimer = 0f,
                    spinTimer = 0f,
                    rolloverTimer = 0f,
                    x = pos[0],
                    y = pos[1],
                    z = pos[2],
                    vx = smp.tx * 20f,
                    vz = smp.tz * 20f,
                    yawRate = 0f,
                    headingRad = h,
                    speedMps = 20f,
                    speedKmh = 20f * 3.6f,
                    lateralOffset = safeLat
                )
            } else {
                r.copy(
                    wreckRespawnTimer = rem,
                    vx = r.vx * 0.90f,
                    vz = r.vz * 0.90f,
                    speedMps = r.speedMps * 0.90f,
                    speedKmh = r.speedMps * 0.90f * 3.6f
                )
            }
            racers[index] = r
            return
        }

        if (r.finished) {
            val cruiseInput = computeAiInput(r, dt).copy(brakeOrDrift = false)
            advanceFreeBodyPhysics(index, r, cruiseInput, dt)
            return
        }

        if (input.swapSlotPressed) {
            r = r.copy(activeSlot = (r.activeSlot + 1) % 3)
        }
        if (input.dropSlotPressed) {
            val newSlots = r.slots.toMutableList()
            val newCharges = r.slotCharges.toMutableList()
            newSlots[r.activeSlot] = null
            newCharges[r.activeSlot] = 0
            r = r.copy(slots = newSlots, slotCharges = newCharges)
        }
        if (input.fireForwardPressed || input.fireBackwardPressed) {
            r = fireActivePowerUp(r, forward = !input.fireBackwardPressed)
        }

        advanceFreeBodyPhysics(index, r, input, dt)
    }

    private fun advanceFreeBodyPhysics(
        index: Int,
        rInput: RacerState,
        input: PlayerInputState,
        dt: Float
    ) {
        val r = rInput
        val currentProj = spline.projectPoint(r.x, r.z, r.trackS)
        val onAsphalt = abs(currentProj.lateral) <= track.roadHalfWidth
        val surfaceGrip = if (onAsphalt) 1.0f else 0.58f
        val offRoadRollDrag = if (onAsphalt) 0f else 2250f

        // Car physical mass & engine power/torque curve
        val massKg = if (r.car.category == CarCategory.B) 1480f else 1360f
        val catFactor = r.car.category.baseSpeedFactor

        val aiBand = if (!r.isPlayer) {
            val p1Progress = racers.firstOrNull { it.playerNumber == 1 }?.totalProgress ?: r.totalProgress
            val gap = p1Progress - r.totalProgress
            (1f + (gap / 520f).coerceIn(-0.07f, 0.08f))
        } else 1f
        val paceFactor = if (r.isPlayer) 1.0f else (config.difficulty.speedMultiplier * aiBand)

        val stunMult = if (r.stunTimer > 0f) 0.42f else 1.0f
        val maxPowerWatts = (310_000f + r.car.speed * 720f) * catFactor * paceFactor * stunMult
        val peakTractionN = (9600f + r.car.acceleration * 42f) * surfaceGrip * stunMult

        // Decompose current world velocity into car local frame
        val fx = sin(r.headingRad)
        val fz = cos(r.headingRad)
        val vFwd = r.vx * fx + r.vz * fz

        val steerCmd = input.steer.coerceIn(-1f, 1f)
        val isDrifting = input.brakeOrDrift && abs(steerCmd) > 0.2f && vFwd > 14f
        val isBraking = input.brakeOrDrift && !isDrifting

        // Longitudinal forces: engine torque/power vs aerodynamic drag, rolling friction, and road grade
        val engineForce = when {
            r.nitroTimer > 0f -> minOf(peakTractionN * 1.35f, maxPowerWatts / maxOf(vFwd, 12f)) + 6800f
            isBraking -> if (vFwd > 0.8f) -15_500f * surfaceGrip else 0f
            input.accelerate -> minOf(peakTractionN, maxPowerWatts / maxOf(vFwd, 11f)) - (if (isDrifting) 2600f else 0f)
            else -> 0f
        }
        val aeroDrag = -1.28f * vFwd * abs(vFwd)
        val rollingRes = if (abs(vFwd) > 0.2f) -sign(vFwd) * (320f + offRoadRollDrag) else 0f
        val slopeDot = fx * currentProj.tx + fz * currentProj.tz
        val gravitySlope = -massKg * 9.81f * currentProj.ty * slopeDot

        val longAccel = (engineForce + aeroDrag + rollingRes + gravitySlope) / massKg
        val accelVx = r.vx + fx * longAccel * dt
        val accelVz = r.vz + fz * longAccel * dt

        // Progressive Blur / Horizon Chase steering: smooth turn-in on micro-taps, crisp center return, matched tire grip
        val steerRate = if (abs(steerCmd) > abs(r.steerInput)) 12.5f else 17.5f
        val smoothedSteer = r.steerInput + (steerCmd - r.steerInput) * (dt * steerRate).coerceAtMost(1f)
        val speedTurnEnable = (abs(vFwd) / 5.5f).coerceIn(0f, 1f)
        val highSpeedDamp = 1f / (1f + abs(vFwd) * 0.0145f)
        val driftYawBoost = if (isDrifting) 1.28f else 1.0f
        val baseYawAuth = (2.25f + r.car.handling * 0.007f) * speedTurnEnable * highSpeedDamp * driftYawBoost

        // Caster self-aligning torque gently stabilizes slip when wheel is centered
        val isSpinning = r.spinTimer > 0f
        val preSlip = atan2(r.vx * (-fz) + r.vz * fx, maxOf(abs(vFwd), 6f))
        val alignAssist = if (!isSpinning && abs(steerCmd) < 0.08f && !isDrifting) preSlip * 1.4f else 0f

        // Positive steerCmd (right) decreases headingRad in OpenGL right-handed +Y-up space; -alignAssist aligns nose toward velocity
        val targetYawRate = -smoothedSteer * baseYawAuth - alignAssist
        val newYawRate = if (isSpinning) {
            // Preserve spinout angular momentum while damping gently until spinTimer ends
            r.yawRate * (1f - dt * 1.35f).coerceIn(0.80f, 0.99f) + targetYawRate * (dt * 1.8f).coerceAtMost(0.25f)
        } else {
            r.yawRate + (targetYawRate - r.yawRate) * (dt * 16f).coerceAtMost(1f)
        }
        var newHeading = wrapAngle(r.headingRad + newYawRate * dt)

        // Project world velocity onto the NEW car heading so nose pivots crisply and tires carve into the apex
        val nfx = sin(newHeading)
        val nfz = cos(newHeading)
        val nrx = -cos(newHeading)
        val nrz = sin(newHeading)
        var newVFwd = (accelVx * nfx + accelVz * nfz).coerceAtLeast(0f)
        val vLatAfterPivot = accelVx * nrx + accelVz * nrz

        val spinGripScale = if (isSpinning) 0.36f else 1.0f
        val maxLatGripAccel = (46f + r.car.handling * 0.28f) * surfaceGrip * spinGripScale * (if (isDrifting) 0.48f else 1.0f)
        val neededLatAccel = -vLatAfterPivot / dt
        val clampedLatAccel = neededLatAccel.coerceIn(-maxLatGripAccel, maxLatGripAccel)
        val newVLat = vLatAfterPivot + clampedLatAccel * dt

        // Slight tire scrub drag only on genuine drift slip
        newVFwd = (newVFwd - abs(newVLat) * 0.14f * dt).coerceAtLeast(0f)

        var newVx = nfx * newVFwd + nrx * newVLat
        var newVz = nfz * newVFwd + nrz * newVLat

        var newX = r.x + newVx * dt
        var newZ = r.z + newVz * dt

        var nextProj = spline.projectPoint(newX, newZ, r.trackS)
        val wallLimit = track.roadHalfWidth + 1.05f
        if (abs(nextProj.lateral) > wallLimit) {
            val clampedLat = nextProj.lateral.coerceIn(-wallLimit, wallLimit)
            val excess = nextProj.lateral - clampedLat
            newX -= nextProj.rx * excess
            newZ -= nextProj.rz * excess

            val vOut = newVx * nextProj.rx + newVz * nextProj.rz
            if (vOut * excess > 0f) {
                newVx -= nextProj.rx * vOut * 1.28f
                newVz -= nextProj.rz * vOut * 1.28f
                // Horizon Chase wall-glance: shallow brushes preserve flow; hard angled slams scrub speed
                val impactRatio = (abs(vOut) / maxOf(newVFwd, 10f)).coerceIn(0f, 1f)
                val scrapeFriction = (1f - impactRatio * 0.28f).coerceIn(0.72f, 0.985f)
                newVx *= scrapeFriction
                newVz *= scrapeFriction
                if (r.isPlayer && abs(vOut) > 6.5f) {
                    onHapticPulse(25)
                    triggerCameraShake(1, 0.22f)
                }
            }
            val wallHeading = atan2(nextProj.tx, nextProj.tz)
            newHeading = lerpAngle(newHeading, wallHeading, (dt * 4.0f).coerceAtMost(1f))
            nextProj = spline.projectPoint(newX, newZ, nextProj.s)
        }

        // Lap crossing detection (handles start/finish wrap safely)
        val prevS = r.trackS
        val newS = nextProj.s
        var lapIdx = r.internalLapIndex
        var newBestLap = r.bestLapMs
        var newLapStart = r.currentLapStartMs
        var isFinished = r.finished
        var finishTime = r.finishTimeMs

        if (prevS > spline.totalLength * 0.72f && newS < spline.totalLength * 0.28f) {
            lapIdx += 1
            if (lapIdx > 0) {
                val lapDuration = elapsedRaceMs - newLapStart
                if (lapDuration > 4000L && (newBestLap == 0L || lapDuration < newBestLap)) {
                    newBestLap = lapDuration
                }
                newLapStart = elapsedRaceMs
                if (lapIdx >= track.laps && !isFinished) {
                    isFinished = true
                    finishTime = elapsedRaceMs
                } else if (!isFinished && r.isPlayer) {
                    onSoundCue(SoundCue.LAP_COMPLETE)
                    pushFeed("${r.name} • VOLTA ${lapIdx + 1}/${track.laps}", 0xFFFFB800.toInt())
                }
            }
        } else if (prevS < spline.totalLength * 0.28f && newS > spline.totalLength * 0.72f) {
            lapIdx -= 1
        }

        // Weight transfer: subtle GT race-suspension pitch (squat/dive) & stiff roll (max ~2 deg in tight turns)
        val targetPitch = -nextProj.ty - (longAccel * 0.0018f).coerceIn(-0.035f, 0.035f)
        val latAccel = newYawRate * newVFwd
        val roadBankRoll = -nextProj.bankRad
        val suspRoll = (latAccel * 0.0011f).coerceIn(-0.035f, 0.035f)
        val targetRoll = roadBankRoll + suspRoll
        val newPitch = r.pitchRad + (targetPitch - r.pitchRad) * (dt * 12f).coerceAtMost(1f)
        val newRoll = r.rollRad + (targetRoll - r.rollRad) * (dt * 12f).coerceAtMost(1f)

        val finalSpeedMps = sqrt(newVx * newVx + newVz * newVz)
        val nextWheelSpin = (r.wheelSpinRad + (newVFwd * dt) / 0.335f) % (2f * PI.toFloat())
        val slipAngle = atan2(newVLat, maxOf(abs(newVFwd), 6f)).coerceIn(-0.55f, 0.55f)
        val driftFans = if (isDrifting && r.isPlayer && Random.nextFloat() < 0.25f) 4 else 0

        val displayLap = (lapIdx + 1).coerceIn(1, track.laps)
        val totalProg = if (isFinished) {
            track.laps * spline.totalLength + newS
        } else {
            lapIdx * spline.totalLength + newS
        }

        racers[index] = r.copy(
            x = newX,
            y = nextProj.surfaceY,
            z = newZ,
            vx = newVx,
            vz = newVz,
            yawRate = newYawRate,
            headingRad = newHeading,
            splineHeadingRad = atan2(nextProj.tx, nextProj.tz),
            pitchRad = newPitch,
            rollRad = newRoll,
            steerInput = smoothedSteer,
            wheelSpinRad = nextWheelSpin,
            speedMps = finalSpeedMps,
            speedKmh = finalSpeedMps * 3.6f,
            driftAngle = slipAngle,
            trackS = newS,
            lateralOffset = nextProj.lateral,
            lap = displayLap,
            internalLapIndex = lapIdx,
            totalProgress = totalProg,
            bestLapMs = newBestLap,
            currentLapStartMs = newLapStart,
            finished = isFinished,
            finishTimeMs = finishTime,
            fansEarned = r.fansEarned + driftFans
        )
    }

    private fun fireActivePowerUp(r: RacerState, forward: Boolean): RacerState {
        val type = r.activePowerUp ?: return r
        val slots = r.slots.toMutableList()
        val charges = r.slotCharges.toMutableList()
        val currentCharge = (charges[r.activeSlot].takeIf { it > 0 } ?: if (type == PowerUpType.BOLT) 3 else 1)
        val nextCharge = (currentCharge - 1).coerceAtLeast(0)
        charges[r.activeSlot] = nextCharge
        val nextActive = if (nextCharge <= 0) {
            slots[r.activeSlot] = null
            (0..2).firstOrNull { slots[it] != null } ?: r.activeSlot
        } else {
            r.activeSlot
        }

        val smp = spline.sampleAt(r.trackS)
        val dirSign = if (forward || !type.supportsReverse) 1f else -1f

        when (type) {
            PowerUpType.NITRO -> {
                if (r.isPlayer) {
                    onSoundCue(SoundCue.NITRO_BOOST)
                    onHapticPulse(50)
                    triggerCameraShake(1, 0.25f)
                }
                val fx = sin(r.headingRad)
                val fz = cos(r.headingRad)
                val surgeVx = r.vx + fx * 10.5f
                val surgeVz = r.vz + fz * 10.5f
                val surgeSpd = sqrt(surgeVx * surgeVx + surgeVz * surgeVz)
                spawnBurst(
                    x = r.x - fx * 2.1f,
                    y = r.y + 0.55f,
                    z = r.z - fz * 2.1f,
                    colorHex = PowerUpType.NITRO.colorHex,
                    radius = 2.6f,
                    style = BurstStyle.NITRO_PULSE,
                    maxAge = 0.42f,
                    yawRad = r.headingRad
                )
                return r.copy(
                    slots = slots,
                    slotCharges = charges,
                    activeSlot = nextActive,
                    vx = surgeVx,
                    vz = surgeVz,
                    speedMps = surgeSpd,
                    speedKmh = surgeSpd * 3.6f,
                    nitroTimer = 2.6f,
                    fansEarned = r.fansEarned + if (r.isPlayer) 25 else 0
                )
            }
            PowerUpType.SHIELD -> {
                if (r.isPlayer) onSoundCue(SoundCue.SHIELD_ON)
                spawnBurst(
                    x = r.x,
                    y = r.y + 0.85f,
                    z = r.z,
                    colorHex = PowerUpType.SHIELD.colorHex,
                    radius = 3.2f,
                    style = BurstStyle.SHIELD_DEFLECT,
                    maxAge = 0.45f
                )
                return r.copy(slots = slots, slotCharges = charges, activeSlot = nextActive, shieldTimer = 7.0f)
            }
            PowerUpType.REPAIR -> {
                if (r.isPlayer) onSoundCue(SoundCue.REPAIR_ON)
                spawnBurst(
                    x = r.x,
                    y = r.y + 0.7f,
                    z = r.z,
                    colorHex = PowerUpType.REPAIR.colorHex,
                    radius = 3.8f,
                    style = BurstStyle.REPAIR_HALO,
                    maxAge = 0.65f
                )
                return r.copy(
                    slots = slots,
                    slotCharges = charges,
                    activeSlot = nextActive,
                    health = (r.health + 60f).coerceAtMost(r.maxHealth),
                    stunTimer = 0f,
                    spinTimer = 0f,
                    boltUnbalanceStacks = 0,
                    boltStackDecayTimer = 0f
                )
            }
            PowerUpType.BARGE -> {
                if (r.isPlayer) {
                    onSoundCue(SoundCue.BARGE_BLAST)
                    onHapticPulse(95)
                    triggerCameraShake(r.playerNumber, 0.78f)
                }
                val blastRadius = 19.0f
                val blastRadiusSq = blastRadius * blastRadius
                // Expanding radial force-field dome + shockwave ring
                spawnBurst(
                    x = r.x,
                    y = r.y + 0.55f,
                    z = r.z,
                    colorHex = PowerUpType.BARGE.colorHex,
                    radius = blastRadius,
                    style = BurstStyle.BARGE_FIELD,
                    maxAge = 0.52f
                )
                spawnBurst(
                    x = r.x,
                    y = r.y + 0.45f,
                    z = r.z,
                    colorHex = PowerUpType.BARGE.colorHex,
                    radius = blastRadius,
                    style = BurstStyle.SHOCKWAVE_RING,
                    maxAge = 0.48f
                )

                var extraFans = 0
                var extraWrecks = 0
                var hitCars = 0
                for (j in racers.indices) {
                    if (j == r.index) continue
                    val target = racers[j]
                    if (target.isWrecked || target.isIntangible) continue
                    val dx = target.x - r.x
                    val dz = target.z - r.z
                    val dSq = dx * dx + dz * dz
                    if (dSq < blastRadiusSq) {
                        val dist = sqrt(dSq).coerceAtLeast(0.4f)
                        val falloff = (1.15f - dist / (blastRadius * 1.15f)).coerceIn(0.45f, 1.0f)
                        val rxNorm = dx / dist
                        val rzNorm = dz / dist
                        val impulse = 22.5f * falloff
                        val hadShield = racers[j].shieldTimer > 0f
                        val res = applyDamage(
                            targetIndex = j,
                            amount = 26f * falloff,
                            attackerIndex = r.index,
                            lateralImpulse = 0f,
                            source = PowerUpType.BARGE,
                            impulseX = rxNorm * impulse,
                            impulseZ = rzNorm * impulse,
                            speedKeepFactor = 0.78f
                        )
                        if (!hadShield && !racers[j].isWrecked) {
                            val sideCross = smp.tx * rzNorm - smp.tz * rxNorm
                            val dirSignBarge = if (sideCross >= 0f) 1f else -1f
                            if (falloff >= 0.74f) {
                                // Close/strong Barge blast can flip the rival into the air!
                                triggerRollover(j, dirSignBarge, speedKeepFactor = 0.74f)
                            } else {
                                triggerSpin(j, dirSignBarge, duration = 0.42f, yawVel = 5.4f * falloff)
                            }
                        }
                        extraFans += res.first
                        extraWrecks += res.second
                        hitCars++
                    }
                }

                // Force-field eliminates armed mines, chasing missiles, active Bolts, and active Snowballs
                var clearedThreats = 0
                val projIt = projectiles.listIterator()
                while (projIt.hasNext()) {
                    val p = projIt.next()
                    if (p.ownerIndex == r.index) continue
                    val dx = p.x - r.x
                    val dz = p.z - r.z
                    if (dx * dx + dz * dz <= blastRadiusSq) {
                        spawnBurst(p.x, p.y, p.z, PowerUpType.BARGE.colorHex, 3.0f, BurstStyle.SHIELD_DEFLECT, 0.36f)
                        projIt.remove()
                        clearedThreats++
                        extraFans += 25
                    }
                }
                val mineIt = mines.listIterator()
                while (mineIt.hasNext()) {
                    val m = mineIt.next()
                    val dx = m.x - r.x
                    val dz = m.z - r.z
                    if (dx * dx + dz * dz <= blastRadiusSq) {
                        spawnBurst(m.x, m.y + 0.4f, m.z, PowerUpType.MINE.colorHex, 3.8f)
                        mineIt.remove()
                        clearedThreats++
                        extraFans += 25
                    }
                }
                val snowIt = shockDomes.listIterator()
                while (snowIt.hasNext()) {
                    val s = snowIt.next()
                    val dx = s.x - r.x
                    val dz = s.z - r.z
                    if (dx * dx + dz * dz <= blastRadiusSq) {
                        spawnBurst(s.x, s.y + 1.4f, s.z, PowerUpType.SNOWBALL.colorHex, 5.2f)
                        snowIt.remove()
                        clearedThreats++
                        extraFans += 25
                    }
                }

                if (r.isPlayer) {
                    when {
                        hitCars > 0 && clearedThreats > 0 ->
                            pushFeed("EMPURRÃO: $hitCars RIVAIS + $clearedThreats ATAQUES!", PowerUpType.BARGE.colorHex)
                        hitCars > 0 ->
                            pushFeed("EMPURRÃO ARREMESSOU $hitCars CARRO(S)!", PowerUpType.BARGE.colorHex)
                        clearedThreats > 0 ->
                            pushFeed("EMPURRÃO ANULOU $clearedThreats AMEAÇA(S)!", PowerUpType.BARGE.colorHex)
                    }
                }

                return r.copy(
                    slots = slots,
                    slotCharges = charges,
                    activeSlot = nextActive,
                    fansEarned = r.fansEarned + extraFans,
                    wrecksScored = r.wrecksScored + extraWrecks
                )
            }
            PowerUpType.SHUNT -> {
                val targetIdx = findNearestTarget(r, ahead = forward)
                if (r.isPlayer) onSoundCue(SoundCue.SHUNT_FIRE)
                val launchHeading = atan2(smp.tx * dirSign, smp.tz * dirSign)
                val spawnX = r.x + smp.tx * 3.5f * dirSign
                val spawnZ = r.z + smp.tz * 3.5f * dirSign
                spawnBurst(spawnX, r.y + 0.85f, spawnZ, PowerUpType.SHUNT.colorHex, 2.1f)
                projectiles.add(
                    ProjectileEntity(
                        id = nextEntityId++,
                        ownerIndex = r.index,
                        type = PowerUpType.SHUNT,
                        x = spawnX,
                        y = r.y + 0.9f,
                        z = spawnZ,
                        vx = smp.tx * 126f * dirSign,
                        vz = smp.tz * 126f * dirSign,
                        trackS = spline.wrapS(r.trackS + 4f * dirSign),
                        lateralOffset = r.lateralOffset,
                        forwardDirection = forward,
                        targetRacerIndex = targetIdx,
                        lifeTimer = 4.8f,
                        headingRad = launchHeading
                    )
                )
            }
            PowerUpType.BOLT -> {
                // 3-charge plasma bolt: each fire consumes 1 charge and fires 1 fast unbalancing Bolt
                if (r.isPlayer) onSoundCue(SoundCue.BOLT_FIRE)
                val targetIdx = findNearestTarget(r, ahead = forward)
                val boltHeading = atan2(smp.tx * dirSign, smp.tz * dirSign)
                val sOff = 4.2f * dirSign
                val pos = spline.worldPosition(spline.wrapS(r.trackS + sOff), r.lateralOffset, 0.85f)
                spawnBurst(pos[0], pos[1], pos[2], PowerUpType.BOLT.colorHex, 1.4f)
                projectiles.add(
                    ProjectileEntity(
                        id = nextEntityId++,
                        ownerIndex = r.index,
                        type = PowerUpType.BOLT,
                        x = pos[0],
                        y = pos[1],
                        z = pos[2],
                        vx = smp.tx * 152f * dirSign,
                        vz = smp.tz * 152f * dirSign,
                        trackS = spline.wrapS(r.trackS + sOff),
                        lateralOffset = r.lateralOffset,
                        forwardDirection = forward,
                        targetRacerIndex = targetIdx,
                        lifeTimer = 2.4f,
                        headingRad = boltHeading
                    )
                )
            }
            PowerUpType.MINE -> {
                if (r.isPlayer) onSoundCue(SoundCue.MINE_DROP)
                val mineS = spline.wrapS(r.trackS + if (forward) 48f else -5.5f)
                val pos = spline.worldPosition(mineS, r.lateralOffset, 0.25f)
                spawnBurst(pos[0], pos[1] + 0.4f, pos[2], PowerUpType.MINE.colorHex, 2.2f, BurstStyle.SHOCKWAVE_RING, 0.35f)
                mines.add(
                    MineTrap(
                        id = nextEntityId++,
                        ownerIndex = r.index,
                        x = pos[0],
                        y = pos[1],
                        z = pos[2],
                        trackS = mineS,
                        lateralOffset = r.lateralOffset,
                        lifeTimer = 18f
                    )
                )
            }
            PowerUpType.SNOWBALL -> {
                if (r.isPlayer) {
                    onSoundCue(SoundCue.SHOCK_CAST)
                    onHapticPulse(55)
                }
                // Car launches a blizzard energy column straight up into the sky
                spawnBurst(
                    x = r.x,
                    y = r.y + 0.5f,
                    z = r.z,
                    colorHex = PowerUpType.SNOWBALL.colorHex,
                    radius = 2.8f,
                    style = BurstStyle.BLIZZARD_BEAM,
                    maxAge = 1.05f
                )
                spawnBurst(
                    x = r.x,
                    y = r.y + 0.35f,
                    z = r.z,
                    colorHex = 0xFFFFFFFF.toInt(),
                    radius = 4.5f,
                    style = BurstStyle.SHOCKWAVE_RING,
                    maxAge = 0.55f
                )

                // Spawn 3 to 5 giant snowballs a few meters ahead of the 1st-place racer (~10s lifetime)
                val leader = racers.firstOrNull { it.rank == 1 && !it.isWrecked }
                    ?: racers.filter { !it.isWrecked }.minByOrNull { it.rank }
                    ?: r
                val count = Random.nextInt(3, 6)
                val baseS = leader.trackS + 34f
                val lanePool = listOf(-8.0f, -4.0f, 0f, 4.0f, 8.0f).shuffled()
                for (idx in 0 until count) {
                    val lat = lanePool[idx]
                    val ballS = spline.wrapS(baseS + idx * 11.5f)
                    val pos = spline.worldPosition(ballS, lat, 0f)
                    spawnBurst(pos[0], pos[1] + 0.4f, pos[2], PowerUpType.SNOWBALL.colorHex, 5.2f, BurstStyle.SHOCKWAVE_RING, 0.70f)
                    shockDomes.add(
                        ShockDome(
                            id = nextEntityId++,
                            ownerIndex = r.index,
                            x = pos[0],
                            y = pos[1],
                            z = pos[2],
                            trackS = ballS,
                            lateralOffset = lat,
                            radius = 3.8f,
                            lifeTimer = 10.0f,
                            maxLife = 10.0f
                        )
                    )
                }
                if (r.isPlayer) {
                    pushFeed("NEVASCA! $count BOLAS DE NEVE À FRENTE DO LÍDER!", PowerUpType.SNOWBALL.colorHex)
                }
            }
        }
        return r.copy(slots = slots, slotCharges = charges, activeSlot = nextActive)
    }

    /**
     * Horizon Chase-inspired 2D SAT Oriented Bounding Box (OBB) collision solver.
     * Matches true chassis footprint (4.76m x 2.22m) across 2 passes so bumpers, rear ends,
     * and fender corners never sink or clip inside another car.
     */
    private fun resolveCarCollisions() {
        val halfLength = 2.38f
        val halfWidth = 1.11f
        val broadRadiusSq = 5.4f * 5.4f
        val wallLimit = track.roadHalfWidth + 1.05f

        for (pass in 0..1) {
            for (i in 0 until racers.size) {
                if (racers[i].isWrecked || racers[i].isIntangible) continue
                for (j in i + 1 until racers.size) {
                    val a = racers[i]
                    if (a.isWrecked || a.isIntangible) continue
                    val b = racers[j]
                    if (b.isWrecked || b.isIntangible) continue

                    val dx = b.x - a.x
                    val dz = b.z - a.z
                    if (dx * dx + dz * dz > broadRadiusSq) continue

                    if (!computeObbSat(a, b, halfLength, halfWidth, satScratch)) continue
                    val nx = satScratch[0]
                    val nz = satScratch[1]
                    val penetration = satScratch[2]

                    // Armor-weighted mass split (heavier armor holds ground better)
                    val massA = (if (a.car.category == CarCategory.B) 1480f else 1360f) + a.car.armor * 3f
                    val massB = (if (b.car.category == CarCategory.B) 1480f else 1360f) + b.car.armor * 3f
                    val invA = 1f / massA
                    val invB = 1f / massB
                    val invSum = invA + invB
                    val shareA = invA / invSum
                    val shareB = invB / invSum

                    // 100% positional separation along Minimum Translation Vector (zero body sinking!)
                    var ax = a.x - nx * (penetration * shareA)
                    var az = a.z - nz * (penetration * shareA)
                    var bx = b.x + nx * (penetration * shareB)
                    var bz = b.z + nz * (penetration * shareB)

                    // Clamp inside guardrails so pack collisions cannot force a car outside walls
                    val projA = spline.projectPoint(ax, az, a.trackS)
                    var aLat = projA.lateral
                    var aY = projA.surfaceY
                    if (abs(aLat) > wallLimit) {
                        val excA = aLat - aLat.coerceIn(-wallLimit, wallLimit)
                        ax -= projA.rx * excA
                        az -= projA.rz * excA
                        aLat = aLat.coerceIn(-wallLimit, wallLimit)
                        aY = projA.centerY + projA.ry * aLat
                    }
                    val projB = spline.projectPoint(bx, bz, b.trackS)
                    var bLat = projB.lateral
                    var bY = projB.surfaceY
                    if (abs(bLat) > wallLimit) {
                        val excB = bLat - bLat.coerceIn(-wallLimit, wallLimit)
                        bx -= projB.rx * excB
                        bz -= projB.rz * excB
                        bLat = bLat.coerceIn(-wallLimit, wallLimit)
                        bY = projB.centerY + projB.ry * bLat
                    }

                    var avx = a.vx
                    var avz = a.vz
                    var bvx = b.vx
                    var bvz = b.vz
                    var aSpin = a.spinTimer
                    var bSpin = b.spinTimer
                    var aYawRate = a.yawRate
                    var bYawRate = b.yawRate
                    var aRollover = a.rolloverTimer
                    var bRollover = b.rolloverTimer
                    var aRolloverDir = a.rolloverDir
                    var bRolloverDir = b.rolloverDir

                    // Apply Horizon Chase momentum, rear speed transfer, side-spin, and extreme rollover only on pass 0
                    if (pass == 0) {
                        val aFwdX = sin(a.headingRad); val aFwdZ = cos(a.headingRad)
                        val bFwdX = sin(b.headingRad); val bFwdZ = cos(b.headingRad)
                        val relVn = (bvx - avx) * nx + (bvz - avz) * nz
                        val isFrontRear = maxOf(abs(aFwdX * nx + aFwdZ * nz), abs(bFwdX * nx + bFwdZ * nz)) > 0.65f

                        if (relVn < 0f) {
                            val closingSpeed = -relVn
                            val restitution = if (isFrontRear) 0.40f else 0.50f
                            val jScalar = -(1f + restitution) * relVn / invSum
                            avx -= jScalar * invA * nx
                            avz -= jScalar * invA * nz
                            bvx += jScalar * invB * nx
                            bvz += jScalar * invB * nz

                            if (isFrontRear) {
                                // Horizon Chase rear-ender: trailing car loses substantial speed & transfers a share forward to front car
                                val aIsRear = (aFwdX * nx + aFwdZ * nz) > 0f
                                if (aIsRear) {
                                    val rSpd = sqrt(avx * avx + avz * avz)
                                    val lossFrac = (0.32f + (closingSpeed / 40f).coerceIn(0f, 0.20f))
                                    val lost = (rSpd * lossFrac).coerceIn(minOf(rSpd, 4.5f), 25f)
                                    if (rSpd > 0.5f) {
                                        val keepScale = ((rSpd - lost).coerceAtLeast(8f)) / rSpd
                                        avx *= keepScale
                                        avz *= keepScale
                                    }
                                    val transfer = lost * 0.50f
                                    val fSpdBefore = sqrt(bvx * bvx + bvz * bvz)
                                    bvx += nx * transfer
                                    bvz += nz * transfer
                                    val fSpdAfter = sqrt(bvx * bvx + bvz * bvz)
                                    val maxBoosted = maxOf(fSpdBefore, 66f)
                                    if (fSpdAfter > maxBoosted && fSpdAfter > 0.1f) {
                                        val cap = maxBoosted / fSpdAfter
                                        bvx *= cap
                                        bvz *= cap
                                    }
                                    if (closingSpeed > 25.5f) {
                                        bRollover = 0.85f
                                        bRolloverDir = if ((aFwdX * nz - aFwdZ * nx) >= 0f) 1f else -1f
                                    }
                                } else {
                                    val rSpd = sqrt(bvx * bvx + bvz * bvz)
                                    val lossFrac = (0.32f + (closingSpeed / 40f).coerceIn(0f, 0.20f))
                                    val lost = (rSpd * lossFrac).coerceIn(minOf(rSpd, 4.5f), 25f)
                                    if (rSpd > 0.5f) {
                                        val keepScale = ((rSpd - lost).coerceAtLeast(8f)) / rSpd
                                        bvx *= keepScale
                                        bvz *= keepScale
                                    }
                                    val transfer = lost * 0.50f
                                    val fSpdBefore = sqrt(avx * avx + avz * avz)
                                    avx -= nx * transfer
                                    avz -= nz * transfer
                                    val fSpdAfter = sqrt(avx * avx + avz * avz)
                                    val maxBoosted = maxOf(fSpdBefore, 66f)
                                    if (fSpdAfter > maxBoosted && fSpdAfter > 0.1f) {
                                        val cap = maxBoosted / fSpdAfter
                                        avx *= cap
                                        avz *= cap
                                    }
                                    if (closingSpeed > 25.5f) {
                                        aRollover = 0.85f
                                        aRolloverDir = if ((bFwdX * (-nz) - bFwdZ * (-nx)) >= 0f) 1f else -1f
                                    }
                                }
                            } else {
                                // Side collision: light rub keeps racing flow; heavy slam spins; extreme slam flips!
                                val hitSignB = if ((bFwdX * nz - bFwdZ * nx) >= 0f) 1f else -1f
                                val hitSignA = -hitSignB
                                when {
                                    closingSpeed > 19.5f -> {
                                        // Extremely strong collision -> rollover flip (car drops back upright + 1.5s intangible!)
                                        val bTakesFlip = shareB >= shareA || (avx * nx + avz * nz) > -(bvx * nx + bvz * nz)
                                        if (bTakesFlip) {
                                            bRollover = 0.85f
                                            bRolloverDir = hitSignB
                                            bvx *= 0.72f; bvz *= 0.72f
                                        } else {
                                            aRollover = 0.85f
                                            aRolloverDir = hitSignA
                                            avx *= 0.72f; avz *= 0.72f
                                        }
                                        if (closingSpeed > 24.5f) {
                                            // Colossal mutual crash flips both
                                            aRollover = 0.85f; aRolloverDir = hitSignA
                                            bRollover = 0.85f; bRolloverDir = hitSignB
                                        }
                                    }
                                    closingSpeed > 9.5f -> {
                                        // Strong side hit -> spins the struck/lighter car
                                        val spinDur = (0.45f + (closingSpeed - 9.5f) * 0.04f).coerceAtMost(0.85f)
                                        val spinRate = 6.8f + (closingSpeed - 9.5f) * 0.45f
                                        val bImpact = (avx * nx + avz * nz) > -(bvx * nx + bvz * nz)
                                        if (bImpact) {
                                            bSpin = maxOf(bSpin, spinDur)
                                            bYawRate = hitSignB * spinRate
                                            bvx *= 0.84f; bvz *= 0.84f
                                            avx *= 0.94f; avz *= 0.94f
                                        } else {
                                            aSpin = maxOf(aSpin, spinDur)
                                            aYawRate = hitSignA * spinRate
                                            avx *= 0.84f; avz *= 0.84f
                                            bvx *= 0.94f; bvz *= 0.94f
                                        }
                                    }
                                    else -> {
                                        // Clean light side-by-side rub: preserve Horizon Chase racing flow
                                        avx *= 0.982f; avz *= 0.982f
                                        bvx *= 0.982f; bvz *= 0.982f
                                    }
                                }
                            }

                            if (closingSpeed > 4.5f) {
                                val cx = (ax + bx) * 0.5f - nx * (halfWidth * 0.1f)
                                val cz = (az + bz) * 0.5f - nz * (halfWidth * 0.1f)
                                val cy = (aY + bY) * 0.5f + 0.55f
                                spawnBurst(cx, cy, cz, 0xFFFFB800.toInt(), if (closingSpeed > 15f) 3.4f else 1.7f)
                                if (a.isPlayer || b.isPlayer) {
                                    onHapticPulse(if (closingSpeed > 15f) 75 else if (isFrontRear) 42 else 22)
                                    triggerCameraShake(1, if (closingSpeed > 15f) 0.65f else if (isFrontRear) 0.30f else 0.16f)
                                }
                            }
                        } else if (!isFrontRear && penetration > 0.02f) {
                            // Gentle sideways pop prevents two cars sticking glued door-to-door
                            avx -= nx * (1.8f * shareA)
                            avz -= nz * (1.8f * shareA)
                            bvx += nx * (1.8f * shareB)
                            bvz += nz * (1.8f * shareB)
                        }
                    }

                    racers[i] = a.copy(
                        x = ax, y = aY, z = az,
                        vx = avx, vz = avz,
                        yawRate = aYawRate,
                        spinTimer = aSpin,
                        rolloverTimer = aRollover,
                        rolloverDuration = if (aRollover > 0f) 0.85f else a.rolloverDuration,
                        rolloverDir = aRolloverDir,
                        speedMps = sqrt(avx * avx + avz * avz),
                        speedKmh = sqrt(avx * avx + avz * avz) * 3.6f,
                        trackS = projA.s,
                        lateralOffset = aLat
                    )
                    racers[j] = b.copy(
                        x = bx, y = bY, z = bz,
                        vx = bvx, vz = bvz,
                        yawRate = bYawRate,
                        spinTimer = bSpin,
                        rolloverTimer = bRollover,
                        rolloverDuration = if (bRollover > 0f) 0.85f else b.rolloverDuration,
                        rolloverDir = bRolloverDir,
                        speedMps = sqrt(bvx * bvx + bvz * bvz),
                        speedKmh = sqrt(bvx * bvx + bvz * bvz) * 3.6f,
                        trackS = projB.s,
                        lateralOffset = bLat
                    )
                }
            }
        }
    }

    private fun computeObbSat(
        a: RacerState,
        b: RacerState,
        halfL: Float,
        halfW: Float,
        out: FloatArray
    ): Boolean {
        val afx = sin(a.headingRad); val afz = cos(a.headingRad)
        val arx = -afz; val arz = afx
        val bfx = sin(b.headingRad); val bfz = cos(b.headingRad)
        val brx = -bfz; val brz = bfx

        val dx = b.x - a.x
        val dz = b.z - a.z

        var minPen = Float.MAX_VALUE
        var minNx = 0f
        var minNz = 1f

        // Test 4 separating axes: aFwd, aRight, bFwd, bRight
        for (axisIdx in 0 until 4) {
            val ux: Float
            val uz: Float
            when (axisIdx) {
                0 -> { ux = afx; uz = afz }
                1 -> { ux = arx; uz = arz }
                2 -> { ux = bfx; uz = bfz }
                else -> { ux = brx; uz = brz }
            }
            val rA = halfL * abs(afx * ux + afz * uz) + halfW * abs(arx * ux + arz * uz)
            val rB = halfL * abs(bfx * ux + bfz * uz) + halfW * abs(brx * ux + brz * uz)
            val centerProj = dx * ux + dz * uz
            val pen = (rA + rB) - abs(centerProj)
            if (pen <= 0f) return false
            if (pen < minPen) {
                minPen = pen
                if (centerProj >= 0f) {
                    minNx = ux; minNz = uz
                } else {
                    minNx = -ux; minNz = -uz
                }
            }
        }

        out[0] = minNx
        out[1] = minNz
        out[2] = minPen
        return true
    }

    private fun checkOrbPickups() {
        for (rIdx in racers.indices) {
            val r = racers[rIdx]
            if (r.isWrecked) continue
            for (oIdx in orbs.indices) {
                val orb = orbs[oIdx]
                if (orb.respawnTimer > 0f) continue
                val dx = r.x - orb.x
                val dz = r.z - orb.z
                if (dx * dx + dz * dz < 11.5f) {
                    val slots = r.slots.toMutableList()
                    val charges = r.slotCharges.toMutableList()
                    val emptyIdx = slots.indexOfFirst { it == null }
                    if (emptyIdx != -1) {
                        slots[emptyIdx] = orb.type
                        charges[emptyIdx] = if (orb.type == PowerUpType.BOLT) 3 else 1
                        val newActive = if (r.activePowerUp == null) emptyIdx else r.activeSlot
                        racers[rIdx] = r.copy(
                            slots = slots,
                            slotCharges = charges,
                            activeSlot = newActive,
                            fansEarned = r.fansEarned + if (r.isPlayer) 20 else 0
                        )
                        orbs[oIdx] = orb.copy(respawnTimer = 6.5f)
                        if (r.isPlayer) onSoundCue(SoundCue.ORB_PICKUP)
                        spawnBurst(orb.x, orb.y, orb.z, orb.type.colorHex, 2.4f)
                    }
                }
            }
        }
    }

    private fun updateProjectiles(dt: Float) {
        val iterator = projectiles.listIterator()
        while (iterator.hasNext()) {
            var p = iterator.next()
            val rem = p.lifeTimer - dt
            if (rem <= 0f) {
                iterator.remove()
                continue
            }

            val dirSign = if (p.forwardDirection) 1f else -1f
            val speed = if (p.type == PowerUpType.SHUNT) 128f else 152f
            val nextS = spline.wrapS(p.trackS + speed * dirSign * dt)
            var nextLat = p.lateralOffset
            var targetIdx = p.targetRacerIndex

            if (p.type == PowerUpType.SHUNT) {
                if (targetIdx !in racers.indices || racers[targetIdx].isWrecked || targetIdx == p.ownerIndex) {
                    // Dynamic re-acquisition near missile's current track position
                    var bestD = 140f
                    targetIdx = -1
                    for (cand in racers) {
                        if (cand.index == p.ownerIndex || cand.isWrecked) continue
                        val d = if (p.forwardDirection) forwardDistanceS(nextS, cand.trackS) else forwardDistanceS(cand.trackS, nextS)
                        if (d in 1f..bestD) {
                            bestD = d
                            targetIdx = cand.index
                        }
                    }
                }
                if (targetIdx in racers.indices) {
                    val target = racers[targetIdx]
                    if (!target.isWrecked) {
                        val latDiff = target.lateralOffset - nextLat
                        nextLat += latDiff.coerceIn(-28f * dt, 28f * dt)
                    }
                }
            } else if (p.type == PowerUpType.BOLT && targetIdx in racers.indices) {
                // Subtle Bolt lane convergence toward locked target within a tight corridor
                val target = racers[targetIdx]
                if (!target.isWrecked) {
                    val latDiff = target.lateralOffset - nextLat
                    if (abs(latDiff) < 5.5f) {
                        nextLat += latDiff.coerceIn(-7.5f * dt, 7.5f * dt)
                    }
                }
            }

            val pos = spline.worldPosition(nextS, nextLat, 0.85f)
            val dxStep = pos[0] - p.x
            val dzStep = pos[2] - p.z
            val nextHeading = if (dxStep * dxStep + dzStep * dzStep > 0.0001f) atan2(dxStep, dzStep) else p.headingRad

            if (p.type == PowerUpType.SHUNT && (p.lifeTimer * 14f).toInt() != (rem * 14f).toInt()) {
                spawnBurst(p.x, p.y, p.z, PowerUpType.SHUNT.colorHex, 1.15f, BurstStyle.EXPLOSION, 0.24f)
            }

            p = p.copy(
                x = pos[0],
                y = pos[1],
                z = pos[2],
                trackS = nextS,
                lateralOffset = nextLat,
                targetRacerIndex = targetIdx,
                lifeTimer = rem,
                headingRad = nextHeading
            )

            // 1. Active projectiles (SHUNT & BOLT) collide with Mines and annul each other!
            var hit = false
            val mineIt = mines.listIterator()
            while (mineIt.hasNext()) {
                val m = mineIt.next()
                val mdx = m.x - p.x
                val mdz = m.z - p.z
                if (mdx * mdx + mdz * mdz < 16.5f) {
                    spawnBurst(m.x, m.y + 0.5f, m.z, PowerUpType.MINE.colorHex, 4.4f)
                    spawnBurst(m.x, m.y + 0.3f, m.z, p.type.colorHex, 4.8f, BurstStyle.SHOCKWAVE_RING, 0.40f)
                    mineIt.remove()
                    if (p.ownerIndex in racers.indices) {
                        val owner = racers[p.ownerIndex]
                        racers[p.ownerIndex] = owner.copy(fansEarned = owner.fansEarned + 30)
                    }
                    hit = true
                    break
                }
            }

            // 2. Active projectiles (SHUNT & BOLT) collide with Snowballs in action and annul each other!
            if (!hit) {
                val snowIt = shockDomes.listIterator()
                while (snowIt.hasNext()) {
                    val sd = snowIt.next()
                    val sdx = sd.x - p.x
                    val sdz = sd.z - p.z
                    val hitRad = sd.radius + 1.1f
                    if (sdx * sdx + sdz * sdz < hitRad * hitRad) {
                        spawnBurst(sd.x, sd.y + 1.4f, sd.z, PowerUpType.SNOWBALL.colorHex, 5.2f)
                        spawnBurst(p.x, p.y, p.z, p.type.colorHex, 4.5f, BurstStyle.SHOCKWAVE_RING, 0.40f)
                        snowIt.remove()
                        hit = true
                        break
                    }
                }
            }

            // 3. Projectile vs Racer hit (with 3-charge cumulative Bolt unbalance + light speed loss)
            if (!hit) {
                for (rIdx in racers.indices) {
                    if (rIdx == p.ownerIndex) continue
                    val target = racers[rIdx]
                    if (target.isWrecked || target.isIntangible) continue
                    val dx = target.x - p.x
                    val dz = target.z - p.z
                    if (dx * dx + dz * dz < 11.5f) {
                        val isShunt = p.type == PowerUpType.SHUNT
                        val knockDir = if (target.lateralOffset >= p.lateralOffset) 1f else -1f
                        if (isShunt) {
                            val res = applyDamage(
                                targetIndex = rIdx,
                                amount = 40f,
                                attackerIndex = p.ownerIndex,
                                lateralImpulse = knockDir * 12.5f,
                                source = PowerUpType.SHUNT,
                                speedKeepFactor = 0.70f
                            )
                            spawnBurst(p.x, p.y, p.z, PowerUpType.SHUNT.colorHex, 6.2f, BurstStyle.SHOCKWAVE_RING, 0.42f)
                            if (p.ownerIndex in racers.indices) {
                                val owner = racers[p.ownerIndex]
                                racers[p.ownerIndex] = owner.copy(
                                    fansEarned = owner.fansEarned + res.first,
                                    wrecksScored = owner.wrecksScored + res.second
                                )
                            }
                        } else {
                            // BOLT: very low speed loss on 1 hit, cumulative speed drop + unbalancing across 3 hits!
                            val hadShield = target.shieldTimer > 0f
                            val nextStacks = if (hadShield) 0 else (target.boltUnbalanceStacks + 1).coerceAtMost(3)
                            val boltKeep = when (nextStacks) {
                                1 -> 0.93f
                                2 -> 0.90f
                                else -> 0.87f
                            }
                            val res = applyDamage(
                                targetIndex = rIdx,
                                amount = 10f + nextStacks * 3f,
                                attackerIndex = p.ownerIndex,
                                lateralImpulse = knockDir * (3.2f + nextStacks * 2.1f),
                                source = PowerUpType.BOLT,
                                speedKeepFactor = boltKeep
                            )
                            if (!hadShield && !racers[rIdx].isWrecked) {
                                val hitRacer = racers[rIdx]
                                val addedStun = (hitRacer.stunTimer + 0.30f + nextStacks * 0.14f).coerceAtMost(1.8f)
                                val addedSpin = if (nextStacks >= 2) maxOf(hitRacer.spinTimer, 0.25f + (nextStacks - 2) * 0.35f) else hitRacer.spinTimer
                                val yawKick = knockDir * (2.0f + nextStacks * 1.4f)
                                racers[rIdx] = hitRacer.copy(
                                    boltUnbalanceStacks = nextStacks,
                                    boltStackDecayTimer = 1.85f,
                                    stunTimer = addedStun,
                                    spinTimer = addedSpin,
                                    yawRate = hitRacer.yawRate + yawKick
                                )
                            }
                            if (p.ownerIndex in racers.indices) {
                                val owner = racers[p.ownerIndex]
                                racers[p.ownerIndex] = owner.copy(
                                    fansEarned = owner.fansEarned + res.first,
                                    wrecksScored = owner.wrecksScored + res.second
                                )
                            }
                        }
                        hit = true
                        break
                    }
                }
            }

            if (hit) iterator.remove() else iterator.set(p)
        }

        // 4. Projectile vs Projectile mid-air collision & annulment (different owners)
        val annulledIds = mutableSetOf<Int>()
        for (i in 0 until projectiles.size) {
            val a = projectiles[i]
            if (a.id in annulledIds) continue
            for (j in i + 1 until projectiles.size) {
                val b = projectiles[j]
                if (b.id in annulledIds || a.ownerIndex == b.ownerIndex) continue
                val dx = a.x - b.x
                val dz = a.z - b.z
                if (dx * dx + dz * dz < 10.24f) {
                    val mx = (a.x + b.x) * 0.5f
                    val my = (a.y + b.y) * 0.5f
                    val mz = (a.z + b.z) * 0.5f
                    spawnBurst(mx, my, mz, 0xFFFFFFFF.toInt(), 3.6f, BurstStyle.SHOCKWAVE_RING, 0.38f)
                    spawnBurst(mx, my, mz, a.type.colorHex, 2.8f)
                    annulledIds.add(a.id)
                    annulledIds.add(b.id)
                    break
                }
            }
        }
        if (annulledIds.isNotEmpty()) {
            projectiles.removeAll { it.id in annulledIds }
        }
    }

    private fun updateMines(dt: Float) {
        val iterator = mines.listIterator()
        val triggerSq = 3.6f * 3.6f
        val blastRadius = 4.8f
        val blastSq = blastRadius * blastRadius
        while (iterator.hasNext()) {
            val m = iterator.next()
            val rem = m.lifeTimer - dt
            if (rem <= 0f) {
                iterator.remove()
                continue
            }
            var triggered = false
            for (rIdx in racers.indices) {
                val target = racers[rIdx]
                if (target.isWrecked || target.isIntangible) continue
                if (rIdx == m.ownerIndex && rem > 16.5f) continue
                val dx = target.x - m.x
                val dz = target.z - m.z
                if (dx * dx + dz * dz < triggerSq) {
                    triggered = true
                    break
                }
            }
            if (triggered) {
                // Light-to-medium explosion, physical impact, slight speed loss
                spawnBurst(m.x, m.y + 0.55f, m.z, PowerUpType.MINE.colorHex, 4.6f)
                spawnBurst(m.x, m.y + 0.25f, m.z, 0xFFFF5500.toInt(), blastRadius + 0.6f, BurstStyle.SHOCKWAVE_RING, 0.42f)
                var totalFans = 0
                var totalWrecks = 0
                for (rIdx in racers.indices) {
                    val target = racers[rIdx]
                    if (target.isWrecked || target.isIntangible) continue
                    val dx = target.x - m.x
                    val dz = target.z - m.z
                    val dSq = dx * dx + dz * dz
                    if (dSq < blastSq) {
                        val dist = sqrt(dSq).coerceAtLeast(0.4f)
                        val rxNorm = dx / dist
                        val rzNorm = dz / dist
                        val hadShield = target.shieldTimer > 0f
                        val res = applyDamage(
                            targetIndex = rIdx,
                            amount = 24f,
                            attackerIndex = m.ownerIndex,
                            lateralImpulse = 0f,
                            source = PowerUpType.MINE,
                            impulseX = rxNorm * 9.0f,
                            impulseZ = rzNorm * 9.0f,
                            speedKeepFactor = 0.80f
                        )
                        if (!hadShield && !racers[rIdx].isWrecked) {
                            val joltSign = if (target.lateralOffset >= m.lateralOffset) 1f else -1f
                            triggerSpin(rIdx, joltSign, duration = 0.22f, yawVel = 3.2f)
                        }
                        totalFans += res.first
                        totalWrecks += res.second
                    }
                }
                if (m.ownerIndex in racers.indices) {
                    val owner = racers[m.ownerIndex]
                    racers[m.ownerIndex] = owner.copy(
                        fansEarned = owner.fansEarned + totalFans,
                        wrecksScored = owner.wrecksScored + totalWrecks
                    )
                }
                iterator.remove()
            } else {
                iterator.set(m.copy(lifeTimer = rem))
            }
        }
    }

    private fun updateShockDomes(dt: Float) {
        val iterator = shockDomes.listIterator()
        while (iterator.hasNext()) {
            val d = iterator.next()
            val rem = d.lifeTimer - dt
            if (rem <= 0f) {
                spawnBurst(d.x, d.y + 1.6f, d.z, 0xFFE0F7FA.toInt(), 3.8f)
                iterator.remove()
                continue
            }
            if ((d.lifeTimer * 2.2f).toInt() != (rem * 2.2f).toInt()) {
                spawnBurst(d.x, d.y + 1.6f, d.z, PowerUpType.SNOWBALL.colorHex, d.radius * 0.9f, BurstStyle.ELECTRIC_ZAP, 0.36f)
            }
            var shattered = false

            // Snowball vs Mine collision -> both annul each other!
            val mineIt = mines.listIterator()
            while (mineIt.hasNext()) {
                val m = mineIt.next()
                val mdx = m.x - d.x
                val mdz = m.z - d.z
                val rad = d.radius + 1.1f
                if (mdx * mdx + mdz * mdz < rad * rad) {
                    spawnBurst(d.x, d.y + 1.2f, d.z, PowerUpType.SNOWBALL.colorHex, 5.2f)
                    spawnBurst(m.x, m.y + 0.5f, m.z, PowerUpType.MINE.colorHex, 4.4f, BurstStyle.SHOCKWAVE_RING, 0.42f)
                    mineIt.remove()
                    shattered = true
                    break
                }
            }

            if (!shattered) {
                for (rIdx in racers.indices) {
                    if (rIdx == d.ownerIndex) continue
                    val target = racers[rIdx]
                    if (target.isWrecked || target.isIntangible) continue
                    val dx = target.x - d.x
                    val dz = target.z - d.z
                    val dSq = dx * dx + dz * dz
                    if (dSq < d.radius * d.radius) {
                        val dist = sqrt(dSq).coerceAtLeast(0.4f)
                        val res = applyDamage(
                            targetIndex = rIdx,
                            amount = 24f,
                            attackerIndex = d.ownerIndex,
                            lateralImpulse = 0f,
                            source = PowerUpType.SNOWBALL,
                            impulseX = (dx / dist) * 10f,
                            impulseZ = (dz / dist) * 10f
                        )
                        if (!racers[rIdx].isWrecked && racers[rIdx].shieldTimer <= 0f) {
                            racers[rIdx] = racers[rIdx].copy(stunTimer = 2.2f)
                            spawnBurst(target.x, target.y + 1.5f, target.z, 0xFFFFFFFF.toInt(), 5.4f)
                            spawnBurst(d.x, d.y + 0.5f, d.z, PowerUpType.SNOWBALL.colorHex, 6.0f, BurstStyle.SHOCKWAVE_RING, 0.50f)
                        }
                        if (d.ownerIndex in racers.indices) {
                            val owner = racers[d.ownerIndex]
                            racers[d.ownerIndex] = owner.copy(
                                fansEarned = owner.fansEarned + res.first,
                                wrecksScored = owner.wrecksScored + res.second
                            )
                        }
                        shattered = true
                        break
                    }
                }
            }
            if (shattered) iterator.remove() else iterator.set(d.copy(lifeTimer = rem))
        }
    }

    private fun updateParticles(dt: Float) {
        val iterator = bursts.listIterator()
        while (iterator.hasNext()) {
            val b = iterator.next()
            val nextAge = b.age + dt
            if (nextAge >= b.maxAge) iterator.remove() else iterator.set(b.copy(age = nextAge))
        }
    }

    private fun triggerRollover(racerIndex: Int, dir: Float, speedKeepFactor: Float = 0.72f) {
        if (racerIndex !in racers.indices) return
        val r = racers[racerIndex]
        if (r.isWrecked || r.isIntangible) return
        val newVx = r.vx * speedKeepFactor
        val newVz = r.vz * speedKeepFactor
        val newSpd = sqrt(newVx * newVx + newVz * newVz)
        racers[racerIndex] = r.copy(
            rolloverTimer = 0.85f,
            rolloverDuration = 0.85f,
            rolloverDir = if (dir >= 0f) 1f else -1f,
            spinTimer = 0f,
            vx = newVx,
            vz = newVz,
            speedMps = newSpd,
            speedKmh = newSpd * 3.6f
        )
        spawnBurst(r.x, r.y + 0.8f, r.z, 0xFFFFB800.toInt(), 3.6f)
    }

    private fun triggerSpin(racerIndex: Int, yawSign: Float, duration: Float, yawVel: Float) {
        if (racerIndex !in racers.indices) return
        val r = racers[racerIndex]
        if (r.isWrecked || r.isIntangible) return
        racers[racerIndex] = r.copy(
            spinTimer = maxOf(r.spinTimer, duration),
            yawRate = yawSign * yawVel
        )
    }

    private fun applyDamage(
        targetIndex: Int,
        amount: Float,
        attackerIndex: Int,
        lateralImpulse: Float,
        source: PowerUpType,
        impulseX: Float = 0f,
        impulseZ: Float = 0f,
        speedKeepFactor: Float = 0.72f
    ): Pair<Int, Int> {
        val target = racers[targetIndex]
        if (target.isWrecked || target.isIntangible) return 0 to 0

        if (target.shieldTimer > 0f) {
            racers[targetIndex] = target.copy(
                shieldTimer = 0f,
                hitFlashTimer = 0.25f,
                fansEarned = target.fansEarned + if (target.isPlayer) 40 else 0
            )
            spawnBurst(target.x, target.y + 0.9f, target.z, PowerUpType.SHIELD.colorHex, 4.8f, BurstStyle.SHIELD_DEFLECT, 0.48f)
            if (target.isPlayer) {
                onSoundCue(SoundCue.SHIELD_ON)
                pushFeed("ESCUDO BLOQUEOU ${source.title}!", PowerUpType.SHIELD.colorHex)
            }
            return 25 to 0
        }

        val newHp = (target.health - amount).coerceAtLeast(0f)
        val wrecked = newHp <= 0f
        spawnBurst(target.x, target.y + 1f, target.z, source.colorHex, if (wrecked) 7.8f else 4.4f)
        if (wrecked) {
            spawnBurst(target.x, target.y + 0.4f, target.z, 0xFFFF9100.toInt(), 9.2f, BurstStyle.SHOCKWAVE_RING, 0.55f)
        }

        if (target.isPlayer) {
            onSoundCue(if (wrecked) SoundCue.CAR_WRECK else SoundCue.HIT_IMPACT)
            onHapticPulse(if (wrecked) 130 else 65)
            triggerCameraShake(target.playerNumber, if (wrecked) 1.0f else 0.55f)
        } else if (attackerIndex in racers.indices && racers[attackerIndex].isPlayer) {
            onSoundCue(if (wrecked) SoundCue.CAR_WRECK else SoundCue.HIT_IMPACT)
            if (wrecked) {
                val attacker = racers[attackerIndex]
                pushFeed("${attacker.name} NOCAUTEOU ${target.name}!", source.colorHex)
            }
        }

        val smp = spline.sampleAt(target.trackS)
        val speedScale = if (wrecked) 0.22f else speedKeepFactor
        val newVx = target.vx * speedScale + smp.rx * lateralImpulse + impulseX
        val newVz = target.vz * speedScale + smp.rz * lateralImpulse + impulseZ

        racers[targetIndex] = target.copy(
            health = newHp,
            hitFlashTimer = 0.35f,
            vx = newVx,
            vz = newVz,
            speedMps = sqrt(newVx * newVx + newVz * newVz),
            speedKmh = sqrt(newVx * newVx + newVz * newVz) * 3.6f,
            wreckRespawnTimer = if (wrecked) 2.2f else 0f
        )

        return (if (wrecked) 180 else 65) to (if (wrecked) 1 else 0)
    }

    private fun computeAiInput(r: RacerState, dt: Float): PlayerInputState {
        var nextLane = r.aiTargetLane
        var decTimer = r.aiDecisionTimer - dt
        if (decTimer <= 0f) {
            decTimer = 0.85f + Random.nextFloat() * 0.65f
            val hasOpenSlot = r.slots.any { it == null }
            var aheadOrb: PowerUpOrb? = null
            if (hasOpenSlot) {
                var bestOrbDist = 95f
                for (oIdx in orbs.indices) {
                    val o = orbs[oIdx]
                    if (o.respawnTimer > 0f) continue
                    val d = forwardDistanceS(r.trackS, o.trackS)
                    if (d < bestOrbDist) {
                        bestOrbDist = d
                        aheadOrb = o
                    }
                }
            }

            val dangerMine = mines.firstOrNull {
                val d = forwardDistanceS(r.trackS, it.trackS)
                d in 3f..55f && abs(it.lateralOffset - r.lateralOffset) < 3.6f
            }
            nextLane = when {
                dangerMine != null -> if (dangerMine.lateralOffset > 0f) -6f else 6f
                aheadOrb != null -> aheadOrb.lateralOffset
                else -> (Random.nextFloat() * 2f - 1f) * (track.roadHalfWidth * 0.45f)
            }
            racers[r.index] = r.copy(aiTargetLane = nextLane, aiDecisionTimer = decTimer)
        }

        // Lookahead pure-pursuit steering using real vehicle heading
        val lookDist = (18f + r.speedMps * 0.55f).coerceIn(20f, 52f)
        val targetPos = spline.worldPosition(spline.wrapS(r.trackS + lookDist), nextLane, 0f)
        val desiredHeading = atan2(targetPos[0] - r.x, targetPos[2] - r.z)
        val headingErr = wrapAngle(desiredHeading - r.headingRad)
        // Positive steer turns right (decreasing headingRad)
        val steer = (-headingErr * 2.35f).coerceIn(-1f, 1f)

        val aheadSample = spline.sampleAt(spline.wrapS(r.trackS + 32f))
        val shouldBrakeCorner = abs(aheadSample.curvature) > 0.36f && r.speedMps > 46f

        val active = r.activePowerUp
        var fireForward = false
        var fireBackward = false
        val fireChance = if (active == PowerUpType.BOLT) config.difficulty.aggression * 0.28f else config.difficulty.aggression * 0.035f
        if (active != null && Random.nextFloat() < fireChance) {
            when (active) {
                PowerUpType.NITRO -> fireForward = true
                PowerUpType.REPAIR -> if (r.health < r.maxHealth * 0.65f) fireForward = true
                PowerUpType.SHIELD -> if (projectiles.any { it.targetRacerIndex == r.index }) fireForward = true
                PowerUpType.BARGE -> if (racers.any { it.index != r.index && distSq(r, it) < 190f }) fireForward = true
                PowerUpType.SHUNT, PowerUpType.BOLT -> {
                    val aheadTarget = findNearestTarget(r, ahead = true)
                    if (aheadTarget >= 0) fireForward = true
                }
                PowerUpType.MINE -> fireBackward = true
                PowerUpType.SNOWBALL -> fireForward = true
            }
        }

        return PlayerInputState(
            steer = steer,
            accelerate = true,
            brakeOrDrift = shouldBrakeCorner,
            fireForwardPressed = fireForward,
            fireBackwardPressed = fireBackward
        )
    }

    private fun findNearestTarget(r: RacerState, ahead: Boolean): Int {
        var bestIdx = -1
        var bestDist = Float.MAX_VALUE
        for (other in racers) {
            if (other.index == r.index || other.isWrecked) continue
            val d = if (ahead) {
                forwardDistanceS(r.trackS, other.trackS)
            } else {
                forwardDistanceS(other.trackS, r.trackS)
            }
            if (d in 3f..160f && d < bestDist) {
                bestDist = d
                bestIdx = other.index
            }
        }
        return bestIdx
    }

    private fun updateLockOnTargets() {
        for (i in racers.indices) {
            val r = racers[i]
            if (!r.isPlayer) continue
            val hasLockPower = r.activePowerUp == PowerUpType.SHUNT || r.activePowerUp == PowerUpType.BOLT
            val target = if (hasLockPower) findNearestTarget(r, ahead = true) else -1
            if (target != r.lockedTargetIndex) {
                racers[i] = r.copy(lockedTargetIndex = target)
            }
        }
    }

    private fun updateRanks() {
        val sorted = racers.sortedWith(
            compareByDescending<RacerState> { it.finished }
                .thenBy { if (it.finished) it.finishTimeMs else 0L }
                .thenByDescending { it.totalProgress }
        )
        sorted.forEachIndexed { idx, racer ->
            racers[racer.index] = racers[racer.index].copy(rank = idx + 1)
        }
    }

    private fun computeIncomingThreat(playerNumber: Int): IncomingThreat? {
        val player = racers.firstOrNull { it.playerNumber == playerNumber } ?: return null
        val incoming = projectiles
            .filter { it.targetRacerIndex == player.index || (it.type == PowerUpType.BOLT && it.ownerIndex != player.index) }
            .map { p ->
                val dx = p.x - player.x
                val dz = p.z - player.z
                p.type to sqrt(dx * dx + dz * dz)
            }
            .filter { it.second < 110f }
            .minByOrNull { it.second }
        return incoming?.let { IncomingThreat(it.first, it.second) }
    }

    private fun triggerCameraShake(playerNumber: Int, amount: Float) {
        if (playerNumber == 1) p1Shake = maxOf(p1Shake, amount)
    }

    private fun spawnBurst(
        x: Float,
        y: Float,
        z: Float,
        colorHex: Int,
        radius: Float,
        style: BurstStyle = BurstStyle.EXPLOSION,
        maxAge: Float = 0.55f,
        yawRad: Float = 0f
    ) {
        bursts.add(
            ParticleBurst(
                id = nextEntityId++,
                x = x,
                y = y,
                z = z,
                colorHex = colorHex,
                radius = radius,
                age = 0f,
                maxAge = maxAge,
                style = style,
                yawRad = yawRad
            )
        )
    }

    private fun pushFeed(msg: String, accentHex: Int) {
        feedEvents.add(0, RaceFeedEvent(nextFeedId++, msg, accentHex))
        if (feedEvents.size > 3) feedEvents.removeAt(feedEvents.lastIndex)
    }

    private fun forwardDistanceS(fromS: Float, toS: Float): Float {
        var d = toS - fromS
        if (d < 0f) d += spline.totalLength
        return d
    }

    private fun distSq(a: RacerState, b: RacerState): Float {
        val dx = a.x - b.x
        val dz = a.z - b.z
        return dx * dx + dz * dz
    }

    private fun wrapAngle(a: Float): Float {
        var r = (a + PI.toFloat()) % (2f * PI.toFloat())
        if (r < 0f) r += 2f * PI.toFloat()
        return r - PI.toFloat()
    }

    private fun lerpAngle(a: Float, b: Float, t: Float): Float {
        val diff = wrapAngle(b - a)
        return wrapAngle(a + diff * t)
    }

    private fun buildSnapshot(): RaceSnapshot = RaceSnapshot(
        phase = phase,
        countdownSeconds = kotlin.math.ceil(countdownTimer.toDouble()).toInt().coerceIn(0, 3),
        elapsedRaceMs = elapsedRaceMs,
        track = track,
        mode = config.mode,
        racers = racers.toList(),
        orbs = orbs.toList(),
        projectiles = projectiles.toList(),
        mines = mines.toList(),
        shockDomes = shockDomes.toList(),
        bursts = bursts.toList(),
        p1Threat = computeIncomingThreat(1),
        p1CameraShake = p1Shake,
        feedEvents = feedEvents.toList(),
        isPaused = isPaused
    )
}
