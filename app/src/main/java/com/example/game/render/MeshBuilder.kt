package com.example.game.render

import com.example.game.engine.TrackSample
import com.example.game.engine.TrackSpline
import com.example.game.model.CarBodyStyle
import com.example.game.model.TrackBiome
import com.example.game.model.TrackSpec
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

// Vertex format: x, y, z, nx, ny, nz, r, g, b (9 floats = 36 bytes)
object MeshBuilder {
    const val FLOATS_PER_VERTEX = 9

    class MeshData(val vertices: FloatArray) {
        val vertexCount: Int = vertices.size / FLOATS_PER_VERTEX
        val buffer: FloatBuffer = ByteBuffer.allocateDirect(vertices.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(vertices)
                position(0)
            }
    }

    fun buildTrackAndPropsMesh(spec: TrackSpec, spline: TrackSpline): MeshData {
        val list = ArrayList<Float>(140_000)
        val samples = spline.samples
        val n = samples.size
        val hw = spec.roadHalfWidth
        val curbW = 1.35f
        val barrierOffset = hw + curbW + 0.6f
        val pal = spec.palette

        // 1. Wide continuous Horizon Floor (no overlapping inner-corner ribbon artifacts!)
        val floorY = -3.0f
        val floorSize = 1440f
        val tileStep = 240f
        var fx = -floorSize
        while (fx < floorSize) {
            var fz = -floorSize
            while (fz < floorSize) {
                val checker = (((fx / tileStep).toInt() + (fz / tileStep).toInt()) and 1) == 0
                val col = if (checker) pal.groundBase else mixColor(pal.groundBase, pal.groundGrid, 0.22f)
                emitQuad(
                    list,
                    floatArrayOf(fx, floorY, fz),
                    floatArrayOf(fx + tileStep, floorY, fz),
                    floatArrayOf(fx + tileStep, floorY, fz + tileStep),
                    floatArrayOf(fx, floorY, fz + tileStep),
                    col
                )
                fz += tileStep
            }
            fx += tileStep
        }

        // 2. Elevated Track Deck, Side Slopes, Guardrails, Kerbs, and Lane Markings
        for (i in 0 until n) {
            val a = samples[i]
            val b = samples[(i + 1) % n]

            val isStartZone = i < 4
            val alt = (i / 4) % 2 == 0
            val roadCol = if (isStartZone) floatArrayOf(0.86f, 0.89f, 0.96f) else pal.roadSurface
            val curbCol = if (alt) pal.roadShoulderA else pal.roadShoulderB
            val wallCol = if (alt) floatArrayOf(0.28f, 0.32f, 0.42f) else floatArrayOf(0.20f, 0.24f, 0.34f)
            val slopeCol = mixColor(pal.roadSurface, pal.groundBase, 0.55f)

            // Embankment side skirts down to horizon floor
            emitQuad(
                list,
                pt(a, -barrierOffset - 4.5f, -4.5f), pt(a, -barrierOffset, 0.0f),
                pt(b, -barrierOffset, 0.0f), pt(b, -barrierOffset - 4.5f, -4.5f),
                slopeCol
            )
            emitQuad(
                list,
                pt(a, barrierOffset, 0.0f), pt(a, barrierOffset + 4.5f, -4.5f),
                pt(b, barrierOffset + 4.5f, -4.5f), pt(b, barrierOffset, 0.0f),
                slopeCol
            )

            // Left & Right Kerbs
            emitQuad(
                list,
                pt(a, -hw - curbW, 0.06f), pt(a, -hw, 0.02f),
                pt(b, -hw, 0.02f), pt(b, -hw - curbW, 0.06f),
                curbCol
            )
            emitQuad(
                list,
                pt(a, hw, 0.02f), pt(a, hw + curbW, 0.06f),
                pt(b, hw + curbW, 0.06f), pt(b, hw, 0.02f),
                curbCol
            )

            // Left & Right 3D Guardrail Walls
            emitQuad(
                list,
                pt(a, -barrierOffset, 0.0f), pt(a, -barrierOffset, 0.85f),
                pt(b, -barrierOffset, 0.85f), pt(b, -barrierOffset, 0.0f),
                wallCol
            )
            emitQuad(
                list,
                pt(a, barrierOffset, 0.85f), pt(a, barrierOffset, 0.0f),
                pt(b, barrierOffset, 0.0f), pt(b, barrierOffset, 0.85f),
                wallCol
            )
            // Neon guardrail top trim
            val trimCol = if (i % 8 == 0) pal.roadShoulderA else floatArrayOf(0.85f, 0.90f, 0.98f)
            emitQuad(
                list,
                pt(a, -barrierOffset - 0.3f, 0.85f), pt(a, -barrierOffset + 0.1f, 0.85f),
                pt(b, -barrierOffset + 0.1f, 0.85f), pt(b, -barrierOffset - 0.3f, 0.85f),
                trimCol
            )
            emitQuad(
                list,
                pt(a, barrierOffset - 0.1f, 0.85f), pt(a, barrierOffset + 0.3f, 0.85f),
                pt(b, barrierOffset + 0.3f, 0.85f), pt(b, barrierOffset - 0.1f, 0.85f),
                trimCol
            )

            // Main Asphalt
            emitQuad(
                list,
                pt(a, -hw, 0f), pt(a, hw, 0f),
                pt(b, hw, 0f), pt(b, -hw, 0f),
                roadCol
            )

            // Crisp Dual Dashed Lane Markings
            if ((i / 2) % 3 != 0) {
                val stripeCol = floatArrayOf(0.92f, 0.95f, 1.0f)
                emitQuad(
                    list,
                    pt(a, -hw * 0.34f - 0.14f, 0.025f), pt(a, -hw * 0.34f + 0.14f, 0.025f),
                    pt(b, -hw * 0.34f + 0.14f, 0.025f), pt(b, -hw * 0.34f - 0.14f, 0.025f),
                    stripeCol
                )
                emitQuad(
                    list,
                    pt(a, hw * 0.34f - 0.14f, 0.025f), pt(a, hw * 0.34f + 0.14f, 0.025f),
                    pt(b, hw * 0.34f + 0.14f, 0.025f), pt(b, hw * 0.34f - 0.14f, 0.025f),
                    stripeCol
                )
            }

            // Start / Finish Gantry Arch + Overhead Neon Banner
            if (i == 0 || i == n / 2) {
                val leftP = pt(a, -barrierOffset - 0.6f, 0f)
                val rightP = pt(a, barrierOffset + 0.6f, 0f)
                emitBoxAt(list, leftP[0], leftP[1] + 4.8f, leftP[2], 1.2f, 9.6f, 1.2f, pal.roadShoulderA)
                emitBoxAt(list, rightP[0], rightP[1] + 4.8f, rightP[2], 1.2f, 9.6f, 1.2f, pal.roadShoulderB)
                val midP = pt(a, 0f, 9.4f)
                emitOrientedBox(
                    list, midP[0], midP[1], midP[2],
                    a.rx, a.ry, a.rz,
                    a.nx, a.ny, a.nz,
                    a.tx, a.ty, a.tz,
                    (barrierOffset + 1.2f) * 2f, 1.6f, 1.5f,
                    if (i == 0) pal.roadShoulderA else floatArrayOf(0.0f, 0.92f, 1.0f)
                )
            }

            // Roadside Scenery safely cleared from track spline
            if (i % 12 == 0) {
                val side = if ((i / 12) % 2 == 0) -1f else 1f
                val distOut = barrierOffset + 10f + ((i * 5) % 14)
                val pPos = pt(a, side * distOut, -1.0f)
                if (isClearOfTrack(pPos[0], pPos[2], samples, hw + 7.5f)) {
                    when (spec.biome) {
                        TrackBiome.COAST -> {
                            emitBoxAt(list, pPos[0], pPos[1] + 5.0f, pPos[2], 0.85f, 10.0f, 0.85f, pal.propSecondary)
                            emitPyramidAt(list, pPos[0], pPos[1] + 9.6f, pPos[2], 5.4f, 2.2f, pal.propPrimary)
                            emitPyramidAt(list, pPos[0], pPos[1] + 10.6f, pPos[2], 3.6f, 2.0f, pal.propPrimary)
                        }
                        TrackBiome.METRO -> {
                            val bH = 26f + ((i * 11) % 30)
                            emitBoxAt(list, pPos[0], pPos[1] + bH * 0.5f, pPos[2], 10f, bH, 10f, pal.propPrimary)
                            emitBoxAt(list, pPos[0], pPos[1] + bH + 0.5f, pPos[2], 10.4f, 1.0f, 10.4f, pal.propSecondary)
                            emitBoxAt(list, pPos[0], pPos[1] + bH * 0.65f, pPos[2], 10.2f, 0.8f, 10.2f, pal.roadShoulderA)
                        }
                    }
                }
            }
        }

        // 3. Distant Horizon Mountain / City Skyline Ring
        val ringCount = 28
        val ringRadius = 920f
        for (k in 0 until ringCount) {
            val ang = (k.toFloat() / ringCount) * 2f * PI.toFloat()
            val mx = cos(ang) * ringRadius
            val mz = sin(ang) * ringRadius
            val mh = 75f + ((k * 37) % 95)
            val mw = 135f
            if (spec.biome == TrackBiome.COAST) {
                emitPyramidAt(list, mx, floorY, mz, mw, mh, mixColor(pal.skyTop, pal.skyHorizon, 0.35f))
            } else {
                emitBoxAt(list, mx, floorY + mh * 0.5f, mz, mw * 0.72f, mh, mw * 0.72f, mixColor(pal.propPrimary, pal.skyHorizon, 0.25f))
            }
        }

        return MeshData(list.toFloatArray())
    }

