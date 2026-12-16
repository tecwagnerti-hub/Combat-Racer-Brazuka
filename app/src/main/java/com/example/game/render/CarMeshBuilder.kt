package com.example.game.render

import com.example.game.model.CarBodyStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Watertight, sculpted 3D supercar & motorsport wheel builder.
 *
 * All body zones (front bumper corners -> front wheel arch -> doors -> rear wheel arch -> rear quarters)
 * share exact edge coordinates with hood/cabin/rear-deck panels so there are zero hollow gaps or cone artifacts.
 */
object CarMeshBuilder {

    const val WHEEL_FRONT_X = 0.89f
    const val WHEEL_REAR_X = 0.91f
    const val WHEEL_FRONT_Z = 1.44f
    const val WHEEL_REAR_Z = -1.42f
    const val WHEEL_Y = 0.335f
    const val WHEEL_RADIUS = 0.335f

    private val BODY_COL = floatArrayOf(1f, 0f, 0f)
    private val ACCENT_COL = floatArrayOf(0f, 1f, 0f)
    private val NEON_COL = floatArrayOf(0f, 0f, 1f)
    private val GLASS_COL = floatArrayOf(0.05f, 0.11f, 0.24f)
    private val HEADLIGHT_COL = floatArrayOf(0.98f, 0.97f, 0.86f)
    private val CARBON_COL = floatArrayOf(0.11f, 0.12f, 0.14f)
    private val DARK_LINER_COL = floatArrayOf(0.05f, 0.05f, 0.065f)
    private val CHROME_COL = floatArrayOf(0.76f, 0.80f, 0.86f)
    private val CALIPER_COL = floatArrayOf(0.94f, 0.14f, 0.18f)
    private val TIRE_COL = floatArrayOf(0.085f, 0.088f, 0.10f)
    private val TIRE_SHOULDER_COL = floatArrayOf(0.115f, 0.12f, 0.135f)
    private val RIM_ALLOY_COL = floatArrayOf(0.80f, 0.84f, 0.90f)
    private val RIM_BARREL_COL = floatArrayOf(0.18f, 0.20f, 0.25f)
    private val ROTOR_COL = floatArrayOf(0.50f, 0.54f, 0.60f)
    private val CENTER_LOCK_COL = floatArrayOf(0.92f, 0.68f, 0.16f)

    fun buildCarBodyMesh(style: CarBodyStyle): MeshBuilder.MeshData {
        val out = ArrayList<Float>(18_000)
        if (style == CarBodyStyle.VIPER_GT) {
            buildViperGt(out)
        } else {
            buildApexR8(out)
        }
        return MeshBuilder.MeshData(out.toFloatArray())
    }

    /**
     * 20-segment motorsport forged Y-spoke wheel (radius = 0.335m matching WHEEL_Y).
     */
    fun buildWheelMesh(): MeshBuilder.MeshData {
        val out = ArrayList<Float>(4500)
        val segs = 20
        val rTire = WHEEL_RADIUS
        val rShoulder = 0.310f
        val rRimOuter = 0.228f
        val rRimInner = 0.206f
        val rRotor = 0.172f
        val rHub = 0.064f
        val hwTread = 0.132f
        val hwWall = 0.156f
        val hwRim = 0.148f
        val hwBarrel = 0.114f

        for (i in 0 until segs) {
            val a0 = (i.toFloat() / segs) * 2f * PI.toFloat()
            val a1 = ((i + 1).toFloat() / segs) * 2f * PI.toFloat()
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)

            // Smooth cylindrical tire tread
            emitSmoothQuad(
                out,
                pt(-hwTread, s0 * rTire, c0 * rTire), nrm(0f, s0, c0),
                pt(hwTread, s0 * rTire, c0 * rTire), nrm(0f, s0, c0),
                pt(hwTread, s1 * rTire, c1 * rTire), nrm(0f, s1, c1),
                pt(-hwTread, s1 * rTire, c1 * rTire), nrm(0f, s1, c1),
                TIRE_COL
            )

            // Beveled tire shoulders
            emitSmoothQuad(
                out,
                pt(hwTread, s0 * rTire, c0 * rTire), nrm(0.45f, s0 * 0.89f, c0 * 0.89f),
                pt(hwWall, s0 * rShoulder, c0 * rShoulder), nrm(0.75f, s0 * 0.66f, c0 * 0.66f),
                pt(hwWall, s1 * rShoulder, c1 * rShoulder), nrm(0.75f, s1 * 0.66f, c1 * 0.66f),
                pt(hwTread, s1 * rTire, c1 * rTire), nrm(0.45f, s1 * 0.89f, c1 * 0.89f),
                TIRE_SHOULDER_COL
            )
            emitSmoothQuad(
                out,
                pt(-hwWall, s0 * rShoulder, c0 * rShoulder), nrm(-0.75f, s0 * 0.66f, c0 * 0.66f),
                pt(-hwTread, s0 * rTire, c0 * rTire), nrm(-0.45f, s0 * 0.89f, c0 * 0.89f),
                pt(-hwTread, s1 * rTire, c1 * rTire), nrm(-0.45f, s1 * 0.89f, c1 * 0.89f),
                pt(-hwWall, s1 * rShoulder, c1 * rShoulder), nrm(-0.75f, s1 * 0.66f, c1 * 0.66f),
                TIRE_SHOULDER_COL
            )

            // Tire sidewalls
            emitQuad(
                out,
                pt(hwRim, s0 * rRimOuter, c0 * rRimOuter),
                pt(hwRim, s1 * rRimOuter, c1 * rRimOuter),
                pt(hwWall, s1 * rShoulder, c1 * rShoulder),
                pt(hwWall, s0 * rShoulder, c0 * rShoulder),
                TIRE_COL
            )
            emitQuad(
                out,
                pt(-hwWall, s0 * rShoulder, c0 * rShoulder),
                pt(-hwWall, s1 * rShoulder, c1 * rShoulder),
                pt(-hwRim, s1 * rRimOuter, c1 * rRimOuter),
                pt(-hwRim, s0 * rRimOuter, c0 * rRimOuter),
                TIRE_COL
            )

            // Polished alloy rim lip
            emitQuad(
                out,
                pt(hwRim - 0.014f, s0 * rRimInner, c0 * rRimInner),
                pt(hwRim - 0.014f, s1 * rRimInner, c1 * rRimInner),
                pt(hwRim, s1 * rRimOuter, c1 * rRimOuter),
                pt(hwRim, s0 * rRimOuter, c0 * rRimOuter),
                RIM_ALLOY_COL
            )
            emitQuad(
                out,
                pt(-hwRim, s0 * rRimOuter, c0 * rRimOuter),
                pt(-hwRim, s1 * rRimOuter, c1 * rRimOuter),
                pt(-hwRim + 0.014f, s1 * rRimInner, c1 * rRimInner),
                pt(-hwRim + 0.014f, s0 * rRimInner, c0 * rRimInner),
                RIM_ALLOY_COL
            )

            // Deep recessed wheel barrel
            emitSmoothQuad(
                out,
                pt(-hwBarrel, s0 * rRimInner, c0 * rRimInner), nrm(0f, -s0, -c0),
                pt(hwRim - 0.014f, s0 * rRimInner, c0 * rRimInner), nrm(0f, -s0, -c0),
                pt(hwRim - 0.014f, s1 * rRimInner, c1 * rRimInner), nrm(0f, -s1, -c1),
                pt(-hwBarrel, s1 * rRimInner, c1 * rRimInner), nrm(0f, -s1, -c1),
                RIM_BARREL_COL
            )

            // Slotted brake rotor disc (+X outward normal)
            val slotCol = if (i % 4 == 0) RIM_BARREL_COL else ROTOR_COL
            emitTri(
                out,
                pt(0.042f, 0f, 0f),
                pt(0.042f, s1 * rRotor, c1 * rRotor),
                pt(0.042f, s0 * rRotor, c0 * rRotor),
                slotCol
            )
            // Inner wheel backing cap (-X outward normal)
            emitTri(
                out,
                pt(-hwBarrel, 0f, 0f),
                pt(-hwBarrel, s0 * rRimInner, c0 * rRimInner),
                pt(-hwBarrel, s1 * rRimInner, c1 * rRimInner),
                RIM_BARREL_COL
            )
        }

        // 5 Twin-Spoke (Y-Spoke) Alloy Spokes
        for (k in 0 until 5) {
            val baseAng = (k.toFloat() / 5f) * 2f * PI.toFloat()
            for (branch in intArrayOf(-1, 1)) {
                val aInner = baseAng + branch * 0.06f
                val aOuter = baseAng + branch * 0.24f
                emitSpokeBar(
                    out,
                    xIn = 0.095f, yIn = sin(aInner) * rHub, zIn = cos(aInner) * rHub,
                    xOut = hwRim - 0.016f, yOut = sin(aOuter) * rRimInner, zOut = cos(aOuter) * rRimInner,
                    halfThick = 0.014f,
                    halfDepth = 0.013f,
                    col = RIM_ALLOY_COL
                )
            }
        }

