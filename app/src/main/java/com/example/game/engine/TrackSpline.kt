package com.example.game.engine

import com.example.game.model.TrackControlPoint
import com.example.game.model.TrackSpec
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class TrackSample(
    val s: Float,
    val x: Float,
    val y: Float,
    val z: Float,
    val tx: Float,
    val ty: Float,
    val tz: Float,
    val rx: Float,
    val ry: Float,
    val rz: Float,
    val nx: Float,
    val ny: Float,
    val nz: Float,
    val bankRad: Float,
    val curvature: Float
)

data class TrackProjection(
    val s: Float,
    val lateral: Float,
    val centerY: Float,
    val surfaceY: Float,
    val tx: Float,
    val ty: Float,
    val tz: Float,
    val rx: Float,
    val ry: Float,
    val rz: Float,
    val bankRad: Float,
    val curvature: Float
)

class TrackSpline(val spec: TrackSpec) {

    val samples: List<TrackSample>
    val totalLength: Float

    init {
        val raw = buildDenseSamples(spec.controlPoints, stepsPerSegment = 72)
        samples = raw.first
        totalLength = raw.second
    }

    fun wrapS(s: Float): Float {
        var r = s % totalLength
        if (r < 0f) r += totalLength
        return r
    }

    fun sampleAt(sInput: Float): TrackSample {
        val s = wrapS(sInput)
        // Binary search on cumulative arc length s
        var low = 0
        var high = samples.size - 1
        while (low < high - 1) {
            val mid = (low + high) ushr 1
            if (samples[mid].s <= s) low = mid else high = mid
        }
        val a = samples[low]
        val b = samples[(low + 1) % samples.size]
        val segLen = if (low == samples.size - 1) (totalLength - a.s) else (b.s - a.s)
        val t = if (segLen > 0.0001f) ((s - a.s) / segLen).coerceIn(0f, 1f) else 0f

        val x = lerp(a.x, b.x, t)
        val y = lerp(a.y, b.y, t)
        val z = lerp(a.z, b.z, t)
        val tx = lerp(a.tx, b.tx, t)
        val ty = lerp(a.ty, b.ty, t)
        val tz = lerp(a.tz, b.tz, t)
        val tLen = sqrt(tx * tx + ty * ty + tz * tz).coerceAtLeast(0.0001f)
        val ntx = tx / tLen
        val nty = ty / tLen
        val ntz = tz / tLen

        val rx = lerp(a.rx, b.rx, t)
        val ry = lerp(a.ry, b.ry, t)
        val rz = lerp(a.rz, b.rz, t)
        val rLen = sqrt(rx * rx + ry * ry + rz * rz).coerceAtLeast(0.0001f)
        val nrx = rx / rLen
        val nry = ry / rLen
        val nrz = rz / rLen

        val nx = lerp(a.nx, b.nx, t)
        val ny = lerp(a.ny, b.ny, t)
        val nz = lerp(a.nz, b.nz, t)

        return TrackSample(
            s = s,
            x = x,
            y = y,
            z = z,
            tx = ntx,
            ty = nty,
            tz = ntz,
            rx = nrx,
            ry = nry,
            rz = nrz,
            nx = nx,
            ny = ny,
            nz = nz,
            bankRad = lerp(a.bankRad, b.bankRad, t),
            curvature = lerp(a.curvature, b.curvature, t)
        )
    }

    fun worldPosition(s: Float, lateralOffset: Float, heightOffset: Float = 0f): FloatArray {
        val smp = sampleAt(s)
        return floatArrayOf(
            smp.x + smp.rx * lateralOffset + smp.nx * heightOffset,
            smp.y + smp.ry * lateralOffset + smp.ny * heightOffset,
            smp.z + smp.rz * lateralOffset + smp.nz * heightOffset
        )
    }

    private fun findSampleIndex(sWrapped: Float): Int {
        var low = 0
        var high = samples.size - 1
        while (low < high - 1) {
            val mid = (low + high) ushr 1
            if (samples[mid].s <= sWrapped) low = mid else high = mid
        }
        return low
    }