    fun buildCarBodyMesh(style: CarBodyStyle): MeshData = CarMeshBuilder.buildCarBodyMesh(style)

    fun buildWheelMesh(): MeshData = CarMeshBuilder.buildWheelMesh()

    fun buildOctahedronMesh(): MeshData {
        val list = ArrayList<Float>(8 * 3 * FLOATS_PER_VERTEX)
        val col = floatArrayOf(1f, 1f, 1f)
        val top = floatArrayOf(0f, 1f, 0f)
        val bot = floatArrayOf(0f, -1f, 0f)
        val ring = listOf(
            floatArrayOf(1f, 0f, 0f),
            floatArrayOf(0f, 0f, 1f),
            floatArrayOf(-1f, 0f, 0f),
            floatArrayOf(0f, 0f, -1f)
        )
        for (i in 0..3) {
            val a = ring[i]
            val b = ring[(i + 1) % 4]
            emitTri(list, top, a, b, col)
            emitTri(list, bot, b, a, col)
        }
        return MeshData(list.toFloatArray())
    }

    fun buildDomeMesh(): MeshData {
        val list = ArrayList<Float>(16 * 3 * FLOATS_PER_VERTEX)
        val col = floatArrayOf(1f, 1f, 1f)
        val segs = 12
        val apex = floatArrayOf(0f, 1f, 0f)
        for (i in 0 until segs) {
            val a0 = (i.toFloat() / segs) * 2f * PI.toFloat()
            val a1 = ((i + 1).toFloat() / segs) * 2f * PI.toFloat()
            val p0 = floatArrayOf(cos(a0), 0f, sin(a0))
            val p1 = floatArrayOf(cos(a1), 0f, sin(a1))
            emitTri(list, apex, p0, p1, col)
            emitTri(list, floatArrayOf(0f, 0f, 0f), p1, p0, col)
        }
        return MeshData(list.toFloatArray())
    }