        // Gold Anodized Center-Lock Hub Nut
        val hubSegs = 8
        for (i in 0 until hubSegs) {
            val a0 = (i.toFloat() / hubSegs) * 2f * PI.toFloat()
            val a1 = ((i + 1).toFloat() / hubSegs) * 2f * PI.toFloat()
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            emitQuad(
                out,
                pt(0.114f, s0 * 0.046f, c0 * 0.046f),
                pt(0.114f, s1 * 0.046f, c1 * 0.046f),
                pt(0.100f, s1 * rHub, c1 * rHub),
                pt(0.100f, s0 * rHub, c0 * rHub),
                RIM_BARREL_COL
            )
            emitQuad(
                out,
                pt(0.114f, s0 * 0.040f, c0 * 0.040f),
                pt(0.142f, s0 * 0.032f, c0 * 0.032f),
                pt(0.142f, s1 * 0.032f, c1 * 0.032f),
                pt(0.114f, s1 * 0.040f, c1 * 0.040f),
                CENTER_LOCK_COL
            )
            emitTri(
                out,
                pt(0.142f, 0f, 0f),
                pt(0.142f, s1 * 0.032f, c1 * 0.032f),
                pt(0.142f, s0 * 0.032f, c0 * 0.032f),
                CENTER_LOCK_COL
            )
        }

