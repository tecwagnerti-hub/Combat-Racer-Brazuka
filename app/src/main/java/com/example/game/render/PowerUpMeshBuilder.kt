package com.example.game.render

import com.example.game.model.PowerUpType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object PowerUpMeshBuilder {
    private val BODY = floatArrayOf(1f, 0f, 0f)
    private val ACCENT = floatArrayOf(0f, 1f, 0f)
    private val NEON = floatArrayOf(0f, 0f, 1f)
    private val WHITE_HOT = floatArrayOf(0.96f, 0.96f, 0.86f)
    private val DARK_STEEL = floatArrayOf(0.14f, 0.14f, 0.17f)

    fun buildSymbolMesh(type: PowerUpType): MeshBuilder.MeshData = when (type) {
        PowerUpType.NITRO -> buildNitroSymbolMesh()
        PowerUpType.SHUNT -> buildMissileSymbolMesh()
        PowerUpType.BARGE -> buildBargeSymbolMesh()
        PowerUpType.BOLT -> buildBoltSymbolMesh()
        PowerUpType.SNOWBALL -> buildSnowballSymbolMesh()
        PowerUpType.MINE -> buildMineSymbolMesh()
        PowerUpType.SHIELD -> buildShieldSymbolMesh()
        PowerUpType.REPAIR -> buildRepairSymbolMesh()
    }

    /**
     * NITRO: Bold 3D dual boost chevrons (>>) pointing upward/forward with glowing inner core.
     */
    private fun buildNitroSymbolMesh(): MeshBuilder.MeshData {
        val list = ArrayList<Float>(360 * MeshBuilder.FLOATS_PER_VERTEX)
        for (stack in 0..1) {
            val yOff = -0.24f + stack * 0.44f
            emitChevron3D(list, cx = 0f, cy = yOff, cz = 0f, width = 0.72f, height = 0.42f, depth = 0.24f, col = NEON)
            emitChevron3D(list, cx = 0f, cy = yOff + 0.04f, cz = 0f, width = 0.44f, height = 0.24f, depth = 0.28f, col = WHITE_HOT)
        }
        // Small rocket base bar
        emitBox(list, 0f, -0.58f, 0f, 0.36f, 0.22f, 0.22f, ACCENT)
        return MeshBuilder.MeshData(list.toFloatArray())
    }

    /**
     * MÍSSIL (SHUNT): Sleek tilted 3D homing rocket with crimson warhead, white fuselage, and 4 delta fins.
     */
    private fun buildMissileSymbolMesh(): MeshBuilder.MeshData {
        val list = ArrayList<Float>(420 * MeshBuilder.FLOATS_PER_VERTEX)
        val segs = 10
        val r = 0.26f
        val tilt = 0.58f // 33 deg upward pitch for clear silhouette
        val cT = cos(tilt)
        val sT = sin(tilt)

        fun rotP(x: Float, y: Float, z: Float): FloatArray = floatArrayOf(
            x,
            y * cT - z * sT,
            y * sT + z * cT
        )

        for (i in 0 until segs) {
            val a0 = (i.toFloat() / segs) * 2f * PI.toFloat()
            val a1 = ((i + 1).toFloat() / segs) * 2f * PI.toFloat()
            val n0 = rotP(cos(a0) * r, sin(a0) * r, 0.32f)
            val n1 = rotP(cos(a1) * r, sin(a1) * r, 0.32f)
            val t0 = rotP(cos(a0) * r, sin(a0) * r, -0.68f)
            val t1 = rotP(cos(a1) * r, sin(a1) * r, -0.68f)
            emitTri(list, rotP(0f, 0f, 0.96f), n0, n1, NEON)
            emitQuad(list, t0, t1, n1, n0, WHITE_HOT)
            emitTri(list, rotP(0f, 0f, -0.96f), t1, t0, ACCENT)
        }
        // 4 chunky stabilizer fins
        for (f in 0 until 4) {
            val ang = f * (PI.toFloat() * 0.5f) + PI.toFloat() * 0.25f
            val ca = cos(ang); val sa = sin(ang)
            val p0 = rotP(ca * 0.22f, sa * 0.22f, -0.14f)
            val p1 = rotP(ca * 0.22f, sa * 0.22f, -0.68f)
            val p2 = rotP(ca * 0.66f, sa * 0.66f, -0.76f)
            emitDoubleTri(list, p0, p1, p2, BODY)
        }
        return MeshBuilder.MeshData(list.toFloatArray())
    }

    /**
     * EMPURRÃO (BARGE): Central core with 4 bold outward repulsor arrows (< [O] >) pushing outward.
     */
    private fun buildBargeSymbolMesh(): MeshBuilder.MeshData {
        val list = ArrayList<Float>(360 * MeshBuilder.FLOATS_PER_VERTEX)
        // Glowing center core
        emitBox(list, 0f, 0f, 0f, 0.42f, 0.42f, 0.42f, WHITE_HOT)
        // 4 radial outward push arrows
        val dirs = listOf(
            floatArrayOf(1f, 0f, 0f),
            floatArrayOf(-1f, 0f, 0f),
            floatArrayOf(0f, 0f, 1f),
            floatArrayOf(0f, 0f, -1f)
        )
        dirs.forEach { d ->
            val dx = d[0]; val dz = d[2]
            val rx = -dz; val rz = dx
            val shaftStart = 0.26f
            val headBase = 0.52f
            val tipDist = 0.96f
            val h = 0.14f
            // Shaft box
            emitBox(list, dx * 0.40f, 0f, dz * 0.40f, abs(dx) * 0.34f + abs(rx) * 0.18f, 0.22f, abs(dz) * 0.34f + abs(rz) * 0.18f, BODY)
            // Arrowhead pyramid pointing outward
            val tip = floatArrayOf(dx * tipDist, 0f, dz * tipDist)
            val b0 = floatArrayOf(dx * headBase + rx * 0.34f, -h, dz * headBase + rz * 0.34f)
            val b1 = floatArrayOf(dx * headBase + rx * 0.34f, h, dz * headBase + rz * 0.34f)
            val b2 = floatArrayOf(dx * headBase - rx * 0.34f, h, dz * headBase - rz * 0.34f)
            val b3 = floatArrayOf(dx * headBase - rx * 0.34f, -h, dz * headBase - rz * 0.34f)
            emitTri(list, tip, b0, b1, NEON)
            emitTri(list, tip, b1, b2, NEON)
            emitTri(list, tip, b2, b3, NEON)
            emitTri(list, tip, b3, b0, NEON)
            emitQuad(list, b3, b2, b1, b0, BODY)
        }
        return MeshBuilder.MeshData(list.toFloatArray())
    }

    /**
     * BOLT: 3 crisp side-by-side plasma energy darts/arrows representing triple forward shots.
     */
    private fun buildBoltSymbolMesh(): MeshBuilder.MeshData {
        val list = ArrayList<Float>(360 * MeshBuilder.FLOATS_PER_VERTEX)
        val offsetsX = floatArrayOf(-0.46f, 0f, 0.46f)
        val offsetsY = floatArrayOf(-0.08f, 0.10f, -0.08f)
        for (idx in 0..2) {
            val ox = offsetsX[idx]
            val oy = offsetsY[idx]
            // Shaft
            emitBox(list, ox, oy - 0.12f, 0f, 0.16f, 0.56f, 0.16f, NEON)
            // Sharp top arrowhead
            val tip = floatArrayOf(ox, oy + 0.58f, 0f)
            val a0 = floatArrayOf(ox - 0.22f, oy + 0.10f, 0.14f)
            val a1 = floatArrayOf(ox + 0.22f, oy + 0.10f, 0.14f)
            val a2 = floatArrayOf(ox + 0.22f, oy + 0.10f, -0.14f)
            val a3 = floatArrayOf(ox - 0.22f, oy + 0.10f, -0.14f)
            emitTri(list, tip, a0, a1, WHITE_HOT)
            emitTri(list, tip, a1, a2, WHITE_HOT)
            emitTri(list, tip, a2, a3, WHITE_HOT)
            emitTri(list, tip, a3, a0, WHITE_HOT)
            emitQuad(list, a3, a2, a1, a0, ACCENT)
        }
        return MeshBuilder.MeshData(list.toFloatArray())
    }

    /**
     * BOLA DE NEVE: Faceted snowy white sphere crowned with 6 glacial frost crystal spikes.
     */
    private fun buildSnowballSymbolMesh(): MeshBuilder.MeshData {
        val list = ArrayList<Float>(520 * MeshBuilder.FLOATS_PER_VERTEX)
        emitFacetedSphere(list, radius = 0.54f, rings = 6, segs = 10, lumpAmp = 0.05f, primaryCol = WHITE_HOT, secondaryCol = NEON)
        // 6 bold crystal spikes forming a 3D snowflake silhouette
        val spikeAxes = listOf(
            floatArrayOf(1f, 0f, 0f), floatArrayOf(-1f, 0f, 0f),
            floatArrayOf(0f, 1f, 0f), floatArrayOf(0f, -1f, 0f),
            floatArrayOf(0f, 0f, 1f), floatArrayOf(0f, 0f, -1f)
        )
        spikeAxes.forEach { d ->
            emitCrystalSpike(list, d[0], d[1], d[2], baseR = 0.44f, tipR = 0.98f, width = 0.17f, col = NEON)
        }
        return MeshBuilder.MeshData(list.toFloatArray())
    }

    /**
     * MINA: Dark armored proximity mine with bold hazard spikes & pulsing top beacon.
     */
    private fun buildMineSymbolMesh(): MeshBuilder.MeshData {
        val list = ArrayList<Float>(420 * MeshBuilder.FLOATS_PER_VERTEX)
        emitBox(list, 0f, 0f, 0f, 0.72f, 0.52f, 0.72f, DARK_STEEL)
        emitBox(list, 0f, 0f, 0f, 0.78f, 0.18f, 0.78f, BODY)
        emitBox(list, 0f, 0.34f, 0f, 0.32f, 0.18f, 0.32f, ACCENT)
        val spikeDirs = listOf(
            floatArrayOf(1f, 0f, 0f), floatArrayOf(-1f, 0f, 0f),
            floatArrayOf(0f, 0f, 1f), floatArrayOf(0f, 0f, -1f),
            floatArrayOf(0.707f, 0.55f, 0.707f), floatArrayOf(-0.707f, 0.55f, 0.707f),
            floatArrayOf(0.707f, 0.55f, -0.707f), floatArrayOf(-0.707f, 0.55f, -0.707f)
        )
        spikeDirs.forEach { d ->
            val len = sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]).coerceAtLeast(0.001f)
            emitCrystalSpike(list, d[0] / len, d[1] / len, d[2] / len, baseR = 0.34f, tipR = 0.88f, width = 0.13f, col = NEON)
        }
        return MeshBuilder.MeshData(list.toFloatArray())
    }

    /**
     * ESCUDO (SHIELD): Upright sculpted 3D heater shield crest with glowing rim and inner emblem.
     */
    private fun buildShieldSymbolMesh(): MeshBuilder.MeshData {
        val list = ArrayList<Float>(240 * MeshBuilder.FLOATS_PER_VERTEX)
        val zF = 0.12f
        val zB = -0.12f
        // Shield outer rim + inner face front & back
        val outline = listOf(
            floatArrayOf(-0.62f, 0.58f),
            floatArrayOf(0.62f, 0.58f),
            floatArrayOf(0.56f, -0.08f),
            floatArrayOf(0f, -0.76f),
            floatArrayOf(-0.56f, -0.08f)
        )
        val cF = floatArrayOf(0f, 0.08f, zF + 0.05f)
        val cB = floatArrayOf(0f, 0.08f, zB - 0.05f)
        for (i in outline.indices) {
            val a = outline[i]
            val b = outline[(i + 1) % outline.size]
            val af = floatArrayOf(a[0], a[1], zF)
            val bf = floatArrayOf(b[0], b[1], zF)
            val ab = floatArrayOf(a[0], a[1], zB)
            val bb = floatArrayOf(b[0], b[1], zB)
            emitTri(list, cF, af, bf, BODY)
            emitTri(list, cB, bb, ab, BODY)
            emitQuad(list, ab, bb, bf, af, NEON)
        }
        // Raised inner cross emblem
        emitBox(list, 0f, 0.04f, 0f, 0.18f, 0.64f, 0.34f, WHITE_HOT)
        emitBox(list, 0f, 0.14f, 0f, 0.58f, 0.18f, 0.34f, WHITE_HOT)
        return MeshBuilder.MeshData(list.toFloatArray())
    }

    /**
     * REPARO (REPAIR): Crisp thick 3D glowing Medic Cross (+) readable from every angle.
     */
    private fun buildRepairSymbolMesh(): MeshBuilder.MeshData {
        val list = ArrayList<Float>(180 * MeshBuilder.FLOATS_PER_VERTEX)
        // Outer glowing mint cross
        emitBox(list, 0f, 0f, 0f, 0.34f, 1.18f, 0.24f, NEON)
        emitBox(list, 0f, 0f, 0f, 1.18f, 0.34f, 0.24f, NEON)
        // Raised bright white inner highlight cross
        emitBox(list, 0f, 0f, 0f, 0.18f, 0.92f, 0.30f, WHITE_HOT)
        emitBox(list, 0f, 0f, 0f, 0.92f, 0.18f, 0.30f, WHITE_HOT)
        return MeshBuilder.MeshData(list.toFloatArray())
    }

    /**
     * Huge sculpted 3D Snowball boulder dropped onto the track ahead of 1st place (10s hazard).
     */
    fun buildSnowballMesh(): MeshBuilder.MeshData {
        val list = ArrayList<Float>(960 * MeshBuilder.FLOATS_PER_VERTEX)
        emitFacetedSphere(list, radius = 1.0f, rings = 9, segs = 14, lumpAmp = 0.085f, primaryCol = WHITE_HOT, secondaryCol = NEON)
        return MeshBuilder.MeshData(list.toFloatArray())
    }

    /**
     * Towering spiraling blizzard energy beam launched straight skyward from the casting car.
     */
    fun buildBlizzardBeamMesh(): MeshBuilder.MeshData {
        val list = ArrayList<Float>(420 * MeshBuilder.FLOATS_PER_VERTEX)
        val segs = 12
        val tiers = 5
        for (t in 0 until tiers) {
            val y0 = t.toFloat() / tiers
            val y1 = (t + 1).toFloat() / tiers
            val r0 = 0.48f + y0 * 0.55f
            val r1 = 0.48f + y1 * 0.55f
            val twist0 = y0 * 2.2f
            val twist1 = y1 * 2.2f
            for (i in 0 until segs) {
                val a0 = (i.toFloat() / segs) * 2f * PI.toFloat()
                val a1 = ((i + 1).toFloat() / segs) * 2f * PI.toFloat()
                val p00 = floatArrayOf(cos(a0 + twist0) * r0, y0, sin(a0 + twist0) * r0)
                val p10 = floatArrayOf(cos(a1 + twist0) * r0, y0, sin(a1 + twist0) * r0)
                val p11 = floatArrayOf(cos(a1 + twist1) * r1, y1, sin(a1 + twist1) * r1)
                val p01 = floatArrayOf(cos(a0 + twist1) * r1, y1, sin(a0 + twist1) * r1)
                val c = if (i % 3 == 0) WHITE_HOT else NEON
                emitQuad(list, p00, p10, p11, p01, c)
            }
        }
        return MeshBuilder.MeshData(list.toFloatArray())
    }

    /**
     * Crisp 3D 4-corner targeting reticle bracket hovering over locked rival car.
     */
    fun buildLockReticleMesh(): MeshBuilder.MeshData {
        val list = ArrayList<Float>(160 * MeshBuilder.FLOATS_PER_VERTEX)
        val r = 1.0f
        val arm = 0.36f
        val th = 0.08f
        val corners = listOf(1f to 1f, -1f to 1f, -1f to -1f, 1f to -1f)
        corners.forEach { (sx, sz) ->
            emitBox(list, sx * (r - arm * 0.5f), 0f, sz * r, arm, th, th, NEON)
            emitBox(list, sx * r, 0f, sz * (r - arm * 0.5f), th, th, arm, NEON)
            emitBox(list, sx * r, 0f, sz * r, th * 1.4f, th * 1.5f, th * 1.4f, WHITE_HOT)
        }
        return MeshBuilder.MeshData(list.toFloatArray())
    }

    private fun emitChevron3D(
        out: MutableList<Float>,
        cx: Float,
        cy: Float,
        cz: Float,
        width: Float,
        height: Float,
        depth: Float,
        col: FloatArray
    ) {
        val hw = width * 0.5f
        val hz = depth * 0.5f
        val thick = height * 0.44f
        // Left wing & right wing extruded
        val tipTop = floatArrayOf(cx, cy + height * 0.5f, cz)
        val tipBot = floatArrayOf(cx, cy + height * 0.5f - thick, cz)
        val lOut = floatArrayOf(cx - hw, cy - height * 0.5f + thick * 0.5f, cz)
        val lIn = floatArrayOf(cx - hw + thick * 0.7f, cy - height * 0.5f, cz)
        val rOut = floatArrayOf(cx + hw, cy - height * 0.5f + thick * 0.5f, cz)
        val rIn = floatArrayOf(cx + hw - thick * 0.7f, cy - height * 0.5f, cz)

        fun extrudeQuad(a: FloatArray, b: FloatArray, c: FloatArray, d: FloatArray) {
            val af = floatArrayOf(a[0], a[1], cz + hz); val bf = floatArrayOf(b[0], b[1], cz + hz)
            val cf = floatArrayOf(c[0], c[1], cz + hz); val df = floatArrayOf(d[0], d[1], cz + hz)
            val ab = floatArrayOf(a[0], a[1], cz - hz); val bb = floatArrayOf(b[0], b[1], cz - hz)
            val cb = floatArrayOf(c[0], c[1], cz - hz); val db = floatArrayOf(d[0], d[1], cz - hz)
            emitQuad(out, af, bf, cf, df, col)
            emitQuad(out, db, cb, bb, ab, col)
            emitQuad(out, ab, bb, bf, af, col)
            emitQuad(out, bb, cb, cf, bf, col)
            emitQuad(out, cb, db, df, cf, col)
            emitQuad(out, db, ab, af, df, col)
        }
        extrudeQuad(lOut, lIn, tipBot, tipTop)
        extrudeQuad(tipBot, rIn, rOut, tipTop)
    }

    private fun emitFacetedSphere(
        out: MutableList<Float>,
        radius: Float,
        rings: Int,
        segs: Int,
        lumpAmp: Float,
        primaryCol: FloatArray,
        secondaryCol: FloatArray
    ) {
        fun spherePt(uIdx: Int, vIdx: Int): FloatArray {
            val v = (vIdx.toFloat() / rings) * PI.toFloat()
            val u = (uIdx.toFloat() / segs) * 2f * PI.toFloat()
            val lump = 1f + sin(u * 3f + v * 2f) * cos(v * 4f) * lumpAmp
            val r = radius * lump
            return floatArrayOf(
                r * sin(v) * cos(u),
                r * cos(v),
                r * sin(v) * sin(u)
            )
        }
        for (v in 0 until rings) {
            for (u in 0 until segs) {
                val p00 = spherePt(u, v)
                val p10 = spherePt(u + 1, v)
                val p11 = spherePt(u + 1, v + 1)
                val p01 = spherePt(u, v + 1)
                val col = if ((u + v) % 4 == 0) secondaryCol else primaryCol
                if (v == 0) {
                    emitTri(out, p00, p11, p01, col)
                } else if (v == rings - 1) {
                    emitTri(out, p00, p10, p01, col)
                } else {
                    emitQuad(out, p00, p10, p11, p01, col)
                }
            }
        }
    }

    private fun emitCrystalSpike(
        out: MutableList<Float>,
        ux: Float,
        uy: Float,
        uz: Float,
        baseR: Float,
        tipR: Float,
        width: Float,
        col: FloatArray
    ) {
        val px = if (abs(uy) > 0.8f) 1f else -uz
        val pz = if (abs(uy) > 0.8f) 0f else ux
        val pLen = sqrt(px * px + pz * pz).coerceAtLeast(0.001f)
        val rx = (px / pLen) * width
        val rz = (pz / pLen) * width
        val qx = (uy * pz) / pLen * width
        val qy = (uz * px - ux * pz) / pLen * width
        val qz = (-uy * px) / pLen * width

        val tip = floatArrayOf(ux * tipR, uy * tipR, uz * tipR)
        val b0 = floatArrayOf(ux * baseR + rx, uy * baseR, uz * baseR + rz)
        val b1 = floatArrayOf(ux * baseR + qx, uy * baseR + qy, uz * baseR + qz)
        val b2 = floatArrayOf(ux * baseR - rx, uy * baseR, uz * baseR - rz)
        val b3 = floatArrayOf(ux * baseR - qx, uy * baseR - qy, uz * baseR - qz)
        emitTri(out, tip, b0, b1, col)
        emitTri(out, tip, b1, b2, col)
        emitTri(out, tip, b2, b3, col)
        emitTri(out, tip, b3, b0, col)
    }

    private fun emitBox(
        out: MutableList<Float>,
        cx: Float,
        cy: Float,
        cz: Float,
        sx: Float,
        sy: Float,
        sz: Float,
        col: FloatArray
    ) {
        val hx = sx * 0.5f; val hy = sy * 0.5f; val hz = sz * 0.5f
        val p000 = floatArrayOf(cx - hx, cy - hy, cz - hz)
        val p100 = floatArrayOf(cx + hx, cy - hy, cz - hz)
        val p110 = floatArrayOf(cx + hx, cy + hy, cz - hz)
        val p010 = floatArrayOf(cx - hx, cy + hy, cz - hz)
        val p001 = floatArrayOf(cx - hx, cy - hy, cz + hz)
        val p101 = floatArrayOf(cx + hx, cy - hy, cz + hz)
        val p111 = floatArrayOf(cx + hx, cy + hy, cz + hz)
        val p011 = floatArrayOf(cx - hx, cy + hy, cz + hz)
        emitQuad(out, p011, p111, p110, p010, col)
        emitQuad(out, p000, p100, p101, p001, col)
        emitQuad(out, p001, p101, p111, p011, col)
        emitQuad(out, p100, p000, p010, p110, col)
        emitQuad(out, p101, p100, p110, p111, col)
        emitQuad(out, p000, p001, p011, p010, col)
    }

    private fun emitDoubleTri(out: MutableList<Float>, a: FloatArray, b: FloatArray, c: FloatArray, col: FloatArray) {
        emitTri(out, a, b, c, col)
        emitTri(out, a, c, b, col)
    }

    private fun emitQuad(
        out: MutableList<Float>,
        p0: FloatArray,
        p1: FloatArray,
        p2: FloatArray,
        p3: FloatArray,
        col: FloatArray
    ) {
        emitTri(out, p0, p1, p2, col)
        emitTri(out, p0, p2, p3, col)
    }

    private fun emitTri(
        out: MutableList<Float>,
        a: FloatArray,
        b: FloatArray,
        c: FloatArray,
        col: FloatArray
    ) {
        val ux = b[0] - a[0]; val uy = b[1] - a[1]; val uz = b[2] - a[2]
        val vx = c[0] - a[0]; val vy = c[1] - a[1]; val vz = c[2] - a[2]
        var nx = uy * vz - uz * vy
        var ny = uz * vx - ux * vz
        var nz = ux * vy - uy * vx
        val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.0001f)
        nx /= len; ny /= len; nz /= len
        addVertex(out, a, nx, ny, nz, col)
        addVertex(out, b, nx, ny, nz, col)
        addVertex(out, c, nx, ny, nz, col)
    }

    private fun addVertex(
        out: MutableList<Float>,
        p: FloatArray,
        nx: Float,
        ny: Float,
        nz: Float,
        col: FloatArray
    ) {
        out.add(p[0]); out.add(p[1]); out.add(p[2])
        out.add(nx); out.add(ny); out.add(nz)
        out.add(col[0]); out.add(col[1]); out.add(col[2])
    }
}