    fun buildRingMesh(): MeshData {
        val list = ArrayList<Float>(24 * 6 * 2 * 3 * FLOATS_PER_VERTEX)
        val segs = 24
        val sides = 5
        val majorR = 1.0f
        val minorR = 0.085f
        val neonCol = floatArrayOf(0f, 0f, 1f)
        val coreCol = floatArrayOf(0.95f, 0.95f, 0.85f)

        for (i in 0 until segs) {
            val u0 = (i.toFloat() / segs) * 2f * PI.toFloat()
            val u1 = ((i + 1).toFloat() / segs) * 2f * PI.toFloat()
            val cu0 = cos(u0); val su0 = sin(u0)
            val cu1 = cos(u1); val su1 = sin(u1)

            for (j in 0 until sides) {
                val v0 = (j.toFloat() / sides) * 2f * PI.toFloat()
                val v1 = ((j + 1).toFloat() / sides) * 2f * PI.toFloat()
                val cv0 = cos(v0); val sv0 = sin(v0)
                val cv1 = cos(v1); val sv1 = sin(v1)

                val r00 = majorR + minorR * cv0
                val r01 = majorR + minorR * cv1
                val p00 = floatArrayOf(r00 * cu0, minorR * sv0, r00 * su0)
                val p10 = floatArrayOf(r00 * cu1, minorR * sv0, r00 * su1)
                val p11 = floatArrayOf(r01 * cu1, minorR * sv1, r01 * su1)
                val p01 = floatArrayOf(r01 * cu0, minorR * sv1, r01 * su0)
                val c = if (j == 1 || j == 2) coreCol else neonCol
                emitQuad(list, p00, p10, p11, p01, c)
            }
        }
        return MeshData(list.toFloatArray())
    }