        return MeshBuilder.MeshData(out.toFloatArray())
    }

    // =========================================================================
    // HERO CAR 1: VIPER GTS-R BLUR (Front-V10 GT Coupe)
    // =========================================================================
    private fun buildViperGt(out: MutableList<Float>) {
        // Shared profile functions guarantee 100% flush, seamless connections across all panels!
        val rFrontArch = 0.390f
        val rRearArch = 0.405f
        val zFArchF = WHEEL_FRONT_Z + rFrontArch // 1.83
        val zFArchR = WHEEL_FRONT_Z - rFrontArch // 1.05
        val zRArchF = WHEEL_REAR_Z + rRearArch   // -1.015
        val zRArchR = WHEEL_REAR_Z - rRearArch   // -1.825

        fun hoodEdgeX(z: Float): Float = when {
            z >= 1.83f -> lerp(0.84f, 0.72f, ((z - 1.83f) / (2.34f - 1.83f)).coerceIn(0f, 1f))
            z >= 0.76f -> lerp(0.82f, 0.84f, ((z - 0.76f) / (1.83f - 0.76f)).coerceIn(0f, 1f))
            z >= -1.48f -> lerp(0.82f, 0.82f, 0f)
            else -> lerp(0.82f, 0.80f, ((-1.48f - z) / (-1.48f - (-2.28f))).coerceIn(0f, 1f))
        }

        fun beltHeightY(z: Float): Float = when {
            z >= 1.83f -> lerp(0.70f, 0.48f, ((z - 1.83f) / (2.34f - 1.83f)).coerceIn(0f, 1f))
            z >= 1.44f -> lerp(0.79f, 0.70f, ((z - 1.44f) / (1.83f - 1.44f)).coerceIn(0f, 1f))
            z >= 0.76f -> lerp(0.79f, 0.79f, 0f)
            z >= -1.015f -> lerp(0.84f, 0.79f, ((z - (-1.015f)) / (0.76f - (-1.015f))).coerceIn(0f, 1f))
            z >= -1.42f -> lerp(0.87f, 0.84f, ((z - (-1.42f)) / (-1.015f - (-1.42f))).coerceIn(0f, 1f))
            else -> lerp(0.85f, 0.87f, ((z - (-2.28f)) / (-1.42f - (-2.28f))).coerceIn(0f, 1f))
        }

        fun outerFlankX(z: Float): Float = when {
            z >= 1.83f -> lerp(1.06f, 0.92f, ((z - 1.83f) / (2.34f - 1.83f)).coerceIn(0f, 1f))
            z >= 1.05f -> 1.07f
            z >= 0.00f -> lerp(0.98f, 1.04f, (z / 1.05f).coerceIn(0f, 1f))
            z >= -1.015f -> lerp(1.11f, 0.98f, ((z - (-1.015f)) / 1.015f).coerceIn(0f, 1f))
            z >= -1.825f -> 1.12f
            else -> lerp(0.95f, 1.10f, ((z - (-2.28f)) / (-1.825f - (-2.28f))).coerceIn(0f, 1f))
        }

        // 1. Structural Chassis Underbody & Enclosed Wheel-Well Tubs
        buildUnderbodyAndWheelWells(out, zFront = 2.34f, zRear = -2.28f, yFloor = 0.16f, wellInnerX = 0.67f)

        // 2. Smoothly Contoured Long V10 Hood (using exact shared hoodEdgeX & beltHeightY)
        val hoodZs = floatArrayOf(2.34f, 2.08f, 1.83f, 1.44f, 1.05f, 0.76f)
        val hoodGrid = Array(hoodZs.size) { i ->
            val z = hoodZs[i]
            val hw = hoodEdgeX(z)
            val yE = beltHeightY(z)
            val bulge = when {
                z >= 1.83f -> 0.05f
                z >= 1.05f -> 0.08f
                else -> 0.06f
            }
            hoodRow(z = z, hw = hw, yEdge = yE, yMid = yE + bulge * 0.70f, yCenter = yE + bulge)
        }
        emitSmoothSurfaceGrid(out, hoodGrid, BODY_COL)

        // Twin Hood Heat-Extractor Louvers
        for (side in intArrayOf(-1, 1)) {
            emitRotatedBox(out, side * 0.42f, 0.80f, 1.40f, 0.24f, 0.03f, 0.36f, -3f, 0f, side * 4f, DARK_LINER_COL)
            for (slat in -1..1) {
                emitRotatedBox(out, side * 0.42f, 0.815f, 1.40f + slat * 0.10f, 0.22f, 0.016f, 0.04f, -18f, 0f, side * 4f, CARBON_COL)
            }
        }

        // 3. Watertight Front Bumper Sides -> Front Wheel Arch Fender -> Doors -> Rear Arch -> Rear Quarters
        buildQuarterPanelSection(
            out,
            zFront = 2.34f, zBack = zFArchF,
            xTopF = hoodEdgeX(2.34f), xTopB = hoodEdgeX(zFArchF),
            yTopF = beltHeightY(2.34f), yTopB = beltHeightY(zFArchF),
            xSideF = outerFlankX(2.34f), xSideB = outerFlankX(zFArchF),
            yBotF = 0.18f, yBotB = 0.18f,
            col = BODY_COL
        )

        buildWatertightWheelArchPanel(
            out,
            zWheel = WHEEL_FRONT_Z,
            yWheel = WHEEL_Y,
            rArch = rFrontArch,
            yBottom = 0.18f,
            xLip = 0.99f,
            xSideAt = ::outerFlankX,
            xTopAt = ::hoodEdgeX,
            yTopAt = ::beltHeightY,
            col = BODY_COL
        )

        buildDoorSidePanels(
            out,
            zPoints = floatArrayOf(zFArchR, 0.55f, 0.00f, -0.50f, zRArchF),
            xBottom = floatArrayOf(1.04f, 1.00f, 0.99f, 1.02f, 1.08f),
            xCrease = floatArrayOf(0.96f, 0.92f, 0.92f, 0.98f, 1.05f),
            xBelt = floatArrayOf(outerFlankX(zFArchR), 0.99f, 0.98f, 1.04f, outerFlankX(zRArchF)),
            xTop = floatArrayOf(hoodEdgeX(zFArchR), 0.80f, 0.79f, 0.80f, hoodEdgeX(zRArchF)),
            yBottom = 0.18f,
            yCrease = 0.45f,
            yBeltAt = { z -> beltHeightY(z) - 0.03f },
            yTopAt = ::beltHeightY,
            sidePanelCol = BODY_COL
        )

        buildWatertightWheelArchPanel(
            out,
            zWheel = WHEEL_REAR_Z,
            yWheel = WHEEL_Y,
            rArch = rRearArch,
            yBottom = 0.18f,
            xLip = 1.03f,
            xSideAt = ::outerFlankX,
            xTopAt = ::hoodEdgeX,
            yTopAt = ::beltHeightY,
            col = BODY_COL
        )

        buildQuarterPanelSection(
            out,
            zFront = zRArchR, zBack = -2.28f,
            xTopF = hoodEdgeX(zRArchR), xTopB = hoodEdgeX(-2.28f),
            yTopF = beltHeightY(zRArchR), yTopB = beltHeightY(-2.28f),
            xSideF = outerFlankX(zRArchR), xSideB = outerFlankX(-2.28f),
            yBotF = 0.22f, yBotB = 0.26f,
            col = BODY_COL
        )

        // Viper Side-Sill Exhaust Ports, Fender Gill & Carbon Side Skirts
        for (side in intArrayOf(-1, 1)) {
            emitBox(out, side * 1.01f, 0.165f, 0.02f, 0.14f, 0.05f, 2.02f, CARBON_COL)
            emitBox(out, side * 1.07f, 0.21f, -0.84f, 0.05f, 0.12f, 0.22f, CARBON_COL)
            emitBox(out, side * 1.02f, 0.27f, -0.62f, 0.06f, 0.085f, 0.22f, CHROME_COL)
            emitBox(out, side * 1.035f, 0.27f, -0.62f, 0.03f, 0.05f, 0.14f, DARK_LINER_COL)
            emitRotatedBox(out, side * 0.99f, 0.54f, 0.94f, 0.05f, 0.20f, 0.14f, 0f, side * -12f, 0f, DARK_LINER_COL)
        }

        // 4. Front Fascia + Recessed Grille + Headlights + Carbon Splitter
        buildViperFrontFascia(out)

        // 5. Fastback Cabin (Windshield, A/B/C Pillars, Double-Bubble Roof, Side Glass, Fastback Window)
        buildFastbackCabin(
            out,
            zWindshieldBot = 0.76f, zWindshieldTop = 0.10f,
            zRoofRear = -0.68f, zFastbackRear = -1.48f,
            wBelt = 0.80f, wRoof = 0.58f, wRearDeck = 0.74f,
            yBelt = 0.79f, yRoof = 1.18f, yRearDeck = 0.87f,
            doubleBubble = true
        )

        // 6. Smooth Rear Deck matching hoodEdgeX & beltHeightY
        val deckZs = floatArrayOf(-1.48f, -1.88f, -2.28f)
        val rearDeckGrid = Array(deckZs.size) { i ->
            val z = deckZs[i]
            val hw = hoodEdgeX(z)
            val yE = beltHeightY(z)
            hoodRow(z = z, hw = hw, yEdge = yE, yMid = yE + 0.025f, yCenter = yE + 0.025f)
        }
        emitSmoothSurfaceGrid(out, rearDeckGrid, BODY_COL)

        // Twin Viper Racing Stripes cleanly contoured over hood, roof, and rear deck
        for (side in intArrayOf(-1, 1)) {
            val sx = side * 0.155f
            emitRotatedBox(out, sx, 0.65f, 2.04f, 0.145f, 0.025f, 0.56f, 21f, 0f, 0f, ACCENT_COL)
            emitRotatedBox(out, sx, 0.845f, 1.28f, 0.145f, 0.025f, 1.04f, 4f, 0f, 0f, ACCENT_COL)
            emitBox(out, sx, 1.195f, -0.30f, 0.145f, 0.025f, 0.78f, ACCENT_COL)
            emitRotatedBox(out, sx, 0.885f, -1.88f, 0.145f, 0.025f, 0.76f, -1f, 0f, 0f, ACCENT_COL)
        }

        // 7. Rear Fascia, 5-Fin Diffuser, Quad Exhausts, LED Tail Lights & GT Wing
        buildRearBumperAssembly(out, zRear = -2.28f, halfW = 0.94f, quadExhaust = true, fullWidthLightBar = false)
        emitRotatedBox(out, 0f, 0.90f, -2.24f, 1.58f, 0.075f, 0.15f, -22f, 0f, 0f, BODY_COL)
        buildSculptedGtWing(out, wingZ = -2.14f, wingY = 1.23f, span = 2.06f, chord = 0.38f, pylonX = 0.44f, bladeCol = ACCENT_COL)

        buildWingMirrors(out, x = 0.98f, y = 0.84f, z = 0.46f, capCol = ACCENT_COL)
        buildStationaryCalipers(out)
        buildUnderglowStrips(out)
    }

    // =========================================================================
    // HERO CAR 2: APEX R8 LMS (Mid-Engine GT3 Prototype)
    // =========================================================================
    private fun buildApexR8(out: MutableList<Float>) {
        val rFrontArch = 0.385f
        val rRearArch = 0.405f
        val zFArchF = WHEEL_FRONT_Z + rFrontArch // 1.825
        val zFArchR = WHEEL_FRONT_Z - rFrontArch // 1.055
        val zRArchF = WHEEL_REAR_Z + rRearArch   // -1.015
        val zRArchR = WHEEL_REAR_Z - rRearArch   // -1.825

        fun hoodEdgeX(z: Float): Float = when {
            z >= 1.825f -> lerp(0.85f, 0.76f, ((z - 1.825f) / (2.30f - 1.825f)).coerceIn(0f, 1f))
            z >= 0.94f -> lerp(0.82f, 0.85f, ((z - 0.94f) / (1.825f - 0.94f)).coerceIn(0f, 1f))
            z >= -1.42f -> 0.82f
            else -> lerp(0.80f, 0.82f, ((z - (-2.24f)) / (-1.42f - (-2.24f))).coerceIn(0f, 1f))
        }

        fun beltHeightY(z: Float): Float = when {
            z >= 1.825f -> lerp(0.66f, 0.41f, ((z - 1.825f) / (2.30f - 1.825f)).coerceIn(0f, 1f))
            z >= 1.44f -> lerp(0.76f, 0.66f, ((z - 1.44f) / (1.825f - 1.44f)).coerceIn(0f, 1f))
            z >= 0.94f -> 0.76f
            z >= -1.015f -> lerp(0.83f, 0.76f, ((z - (-1.015f)) / (0.94f - (-1.015f))).coerceIn(0f, 1f))
            z >= -1.42f -> lerp(0.85f, 0.83f, ((z - (-1.42f)) / (-1.015f - (-1.42f))).coerceIn(0f, 1f))
            else -> lerp(0.82f, 0.85f, ((z - (-2.24f)) / (-1.42f - (-2.24f))).coerceIn(0f, 1f))
        }

        fun outerFlankX(z: Float): Float = when {
            z >= 1.825f -> lerp(1.06f, 0.94f, ((z - 1.825f) / (2.30f - 1.825f)).coerceIn(0f, 1f))
            z >= 1.055f -> 1.07f
            z >= 0.00f -> lerp(0.96f, 1.04f, (z / 1.055f).coerceIn(0f, 1f))
            z >= -1.015f -> lerp(1.12f, 0.96f, ((z - (-1.015f)) / 1.015f).coerceIn(0f, 1f))
            z >= -1.825f -> 1.13f
            else -> lerp(0.96f, 1.11f, ((z - (-2.24f)) / (-1.825f - (-2.24f))).coerceIn(0f, 1f))
        }

        // 1. Low-Slung GT3 Chassis Tub & Enclosed Wheel Wells
        buildUnderbodyAndWheelWells(out, zFront = 2.30f, zRear = -2.24f, yFloor = 0.145f, wellInnerX = 0.67f)

        // 2. Razor-Low Wedged Front Hood
        val hoodZs = floatArrayOf(2.30f, 2.04f, 1.825f, 1.44f, 1.055f, 0.94f)
        val hoodGrid = Array(hoodZs.size) { i ->
            val z = hoodZs[i]
            val hw = hoodEdgeX(z)
            val yE = beltHeightY(z)
            hoodRow(z = z, hw = hw, yEdge = yE, yMid = yE + 0.035f, yCenter = yE + 0.042f)
        }
        emitSmoothSurfaceGrid(out, hoodGrid, BODY_COL)

        // Central Hood NACA Cooling Duct
        emitRotatedBox(out, 0f, 0.665f, 1.54f, 0.42f, 0.035f, 0.42f, -13f, 0f, 0f, DARK_LINER_COL)
        emitRotatedBox(out, 0f, 0.69f, 1.46f, 0.38f, 0.018f, 0.045f, -18f, 0f, 0f, CARBON_COL)

        // 3. Watertight Front Bumper Sides -> Front Arch -> Doors -> Rear Arch -> Rear Quarters
        buildQuarterPanelSection(
            out,
            zFront = 2.30f, zBack = zFArchF,
            xTopF = hoodEdgeX(2.30f), xTopB = hoodEdgeX(zFArchF),
            yTopF = beltHeightY(2.30f), yTopB = beltHeightY(zFArchF),
            xSideF = outerFlankX(2.30f), xSideB = outerFlankX(zFArchF),
            yBotF = 0.16f, yBotB = 0.16f,
            col = BODY_COL
        )

        buildWatertightWheelArchPanel(
            out,
            zWheel = WHEEL_FRONT_Z,
            yWheel = WHEEL_Y,
            rArch = rFrontArch,
            yBottom = 0.16f,
            xLip = 0.99f,
            xSideAt = ::outerFlankX,
            xTopAt = ::hoodEdgeX,
            yTopAt = ::beltHeightY,
            col = BODY_COL
        )

        buildDoorSidePanels(
            out,
            zPoints = floatArrayOf(zFArchR, 0.52f, 0.02f, -0.42f, zRArchF),
            xBottom = floatArrayOf(1.04f, 1.00f, 0.99f, 1.02f, 1.09f),
            xCrease = floatArrayOf(0.95f, 0.90f, 0.89f, 0.91f, 1.05f),
            xBelt = floatArrayOf(outerFlankX(zFArchR), 0.97f, 0.95f, 1.00f, outerFlankX(zRArchF)),
            xTop = floatArrayOf(hoodEdgeX(zFArchR), 0.78f, 0.78f, 0.80f, hoodEdgeX(zRArchF)),
            yBottom = 0.16f,
            yCrease = 0.42f,
            yBeltAt = { z -> beltHeightY(z) - 0.03f },
            yTopAt = ::beltHeightY,
            sidePanelCol = BODY_COL
        )

        buildWatertightWheelArchPanel(
            out,
            zWheel = WHEEL_REAR_Z,
            yWheel = WHEEL_Y,
            rArch = rRearArch,
            yBottom = 0.16f,
            xLip = 1.03f,
            xSideAt = ::outerFlankX,
            xTopAt = ::hoodEdgeX,
            yTopAt = ::beltHeightY,
            col = BODY_COL
        )

        buildQuarterPanelSection(
            out,
            zFront = zRArchR, zBack = -2.24f,
            xTopF = hoodEdgeX(zRArchR), xTopB = hoodEdgeX(-2.24f),
            yTopF = beltHeightY(zRArchR), yTopB = beltHeightY(-2.24f),
            xSideF = outerFlankX(zRArchR), xSideB = outerFlankX(-2.24f),
            yBotF = 0.20f, yBotB = 0.24f,
            col = BODY_COL
        )

        // Extended Carbon Side Skirts & Signature R8 Vertical Side-Blade
        for (side in intArrayOf(-1, 1)) {
            emitBox(out, side * 1.02f, 0.155f, 0.02f, 0.16f, 0.048f, 2.02f, CARBON_COL)
            emitBox(out, side * 1.08f, 0.21f, -0.84f, 0.055f, 0.13f, 0.24f, CARBON_COL)
            emitBox(out, side * 0.96f, 0.56f, -0.58f, 0.08f, 0.44f, 0.24f, DARK_LINER_COL)
            emitRotatedBox(out, side * 1.045f, 0.62f, -0.68f, 0.075f, 0.62f, 0.42f, -8f, side * -5f, 0f, ACCENT_COL)
        }

        // 4. Front Singleframe Grille + LED Blades + Splitter
        buildApexFrontFascia(out)

        // 5. Cab-Forward Teardrop Canopy + Roof Snorkel Scoop
        buildFastbackCabin(
            out,
            zWindshieldBot = 0.94f, zWindshieldTop = 0.26f,
            zRoofRear = -0.48f, zFastbackRear = -0.84f,
            wBelt = 0.79f, wRoof = 0.58f, wRearDeck = 0.68f,
            yBelt = 0.76f, yRoof = 1.14f, yRearDeck = 0.95f,
            doubleBubble = false
        )
        emitRotatedBox(out, 0f, 1.18f, -0.30f, 0.24f, 0.13f, 0.62f, -4f, 0f, 0f, ACCENT_COL)
        emitBox(out, 0f, 1.18f, 0.02f, 0.18f, 0.08f, 0.04f, DARK_LINER_COL)
        emitBox(out, 0f, 1.05f, -0.78f, 0.06f, 0.18f, 0.44f, CARBON_COL)

        // 6. Exposed Mid-Engine V10 Louvered Bay + Painted Rear Deck Haunches
        for (side in intArrayOf(-1, 1)) {
            val sideDeck = arrayOf(
                arrayOf(pt(side * 0.42f, 0.87f, -0.72f), pt(side * hoodEdgeX(-0.72f), beltHeightY(-0.72f), -0.72f)),
                arrayOf(pt(side * 0.44f, 0.86f, -1.42f), pt(side * hoodEdgeX(-1.42f), beltHeightY(-1.42f), -1.42f)),
                arrayOf(pt(side * 0.44f, 0.83f, -2.24f), pt(side * hoodEdgeX(-2.24f), beltHeightY(-2.24f), -2.24f))
            )
            if (side > 0) {
                emitSmoothSurfaceGrid(out, sideDeck, BODY_COL)
            } else {
                val flipped = sideDeck.map { row -> arrayOf(row[1], row[0]) }.toTypedArray()
                emitSmoothSurfaceGrid(out, flipped, BODY_COL)
            }
        }
        emitBox(out, 0f, 0.72f, -1.32f, 0.84f, 0.08f, 1.16f, DARK_LINER_COL)
        emitBox(out, -0.17f, 0.78f, -1.28f, 0.20f, 0.08f, 0.84f, ACCENT_COL)
        emitBox(out, 0.17f, 0.78f, -1.28f, 0.20f, 0.08f, 0.84f, ACCENT_COL)
        emitBox(out, 0f, 0.81f, -1.28f, 0.12f, 0.06f, 0.76f, CHROME_COL)
        for (k in 0..4) {
            val lz = -0.86f - k * 0.21f
            emitRotatedBox(out, 0f, 0.84f - k * 0.01f, lz, 0.80f, 0.025f, 0.08f, -16f, 0f, 0f, CARBON_COL)
        }
        emitBox(out, 0f, 0.82f, -2.05f, 0.88f, 0.06f, 0.36f, CARBON_COL)

        buildRearBumperAssembly(out, zRear = -2.24f, halfW = 0.96f, quadExhaust = false, fullWidthLightBar = true)
        buildSculptedGtWing(out, wingZ = -2.14f, wingY = 1.24f, span = 2.10f, chord = 0.40f, pylonX = 0.38f, bladeCol = CARBON_COL)

        buildWingMirrors(out, x = 0.98f, y = 0.82f, z = 0.56f, capCol = ACCENT_COL)
        buildStationaryCalipers(out)
        buildUnderglowStrips(out)
    }

    // =========================================================================
    // WATERTIGHT FENDER, ARCH, AND BODY SHELL BUILDERS
    // =========================================================================

    private fun buildUnderbodyAndWheelWells(
        out: MutableList<Float>,
        zFront: Float,
        zRear: Float,
        yFloor: Float,
        wellInnerX: Float
    ) {
        val zFWellMax = WHEEL_FRONT_Z + 0.42f
        val zFWellMin = WHEEL_FRONT_Z - 0.42f
        val zRWellMax = WHEEL_REAR_Z + 0.44f
        val zRWellMin = WHEEL_REAR_Z - 0.44f

        // Center structural chassis pan
        emitBox(out, 0f, yFloor + 0.14f, (zFront + zRear) * 0.5f, wellInnerX * 2f, 0.28f, zFront - zRear - 0.08f, DARK_LINER_COL)

        // Enclosed dark wheel-well tubs behind all 4 wheels
        for (side in intArrayOf(-1, 1)) {
            // Front well tub
            emitBox(out, side * wellInnerX, 0.45f, WHEEL_FRONT_Z, 0.04f, 0.56f, zFWellMax - zFWellMin, DARK_LINER_COL)
            emitBox(out, side * 0.86f, 0.745f, WHEEL_FRONT_Z, 0.42f, 0.04f, zFWellMax - zFWellMin, DARK_LINER_COL)
            emitBox(out, side * 0.84f, 0.44f, zFWellMax, 0.38f, 0.54f, 0.04f, DARK_LINER_COL)
            emitBox(out, side * 0.84f, 0.44f, zFWellMin, 0.38f, 0.54f, 0.04f, DARK_LINER_COL)

            // Rear well tub
            emitBox(out, side * wellInnerX, 0.46f, WHEEL_REAR_Z, 0.04f, 0.58f, zRWellMax - zRWellMin, DARK_LINER_COL)
            emitBox(out, side * 0.88f, 0.765f, WHEEL_REAR_Z, 0.44f, 0.04f, zRWellMax - zRWellMin, DARK_LINER_COL)
            emitBox(out, side * 0.85f, 0.45f, zRWellMax, 0.40f, 0.56f, 0.04f, DARK_LINER_COL)
            emitBox(out, side * 0.85f, 0.45f, zRWellMin, 0.40f, 0.56f, 0.04f, DARK_LINER_COL)
        }
    }

    /**
     * Solid quarter-panel side wall between two Z stations (front bumper cheeks & rear quarters).
     * Connects top hood/deck edge seamlessly to the outer flank & lower sill with ZERO hollow corners.
     */
    private fun buildQuarterPanelSection(
        out: MutableList<Float>,
        zFront: Float,
        zBack: Float,
        xTopF: Float,
        xTopB: Float,
        yTopF: Float,
        yTopB: Float,
        xSideF: Float,
        xSideB: Float,
        yBotF: Float,
        yBotB: Float,
        col: FloatArray
    ) {
        val yCreaseF = yBotF + (yTopF - yBotF) * 0.86f
        val yCreaseB = yBotB + (yTopB - yBotB) * 0.86f
        val rightGrid = arrayOf(
            arrayOf(pt(xTopF, yTopF, zFront), pt(xSideF, yCreaseF, zFront), pt(xSideF - 0.02f, yBotF, zFront)),
            arrayOf(pt(xTopB, yTopB, zBack), pt(xSideB, yCreaseB, zBack), pt(xSideB - 0.02f, yBotB, zBack))
        )
        val leftGrid = arrayOf(
            arrayOf(pt(-xSideF + 0.02f, yBotF, zFront), pt(-xSideF, yCreaseF, zFront), pt(-xTopF, yTopF, zFront)),
            arrayOf(pt(-xSideB + 0.02f, yBotB, zBack), pt(-xSideB, yCreaseB, zBack), pt(-xTopB, yTopB, zBack))
        )
        emitSmoothSurfaceGrid(out, rightGrid, col)
        emitSmoothSurfaceGrid(out, leftGrid, col)
    }

    /**
     * Watertight flat-topped automotive fender panel with a semicircular wheel-arch cutout and inner lip.
     * Every top vertex sits on the true hood/beltline contour (no conical humps!), and front/back skirts
     * below axle height close solidly into the bumper and rocker sill.
     */
    private fun buildWatertightWheelArchPanel(
        out: MutableList<Float>,
        zWheel: Float,
        yWheel: Float,
        rArch: Float,
        yBottom: Float,
        xLip: Float,
        xSideAt: (Float) -> Float,
        xTopAt: (Float) -> Float,
        yTopAt: (Float) -> Float,
        col: FloatArray
    ) {
        val steps = 12
        val rightSideGrid = Array(steps + 1) { Array(3) { FloatArray(3) } }
        val leftSideGrid = Array(steps + 1) { Array(3) { FloatArray(3) } }
        val rightLipGrid = Array(steps + 1) { Array(2) { FloatArray(3) } }
        val leftLipGrid = Array(steps + 1) { Array(2) { FloatArray(3) } }

        for (i in 0..steps) {
            val theta = PI.toFloat() * (1f - i.toFloat() / steps) // PI (front) -> 0 (back)
            val z = zWheel - cos(theta) * rArch
            val yArch = yWheel + sin(theta) * rArch
            val xSide = xSideAt(z)
            val xTop = xTopAt(z)
            val yTop = yTopAt(z)
            val yCrease = (yTop - 0.045f).coerceAtLeast(yArch + 0.015f)

            rightSideGrid[i][0] = pt(xTop, yTop, z)
            rightSideGrid[i][1] = pt(xSide, yCrease, z)
            rightSideGrid[i][2] = pt(xSide, yArch, z)

            leftSideGrid[i][0] = pt(-xSide, yArch, z)
            leftSideGrid[i][1] = pt(-xSide, yCrease, z)
            leftSideGrid[i][2] = pt(-xTop, yTop, z)

            rightLipGrid[i][0] = pt(xSide, yArch, z)
            rightLipGrid[i][1] = pt(xLip, yArch, z)

            leftLipGrid[i][0] = pt(-xLip, yArch, z)
            leftLipGrid[i][1] = pt(-xSide, yArch, z)
        }

        emitSmoothSurfaceGrid(out, rightSideGrid, col)
        emitSmoothSurfaceGrid(out, leftSideGrid, col)
        emitFlatSurfaceGrid(out, rightLipGrid, CARBON_COL)
        emitFlatSurfaceGrid(out, leftLipGrid, CARBON_COL)

        // Close lower corner skirts from axle height (yWheel) down to yBottom at front & rear of arch
        val zFront = zWheel + rArch
        val zRear = zWheel - rArch
        val xSF = xSideAt(zFront)
        val xSR = xSideAt(zRear)

        for (side in intArrayOf(-1, 1)) {
            // Vertical front-of-arch strip (theta = PI down to yBottom, sealed to bumper edge)
            if (side > 0) {
                emitQuad(
                    out,
                    pt(xSF, yWheel, zFront), pt(xLip, yWheel, zFront),
                    pt(xLip, yBottom, zFront), pt(xSF - 0.02f, yBottom, zFront),
                    col
                )
                // Vertical rear-of-arch strip (theta = 0 down to yBottom, sealed to rocker sill)
                emitQuad(
                    out,
                    pt(xLip, yWheel, zRear), pt(xSR, yWheel, zRear),
                    pt(xSR - 0.02f, yBottom, zRear), pt(xLip, yBottom, zRear),
                    col
                )
            } else {
                emitQuad(
                    out,
                    pt(-xLip, yWheel, zFront), pt(-xSF, yWheel, zFront),
                    pt(-xSF + 0.02f, yBottom, zFront), pt(-xLip, yBottom, zFront),
                    col
                )
                emitQuad(
                    out,
                    pt(-xSR, yWheel, zRear), pt(-xLip, yWheel, zRear),
                    pt(-xLip, yBottom, zRear), pt(-xSR + 0.02f, yBottom, zRear),
                    col
                )
            }
        }
    }

    private fun buildDoorSidePanels(
        out: MutableList<Float>,
        zPoints: FloatArray,
        xBottom: FloatArray,
        xCrease: FloatArray,
        xBelt: FloatArray,
        xTop: FloatArray,
        yBottom: Float,
        yCrease: Float,
        yBeltAt: (Float) -> Float,
        yTopAt: (Float) -> Float,
        sidePanelCol: FloatArray
    ) {
        val n = zPoints.size
        val rightGrid = Array(n) { i ->
            val z = zPoints[i]
            arrayOf(
                pt(xTop[i], yTopAt(z), z),
                pt(xBelt[i], yBeltAt(z), z),
                pt(xCrease[i], yCrease, z),
                pt(xBottom[i], yBottom, z)
            )
        }
        val leftGrid = Array(n) { i ->
            val z = zPoints[i]
            arrayOf(
                pt(-xBottom[i], yBottom, z),
                pt(-xCrease[i], yCrease, z),
                pt(-xBelt[i], yBeltAt(z), z),
                pt(-xTop[i], yTopAt(z), z)
            )
        }
        emitSmoothSurfaceGrid(out, rightGrid, sidePanelCol)
        emitSmoothSurfaceGrid(out, leftGrid, sidePanelCol)
    }

    private fun buildFastbackCabin(
        out: MutableList<Float>,
        zWindshieldBot: Float,
        zWindshieldTop: Float,
        zRoofRear: Float,
        zFastbackRear: Float,
        wBelt: Float,
        wRoof: Float,
        wRearDeck: Float,
        yBelt: Float,
        yRoof: Float,
        yRearDeck: Float,
        doubleBubble: Boolean
    ) {
        // Curved Windshield
        val wsGrid = arrayOf(
            arrayOf(pt(-wBelt + 0.04f, yBelt, zWindshieldBot), pt(0f, yBelt + 0.04f, zWindshieldBot + 0.06f), pt(wBelt - 0.04f, yBelt, zWindshieldBot)),
            arrayOf(pt(-wRoof + 0.04f, yRoof - 0.02f, zWindshieldTop), pt(0f, yRoof + 0.01f, zWindshieldTop + 0.04f), pt(wRoof - 0.04f, yRoof - 0.02f, zWindshieldTop))
        )
        emitSmoothSurfaceGrid(out, wsGrid, GLASS_COL)

        // Solid Sculpted Roof
        val bubble = if (doubleBubble) 0.028f else 0.0f
        val roofGrid = arrayOf(
            arrayOf(
                pt(-wRoof, yRoof - 0.02f, zWindshieldTop),
                pt(-wRoof * 0.45f, yRoof + 0.015f + bubble, zWindshieldTop),
                pt(0f, yRoof + 0.018f, zWindshieldTop),
                pt(wRoof * 0.45f, yRoof + 0.015f + bubble, zWindshieldTop),
                pt(wRoof, yRoof - 0.02f, zWindshieldTop)
            ),
            arrayOf(
                pt(-wRoof, yRoof - 0.02f, (zWindshieldTop + zRoofRear) * 0.5f),
                pt(-wRoof * 0.45f, yRoof + 0.025f + bubble, (zWindshieldTop + zRoofRear) * 0.5f),
                pt(0f, yRoof + 0.024f, (zWindshieldTop + zRoofRear) * 0.5f),
                pt(wRoof * 0.45f, yRoof + 0.025f + bubble, (zWindshieldTop + zRoofRear) * 0.5f),
                pt(wRoof, yRoof - 0.02f, (zWindshieldTop + zRoofRear) * 0.5f)
            ),
            arrayOf(
                pt(-wRoof, yRoof - 0.02f, zRoofRear),
                pt(-wRoof * 0.45f, yRoof + 0.01f + bubble, zRoofRear),
                pt(0f, yRoof + 0.012f, zRoofRear),
                pt(wRoof * 0.45f, yRoof + 0.01f + bubble, zRoofRear),
                pt(wRoof, yRoof - 0.02f, zRoofRear)
            )
        )
        emitSmoothSurfaceGrid(out, roofGrid, BODY_COL)

        // Rear Fastback Glass Window
        val rearGlassGrid = arrayOf(
            arrayOf(pt(-wRoof + 0.07f, yRoof - 0.02f, zRoofRear), pt(0f, yRoof + 0.01f, zRoofRear), pt(wRoof - 0.07f, yRoof - 0.02f, zRoofRear)),
            arrayOf(pt(-wRearDeck + 0.16f, yRearDeck, zFastbackRear), pt(0f, yRearDeck + 0.02f, zFastbackRear), pt(wRearDeck - 0.16f, yRearDeck, zFastbackRear))
        )
        emitSmoothSurfaceGrid(out, rearGlassGrid, GLASS_COL)

        // Side Windows + A/B/C Pillars
        for (side in intArrayOf(-1, 1)) {
            val swTopF = pt(side * (wRoof - 0.01f), yRoof - 0.03f, zWindshieldTop - 0.05f)
            val swTopR = pt(side * (wRoof - 0.01f), yRoof - 0.03f, zRoofRear + 0.05f)
            val swBotR = pt(side * (wBelt - 0.01f), yBelt + 0.01f, zRoofRear - 0.12f)
            val swBotF = pt(side * (wBelt - 0.01f), yBelt + 0.01f, zWindshieldBot - 0.12f)
            if (side > 0) {
                emitQuad(out, swTopF, swTopR, swBotR, swBotF, GLASS_COL)
            } else {
                emitQuad(out, swBotF, swBotR, swTopR, swTopF, GLASS_COL)
            }

            emitBeam(
                out,
                pt(side * (wBelt - 0.02f), yBelt + 0.02f, zWindshieldBot),
                pt(side * (wRoof - 0.01f), yRoof - 0.01f, zWindshieldTop),
                0.055f, 0.055f, CARBON_COL
            )
            val zMid = (zWindshieldTop + zRoofRear) * 0.5f - 0.05f
            emitBeam(
                out,
                pt(side * (wBelt - 0.01f), yBelt, zMid - 0.05f),
                pt(side * (wRoof - 0.01f), yRoof - 0.02f, zMid),
                0.05f, 0.05f, CARBON_COL
            )
            emitBeam(
                out,
                pt(side * (wRearDeck - 0.04f), yRearDeck - 0.01f, zFastbackRear),
                pt(side * (wRoof - 0.01f), yRoof - 0.02f, zRoofRear),
                0.11f, 0.07f, BODY_COL
            )
            emitBeam(
                out,
                pt(side * (wRoof - 0.01f), yRoof - 0.015f, zWindshieldTop),
                pt(side * (wRoof - 0.01f), yRoof - 0.015f, zRoofRear),
                0.045f, 0.045f, BODY_COL
            )
        }
    }

    private fun buildViperFrontFascia(out: MutableList<Float>) {
        // Flush nose beam connecting cleanly between left/right front bumper corners
        emitBox(out, 0f, 0.41f, 2.31f, 1.54f, 0.14f, 0.12f, BODY_COL)
        emitBox(out, 0f, 0.26f, 2.30f, 1.48f, 0.18f, 0.12f, DARK_LINER_COL)
        emitBox(out, 0f, 0.26f, 2.365f, 1.18f, 0.03f, 0.025f, CARBON_COL)
        emitBox(out, 0f, 0.26f, 2.365f, 0.05f, 0.15f, 0.025f, BODY_COL)

        for (side in intArrayOf(-1, 1)) {
            emitBox(out, side * 0.72f, 0.25f, 2.32f, 0.22f, 0.11f, 0.10f, DARK_LINER_COL)
            emitRotatedBox(out, side * 0.96f, 0.30f, 2.15f, 0.14f, 0.024f, 0.22f, 12f, 0f, side * -12f, CARBON_COL)
            emitRotatedBox(out, side * 0.61f, 0.52f, 2.14f, 0.30f, 0.075f, 0.22f, 20f, side * -14f, 0f, DARK_LINER_COL)
            emitRotatedBox(out, side * 0.61f, 0.525f, 2.17f, 0.25f, 0.045f, 0.15f, 20f, side * -14f, 0f, HEADLIGHT_COL)
        }

        emitBox(out, 0f, 0.155f, 2.30f, 1.94f, 0.05f, 0.36f, CARBON_COL)
        for (side in intArrayOf(-1, 1)) {
            emitBox(out, side * 0.95f, 0.20f, 2.30f, 0.045f, 0.11f, 0.36f, CARBON_COL)
            emitBeam(out, pt(side * 0.42f, 0.17f, 2.45f), pt(side * 0.42f, 0.34f, 2.35f), 0.015f, 0.015f, CHROME_COL)
        }
    }

    private fun buildApexFrontFascia(out: MutableList<Float>) {
        emitBox(out, 0f, 0.35f, 2.27f, 1.60f, 0.12f, 0.12f, BODY_COL)
        emitBox(out, 0f, 0.23f, 2.26f, 1.52f, 0.17f, 0.12f, DARK_LINER_COL)
        emitBox(out, 0f, 0.24f, 2.325f, 1.00f, 0.025f, 0.025f, ACCENT_COL)

        for (side in intArrayOf(-1, 1)) {
            emitBox(out, side * 0.72f, 0.22f, 2.28f, 0.24f, 0.10f, 0.10f, DARK_LINER_COL)
            emitBox(out, side * 0.72f, 0.22f, 2.30f, 0.22f, 0.025f, 0.08f, CARBON_COL)
            emitRotatedBox(out, side * 0.97f, 0.25f, 2.10f, 0.15f, 0.024f, 0.22f, 14f, 0f, side * -10f, CARBON_COL)
            emitRotatedBox(out, side * 0.95f, 0.36f, 2.06f, 0.11f, 0.022f, 0.17f, 14f, 0f, side * -10f, CARBON_COL)
            emitRotatedBox(out, side * 0.62f, 0.44f, 2.10f, 0.32f, 0.07f, 0.22f, 22f, side * -18f, 0f, DARK_LINER_COL)
            emitRotatedBox(out, side * 0.62f, 0.445f, 2.13f, 0.28f, 0.035f, 0.16f, 22f, side * -18f, 0f, HEADLIGHT_COL)
        }

        emitBox(out, 0f, 0.14f, 2.27f, 1.98f, 0.048f, 0.38f, CARBON_COL)
        for (side in intArrayOf(-1, 1)) {
            emitBox(out, side * 0.97f, 0.195f, 2.27f, 0.045f, 0.13f, 0.38f, CARBON_COL)
            emitBeam(out, pt(side * 0.38f, 0.15f, 2.43f), pt(side * 0.38f, 0.30f, 2.31f), 0.014f, 0.014f, CHROME_COL)
        }
    }

    private fun buildRearBumperAssembly(
        out: MutableList<Float>,
        zRear: Float,
        halfW: Float,
        quadExhaust: Boolean,
        fullWidthLightBar: Boolean
    ) {
        emitBox(out, 0f, 0.70f, zRear + 0.04f, halfW * 1.88f, 0.28f, 0.14f, BODY_COL)
        emitBox(out, 0f, 0.56f, zRear - 0.01f, halfW * 1.72f, 0.20f, 0.06f, DARK_LINER_COL)

        if (fullWidthLightBar) {
            emitBox(out, 0f, 0.73f, zRear - 0.03f, 1.74f, 0.045f, 0.04f, NEON_COL)
            emitBox(out, -0.66f, 0.69f, zRear - 0.035f, 0.42f, 0.09f, 0.045f, NEON_COL)
            emitBox(out, 0.66f, 0.69f, zRear - 0.035f, 0.42f, 0.09f, 0.045f, NEON_COL)
        } else {
            for (side in intArrayOf(-1, 1)) {
                emitBox(out, side * 0.62f, 0.72f, zRear - 0.03f, 0.48f, 0.11f, 0.05f, DARK_LINER_COL)
                emitBox(out, side * 0.52f, 0.72f, zRear - 0.045f, 0.18f, 0.075f, 0.035f, NEON_COL)
                emitBox(out, side * 0.73f, 0.72f, zRear - 0.045f, 0.18f, 0.075f, 0.035f, NEON_COL)
            }
            emitBox(out, 0f, 0.85f, zRear + 0.01f, 0.44f, 0.035f, 0.04f, NEON_COL)
        }

        // 5-Fin Carbon Venturi Diffuser
        emitBox(out, 0f, 0.21f, zRear + 0.06f, 1.66f, 0.05f, 0.44f, CARBON_COL)
        for (fx in floatArrayOf(-0.68f, -0.34f, 0f, 0.34f, 0.68f)) {
            emitBox(out, fx, 0.26f, zRear + 0.02f, 0.045f, 0.20f, 0.40f, CARBON_COL)
        }

        val exhaustXs = if (quadExhaust) listOf(-0.56f, -0.40f, 0.40f, 0.56f) else listOf(-0.50f, 0.50f)
        val exRadius = if (quadExhaust) 0.095f else 0.135f
        for (ex in exhaustXs) {
            emitBox(out, ex, 0.36f, zRear - 0.03f, exRadius, exRadius, 0.14f, CHROME_COL)
            emitBox(out, ex, 0.36f, zRear - 0.09f, exRadius * 0.65f, exRadius * 0.65f, 0.04f, DARK_LINER_COL)
        }
    }

    private fun buildSculptedGtWing(
        out: MutableList<Float>,
        wingZ: Float,
        wingY: Float,
        span: Float,
        chord: Float,
        pylonX: Float,
        bladeCol: FloatArray
    ) {
        val hs = span * 0.5f
        val zLead = wingZ + chord * 0.5f
        val zMid = wingZ
        val zTrail = wingZ - chord * 0.5f

        val bladeTop = arrayOf(
            arrayOf(pt(-hs, wingY - 0.01f, zLead), pt(0f, wingY - 0.02f, zLead), pt(hs, wingY - 0.01f, zLead)),
            arrayOf(pt(-hs, wingY + 0.035f, zMid), pt(0f, wingY + 0.025f, zMid), pt(hs, wingY + 0.035f, zMid)),
            arrayOf(pt(-hs, wingY + 0.065f, zTrail), pt(0f, wingY + 0.055f, zTrail), pt(hs, wingY + 0.065f, zTrail))
        )
        emitSmoothSurfaceGrid(out, bladeTop, bladeCol)

        val bladeBot = arrayOf(
            arrayOf(pt(hs, wingY - 0.025f, zLead), pt(0f, wingY - 0.035f, zLead), pt(-hs, wingY - 0.025f, zLead)),
            arrayOf(pt(hs, wingY - 0.005f, zMid), pt(0f, wingY - 0.015f, zMid), pt(-hs, wingY - 0.005f, zMid)),
            arrayOf(pt(hs, wingY + 0.045f, zTrail), pt(0f, wingY + 0.035f, zTrail), pt(-hs, wingY + 0.045f, zTrail))
        )
        emitSmoothSurfaceGrid(out, bladeBot, bladeCol)

        emitBox(out, 0f, wingY + 0.06f, zTrail, span, 0.025f, 0.025f, ACCENT_COL)

        for (side in intArrayOf(-1, 1)) {
            emitRotatedBox(out, side * pylonX, wingY - 0.19f, wingZ + 0.02f, 0.055f, 0.38f, 0.24f, 14f, 0f, 0f, CARBON_COL)
            emitRotatedBox(out, side * (hs + 0.02f), wingY - 0.01f, wingZ, 0.04f, 0.24f, chord + 0.12f, -10f, 0f, 0f, BODY_COL)
            emitRotatedBox(out, side * (hs + 0.042f), wingY - 0.01f, wingZ, 0.015f, 0.16f, chord, -10f, 0f, 0f, ACCENT_COL)
        }
    }

    private fun buildWingMirrors(out: MutableList<Float>, x: Float, y: Float, z: Float, capCol: FloatArray) {
        for (side in intArrayOf(-1, 1)) {
            emitBeam(out, pt(side * (x - 0.18f), y - 0.07f, z + 0.02f), pt(side * x, y, z), 0.025f, 0.035f, CARBON_COL)
            emitRotatedBox(out, side * (x + 0.03f), y + 0.01f, z, 0.19f, 0.095f, 0.15f, 0f, side * -18f, 0f, capCol)
            emitBox(out, side * (x + 0.03f), y + 0.01f, z - 0.072f, 0.14f, 0.065f, 0.02f, GLASS_COL)
        }
    }

    private fun buildStationaryCalipers(out: MutableList<Float>) {
        for (side in intArrayOf(-1, 1)) {
            emitRotatedBox(out, side * 0.835f, WHEEL_Y + 0.05f, WHEEL_FRONT_Z - 0.10f, 0.07f, 0.12f, 0.085f, -22f, 0f, 0f, CALIPER_COL)
            emitRotatedBox(out, side * 0.855f, WHEEL_Y + 0.05f, WHEEL_REAR_Z + 0.10f, 0.07f, 0.12f, 0.085f, 22f, 0f, 0f, CALIPER_COL)
        }
    }

    private fun buildUnderglowStrips(out: MutableList<Float>) {
        emitBox(out, -0.92f, 0.14f, 0.02f, 0.045f, 0.02f, 1.85f, NEON_COL)
        emitBox(out, 0.92f, 0.14f, 0.02f, 0.045f, 0.02f, 1.85f, NEON_COL)
    }

    // =========================================================================
    // GEOMETRY & SMOOTH-NORMAL HELPERS
    // =========================================================================

    private fun hoodRow(z: Float, hw: Float, yEdge: Float, yMid: Float, yCenter: Float): Array<FloatArray> = arrayOf(
        pt(-hw, yEdge, z),
        pt(-hw * 0.56f, yMid, z),
        pt(-hw * 0.22f, yCenter - 0.01f, z),
        pt(0f, yCenter, z),
        pt(hw * 0.22f, yCenter - 0.01f, z),
        pt(hw * 0.56f, yMid, z),
        pt(hw, yEdge, z)
    )

    private fun emitSmoothSurfaceGrid(
        out: MutableList<Float>,
        grid: Array<Array<FloatArray>>,
        col: FloatArray
    ) {
        val rows = grid.size
        val cols = grid[0].size
        val normAcc = Array(rows) { Array(cols) { FloatArray(3) } }

        for (r in 0 until rows - 1) {
            for (c in 0 until cols - 1) {
                val p00 = grid[r][c]
                val p01 = grid[r][c + 1]
                val p11 = grid[r + 1][c + 1]
                val p10 = grid[r + 1][c]
                addFaceNormal(p00, p01, p11, normAcc[r][c], normAcc[r][c + 1], normAcc[r + 1][c + 1])
                addFaceNormal(p00, p11, p10, normAcc[r][c], normAcc[r + 1][c + 1], normAcc[r + 1][c])
            }
        }
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val n = normAcc[r][c]
                val len = sqrt(n[0] * n[0] + n[1] * n[1] + n[2] * n[2]).coerceAtLeast(0.0001f)
                n[0] /= len; n[1] /= len; n[2] /= len
            }
        }

        for (r in 0 until rows - 1) {
            for (c in 0 until cols - 1) {
                emitSmoothQuad(
                    out,
                    grid[r][c], normAcc[r][c],
                    grid[r][c + 1], normAcc[r][c + 1],
                    grid[r + 1][c + 1], normAcc[r + 1][c + 1],
                    grid[r + 1][c], normAcc[r + 1][c],
                    col
                )
            }
        }
    }

    private fun emitFlatSurfaceGrid(
        out: MutableList<Float>,
        grid: Array<Array<FloatArray>>,
        col: FloatArray
    ) {
        for (r in 0 until grid.size - 1) {
            for (c in 0 until grid[0].size - 1) {
                emitQuad(out, grid[r][c], grid[r][c + 1], grid[r + 1][c + 1], grid[r + 1][c], col)
            }
        }
    }

    private fun addFaceNormal(
        a: FloatArray, b: FloatArray, c: FloatArray,
        na: FloatArray, nb: FloatArray, nc: FloatArray
    ) {
        val ux = b[0] - a[0]; val uy = b[1] - a[1]; val uz = b[2] - a[2]
        val vx = c[0] - a[0]; val vy = c[1] - a[1]; val vz = c[2] - a[2]
        val nx = uy * vz - uz * vy
        val ny = uz * vx - ux * vz
        val nz = ux * vy - uy * vx
        na[0] += nx; na[1] += ny; na[2] += nz
        nb[0] += nx; nb[1] += ny; nb[2] += nz
        nc[0] += nx; nc[1] += ny; nc[2] += nz
    }

    private fun emitSmoothQuad(
        out: MutableList<Float>,
        p0: FloatArray, n0: FloatArray,
        p1: FloatArray, n1: FloatArray,
        p2: FloatArray, n2: FloatArray,
        p3: FloatArray, n3: FloatArray,
        col: FloatArray
    ) {
        addVertex(out, p0, n0, col); addVertex(out, p1, n1, col); addVertex(out, p2, n2, col)
        addVertex(out, p0, n0, col); addVertex(out, p2, n2, col); addVertex(out, p3, n3, col)
    }

    private fun emitQuad(
        out: MutableList<Float>,
        p0: FloatArray, p1: FloatArray, p2: FloatArray, p3: FloatArray,
        col: FloatArray
    ) {
        emitTri(out, p0, p1, p2, col)
        emitTri(out, p0, p2, p3, col)
    }

    private fun emitTri(
        out: MutableList<Float>,
        a: FloatArray, b: FloatArray, c: FloatArray,
        col: FloatArray
    ) {
        val ux = b[0] - a[0]; val uy = b[1] - a[1]; val uz = b[2] - a[2]
        val vx = c[0] - a[0]; val vy = c[1] - a[1]; val vz = c[2] - a[2]
        var nx = uy * vz - uz * vy
        var ny = uz * vx - ux * vz
        var nz = ux * vy - uy * vx
        val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.0001f)
        nx /= len; ny /= len; nz /= len
        val n = floatArrayOf(nx, ny, nz)
        addVertex(out, a, n, col)
        addVertex(out, b, n, col)
        addVertex(out, c, n, col)
    }

    private fun addVertex(out: MutableList<Float>, p: FloatArray, n: FloatArray, col: FloatArray) {
        out.add(p[0]); out.add(p[1]); out.add(p[2])
        out.add(n[0]); out.add(n[1]); out.add(n[2])
        out.add(col[0]); out.add(col[1]); out.add(col[2])
    }

    private fun emitBox(
        out: MutableList<Float>,
        cx: Float, cy: Float, cz: Float,
        sx: Float, sy: Float, sz: Float,
        col: FloatArray
    ) {
        val hx = sx * 0.5f; val hy = sy * 0.5f; val hz = sz * 0.5f
        val p000 = pt(cx - hx, cy - hy, cz - hz)
        val p100 = pt(cx + hx, cy - hy, cz - hz)
        val p110 = pt(cx + hx, cy + hy, cz - hz)
        val p010 = pt(cx - hx, cy + hy, cz - hz)
        val p001 = pt(cx - hx, cy - hy, cz + hz)
        val p101 = pt(cx + hx, cy - hy, cz + hz)
        val p111 = pt(cx + hx, cy + hy, cz + hz)
        val p011 = pt(cx - hx, cy + hy, cz + hz)
        emitQuad(out, p011, p111, p110, p010, col)
        emitQuad(out, p000, p100, p101, p001, col)
        emitQuad(out, p001, p101, p111, p011, col)
        emitQuad(out, p100, p000, p010, p110, col)
        emitQuad(out, p101, p100, p110, p111, col)
        emitQuad(out, p000, p001, p011, p010, col)
    }

    private fun emitRotatedBox(
        out: MutableList<Float>,
        cx: Float, cy: Float, cz: Float,
        sx: Float, sy: Float, sz: Float,
        rxDeg: Float, ryDeg: Float, rzDeg: Float,
        col: FloatArray
    ) {
        val rx = rxDeg * (PI.toFloat() / 180f)
        val ry = ryDeg * (PI.toFloat() / 180f)
        val rz = rzDeg * (PI.toFloat() / 180f)
        val cxR = cos(rx); val sxR = sin(rx)
        val cyR = cos(ry); val syR = sin(ry)
        val czR = cos(rz); val szR = sin(rz)

        fun xform(lx: Float, ly: Float, lz: Float): FloatArray {
            val y1 = ly * cxR - lz * sxR
            val z1 = ly * sxR + lz * cxR
            val x2 = lx * cyR + z1 * syR
            val z2 = -lx * syR + z1 * cyR
            val x3 = x2 * czR - y1 * szR
            val y3 = x2 * szR + y1 * czR
            return floatArrayOf(cx + x3, cy + y3, cz + z2)
        }

        val hx = sx * 0.5f; val hy = sy * 0.5f; val hz = sz * 0.5f
        val p000 = xform(-hx, -hy, -hz); val p100 = xform(hx, -hy, -hz)
        val p110 = xform(hx, hy, -hz); val p010 = xform(-hx, hy, -hz)
        val p001 = xform(-hx, -hy, hz); val p101 = xform(hx, -hy, hz)
        val p111 = xform(hx, hy, hz); val p011 = xform(-hx, hy, hz)
        emitQuad(out, p011, p111, p110, p010, col)
        emitQuad(out, p000, p100, p101, p001, col)
        emitQuad(out, p001, p101, p111, p011, col)
        emitQuad(out, p100, p000, p010, p110, col)
        emitQuad(out, p101, p100, p110, p111, col)
        emitQuad(out, p000, p001, p011, p010, col)
    }

    private fun emitBeam(
        out: MutableList<Float>,
        a: FloatArray,
        b: FloatArray,
        halfW: Float,
        halfH: Float,
        col: FloatArray
    ) {
        val dx = b[0] - a[0]; val dy = b[1] - a[1]; val dz = b[2] - a[2]
        val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.001f)
        val fx = dx / len; val fy = dy / len; val fz = dz / len
        var rx = -fz; var rz = fx
        val rLen = sqrt(rx * rx + rz * rz)
        if (rLen < 0.05f) { rx = 1f; rz = 0f } else { rx /= rLen; rz /= rLen }
        val ux = fy * rz
        val uy = fz * rx - fx * rz
        val uz = -fy * rx

        fun p(base: FloatArray, sr: Float, su: Float): FloatArray = floatArrayOf(
            base[0] + rx * halfW * sr + ux * halfH * su,
            base[1] + uy * halfH * su,
            base[2] + rz * halfW * sr + uz * halfH * su
        )
        val a0 = p(a, -1f, -1f); val a1 = p(a, 1f, -1f); val a2 = p(a, 1f, 1f); val a3 = p(a, -1f, 1f)
        val b0 = p(b, -1f, -1f); val b1 = p(b, 1f, -1f); val b2 = p(b, 1f, 1f); val b3 = p(b, -1f, 1f)
        emitQuad(out, a0, a1, b1, b0, col)
        emitQuad(out, a1, a2, b2, b1, col)
        emitQuad(out, a2, a3, b3, b2, col)
        emitQuad(out, a3, a0, b0, b3, col)
    }

    private fun emitSpokeBar(
        out: MutableList<Float>,
        xIn: Float, yIn: Float, zIn: Float,
        xOut: Float, yOut: Float, zOut: Float,
        halfThick: Float, halfDepth: Float,
        col: FloatArray
    ) {
        val dy = yOut - yIn
        val dz = zOut - zIn
        val len = sqrt(dy * dy + dz * dz).coerceAtLeast(0.001f)
        val ty = -dz / len * halfThick
        val tz = dy / len * halfThick

        val i0 = pt(xIn - halfDepth, yIn - ty, zIn - tz)
        val i1 = pt(xIn + halfDepth, yIn - ty, zIn - tz)
        val i2 = pt(xIn + halfDepth, yIn + ty, zIn + tz)
        val i3 = pt(xIn - halfDepth, yIn + ty, zIn + tz)

        val o0 = pt(xOut - halfDepth, yOut - ty * 0.72f, zOut - tz * 0.72f)
        val o1 = pt(xOut + halfDepth, yOut - ty * 0.72f, zOut - tz * 0.72f)
        val o2 = pt(xOut + halfDepth, yOut + ty * 0.72f, zOut + tz * 0.72f)
        val o3 = pt(xOut - halfDepth, yOut + ty * 0.72f, zOut + tz * 0.72f)

        emitQuad(out, i1, o1, o2, i2, col)
        emitQuad(out, i3, o3, o0, i0, col)
        emitQuad(out, i2, o2, o3, i3, col)
        emitQuad(out, i0, o0, o1, i1, col)
    }

    private fun pt(x: Float, y: Float, z: Float): FloatArray = floatArrayOf(x, y, z)
    private fun nrm(x: Float, y: Float, z: Float): FloatArray {
        val len = sqrt(x * x + y * y + z * z).coerceAtLeast(0.0001f)
        return floatArrayOf(x / len, y / len, z / len)
    }
    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}
