package com.example

import com.example.game.engine.RaceSimulation
import com.example.game.engine.TrackSpline
import com.example.game.model.BurstStyle
import com.example.game.model.CarBodyStyle
import com.example.game.model.GameCatalog
import com.example.game.model.PlayerInputState
import com.example.game.model.PowerUpType
import com.example.game.model.RaceMode
import com.example.game.model.RacePhase
import com.example.game.model.RaceSetupConfig
import com.example.game.render.CarMeshBuilder
import com.example.game.render.MeshBuilder
import com.example.game.render.PowerUpMeshBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class RaceSimulationTest {

    @Test
    fun catalogHasTwoSculptedHeroCarsAndTwoTracks() {
        assertEquals(2, GameCatalog.cars.size)
        assertEquals(2, GameCatalog.tracks.size)
    }

    @Test
    fun carWheelAndPowerUpMeshesHaveValidGeometryAndFiniteNormals() {
        val meshes = listOf(
            CarMeshBuilder.buildCarBodyMesh(CarBodyStyle.VIPER_GT),
            CarMeshBuilder.buildCarBodyMesh(CarBodyStyle.APEX_R8),
            CarMeshBuilder.buildWheelMesh(),
            MeshBuilder.buildRingMesh(),
            MeshBuilder.buildMissileMesh(),
            MeshBuilder.buildBoltMesh(),
            MeshBuilder.buildMineMesh(),
            MeshBuilder.buildFlameConeMesh(),
            PowerUpMeshBuilder.buildSnowballMesh(),
            PowerUpMeshBuilder.buildBlizzardBeamMesh(),
            PowerUpMeshBuilder.buildLockReticleMesh()
        ) + PowerUpType.entries.map { PowerUpMeshBuilder.buildSymbolMesh(it) }
        meshes.forEach { mesh ->
            assertTrue(mesh.vertices.isNotEmpty())
            assertEquals(0, mesh.vertices.size % MeshBuilder.FLOATS_PER_VERTEX)
            assertEquals(0, mesh.vertexCount % 3)
            var i = 0
            while (i < mesh.vertices.size) {
                for (k in 0 until MeshBuilder.FLOATS_PER_VERTEX) {
                    assertTrue("Vertex float must be finite", mesh.vertices[i + k].isFinite())
                }
                val nx = mesh.vertices[i + 3]
                val ny = mesh.vertices[i + 4]
                val nz = mesh.vertices[i + 5]
                val nLen = sqrt(nx * nx + ny * ny + nz * nz)
                assertTrue("Normal must be unit length, got $nLen", nLen > 0.9f && nLen < 1.1f)
                i += MeshBuilder.FLOATS_PER_VERTEX
            }
        }
        assertTrue(
            "Hero car meshes should have rich sculpted detail (>2400 vertices)",
            meshes[0].vertexCount > 2400 && meshes[1].vertexCount > 2400
        )
    }

    @Test
    fun allTracksBuildClosedSplinesAndProjectPoints() {
        GameCatalog.tracks.forEach { track ->
            val spline = TrackSpline(track)
            assertTrue("Track ${track.id} must have positive length", spline.totalLength > 300f)
            assertTrue(spline.samples.size >= 100)
            val s = spline.sampleAt(120f)
            val proj = spline.projectPoint(s.x + s.rx * 3.5f, s.z + s.rz * 3.5f, 110f)
            assertEquals(3.5f, proj.lateral, 0.35f)
        }
    }

    @Test
    fun projectPointContinuityAcrossEntireTrackHasNoInvisibleSteps() {
        GameCatalog.tracks.forEach { track ->
            val spline = TrackSpline(track)
            val stepM = 1.5f
            val lanes = listOf(-11f, 0f, 11f)
            lanes.forEach { lat ->
                var hintS = 0f
                var prevY = spline.worldPosition(0f, lat, 0f)[1]
                var sCursor = stepM
                while (sCursor < spline.totalLength) {
                    val pos = spline.worldPosition(sCursor, lat, 0f)
                    val proj = spline.projectPoint(pos[0], pos[2], hintS)
                    val dy = abs(proj.surfaceY - prevY)
                    assertTrue(
                        "Track ${track.id} lat=$lat s=$sCursor had surfaceY jump dy=$dy (proj.s=${proj.s}, hint=$hintS)",
                        dy < 0.25f
                    )
                    var ds = proj.s - hintS
                    if (ds < -spline.totalLength * 0.5f) ds += spline.totalLength
                    if (ds > spline.totalLength * 0.5f) ds -= spline.totalLength
                    assertTrue(
                        "Track ${track.id} lat=$lat s=$sCursor had trackS jump ds=$ds (proj.s=${proj.s}, hint=$hintS)",
                        ds > -0.5f && ds < 8.0f
                    )
                    hintS = proj.s
                    prevY = proj.surfaceY
                    sCursor += stepM
                }
            }
        }
    }

    @Test
    fun freeBodyPhysicsRespectsDragTopSpeedAndRequiresManualSteering() {
        val sim = RaceSimulation(
            RaceSetupConfig(
                mode = RaceMode.QUICK_RACE,
                trackId = "sunset_coast",
                player1CarId = "viper_blur_gt"
            )
        )
        var snap = sim.step(0.016f, PlayerInputState())
        assertEquals(12, snap.racers.size)
        assertEquals(RacePhase.COUNTDOWN, snap.phase)

        // Advance past countdown + 7s racing (420 * 0.025 = 10.5s total)
        repeat(420) {
            snap = sim.step(0.025f, PlayerInputState(steer = 0f, accelerate = true))
        }
        assertEquals(RacePhase.RACING, snap.phase)
        val p1Straight = snap.racers.first { it.playerNumber == 1 }
        assertTrue(
            "Car should accelerate naturally under torque & drag (>130 km/h), got ${p1Straight.speedKmh} at s=${p1Straight.trackS}, lat=${p1Straight.lateralOffset}",
            p1Straight.speedKmh > 130f
        )
        assertTrue(
            "Car must NOT effortlessly exceed realistic top speed without nitro (<245 km/h), got ${p1Straight.speedKmh}",
            p1Straight.speedKmh < 245f
        )
        assertTrue("Wheels should spin", p1Straight.wheelSpinRad != 0f)

        // Continue into the first bend with ZERO steering -> must run wide to outer edge
        repeat(180) {
            snap = sim.step(0.025f, PlayerInputState(steer = 0f, accelerate = true))
        }
        val p1Corner = snap.racers.first { it.playerNumber == 1 }
        assertTrue(
            "No autopilot: driving without steering runs wide, got lat=${p1Corner.lateralOffset}, s=${p1Corner.trackS}, kmh=${p1Corner.speedKmh}",
            abs(p1Corner.lateralOffset) > 6f
        )
    }

    @Test
    fun horizonChaseObbCollisionPreventsFrontRearAndCornerSinking() {
        val sim = RaceSimulation(
            RaceSetupConfig(
                mode = RaceMode.QUICK_RACE,
                trackId = "sunset_coast",
                player1CarId = "viper_blur_gt"
            )
        )
        // Advance past countdown and into pack racing
        var snap = sim.step(0.016f, PlayerInputState())
        repeat(240) {
            snap = sim.step(0.025f, PlayerInputState(steer = 0f, accelerate = true))
        }
        // Assert no two active non-intangible cars ever overlap inside their true OBB footprint (no sunk bumpers/corners)
        val racers = snap.racers.filter { !it.isWrecked && !it.isIntangible }
        for (i in racers.indices) {
            for (j in i + 1 until racers.size) {
                val a = racers[i]
                val b = racers[j]
                val dx = b.x - a.x
                val dz = b.z - a.z
                // Check distance along A's forward & right axes; if aligned bumper-to-bumper, dist >= 4.6m; side-by-side >= 2.15m
                val afx = kotlin.math.sin(a.headingRad)
                val afz = kotlin.math.cos(a.headingRad)
                val fwdSep = abs(dx * afx + dz * afz)
                val latSep = abs(dx * (-afz) + dz * afx)
                assertTrue(
                    "Cars ${a.name} and ${b.name} sunk into each other: fwdSep=$fwdSep, latSep=$latSep",
                    fwdSep > 4.60f || latSep > 2.10f
                )
            }
        }
    }

    @Test
    fun upgradedPowerUpsEmitEffectsExecuteCounterplayAndHealStun() {
        val sim = RaceSimulation(
            RaceSetupConfig(
                mode = RaceMode.QUICK_RACE,
                trackId = "sunset_coast",
                player1CarId = "viper_blur_gt"
            )
        )
        // Advance past countdown (3.2s)
        var snap = sim.step(0.016f, PlayerInputState())
        repeat(160) {
            snap = sim.step(0.025f, PlayerInputState(accelerate = true))
        }
        assertEquals(RacePhase.RACING, snap.phase)

        // 1. NITRO grants immediate speed surge + NITRO_PULSE ring burst
        val preNitroSpeed = snap.racers[0].speedMps
        sim.grantPowerUpForTest(0, PowerUpType.NITRO)
        snap = sim.step(0.02f, PlayerInputState(fireForwardPressed = true))
        assertTrue(snap.racers[0].nitroTimer > 2.0f)
        assertTrue(
            "Nitro should give instant surge: pre=$preNitroSpeed, post=${snap.racers[0].speedMps}",
            snap.racers[0].speedMps > preNitroSpeed + 6.0f
        )
        assertTrue(snap.bursts.any { it.style == BurstStyle.NITRO_PULSE })

        // 2. BOLT fires 3 projectiles and clears MINE ahead
        sim.grantPowerUpForTest(0, PowerUpType.MINE)
        snap = sim.step(0.02f, PlayerInputState(fireForwardPressed = true))
        assertTrue("Mine should be placed ahead", snap.mines.isNotEmpty())
        val initialMines = snap.mines.size

        sim.grantPowerUpForTest(0, PowerUpType.BOLT)
        snap = sim.step(0.02f, PlayerInputState(fireForwardPressed = true))
        assertTrue("Bolt should spawn projectiles", snap.projectiles.any { it.type == PowerUpType.BOLT })

        // Step forward so Bolt catches the forward mine or travels cleanly
        repeat(35) {
            snap = sim.step(0.02f, PlayerInputState(accelerate = true))
        }
        assertTrue("Bolt should detonate forward mine on track", snap.mines.size < initialMines)

        // 3. SHUNT locks on target and fires missile with heading & trail
        sim.grantPowerUpForTest(0, PowerUpType.SHUNT)
        snap = sim.step(0.02f, PlayerInputState(fireForwardPressed = true))
        assertTrue(snap.projectiles.any { it.type == PowerUpType.SHUNT })

        // 4. BARGE emits BARGE_FIELD + SHOCKWAVE_RING and clears nearby enemy projectiles
        sim.grantPowerUpForTest(1, PowerUpType.SHUNT)
        snap = sim.step(0.02f, PlayerInputState(accelerate = true))
        sim.grantPowerUpForTest(0, PowerUpType.BARGE)
        snap = sim.step(0.02f, PlayerInputState(fireForwardPressed = true))
        assertTrue(snap.bursts.any { it.style == BurstStyle.SHOCKWAVE_RING })
        assertTrue(snap.bursts.any { it.style == BurstStyle.BARGE_FIELD })

        // 5. SNOWBALL fires skyward BLIZZARD_BEAM and spawns 3-5 large 10s snowballs ahead of 1st place
        val preDomes = snap.shockDomes.size
        sim.grantPowerUpForTest(0, PowerUpType.SNOWBALL)
        snap = sim.step(0.02f, PlayerInputState(fireForwardPressed = true))
        val spawned = snap.shockDomes.size - preDomes
        assertTrue("Expected 3..5 snowballs, got $spawned", spawned in 3..5)
        assertTrue(snap.bursts.any { it.style == BurstStyle.BLIZZARD_BEAM })
        assertTrue(snap.shockDomes.takeLast(spawned).all { it.lifeTimer > 9.0f && it.maxLife >= 9.9f })

        // 6. SHIELD activates defensive barrier & REPAIR heals HP and clears stun
        sim.grantPowerUpForTest(0, PowerUpType.SHIELD)
        snap = sim.step(0.02f, PlayerInputState(fireForwardPressed = true))
        assertTrue(snap.racers[0].shieldTimer > 6.0f)

        sim.setRacerConditionForTest(0, health = 35f, stunTimer = 1.8f)
        sim.grantPowerUpForTest(0, PowerUpType.REPAIR)
        snap = sim.step(0.02f, PlayerInputState(fireForwardPressed = true))
        assertTrue(snap.racers[0].health >= 90f)
        assertEquals(0f, snap.racers[0].stunTimer, 0.001f)
        assertTrue(snap.bursts.any { it.style == BurstStyle.REPAIR_HALO })
    }

    @Test
    fun horizonChaseRearCollisionTransfersSpeedSideSpinAndExtremeFlipGrantsIntangibility() {
        val sim = RaceSimulation(
            RaceSetupConfig(
                mode = RaceMode.QUICK_RACE,
                trackId = "sunset_coast",
                player1CarId = "viper_blur_gt"
            )
        )
        var snap = sim.step(0.016f, PlayerInputState())
        repeat(160) {
            snap = sim.step(0.025f, PlayerInputState(accelerate = true))
        }
        assertEquals(RacePhase.RACING, snap.phase)

        // A. Rear-end collision: rear car loses lots of speed and transfers part of it forward to front car
        sim.setRacerKinematicsForTest(racerIndex = 0, trackS = 200f, lateralOffset = 0f, speedMps = 56f)
        sim.setRacerKinematicsForTest(racerIndex = 1, trackS = 204.2f, lateralOffset = 0f, speedMps = 34f)
        snap = sim.step(0.02f, PlayerInputState(accelerate = true))
        val rearAfter = snap.racers[0].speedMps
        val frontAfter = snap.racers[1].speedMps
        assertTrue("Rear car should lose significant speed (<44 m/s), got $rearAfter", rearAfter < 44f)
        assertTrue("Front car should receive transferred speed (>40 m/s), got $frontAfter", frontAfter > 40f)

        // B. Strong side impact spins the target car
        sim.setRacerKinematicsForTest(racerIndex = 0, trackS = 260f, lateralOffset = -1.6f, speedMps = 44f, headingOffsetRad = -0.35f)
        sim.setRacerKinematicsForTest(racerIndex = 2, trackS = 260f, lateralOffset = 0.4f, speedMps = 44f, headingOffsetRad = 0f)
        snap = sim.step(0.02f, PlayerInputState(accelerate = true))
        assertTrue(
            "Strong side slam should trigger spinTimer or yawRate on target: r0Spin=${snap.racers[0].spinTimer}, r2Spin=${snap.racers[2].spinTimer}",
            snap.racers[0].spinTimer > 0.2f || snap.racers[2].spinTimer > 0.2f
        )

        // C. Extremely strong side T-bone collision flips target car, lands upright, and makes it intangible for 1.5s
        sim.setRacerKinematicsForTest(racerIndex = 0, trackS = 320f, lateralOffset = -1.6f, speedMps = 52f, headingOffsetRad = -0.60f)
        sim.setRacerKinematicsForTest(racerIndex = 3, trackS = 320f, lateralOffset = 0.2f, speedMps = 40f, headingOffsetRad = 0.15f)
        snap = sim.step(0.02f, PlayerInputState(accelerate = true))
        val flippedIdx = if (snap.racers[3].rolloverTimer > 0f) 3 else 0
        assertTrue(
            "Extreme collision should trigger rollover flip",
            snap.racers[flippedIdx].rolloverTimer > 0.5f && snap.racers[flippedIdx].isIntangible
        )

        // Step past the 0.85s flip duration -> lands upright with ~1.5s intangibility
        repeat(45) {
            snap = sim.step(0.02f, PlayerInputState(accelerate = true))
        }
        assertEquals(0f, snap.racers[flippedIdx].rolloverTimer, 0.001f)
        assertTrue(
            "Car landing after rollover must become intangible for ~1.5s, got ${snap.racers[flippedIdx].invulnTimer}",
            snap.racers[flippedIdx].invulnTimer > 1.3f
        )
    }

    @Test
    fun boltThreeChargesStackUnbalanceAndPowerUpsAnnulEachOther() {
        val sim = RaceSimulation(
            RaceSetupConfig(
                mode = RaceMode.QUICK_RACE,
                trackId = "sunset_coast",
                player1CarId = "viper_blur_gt"
            )
        )
        var snap = sim.step(0.016f, PlayerInputState())
        repeat(160) {
            snap = sim.step(0.025f, PlayerInputState(accelerate = true))
        }

        // 1. BOLT has 3 charges and accumulates unbalance & speed drop across 3 hits on the same target
        sim.setRacerKinematicsForTest(racerIndex = 0, trackS = 400f, lateralOffset = 0f, speedMps = 45f)
        sim.setRacerKinematicsForTest(racerIndex = 1, trackS = 415f, lateralOffset = 0f, speedMps = 46f)
        sim.grantPowerUpForTest(0, PowerUpType.BOLT)
        snap = sim.step(0.01f, PlayerInputState())
        assertEquals(3, snap.racers[0].activeSlotCharge)

        // Fire all 3 Bolt charges sequentially into racer 1
        repeat(3) { shotIdx ->
            snap = sim.step(0.02f, PlayerInputState(fireForwardPressed = true, accelerate = true))
            val expectedRemaining = 2 - shotIdx
            assertEquals(expectedRemaining, snap.racers[0].activeSlotCharge)
            repeat(8) {
                snap = sim.step(0.02f, PlayerInputState(accelerate = true))
            }
        }
        assertEquals(null, snap.racers[0].activePowerUp)
        assertTrue(
            "3 Bolt hits should accumulate unbalance stacks on target, got ${snap.racers[1].boltUnbalanceStacks}",
            snap.racers[1].boltUnbalanceStacks >= 2
        )
        assertTrue(snap.racers[1].stunTimer > 0.3f)

        // 2. Active power-ups collide & annul each other: SHUNT missile vs armed MINE & SNOWBALL
        sim.setRacerKinematicsForTest(racerIndex = 0, trackS = 500f, lateralOffset = 0f, speedMps = 45f)
        sim.grantPowerUpForTest(0, PowerUpType.MINE)
        snap = sim.step(0.02f, PlayerInputState(fireForwardPressed = true))
        val minesAfterDrop = snap.mines.size
        assertTrue(minesAfterDrop > 0)

        sim.grantPowerUpForTest(0, PowerUpType.SHUNT)
        snap = sim.step(0.02f, PlayerInputState(fireForwardPressed = true))
        repeat(28) {
            snap = sim.step(0.02f, PlayerInputState(accelerate = true))
        }
        assertTrue("SHUNT missile and forward MINE should collide and annul each other", snap.mines.size < minesAfterDrop)

        // 3. BARGE force-field within close range flips rival & cancels active SNOWBALL
        sim.setRacerKinematicsForTest(racerIndex = 0, trackS = 620f, lateralOffset = 0f, speedMps = 45f)
        sim.setRacerKinematicsForTest(racerIndex = 4, trackS = 625f, lateralOffset = 1.5f, speedMps = 45f)
        sim.setRacerConditionForTest(4, health = 95f, invulnTimer = 0f, shieldTimer = 0f)
        sim.grantPowerUpForTest(0, PowerUpType.BARGE)
        snap = sim.step(0.02f, PlayerInputState(fireForwardPressed = true))
        assertTrue("Close-range BARGE force-field should flip rival", snap.racers[4].rolloverTimer > 0.5f)
        assertTrue(snap.bursts.any { it.style == BurstStyle.BARGE_FIELD })
    }
}