    fun buildMissileMesh(): MeshData {
        val list = ArrayList<Float>(360 * FLOATS_PER_VERTEX)
        val bodyCol = floatArrayOf(1f, 0f, 0f)      // uBodyColor
        val finCol = floatArrayOf(0f, 1f, 0f)       // uAccentColor
        val neonCol = floatArrayOf(0f, 0f, 1f)      // uNeonColor (emissive)
        val nozzleCol = floatArrayOf(0.96f, 0.96f, 0.84f) // hot core

        val segs = 10
        val rBody = 0.24f
        val zNoseTip = 1.05f
        val zNoseBase = 0.42f
        val zTail = -0.78f
        val zNozzle = -1.05f

        for (i in 0 until segs) {
            val a0 = (i.toFloat() / segs) * 2f * PI.toFloat()
            val a1 = ((i + 1).toFloat() / segs) * 2f * PI.toFloat()
            val n0 = floatArrayOf(cos(a0) * rBody, sin(a0) * rBody, zNoseBase)
            val n1 = floatArrayOf(cos(a1) * rBody, sin(a1) * rBody, zNoseBase)
            val t0 = floatArrayOf(cos(a0) * rBody, sin(a0) * rBody, zTail)
            val t1 = floatArrayOf(cos(a1) * rBody, sin(a1) * rBody, zTail)

            // Warhead nose cone
            emitTri(list, floatArrayOf(0f, 0f, zNoseTip), n0, n1, neonCol)
            // Cylindrical fuselage (emissive band near nose)
            val midZ = 0.16f
            val m0 = floatArrayOf(cos(a0) * rBody, sin(a0) * rBody, midZ)
            val m1 = floatArrayOf(cos(a1) * rBody, sin(a1) * rBody, midZ)
            emitQuad(list, m0, m1, n1, n0, neonCol)
            emitQuad(list, t0, t1, m1, m0, bodyCol)
            // Rocket nozzle cone
            emitTri(list, floatArrayOf(0f, 0f, zNozzle), t1, t0, nozzleCol)
        }

        // 4 delta stabilizer fins
        for (f in 0 until 4) {
            val ang = f * (PI.toFloat() * 0.5f) + PI.toFloat() * 0.25f
            val ca = cos(ang); val sa = sin(ang)
            val rx = -sa * 0.04f; val ry = ca * 0.04f
            val baseIn = rBody * 0.82f
            val finOut = 0.62f
            val p0 = floatArrayOf(ca * baseIn - rx, sa * baseIn - ry, -0.18f)
            val p1 = floatArrayOf(ca * baseIn - rx, sa * baseIn - ry, -0.76f)
            val p2 = floatArrayOf(ca * finOut - rx, sa * finOut - ry, -0.82f)
            val p3 = floatArrayOf(ca * finOut + rx, sa * finOut + ry, -0.82f)
            val p4 = floatArrayOf(ca * baseIn + rx, sa * baseIn + ry, -0.76f)
            val p5 = floatArrayOf(ca * baseIn + rx, sa * baseIn + ry, -0.18f)
            emitTri(list, p0, p1, p2, finCol)
            emitTri(list, p5, p3, p4, finCol)
            emitQuad(list, p1, p4, p3, p2, neonCol)
        }

        return MeshData(list.toFloatArray())
    }