    fun projectPoint(x: Float, z: Float, hintS: Float): TrackProjection {
        val n = samples.size
        val hintIdx = findSampleIndex(wrapS(hintS))
        var bestProj: TrackProjection? = null
        var bestDistSq = Float.MAX_VALUE

        // Continuous closest-segment search in local window avoids vertex clamping stair-steps
        for (offset in -24..24) {
            val i0 = ((hintIdx + offset) % n + n) % n
            val i1 = (i0 + 1) % n
            val (proj, dSq) = projectSegment(x, z, i0, i1)
            if (dSq < bestDistSq) {
                bestDistSq = dSq
                bestProj = proj
            }
        }

        // Global fallback if hintS was stale or car jumped far from hint window
        val fallbackThresh = spec.roadHalfWidth + 6f
        if (bestDistSq > fallbackThresh * fallbackThresh) {
            for (i0 in 0 until n) {
                val i1 = (i0 + 1) % n
                val (proj, dSq) = projectSegment(x, z, i0, i1)
                if (dSq < bestDistSq) {
                    bestDistSq = dSq
                    bestProj = proj
                }
            }
        }

        return bestProj ?: projectSegment(x, z, hintIdx, (hintIdx + 1) % n).first
    }

    private fun projectSegment(x: Float, z: Float, i0: Int, i1: Int): Pair<TrackProjection, Float> {
        val a = samples[i0]
        val b = samples[i1]
        val abX = b.x - a.x
        val abZ = b.z - a.z
        val abLenSq = (abX * abX + abZ * abZ).coerceAtLeast(0.0001f)
        val t = (((x - a.x) * abX + (z - a.z) * abZ) / abLenSq).coerceIn(0f, 1f)

        val cx = lerp(a.x, b.x, t)
        val cy = lerp(a.y, b.y, t)
        val cz = lerp(a.z, b.z, t)

        val dx = x - cx
        val dz = z - cz
        val distSq = dx * dx + dz * dz

        val tx = lerp(a.tx, b.tx, t)
        val ty = lerp(a.ty, b.ty, t)
        val tz = lerp(a.tz, b.tz, t)
        val tLen = sqrt(tx * tx + ty * ty + tz * tz).coerceAtLeast(0.0001f)

        val rx = lerp(a.rx, b.rx, t)
        val ry = lerp(a.ry, b.ry, t)
        val rz = lerp(a.rz, b.rz, t)
        val rLen = sqrt(rx * rx + ry * ry + rz * rz).coerceAtLeast(0.0001f)
        val nrx = rx / rLen
        val nry = ry / rLen
        val nrz = rz / rLen

        // Match MeshBuilder pt(s, lat, 0) = (s.x + s.rx*lat, s.y + s.ry*lat, s.z + s.rz*lat)
        val rxzSq = (nrx * nrx + nrz * nrz).coerceAtLeast(0.0001f)
        val lateral = (dx * nrx + dz * nrz) / rxzSq
        val segLen = if (i1 == 0) (totalLength - a.s) else (b.s - a.s)
        val sVal = wrapS(a.s + t * segLen)

        return TrackProjection(
            s = sVal,
            lateral = lateral,
            centerY = cy,
            surfaceY = cy + nry * lateral,
            tx = tx / tLen,
            ty = ty / tLen,
            tz = tz / tLen,
            rx = nrx,
            ry = nry,
            rz = nrz,
            bankRad = lerp(a.bankRad, b.bankRad, t),
            curvature = lerp(a.curvature, b.curvature, t)
        ) to distSq
    }

