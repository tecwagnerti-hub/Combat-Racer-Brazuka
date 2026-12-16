package com.example.game.render

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.game.engine.TrackSpline
import com.example.game.model.BurstStyle
import com.example.game.model.CarBodyStyle
import com.example.game.model.PowerUpType
import com.example.game.model.RaceSnapshot
import com.example.game.model.RacerState
import com.example.game.model.TrackSpec
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class RaceGLRenderer(
    private val initialTrack: TrackSpec,
    private val initialSpline: TrackSpline,
    private val stepFrame: ((Float) -> RaceSnapshot?)? = null
) : GLSurfaceView.Renderer {

    @Volatile
    private var latestSnapshot: RaceSnapshot? = null

    private var surfaceWidth = 960
    private var surfaceHeight = 540

    private var worldProgram = 0
    private var skyProgram = 0

    // Cached GL uniform & attribute locations (eliminates ~900 IPC lookups/frame)
    private var uSkyTopLoc = -1
    private var uSkyHorizonLoc = -1
    private var uSunColorLoc = -1
    private var aSkyPosLoc = -1

    private var uMvpLoc = -1
    private var uModelLoc = -1
    private var uUseTintLoc = -1
    private var uBodyColorLoc = -1
    private var uAccentColorLoc = -1
    private var uNeonColorLoc = -1
    private var uFogColorLoc = -1
    private var uWorldSkyTopLoc = -1
    private var uEyePosLoc = -1
    private var uAlphaLoc = -1
    private var aPosLoc = -1
    private var aNormalLoc = -1
    private var aColorLoc = -1

    private var skyVbo = 0
    private var trackMesh: MeshBuilder.MeshData? = null
    private var trackVbo = 0
    private var wheelMesh: MeshBuilder.MeshData? = null
    private var wheelVbo = 0
    private var orbMesh: MeshBuilder.MeshData? = null
    private var orbVbo = 0
    private var domeMesh: MeshBuilder.MeshData? = null
    private var domeVbo = 0
    private var ringMesh: MeshBuilder.MeshData? = null
    private var ringVbo = 0
    private var missileMesh: MeshBuilder.MeshData? = null
    private var missileVbo = 0
    private var boltMesh: MeshBuilder.MeshData? = null
    private var boltVbo = 0
    private var mineMesh: MeshBuilder.MeshData? = null
    private var mineVbo = 0
    private var flameMesh: MeshBuilder.MeshData? = null
    private var flameVbo = 0
    private var snowballMesh: MeshBuilder.MeshData? = null
    private var snowballVbo = 0
    private var blizzardBeamMesh: MeshBuilder.MeshData? = null
    private var blizzardBeamVbo = 0
    private var lockReticleMesh: MeshBuilder.MeshData? = null
    private var lockReticleVbo = 0
    private var shadowMesh: MeshBuilder.MeshData? = null
    private var shadowVbo = 0
    private val symbolMeshes = HashMap<PowerUpType, MeshBuilder.MeshData>()
    private val symbolVbos = HashMap<PowerUpType, Int>()
    private val carMeshes = HashMap<CarBodyStyle, MeshBuilder.MeshData>()
    private val carVbos = HashMap<CarBodyStyle, Int>()

    private val viewMatrix = FloatArray(16)
    private val projMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    // Pre-allocated wheel offset table matching CarMeshBuilder wheel arches
    private val wheelX = floatArrayOf(
        -CarMeshBuilder.WHEEL_FRONT_X,
        CarMeshBuilder.WHEEL_FRONT_X,
        -CarMeshBuilder.WHEEL_REAR_X,
        CarMeshBuilder.WHEEL_REAR_X
    )
    private val wheelZ = floatArrayOf(
        CarMeshBuilder.WHEEL_FRONT_Z,
        CarMeshBuilder.WHEEL_FRONT_Z,
        CarMeshBuilder.WHEEL_REAR_Z,
        CarMeshBuilder.WHEEL_REAR_Z
    )

    // Spring-damped Blur chase camera state
    private var camInitialized = false
    private var camX = 0f
    private var camY = 0f
    private var camZ = 0f
    private var camHeading = 0f
    private var camLookX = 0f
    private var camLookY = 0f
    private var camLookZ = 0f
    private var camRoll = 0f
    private var camFov = 62f

    private var camFwdX = 0f
    private var camFwdZ = 1f
    private var camRightX = -1f
    private var camRightZ = 0f

    private var blendEnabled = false
    private var lastBoundVbo = 0
    private var timeSec = 0f
    private var lastFrameNs = System.nanoTime()

    fun updateSnapshot(snapshot: RaceSnapshot) {
        latestSnapshot = snapshot
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        blendEnabled = false

        worldProgram = createProgram(WORLD_VS, WORLD_FS)
        skyProgram = createProgram(SKY_VS, SKY_FS)

        // Cache sky program locations
        uSkyTopLoc = GLES30.glGetUniformLocation(skyProgram, "uSkyTop")
        uSkyHorizonLoc = GLES30.glGetUniformLocation(skyProgram, "uSkyHorizon")
        uSunColorLoc = GLES30.glGetUniformLocation(skyProgram, "uSunColor")
        aSkyPosLoc = GLES30.glGetAttribLocation(skyProgram, "aPosition")

        // Cache world program locations
        uMvpLoc = GLES30.glGetUniformLocation(worldProgram, "uMvp")
        uModelLoc = GLES30.glGetUniformLocation(worldProgram, "uModel")
        uUseTintLoc = GLES30.glGetUniformLocation(worldProgram, "uUseTint")
        uBodyColorLoc = GLES30.glGetUniformLocation(worldProgram, "uBodyColor")
        uAccentColorLoc = GLES30.glGetUniformLocation(worldProgram, "uAccentColor")
        uNeonColorLoc = GLES30.glGetUniformLocation(worldProgram, "uNeonColor")
        uFogColorLoc = GLES30.glGetUniformLocation(worldProgram, "uFogColor")
        uWorldSkyTopLoc = GLES30.glGetUniformLocation(worldProgram, "uSkyTop")
        uEyePosLoc = GLES30.glGetUniformLocation(worldProgram, "uEyePos")
        uAlphaLoc = GLES30.glGetUniformLocation(worldProgram, "uAlpha")
        aPosLoc = GLES30.glGetAttribLocation(worldProgram, "aPos")
        aNormalLoc = GLES30.glGetAttribLocation(worldProgram, "aNormal")
        aColorLoc = GLES30.glGetAttribLocation(worldProgram, "aColor")

        val quad = floatArrayOf(
            -1f, -1f, 1f, -1f, -1f, 1f,
            -1f, 1f, 1f, -1f, 1f, 1f
        )
        val quadBuf = ByteBuffer.allocateDirect(quad.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply { put(quad); position(0) }
        val skyIds = IntArray(1)
        GLES30.glGenBuffers(1, skyIds, 0)
        skyVbo = skyIds[0]
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, skyVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, quad.size * 4, quadBuf, GLES30.GL_STATIC_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)

        val tMesh = MeshBuilder.buildTrackAndPropsMesh(initialTrack, initialSpline)
        trackMesh = tMesh
        trackVbo = uploadVbo(tMesh)

        val wMesh = MeshBuilder.buildWheelMesh()
        wheelMesh = wMesh
        wheelVbo = uploadVbo(wMesh)

        val oMesh = MeshBuilder.buildOctahedronMesh()
        orbMesh = oMesh
        orbVbo = uploadVbo(oMesh)

        val dMesh = MeshBuilder.buildDomeMesh()
        domeMesh = dMesh
        domeVbo = uploadVbo(dMesh)

        val rMesh = MeshBuilder.buildRingMesh()
        ringMesh = rMesh
        ringVbo = uploadVbo(rMesh)

        val msMesh = MeshBuilder.buildMissileMesh()
        missileMesh = msMesh
        missileVbo = uploadVbo(msMesh)

        val bMesh = MeshBuilder.buildBoltMesh()
        boltMesh = bMesh
        boltVbo = uploadVbo(bMesh)

        val mnMesh = MeshBuilder.buildMineMesh()
        mineMesh = mnMesh
        mineVbo = uploadVbo(mnMesh)

        val flMesh = MeshBuilder.buildFlameConeMesh()
        flameMesh = flMesh
        flameVbo = uploadVbo(flMesh)

        val snMesh = PowerUpMeshBuilder.buildSnowballMesh()
        snowballMesh = snMesh
        snowballVbo = uploadVbo(snMesh)

        val bzMesh = PowerUpMeshBuilder.buildBlizzardBeamMesh()
        blizzardBeamMesh = bzMesh
        blizzardBeamVbo = uploadVbo(bzMesh)

        val lrMesh = PowerUpMeshBuilder.buildLockReticleMesh()
        lockReticleMesh = lrMesh
        lockReticleVbo = uploadVbo(lrMesh)

        PowerUpType.entries.forEach { pType ->
            val sym = PowerUpMeshBuilder.buildSymbolMesh(pType)
            symbolMeshes[pType] = sym
            symbolVbos[pType] = uploadVbo(sym)
        }

        val sMesh = MeshBuilder.buildCarShadowMesh()
        shadowMesh = sMesh
        shadowVbo = uploadVbo(sMesh)

        CarBodyStyle.entries.forEach { style ->
            val cm = MeshBuilder.buildCarBodyMesh(style)
            carMeshes[style] = cm
            carVbos[style] = uploadVbo(cm)
        }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        surfaceWidth = width.coerceAtLeast(1)
        surfaceHeight = height.coerceAtLeast(1)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.040f)
        lastFrameNs = now
        timeSec += dt

        val snap = stepFrame?.invoke(dt) ?: latestSnapshot ?: return
        val pal = snap.track.palette
        val p1 = snap.racers.firstOrNull { it.playerNumber == 1 } ?: snap.racers.firstOrNull() ?: return

        GLES30.glViewport(0, 0, surfaceWidth, surfaceHeight)
        GLES30.glClearColor(pal.skyTop[0], pal.skyTop[1], pal.skyTop[2], 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        setBlend(false)
        drawSky(pal.skyTop, pal.skyHorizon, pal.sunColor)

        val speedNorm = (p1.speedMps / 70f).coerceIn(0f, 1.3f)
        val targetFov = (58f + speedNorm * 10f + (if (p1.nitroTimer > 0f) 9f else 0f)).coerceIn(58f, 77f)
        camFov += (targetFov - camFov) * (dt * 7f).coerceAtMost(1f)
        Matrix.perspectiveM(projMatrix, 0, camFov, surfaceWidth.toFloat() / surfaceHeight.toFloat(), 0.4f, 1050f)

        val camDist = 6.3f + speedNorm * 1.15f + (if (p1.nitroTimer > 0f) 0.85f else 0f)
        val camHeight = 2.35f + speedNorm * 0.22f

        val moveHeading = if (p1.speedMps > 8f) atan2(p1.vx, p1.vz) else p1.headingRad
        val targetHeading = lerpAngle(p1.headingRad, moveHeading, 0.25f)
        if (!camInitialized) {
            camInitialized = true
            camHeading = targetHeading
            camY = p1.y + camHeight
            camLookY = p1.y + 1.15f
        } else {
            camHeading = lerpAngle(camHeading, targetHeading, (dt * 9.5f).coerceAtMost(1f))
            camY += ((p1.y + camHeight) - camY) * (dt * 12f).coerceAtMost(1f)
            camLookY += ((p1.y + 1.15f - p1.pitchRad * 5.5f) - camLookY) * (dt * 14f).coerceAtMost(1f)
        }

        val fwdX = sin(camHeading)
        val fwdZ = cos(camHeading)
        val rightX = -cos(camHeading)
        val rightZ = sin(camHeading)

        // Exact locked chase distance directly behind pivot center (no sideways pre-slide)
        camX = p1.x - fwdX * camDist
        camZ = p1.z - fwdZ * camDist
        camLookX = p1.x + fwdX * 16f
        camLookZ = p1.z + fwdZ * 16f

        camFwdX = fwdX
        camFwdZ = fwdZ
        camRightX = rightX
        camRightZ = rightZ

        val shake = snap.p1CameraShake
        val shakeX = if (shake > 0.01f) (Random.nextFloat() - 0.5f) * shake * 0.7f else 0f
        val shakeY = if (shake > 0.01f) (Random.nextFloat() - 0.5f) * shake * 0.5f else 0f

        val targetRoll = (p1.rollRad * 0.15f).coerceIn(-0.025f, 0.025f)
        camRoll += (targetRoll - camRoll) * (dt * 8f).coerceAtMost(1f)
        val upX = sin(camRoll) * rightX
        val upY = cos(camRoll)
        val upZ = sin(camRoll) * rightZ

        Matrix.setLookAtM(
            viewMatrix, 0,
            camX + shakeX, camY + shakeY, camZ + shakeX,
            camLookX, camLookY, camLookZ,
            upX, upY, upZ
        )
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        GLES30.glUseProgram(worldProgram)
        GLES30.glUniform3fv(uFogColorLoc, 1, pal.skyHorizon, 0)
        GLES30.glUniform3fv(uWorldSkyTopLoc, 1, pal.skyTop, 0)
        GLES30.glUniform3f(uEyePosLoc, camX, camY, camZ)

        if (aPosLoc >= 0) GLES30.glEnableVertexAttribArray(aPosLoc)
        if (aNormalLoc >= 0) GLES30.glEnableVertexAttribArray(aNormalLoc)
        if (aColorLoc >= 0) GLES30.glEnableVertexAttribArray(aColorLoc)
        lastBoundVbo = 0

        // 1. Opaque Track & Scenery
        trackMesh?.let { mesh ->
            Matrix.setIdentityM(modelMatrix, 0)
            drawMesh(trackVbo, mesh.vertexCount, false, 0, 0, 0, 1f)
        }

        // 2. Visible Sculpted Cars + Wheels (opaque first, translucent shields/flames after)
        for (r in snap.racers) {
            if (r.isWrecked) continue
            val distSq = visibilityDistSq(r.x, r.z, maxDist = 420f)
            if (distSq < 0f) continue
            drawCarAndWheels(r, drawWheels = distSq < 120f * 120f)
        }

        // 3. Visible Translucent Power-up Orbs, Projectiles, Mines, Explosions, Shock Domes
        drawCombatEntities(snap)

        if (aPosLoc >= 0) GLES30.glDisableVertexAttribArray(aPosLoc)
        if (aNormalLoc >= 0) GLES30.glDisableVertexAttribArray(aNormalLoc)
        if (aColorLoc >= 0) GLES30.glDisableVertexAttribArray(aColorLoc)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        setBlend(false)
    }

    private fun visibilityDistSq(wx: Float, wz: Float, maxDist: Float): Float {
        val dx = wx - camX
        val dz = wz - camZ
        val fwd = dx * camFwdX + dz * camFwdZ
        if (fwd < -6f) return -1f
        val distSq = dx * dx + dz * dz
        if (distSq > maxDist * maxDist) return -1f
        val side = abs(dx * camRightX + dz * camRightZ)
        if (side > fwd * 1.55f + 22f) return -1f
        return distSq
    }

    private fun setBlend(enable: Boolean) {
        if (blendEnabled == enable) return
        blendEnabled = enable
        if (enable) GLES30.glEnable(GLES30.GL_BLEND) else GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun drawCarAndWheels(r: RacerState, drawWheels: Boolean) {
        val style = r.car.bodyStyle
        val mesh = carMeshes[style] ?: return
        val vbo = carVbos[style] ?: return
        val livery = r.car.liveries.getOrElse(r.liveryIndex) { r.car.primaryColor to r.car.secondaryColor }

        val isFlipping = r.rolloverTimer > 0f
        val flipProgress = if (isFlipping) (1f - r.rolloverTimer / r.rolloverDuration.coerceAtLeast(0.1f)).coerceIn(0f, 1f) else 0f
        val flipLiftY = if (isFlipping) sin(flipProgress * PI.toFloat()) * 3.1f else 0f
        val flipRollDeg = if (isFlipping) flipProgress * 360f * r.rolloverDir else 0f
        val flipPitchDeg = if (isFlipping) sin(flipProgress * PI.toFloat() * 2f) * 14f else 0f

        val headingDeg = (r.headingRad * 57.29578f)
        val pitchDeg = (r.pitchRad * 57.29578f) - (if (r.nitroTimer > 0f) 2.2f else 0f) + flipPitchDeg
        val rollDeg = (r.rollRad * 57.29578f) + flipRollDeg
        val carY = r.y + flipLiftY

        val isInvulnFlicker = r.invulnTimer > 0f && ((timeSec * 14).toInt() % 2 == 0)
        val alpha = if (r.invulnTimer > 0f) (if (isInvulnFlicker) 0.36f else 0.78f) else 1f
        setBlend(alpha < 0.99f)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, r.x, carY, r.z)
        Matrix.rotateM(modelMatrix, 0, headingDeg, 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, pitchDeg, 1f, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, rollDeg, 0f, 0f, 1f)

        val flashTint = if (r.hitFlashTimer > 0f) 0xFFFFFFFF.toInt() else livery.first
        drawMesh(
            vbo = vbo,
            vertexCount = mesh.vertexCount,
            useCarTint = true,
            bodyHex = flashTint,
            accentHex = livery.second,
            neonHex = if (r.nitroTimer > 0f) PowerUpType.NITRO.colorHex else r.car.neonColor,
            alpha = alpha
        )

        // Ground contact shadow anchoring car to the road (shrinks softly as car flips into the air)
        shadowMesh?.let { sm ->
            setBlend(true)
            val shadowScale = (1f - (flipLiftY / 3.1f) * 0.42f).coerceIn(0.45f, 1f)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, r.x, r.y + 0.035f, r.z)
            Matrix.rotateM(modelMatrix, 0, headingDeg, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, shadowScale, 1f, shadowScale)
            drawMesh(shadowVbo, sm.vertexCount, false, 0, 0, 0, 0.58f * alpha * shadowScale)
            setBlend(alpha < 0.99f)
        }

        if (drawWheels) {
            val wMesh = wheelMesh
            if (wMesh != null) {
                val wheelSpinDeg = (r.wheelSpinRad * 57.29578f)
                val frontSteerDeg = -r.steerInput * 24f
                for (i in 0 until 4) {
                    val isLeft = (i and 1) == 0
                    val isRear = i >= 2
                    val steerDeg = if (!isRear) frontSteerDeg else 0f
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, r.x, carY, r.z)
                    Matrix.rotateM(modelMatrix, 0, headingDeg, 0f, 1f, 0f)
                    Matrix.rotateM(modelMatrix, 0, pitchDeg, 1f, 0f, 0f)
                    Matrix.rotateM(modelMatrix, 0, rollDeg, 0f, 0f, 1f)
                    Matrix.translateM(modelMatrix, 0, wheelX[i], CarMeshBuilder.WHEEL_Y, wheelZ[i])
                    if (steerDeg != 0f) {
                        Matrix.rotateM(modelMatrix, 0, steerDeg, 0f, 1f, 0f)
                    }
                    if (isLeft) {
                        Matrix.rotateM(modelMatrix, 0, 180f, 0f, 1f, 0f)
                    }
                    Matrix.rotateM(modelMatrix, 0, if (isLeft) -wheelSpinDeg else wheelSpinDeg, 1f, 0f, 0f)
                    if (isRear) {
                        Matrix.scaleM(modelMatrix, 0, 1.12f, 1.03f, 1.03f)
                    }
                    drawMesh(wheelVbo, wMesh.vertexCount, true, flashTint, livery.second, r.car.neonColor, alpha)
                }
            }
        }

        if (r.nitroTimer > 0f) {
            flameMesh?.let { flame ->
                setBlend(true)
                val jetLen = 1.05f + sin(timeSec * 46f) * 0.28f
                val exhaustX = 0.48f
                for (side in -1..1 step 2) {
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, r.x, carY, r.z)
                    Matrix.rotateM(modelMatrix, 0, headingDeg, 0f, 1f, 0f)
                    Matrix.rotateM(modelMatrix, 0, pitchDeg, 1f, 0f, 0f)
                    Matrix.rotateM(modelMatrix, 0, rollDeg, 0f, 0f, 1f)
                    Matrix.translateM(modelMatrix, 0, side * exhaustX, 0.36f, -2.32f)
                    Matrix.scaleM(modelMatrix, 0, 1.05f, 0.95f, jetLen)
                    drawMesh(
                        flameVbo, flame.vertexCount, true,
                        PowerUpType.NITRO.colorHex, 0xFF00B8FF.toInt(), PowerUpType.NITRO.colorHex, 0.90f
                    )
                }
            }
        }

        if (r.shieldTimer > 0f) {
            setBlend(true)
            domeMesh?.let { shield ->
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, r.x, r.y + 0.08f, r.z)
                Matrix.rotateM(modelMatrix, 0, headingDeg, 0f, 1f, 0f)
                Matrix.scaleM(modelMatrix, 0, 2.55f, 1.75f, 3.20f)
                drawMesh(
                    domeVbo, shield.vertexCount, true,
                    PowerUpType.SHIELD.colorHex, PowerUpType.SHIELD.colorHex, PowerUpType.SHIELD.colorHex, 0.24f
                )
            }
            ringMesh?.let { ring ->
                val rotDeg = (timeSec * 170f) % 360f
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, r.x, r.y + 0.72f, r.z)
                Matrix.rotateM(modelMatrix, 0, rotDeg, 0f, 1f, 0f)
                Matrix.rotateM(modelMatrix, 0, 18f, 1f, 0f, 0f)
                Matrix.scaleM(modelMatrix, 0, 2.75f, 0.9f, 2.75f)
                drawMesh(
                    ringVbo, ring.vertexCount, true,
                    PowerUpType.SHIELD.colorHex, PowerUpType.SHIELD.colorHex, PowerUpType.SHIELD.colorHex, 0.75f
                )

                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, r.x, r.y + 0.72f, r.z)
                Matrix.rotateM(modelMatrix, 0, -rotDeg * 1.25f, 0f, 1f, 0f)
                Matrix.rotateM(modelMatrix, 0, -22f, 0f, 0f, 1f)
                Matrix.scaleM(modelMatrix, 0, 2.45f, 0.9f, 2.45f)
                drawMesh(
                    ringVbo, ring.vertexCount, true,
                    PowerUpType.REPAIR.colorHex, PowerUpType.SHIELD.colorHex, 0xFF69F0AE.toInt(), 0.65f
                )
            }
        }

        if (r.stunTimer > 0f) {
            ringMesh?.let { ring ->
                setBlend(true)
                val flicker = ((timeSec * 18f).toInt() and 1) == 0
                val arcColor = if (flicker) 0xFFFFFFFF.toInt() else PowerUpType.SNOWBALL.colorHex
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, r.x, r.y + 0.85f, r.z)
                Matrix.rotateM(modelMatrix, 0, timeSec * 360f, 0.4f, 1f, 0.3f)
                Matrix.scaleM(modelMatrix, 0, 2.25f, 1.0f, 2.25f)
                drawMesh(ringVbo, ring.vertexCount, true, arcColor, arcColor, arcColor, 0.88f)
            }
        }
    }

    private fun drawCombatEntities(snap: RaceSnapshot) {
        setBlend(true)
        val p1 = snap.racers.firstOrNull { it.playerNumber == 1 }
        val rMesh = ringMesh
        val oMesh = orbMesh

        // 1. Track Power-Up Orbs: Intuitive 3D Symbol per type + Glowing Road Pickup Pad
        for (o in snap.orbs) {
            if (o.respawnTimer > 0f) continue
            if (visibilityDistSq(o.x, o.z, 250f) < 0f) continue
            if (rMesh != null) {
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, o.x, o.y - 1.18f, o.z)
                Matrix.rotateM(modelMatrix, 0, (-timeSec * 90f + o.id * 15f) % 360f, 0f, 1f, 0f)
                val padPulse = 1.50f + sin(timeSec * 5f + o.id) * 0.12f
                Matrix.scaleM(modelMatrix, 0, padPulse, 0.55f, padPulse)
                drawMesh(ringVbo, rMesh.vertexCount, true, o.type.colorHex, o.type.colorHex, o.type.colorHex, 0.65f)
            }
            val symMesh = symbolMeshes[o.type]
            val symVbo = symbolVbos[o.type] ?: 0
            if (symMesh != null && symVbo != 0) {
                Matrix.setIdentityM(modelMatrix, 0)
                val bob = sin(timeSec * 3.8f + o.id) * 0.28f
                Matrix.translateM(modelMatrix, 0, o.x, o.y + 0.15f + bob, o.z)
                Matrix.rotateM(modelMatrix, 0, (timeSec * 115f + o.id * 25f) % 360f, 0f, 1f, 0f)
                Matrix.scaleM(modelMatrix, 0, 1.38f, 1.38f, 1.38f)
                val accent = when (o.type) {
                    PowerUpType.MINE -> 0xFFFF1744.toInt()
                    PowerUpType.SHUNT -> 0xFFFF9100.toInt()
                    PowerUpType.BOLT -> 0xFF00F0FF.toInt()
                    else -> 0xFFFFFFFF.toInt()
                }
                drawMesh(symVbo, symMesh.vertexCount, true, o.type.colorHex, accent, o.type.colorHex, 0.96f)
            }
        }

        // 2. Crisp 4-Corner 3D Lock-On Target Reticle above targeted rival
        if (p1 != null && p1.lockedTargetIndex in snap.racers.indices) {
            val target = snap.racers[p1.lockedTargetIndex]
            if (!target.isWrecked && visibilityDistSq(target.x, target.z, 260f) >= 0f) {
                val lockCol = if (p1.activePowerUp == PowerUpType.BOLT) PowerUpType.BOLT.colorHex else PowerUpType.SHUNT.colorHex
                val lockPulse = 1.55f + sin(timeSec * 12f) * 0.14f
                lockReticleMesh?.let { lr ->
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, target.x, target.y + 2.25f, target.z)
                    Matrix.rotateM(modelMatrix, 0, (timeSec * 145f) % 360f, 0f, 1f, 0f)
                    Matrix.scaleM(modelMatrix, 0, lockPulse, 1.3f, lockPulse)
                    drawMesh(lockReticleVbo, lr.vertexCount, true, lockCol, 0xFFFFFFFF.toInt(), lockCol, 0.95f)
                }
                if (oMesh != null) {
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, target.x, target.y + 2.40f + sin(timeSec * 8f) * 0.14f, target.z)
                    Matrix.rotateM(modelMatrix, 0, (-timeSec * 220f) % 360f, 0f, 1f, 0f)
                    Matrix.scaleM(modelMatrix, 0, 0.35f, 0.55f, 0.35f)
                    drawMesh(orbVbo, oMesh.vertexCount, true, lockCol, lockCol, lockCol, 0.95f)
                }
            }
        }

        // 3. Dedicated Shunt Missiles & Bolt Plasma Lances
        for (p in snap.projectiles) {
            if (visibilityDistSq(p.x, p.z, 260f) < 0f) continue
            val projDeg = p.headingRad * 57.29578f
            if (p.type == PowerUpType.SHUNT) {
                missileMesh?.let { ms ->
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, p.x, p.y + 0.15f, p.z)
                    Matrix.rotateM(modelMatrix, 0, projDeg, 0f, 1f, 0f)
                    Matrix.rotateM(modelMatrix, 0, (timeSec * 520f) % 360f, 0f, 0f, 1f)
                    Matrix.scaleM(modelMatrix, 0, 1.45f, 1.45f, 1.55f)
                    drawMesh(
                        missileVbo, ms.vertexCount, true,
                        0xFFD50000.toInt(), 0xFFFFFFFF.toInt(), PowerUpType.SHUNT.colorHex, 1f
                    )
                }
                flameMesh?.let { fl ->
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, p.x, p.y + 0.15f, p.z)
                    Matrix.rotateM(modelMatrix, 0, projDeg, 0f, 1f, 0f)
                    Matrix.translateM(modelMatrix, 0, 0f, 0f, -1.55f)
                    Matrix.scaleM(modelMatrix, 0, 1.35f, 1.35f, 1.35f + sin(timeSec * 48f) * 0.3f)
                    drawMesh(
                        flameVbo, fl.vertexCount, true,
                        PowerUpType.SHUNT.colorHex, PowerUpType.BARGE.colorHex, PowerUpType.BARGE.colorHex, 0.95f
                    )
                }
            } else {
                boltMesh?.let { bl ->
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, p.x, p.y + 0.1f, p.z)
                    Matrix.rotateM(modelMatrix, 0, projDeg, 0f, 1f, 0f)
                    Matrix.rotateM(modelMatrix, 0, (timeSec * 720f) % 360f, 0f, 0f, 1f)
                    Matrix.scaleM(modelMatrix, 0, 1.35f, 1.35f, 1.55f)
                    drawMesh(
                        boltVbo, bl.vertexCount, true,
                        PowerUpType.BOLT.colorHex, 0xFF00F0FF.toInt(), PowerUpType.BOLT.colorHex, 1f
                    )
                }
            }
        }

        // 4. Spiked Proximity Mines + Danger Radius Ring
        for (m in snap.mines) {
            if (visibilityDistSq(m.x, m.z, 220f) < 0f) continue
            val pulse = 1.0f + sin(timeSec * 12f) * 0.12f
            mineMesh?.let { mn ->
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, m.x, m.y, m.z)
                Matrix.rotateM(modelMatrix, 0, (timeSec * 65f + m.id * 40f) % 360f, 0f, 1f, 0f)
                Matrix.scaleM(modelMatrix, 0, pulse, pulse, pulse)
                drawMesh(
                    mineVbo, mn.vertexCount, true,
                    0xFFFF6D00.toInt(), 0xFFFF1744.toInt(), PowerUpType.MINE.colorHex, 1f
                )
            }
            if (rMesh != null) {
                val warnPulse = 2.4f + sin(timeSec * 10f) * 0.35f
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, m.x, m.y + 0.08f, m.z)
                Matrix.scaleM(modelMatrix, 0, warnPulse, 0.6f, warnPulse)
                drawMesh(
                    ringVbo, rMesh.vertexCount, true,
                    0xFFFF1744.toInt(), 0xFFFF1744.toInt(), 0xFFFF3D00.toInt(), 0.68f
                )
            }
        }

        // 5. Giant Dropping & Rolling Snowballs (3 to 5 huge hazards ahead of 1st place for 10s)
        snowballMesh?.let { snow ->
            for (sd in snap.shockDomes) {
                if (visibilityDistSq(sd.x, sd.z, 290f) < 0f) continue
                val age = (sd.maxLife - sd.lifeTimer).coerceAtLeast(0f)
                val dropFrac = (age / 0.45f).coerceIn(0f, 1f)
                val dropHeight = (1f - dropFrac) * (1f - dropFrac) * 24f
                val meltScale = if (sd.lifeTimer < 1.0f) sd.lifeTimer.coerceIn(0.15f, 1f) else 1f
                val ballScale = sd.radius * 0.72f * meltScale

                // Frost ground perimeter ring
                if (rMesh != null) {
                    val ringScale = sd.radius * (0.92f + sin(timeSec * 6f + sd.id) * 0.06f) * meltScale
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, sd.x, sd.y + 0.10f, sd.z)
                    Matrix.rotateM(modelMatrix, 0, (timeSec * 85f + sd.id * 45f) % 360f, 0f, 1f, 0f)
                    Matrix.scaleM(modelMatrix, 0, ringScale, 0.75f, ringScale)
                    drawMesh(ringVbo, rMesh.vertexCount, true, PowerUpType.SNOWBALL.colorHex, 0xFFFFFFFF.toInt(), PowerUpType.SNOWBALL.colorHex, 0.68f)
                }

                // Huge sculpted rolling Snowball boulder
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, sd.x, sd.y + ballScale * 0.88f + dropHeight, sd.z)
                Matrix.rotateM(modelMatrix, 0, (timeSec * 70f + sd.id * 50f) % 360f, 1f, 0.35f, 0.2f)
                Matrix.scaleM(modelMatrix, 0, ballScale, ballScale, ballScale)
                drawMesh(
                    snowballVbo, snow.vertexCount, true,
                    0xFFFFFFFF.toInt(), PowerUpType.SNOWBALL.colorHex, PowerUpType.SNOWBALL.colorHex, 0.96f
                )
            }
        }

        // 6. Stylized Particle Bursts, Shockwaves & Skyward Blizzard Beam
        for (b in snap.bursts) {
            if (visibilityDistSq(b.x, b.z, 280f) < 0f) continue
            val t = (b.age / b.maxAge).coerceIn(0f, 1f)
            val fade = (1f - t)
            when (b.style) {
                BurstStyle.SHOCKWAVE_RING -> if (rMesh != null) {
                    val rScale = b.radius * (0.16f + t * 0.94f)
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, b.x, b.y, b.z)
                    Matrix.scaleM(modelMatrix, 0, rScale, 1.15f + fade * 0.6f, rScale)
                    drawMesh(ringVbo, rMesh.vertexCount, true, b.colorHex, 0xFFFFFFFF.toInt(), b.colorHex, fade * 0.90f)
                }
                BurstStyle.BARGE_FIELD -> domeMesh?.let { dome ->
                    val fScale = b.radius * (0.18f + t * 0.85f)
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, b.x, b.y - 0.35f, b.z)
                    Matrix.rotateM(modelMatrix, 0, (timeSec * 220f) % 360f, 0f, 1f, 0f)
                    Matrix.scaleM(modelMatrix, 0, fScale, fScale * 0.42f, fScale)
                    drawMesh(domeVbo, dome.vertexCount, true, b.colorHex, 0xFFFFFFFF.toInt(), b.colorHex, fade * 0.42f)
                }
                BurstStyle.NITRO_PULSE -> if (rMesh != null) {
                    val rScale = b.radius * (0.55f + t * 1.1f)
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, b.x, b.y, b.z)
                    Matrix.rotateM(modelMatrix, 0, b.yawRad * 57.29578f, 0f, 1f, 0f)
                    Matrix.rotateM(modelMatrix, 0, 90f, 1f, 0f, 0f)
                    Matrix.scaleM(modelMatrix, 0, rScale, 0.8f, rScale)
                    drawMesh(ringVbo, rMesh.vertexCount, true, b.colorHex, 0xFFFFFFFF.toInt(), b.colorHex, fade * 0.78f)
                }
                BurstStyle.SHIELD_DEFLECT -> if (rMesh != null) {
                    val rScale = b.radius * (0.45f + t * 0.75f)
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, b.x, b.y, b.z)
                    Matrix.rotateM(modelMatrix, 0, timeSec * 240f, 0f, 1f, 0f)
                    Matrix.rotateM(modelMatrix, 0, 26f, 1f, 0f, 0f)
                    Matrix.scaleM(modelMatrix, 0, rScale, 1.0f, rScale)
                    drawMesh(ringVbo, rMesh.vertexCount, true, b.colorHex, b.colorHex, b.colorHex, fade * 0.85f)
                }
                BurstStyle.REPAIR_HALO -> if (rMesh != null) {
                    val rScale = b.radius * (0.65f + (1f - t) * 0.25f)
                    for (layer in 0..1) {
                        Matrix.setIdentityM(modelMatrix, 0)
                        Matrix.translateM(modelMatrix, 0, b.x, b.y + t * 2.1f + layer * 0.55f, b.z)
                        Matrix.rotateM(modelMatrix, 0, (timeSec * 190f + layer * 90f) % 360f, 0f, 1f, 0f)
                        Matrix.scaleM(modelMatrix, 0, rScale, 0.9f, rScale)
                        drawMesh(ringVbo, rMesh.vertexCount, true, b.colorHex, 0xFFFFFFFF.toInt(), b.colorHex, fade * 0.85f)
                    }
                }
                BurstStyle.ELECTRIC_ZAP -> if (rMesh != null) {
                    val rScale = b.radius * (0.6f + t * 0.5f)
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, b.x, b.y, b.z)
                    Matrix.rotateM(modelMatrix, 0, (timeSec * 520f + b.id * 37f) % 360f, 0.5f, 1f, 0.4f)
                    Matrix.scaleM(modelMatrix, 0, rScale, 1.1f, rScale)
                    drawMesh(ringVbo, rMesh.vertexCount, true, b.colorHex, 0xFFFFFFFF.toInt(), b.colorHex, fade * 0.88f)
                }
                BurstStyle.BLIZZARD_BEAM -> blizzardBeamMesh?.let { bz ->
                    val colHeight = 7f + t * 24f
                    val colRadius = b.radius * (0.55f + t * 0.85f)
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, b.x, b.y, b.z)
                    Matrix.rotateM(modelMatrix, 0, (timeSec * 380f) % 360f, 0f, 1f, 0f)
                    Matrix.scaleM(modelMatrix, 0, colRadius, colHeight, colRadius)
                    drawMesh(blizzardBeamVbo, bz.vertexCount, true, b.colorHex, 0xFFFFFFFF.toInt(), b.colorHex, fade * 0.92f)
                }
                BurstStyle.EXPLOSION -> if (oMesh != null) {
                    val rScale = b.radius * (0.3f + t * 0.9f)
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, b.x, b.y, b.z)
                    Matrix.rotateM(modelMatrix, 0, timeSec * 240f, 0f, 1f, 0f)
                    Matrix.scaleM(modelMatrix, 0, rScale, rScale * 0.7f, rScale)
                    drawMesh(orbVbo, oMesh.vertexCount, true, b.colorHex, b.colorHex, b.colorHex, fade * 0.78f)
                }
            }
        }
    }

    private fun lerpAngle(a: Float, b: Float, t: Float): Float {
        var diff = (b - a) % (2f * PI.toFloat())
        if (diff > PI.toFloat()) diff -= 2f * PI.toFloat()
        if (diff < -PI.toFloat()) diff += 2f * PI.toFloat()
        return a + diff * t
    }

    private fun drawSky(skyTop: FloatArray, skyHorizon: FloatArray, sunColor: FloatArray) {
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(false)
        GLES30.glUseProgram(skyProgram)

        GLES30.glUniform3fv(uSkyTopLoc, 1, skyTop, 0)
        GLES30.glUniform3fv(uSkyHorizonLoc, 1, skyHorizon, 0)
        GLES30.glUniform3fv(uSunColorLoc, 1, sunColor, 0)

        if (aSkyPosLoc >= 0) {
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, skyVbo)
            GLES30.glEnableVertexAttribArray(aSkyPosLoc)
            GLES30.glVertexAttribPointer(aSkyPosLoc, 2, GLES30.GL_FLOAT, false, 8, 0)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
            GLES30.glDisableVertexAttribArray(aSkyPosLoc)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        }
        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    }

    private fun drawMesh(
        vbo: Int,
        vertexCount: Int,
        useCarTint: Boolean,
        bodyHex: Int,
        accentHex: Int,
        neonHex: Int,
        alpha: Float
    ) {
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES30.glUniformMatrix4fv(uMvpLoc, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(uModelLoc, 1, false, modelMatrix, 0)
        GLES30.glUniform1f(uUseTintLoc, if (useCarTint) 1f else 0f)
        GLES30.glUniform1f(uAlphaLoc, alpha)

        if (useCarTint) {
            setColorUniform(uBodyColorLoc, bodyHex)
            setColorUniform(uAccentColorLoc, accentHex)
            setColorUniform(uNeonColorLoc, neonHex)
        }

        if (lastBoundVbo != vbo) {
            lastBoundVbo = vbo
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
            val stride = MeshBuilder.FLOATS_PER_VERTEX * 4
            if (aPosLoc >= 0) GLES30.glVertexAttribPointer(aPosLoc, 3, GLES30.GL_FLOAT, false, stride, 0)
            if (aNormalLoc >= 0) GLES30.glVertexAttribPointer(aNormalLoc, 3, GLES30.GL_FLOAT, false, stride, 12)
            if (aColorLoc >= 0) GLES30.glVertexAttribPointer(aColorLoc, 3, GLES30.GL_FLOAT, false, stride, 24)
        }

        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, vertexCount)
    }

    private fun setColorUniform(location: Int, argb: Int) {
        val r = ((argb ushr 16) and 0xFF) / 255f
        val g = ((argb ushr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        GLES30.glUniform3f(location, r, g, b)
    }

    private fun uploadVbo(mesh: MeshBuilder.MeshData): Int {
        val ids = IntArray(1)
        GLES30.glGenBuffers(1, ids, 0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, ids[0])
        mesh.buffer.position(0)
        GLES30.glBufferData(
            GLES30.GL_ARRAY_BUFFER,
            mesh.vertices.size * 4,
            mesh.buffer,
            GLES30.GL_STATIC_DRAW
        )
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        return ids[0]
    }

    private fun createProgram(vsSource: String, fsSource: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vsSource)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fsSource)
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        return shader
    }

    companion object {
        private val SKY_VS = """
            #version 300 es
            in vec2 aPosition;
            out vec2 vUv;
            void main() {
                vUv = aPosition * 0.5 + 0.5;
                gl_Position = vec4(aPosition, 0.999, 1.0);
            }
        """.trimIndent()

        private val SKY_FS = """
            #version 300 es
            precision mediump float;
            in vec2 vUv;
            uniform vec3 uSkyTop;
            uniform vec3 uSkyHorizon;
            uniform vec3 uSunColor;
            out vec4 fragColor;
            void main() {
                float h = clamp((vUv.y - 0.38) / 0.62, 0.0, 1.0);
                vec3 sky = mix(uSkyHorizon, uSkyTop, h * 0.85 + h * h * 0.15);
                vec2 delta = (vUv - vec2(0.5, 0.45)) * vec2(1.75, 1.0);
                float dist = length(delta);
                float sun = smoothstep(0.17, 0.155, dist);
                float glow = smoothstep(0.45, 0.12, dist) * 0.35;
                vec3 col = mix(sky, uSunColor, sun) + uSunColor * glow;
                fragColor = vec4(col, 1.0);
            }
        """.trimIndent()

        private val WORLD_VS = """
            #version 300 es
            in vec3 aPos;
            in vec3 aNormal;
            in vec3 aColor;
            uniform mat4 uMvp;
            uniform mat4 uModel;
            out vec3 vNormal;
            out vec3 vColor;
            out vec3 vWorldPos;
            out float vDist;
            void main() {
                vec4 worldPos = uModel * vec4(aPos, 1.0);
                vec4 clip = uMvp * vec4(aPos, 1.0);
                gl_Position = clip;
                vNormal = mat3(uModel) * aNormal;
                vColor = aColor;
                vWorldPos = worldPos.xyz;
                vDist = clip.w;
            }
        """.trimIndent()

        private val WORLD_FS = """
            #version 300 es
            precision mediump float;
            in vec3 vNormal;
            in vec3 vColor;
            in vec3 vWorldPos;
            in float vDist;
            uniform float uUseTint;
            uniform vec3 uBodyColor;
            uniform vec3 uAccentColor;
            uniform vec3 uNeonColor;
            uniform vec3 uFogColor;
            uniform vec3 uSkyTop;
            uniform vec3 uEyePos;
            uniform float uAlpha;
            out vec4 fragColor;
            const vec3 SUN_DIR = vec3(0.4506, 0.8211, 0.3505);
            void main() {
                vec3 n = normalize(vNormal);
                float diff = max(dot(n, SUN_DIR), 0.0);
                vec3 hemi = mix(uFogColor, uSkyTop, n.y * 0.5 + 0.5) * 0.26;
                vec3 lit;
                if (uUseTint > 0.5) {
                    vec3 baseCol = vColor;
                    float emissive = 0.0;
                    float specPower = 60.0;
                    float specStrength = 0.88;
                    if (vColor.r > 0.9 && vColor.g < 0.1 && vColor.b < 0.1) {
                        baseCol = uBodyColor;
                        specPower = 64.0;
                        specStrength = 0.95;
                    } else if (vColor.g > 0.9 && vColor.r < 0.1 && vColor.b < 0.1) {
                        baseCol = uAccentColor;
                        specPower = 42.0;
                        specStrength = 0.64;
                    } else if (vColor.b > 0.9 && vColor.r < 0.1 && vColor.g < 0.1) {
                        baseCol = uNeonColor;
                        emissive = 0.95;
                    } else if (vColor.r > 0.90 && vColor.g > 0.90 && vColor.b > 0.78) {
                        emissive = 0.88;
                        specPower = 80.0;
                        specStrength = 1.0;
                    } else if (vColor.b > 0.20 && vColor.r < 0.08 && vColor.g < 0.13) {
                        specPower = 110.0;
                        specStrength = 1.45;
                    } else if (vColor.r < 0.18 && vColor.g < 0.18 && vColor.b < 0.18) {
                        specPower = 14.0;
                        specStrength = 0.18;
                    } else {
                        specPower = 72.0;
                        specStrength = 0.95;
                    }
                    vec3 viewDir = normalize(uEyePos - vWorldPos);
                    vec3 halfDir = normalize(SUN_DIR + viewDir);
                    float spec = pow(max(dot(n, halfDir), 0.001), specPower) * specStrength;
                    float rimBase = 1.0 - max(dot(n, viewDir), 0.0);
                    float rim = rimBase * rimBase * rimBase * 0.36;
                    lit = baseCol * (0.40 + 0.62 * diff + emissive) + hemi + vec3(spec) + uNeonColor * rim * 0.38;
                } else {
                    lit = vColor * (0.42 + 0.62 * diff) + hemi;
                }
                float fog = clamp((vDist - 180.0) / 560.0, 0.0, 0.86);
                fragColor = vec4(mix(lit, uFogColor, fog), uAlpha);
            }
        """.trimIndent()
    }
}