    fun buildBoltMesh(): MeshData {
        val list = ArrayList<Float>(180 * FLOATS_PER_VERTEX)
        val neonCol = floatArrayOf(0f, 0f, 1f)
        val coreCol = floatArrayOf(0.96f, 0.96f, 0.86f)
        val finCol = floatArrayOf(0f, 1f, 0f)

        val segs = 6
        val rOuter = 0.26f
        val rCore = 0.13f
        val zFront = 1.25f
        val zMidF = 0.35f
        val zMidB = -0.55f
        val zRear = -1.15f

        for (i in 0 until segs) {
            val a0 = (i.toFloat() / segs) * 2f * PI.toFloat()
            val a1 = ((i + 1).toFloat() / segs) * 2f * PI.toFloat()
            val f0 = floatArrayOf(cos(a0) * rOuter, sin(a0) * rOuter, zMidF)
            val f1 = floatArrayOf(cos(a1) * rOuter, sin(a1) * rOuter, zMidF)
            val b0 = floatArrayOf(cos(a0) * rCore, sin(a0) * rCore, zMidB)
            val b1 = floatArrayOf(cos(a1) * rCore, sin(a1) * rCore, zMidB)
            emitTri(list, floatArrayOf(0f, 0f, zFront), f0, f1, coreCol)
            emitQuad(list, b0, b1, f1, f0, neonCol)
            emitTri(list, floatArrayOf(0f, 0f, zRear), b1, b0, neonCol)
        }
        // Horizontal plasma wings
        emitQuad(
            list,
            floatArrayOf(-0.52f, 0f, -0.15f),
            floatArrayOf(0.52f, 0f, -0.15f),
            floatArrayOf(0.24f, 0f, 0.25f),
            floatArrayOf(-0.24f, 0f, 0.25f),
            finCol
        )
        return MeshData(list.toFloatArray())
    }