    private fun buildDenseSamples(
        pts: List<TrackControlPoint>,
        stepsPerSegment: Int
    ): Pair<List<TrackSample>, Float> {
        val n = pts.size
        val tempPositions = ArrayList<FloatArray>(n * stepsPerSegment)
        val tempBanks = ArrayList<Float>(n * stepsPerSegment)

        for (i in 0 until n) {
            val p0 = pts[(i - 1 + n) % n]
            val p1 = pts[i]
            val p2 = pts[(i + 1) % n]
            val p3 = pts[(i + 2) % n]
            for (step in 0 until stepsPerSegment) {
                val u = step.toFloat() / stepsPerSegment.toFloat()
                val x = catmullRom(p0.x, p1.x, p2.x, p3.x, u)
                val y = catmullRom(p0.y, p1.y, p2.y, p3.y, u)
                val z = catmullRom(p0.z, p1.z, p2.z, p3.z, u)
                val bank = catmullRom(p0.bankDeg, p1.bankDeg, p2.bankDeg, p3.bankDeg, u) * (PI.toFloat() / 180f)
                tempPositions.add(floatArrayOf(x, y, z))
                tempBanks.add(bank)
            }
        }

        val totalPts = tempPositions.size
        val result = ArrayList<TrackSample>(totalPts)
        var cumulativeS = 0f

        for (i in 0 until totalPts) {
            val prev = tempPositions[(i - 1 + totalPts) % totalPts]
            val curr = tempPositions[i]
            val next = tempPositions[(i + 1) % totalPts]

            if (i > 0) {
                val dx = curr[0] - prev[0]
                val dy = curr[1] - prev[1]
                val dz = curr[2] - prev[2]
                cumulativeS += sqrt(dx * dx + dy * dy + dz * dz)
            }

            var tx = next[0] - prev[0]
            var ty = next[1] - prev[1]
            var tz = next[2] - prev[2]
            val tLen = sqrt(tx * tx + ty * ty + tz * tz).coerceAtLeast(0.0001f)
            tx /= tLen; ty /= tLen; tz /= tLen

            // Flat right vector = normalize(cross(tangent, worldUp))
            var rx = -tz
            var ry = 0f
            var rz = tx
            val rLen = sqrt(rx * rx + rz * rz).coerceAtLeast(0.0001f)
            rx /= rLen; rz /= rLen

            // Flat up = cross(right, tangent)
            val ux = ry * tz - rz * ty
            val uy = rz * tx - rx * tz
            val uz = rx * ty - ry * tx

            // Apply banking around tangent
            val bank = tempBanks[i]
            val cb = cos(bank)
            val sb = sin(bank)
            val brx = rx * cb + ux * sb
            val bry = ry * cb + uy * sb
            val brz = rz * cb + uz * sb

            val bnx = ux * cb - rx * sb
            val bny = uy * cb - ry * sb
            val bnz = uz * cb - rz * sb

            // Estimate curvature in XZ
            val v1x = curr[0] - prev[0]
            val v1z = curr[2] - prev[2]
            val v2x = next[0] - curr[0]
            val v2z = next[2] - curr[2]
            val crossY = v1x * v2z - v1z * v2x
            val denom = (sqrt(v1x * v1x + v1z * v1z) * sqrt(v2x * v2x + v2z * v2z)).coerceAtLeast(0.01f)
            val curv = (crossY / denom).coerceIn(-1f, 1f)

            result.add(
                TrackSample(
                    s = cumulativeS,
                    x = curr[0],
                    y = curr[1],
                    z = curr[2],
                    tx = tx,
                    ty = ty,
                    tz = tz,
                    rx = brx,
                    ry = bry,
                    rz = brz,
                    nx = bnx,
                    ny = bny,
                    nz = bnz,
                    bankRad = bank,
                    curvature = curv
                )
            )
        }

        // Add closing segment length from last point back to point 0
        val last = tempPositions.last()
        val first = tempPositions.first()
        val closing = sqrt(
            (first[0] - last[0]) * (first[0] - last[0]) +
                (first[1] - last[1]) * (first[1] - last[1]) +
                (first[2] - last[2]) * (first[2] - last[2])
        )
        return result to (cumulativeS + closing)
    }

    private fun catmullRom(p0: Float, p1: Float, p2: Float, p3: Float, t: Float): Float {
        val t2 = t * t
        val t3 = t2 * t
        return 0.5f * (
            (2f * p1) +
                (-p0 + p2) * t +
                (2f * p0 - 5f * p1 + 4f * p2 - p3) * t2 +
                (-p0 + 3f * p1 - 3f * p2 + p3) * t3
            )
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}