    fun buildMineMesh(): MeshData {
        val list = ArrayList<Float>(420 * FLOATS_PER_VERTEX)
        val darkSteel = floatArrayOf(0.14f, 0.14f, 0.17f)
        val bodyCol = floatArrayOf(1f, 0f, 0f)
        val neonCol = floatArrayOf(0f, 0f, 1f)
        val beaconCol = floatArrayOf(0.96f, 0.96f, 0.84f)

        // Heavy armored central body
        emitBoxAt(list, 0f, 0.25f, 0f, 1.05f, 0.42f, 1.05f, darkSteel)
        emitBoxAt(list, 0f, 0.50f, 0f, 0.72f, 0.16f, 0.72f, bodyCol)
        // Pulsing top warning beacon
        emitPyramidAt(list, 0f, 0.58f, 0f, 0.48f, 0.36f, beaconCol)

        // 4 diagonal hazard spikes + 2 fore/aft spikes around equatorial ring
        val spikeDirs = listOf(
            floatArrayOf(1f, 0f, 0f),
            floatArrayOf(-1f, 0f, 0f),
            floatArrayOf(0f, 0f, 1f),
            floatArrayOf(0f, 0f, -1f),
            floatArrayOf(0.707f, 0.45f, 0.707f),
            floatArrayOf(-0.707f, 0.45f, 0.707f),
            floatArrayOf(0.707f, 0.45f, -0.707f),
            floatArrayOf(-0.707f, 0.45f, -0.707f)
        )
        spikeDirs.forEach { d ->
            val len = sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]).coerceAtLeast(0.001f)
            val ux = d[0] / len; val uy = d[1] / len; val uz = d[2] / len
            // Orthogonal basis for spike cone
            val px = if (kotlin.math.abs(uy) > 0.8f) 1f else -uz
            val py = 0f
            val pz = if (kotlin.math.abs(uy) > 0.8f) 0f else ux
            val pLen = sqrt(px * px + pz * pz).coerceAtLeast(0.001f)
            val rx = (px / pLen) * 0.14f; val rz = (pz / pLen) * 0.14f
            val qx = (uy * pz - uz * py) / pLen * 0.14f
            val qy = (uz * px - ux * pz) / pLen * 0.14f
            val qz = (ux * py - uy * px) / pLen * 0.14f

            val baseR = 0.48f
            val tipR = 1.05f
            val cy = 0.28f
            val tip = floatArrayOf(ux * tipR, cy + uy * tipR, uz * tipR)
            val b0 = floatArrayOf(ux * baseR + rx, cy + uy * baseR, uz * baseR + rz)
            val b1 = floatArrayOf(ux * baseR + qx, cy + uy * baseR + qy, uz * baseR + qz)
            val b2 = floatArrayOf(ux * baseR - rx, cy + uy * baseR, uz * baseR - rz)
            val b3 = floatArrayOf(ux * baseR - qx, cy + uy * baseR - qy, uz * baseR - qz)
            emitTri(list, tip, b0, b1, neonCol)
            emitTri(list, tip, b1, b2, neonCol)
            emitTri(list, tip, b2, b3, neonCol)
            emitTri(list, tip, b3, b0, neonCol)
        }
        return MeshData(list.toFloatArray())
    }

    fun buildFlameConeMesh(): MeshData {
        val list = ArrayList<Float>(160 * FLOATS_PER_VERTEX)
        val outerCol = floatArrayOf(0f, 0f, 1f)       // uNeonColor cyan/orange jet
        val coreCol = floatArrayOf(0.96f, 0.96f, 0.86f) // white-hot inner diamond
        val segs = 8
        // Outer afterburner jet extending backward along -Z
        for (i in 0 until segs) {
            val a0 = (i.toFloat() / segs) * 2f * PI.toFloat()
            val a1 = ((i + 1).toFloat() / segs) * 2f * PI.toFloat()
            val p0 = floatArrayOf(cos(a0) * 0.20f, sin(a0) * 0.20f, 0f)
            val p1 = floatArrayOf(cos(a1) * 0.20f, sin(a1) * 0.20f, 0f)
            emitTri(list, floatArrayOf(0f, 0f, -1.75f), p1, p0, outerCol)
            val c0 = floatArrayOf(cos(a0) * 0.11f, sin(a0) * 0.11f, -0.02f)
            val c1 = floatArrayOf(cos(a1) * 0.11f, sin(a1) * 0.11f, -0.02f)
            emitTri(list, floatArrayOf(0f, 0f, -0.95f), c1, c0, coreCol)
        }
        return MeshData(list.toFloatArray())
    }

    fun buildCarShadowMesh(): MeshData {
        val list = ArrayList<Float>(6 * FLOATS_PER_VERTEX)
        val col = floatArrayOf(0.02f, 0.02f, 0.05f)
        val hw = 1.22f
        val hl = 2.58f
        emitQuad(
            list,
            floatArrayOf(-hw, 0f, -hl),
            floatArrayOf(hw, 0f, -hl),
            floatArrayOf(hw, 0f, hl),
            floatArrayOf(-hw, 0f, hl),
            col
        )
        return MeshData(list.toFloatArray())
    }

    private fun isClearOfTrack(x: Float, z: Float, samples: List<TrackSample>, minDist: Float): Boolean {
        val minSq = minDist * minDist
        for (i in samples.indices step 2) {
            val s = samples[i]
            val dx = x - s.x
            val dz = z - s.z
            if (dx * dx + dz * dz < minSq) return false
        }
        return true
    }

    private fun mixColor(a: FloatArray, b: FloatArray, t: Float): FloatArray = floatArrayOf(
        a[0] + (b[0] - a[0]) * t,
        a[1] + (b[1] - a[1]) * t,
        a[2] + (b[2] - a[2]) * t
    )

    private fun pt(s: TrackSample, lateral: Float, height: Float): FloatArray = floatArrayOf(
        s.x + s.rx * lateral + s.nx * height,
        s.y + s.ry * lateral + s.ny * height,
        s.z + s.rz * lateral + s.nz * height
    )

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

    private fun emitBoxAt(
        out: MutableList<Float>,
        cx: Float, cy: Float, cz: Float,
        sx: Float, sy: Float, sz: Float,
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

    private fun emitOrientedBox(
        out: MutableList<Float>,
        cx: Float, cy: Float, cz: Float,
        rx: Float, ry: Float, rz: Float,
        ux: Float, uy: Float, uz: Float,
        fx: Float, fy: Float, fz: Float,
        sx: Float, sy: Float, sz: Float,
        col: FloatArray
    ) {
        val hx = sx * 0.5f; val hy = sy * 0.5f; val hz = sz * 0.5f
        fun v(sxSign: Float, sySign: Float, szSign: Float): FloatArray = floatArrayOf(
            cx + rx * hx * sxSign + ux * hy * sySign + fx * hz * szSign,
            cy + ry * hx * sxSign + uy * hy * sySign + fy * hz * szSign,
            cz + rz * hx * sxSign + uz * hy * sySign + fz * hz * szSign
        )
        val p000 = v(-1f, -1f, -1f); val p100 = v(1f, -1f, -1f)
        val p110 = v(1f, 1f, -1f); val p010 = v(-1f, 1f, -1f)
        val p001 = v(-1f, -1f, 1f); val p101 = v(1f, -1f, 1f)
        val p111 = v(1f, 1f, 1f); val p011 = v(-1f, 1f, 1f)
        emitQuad(out, p011, p111, p110, p010, col)
        emitQuad(out, p000, p100, p101, p001, col)
        emitQuad(out, p001, p101, p111, p011, col)
        emitQuad(out, p100, p000, p010, p110, col)
        emitQuad(out, p101, p100, p110, p111, col)
        emitQuad(out, p000, p001, p011, p010, col)
    }

    private fun emitPyramidAt(
        out: MutableList<Float>,
        cx: Float, cy: Float, cz: Float,
        baseSize: Float, height: Float,
        col: FloatArray
    ) {
        val h = baseSize * 0.5f
        val apex = floatArrayOf(cx, cy + height, cz)
        val p0 = floatArrayOf(cx - h, cy, cz - h)
        val p1 = floatArrayOf(cx + h, cy, cz - h)
        val p2 = floatArrayOf(cx + h, cy, cz + h)
        val p3 = floatArrayOf(cx - h, cy, cz + h)
        emitTri(out, apex, p0, p1, col)
        emitTri(out, apex, p1, p2, col)
        emitTri(out, apex, p2, p3, col)
        emitTri(out, apex, p3, p0, col)
    }
}
