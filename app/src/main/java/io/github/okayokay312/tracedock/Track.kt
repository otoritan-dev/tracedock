package io.github.okayokay312.tracedock

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sign
import kotlin.math.sin

/**
 * 芯の形（円弧の Track と、壁で折った PolyTrack）。座標は手元の座標（横置きの形）、s は始点から芯に沿った距離、
 * n は芯からの距離（開いた側＝手元の上側が正）。
 */
interface Core {
    val length: Float
    /** s の位置（範囲の外は芯を延ばした所）。 */
    fun point(s: Float, out: FloatArray)
    /** 点 (x, y) を芯へ落とす。out[0] = s、out[1] = n。 */
    fun project(x: Float, y: Float, out: FloatArray)
    /** 芯の向き（ラジアン、s が増える向き）。 */
    fun angle(s: Float): Float
    /** 帯の通り道（s0〜s1）を Path に足す。 */
    fun addTo(path: android.graphics.Path, s0: Float, s1: Float, tmp: FloatArray)
}

/**
 * 折れ線の芯（v2.2.6・023）。壁に押し当てた帯は、壁に触れた点から先が壁に沿って折れる。
 * pts は手元の座標の点の並び（x0, y0, x1, y1, …）。2 点以上。
 */
class PolyTrack(private val pts: FloatArray) : Core {
    private val n = pts.size / 2
    private val cum = FloatArray(n)
    override val length: Float

    init {
        for (i in 1 until n) cum[i] = cum[i - 1] + hypot(pts[2 * i] - pts[2 * i - 2], pts[2 * i + 1] - pts[2 * i - 1])
        length = max(cum[n - 1], 1f)
    }

    /** s が入る区間の始まりの番号（範囲の外は最初・最後の区間）。 */
    private fun seg(s: Float): Int {
        var lo = 0
        var hi = n - 2
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (cum[mid] <= s) lo = mid else hi = mid - 1
        }
        return lo
    }

    override fun point(s: Float, out: FloatArray) {
        val i = seg(s)
        val len = cum[i + 1] - cum[i]
        val t = if (len > 1e-4f) (s - cum[i]) / len else 0f
        out[0] = pts[2 * i] + (pts[2 * i + 2] - pts[2 * i]) * t
        out[1] = pts[2 * i + 1] + (pts[2 * i + 3] - pts[2 * i + 1]) * t
    }

    override fun angle(s: Float): Float {
        var i = seg(s)
        // 長さの無い区間は隣で見る
        while (i < n - 2 && cum[i + 1] - cum[i] < 1e-3f) i++
        return atan2(pts[2 * i + 3] - pts[2 * i + 1], pts[2 * i + 2] - pts[2 * i])
    }

    override fun project(x: Float, y: Float, out: FloatArray) {
        var bestD = Float.MAX_VALUE
        var bestS = 0f
        var bestN = 0f
        for (i in 0 until n - 1) {
            val x0 = pts[2 * i]
            val y0 = pts[2 * i + 1]
            val dx = pts[2 * i + 2] - x0
            val dy = pts[2 * i + 3] - y0
            val len = hypot(dx, dy)
            if (len < 1e-4f) continue
            val ux = dx / len
            val uy = dy / len
            var t = (x - x0) * ux + (y - y0) * uy
            // 始めと終わりの区間は、芯を延ばした所まで
            if (!(i == 0 && t < 0f) && !(i == n - 2 && t > len)) t = t.coerceIn(0f, len)
            val qx = x0 + ux * t
            val qy = y0 + uy * t
            val d = hypot(x - qx, y - qy)
            if (d < bestD) {
                bestD = d
                bestS = cum[i] + t
                // 開いた側（進む向きの左手＝手元の上側）が正
                bestN = (x - qx) * uy - (y - qy) * ux
            }
        }
        out[0] = bestS
        out[1] = bestN
    }

    override fun addTo(path: android.graphics.Path, s0: Float, s1: Float, tmp: FloatArray) {
        point(s0, tmp)
        path.moveTo(tmp[0], tmp[1])
        for (i in 1 until n - 1) if (cum[i] > s0 && cum[i] < s1) path.lineTo(pts[2 * i], pts[2 * i + 1])
        point(s1, tmp)
        path.lineTo(tmp[0], tmp[1])
    }
}

/**
 * バーの芯（ボタンが並ぶ線）。真ん中 M を原点に、左端 A と右端 B を持ち上げた 3 点を通る円弧（そろえばまっすぐ）。
 *
 * - l：A と B の横の距離（弦の横幅）
 * - liftL / liftR：左端・右端の持ち上げ（上が正）。0, 0 ならまっすぐな横棒
 *
 * 左端を下げると右手の親指の弧（右下の隅に中心）、右端を下げると左手の弧になる。
 * 座標は画面と同じ向き（y は下が正）。s は A から芯に沿った距離、n は芯からの距離（画面の上側が正）。
 */
class Track(l: Float, liftL: Float, liftR: Float) : Core {
    val ax = -l / 2f
    val ay = -liftL
    val bx = l / 2f
    val by = -liftR

    val isArc: Boolean
    /** 芯の長さ。 */
    override val length: Float
    private var ox = 0f
    private var oy = 0f
    private var radius = 0f
    private var thA = 0f
    private var thM = 0f
    private var dir = 1f
    private var sM = 0f
    /** 円弧のとき、上側が外側（∩ の形）なら 1、内側（∪ の形）なら -1。 */
    private var upSign = 1f
    // まっすぐなとき
    private var ux = 1f
    private var uy = 0f

    init {
        // 3 点 A, M(0,0), B を通る円。ほぼ一直線ならまっすぐ
        val d = 2f * (ax * by - ay * bx)
        val chord = hypot(bx - ax, by - ay)
        if (abs(d) / 2f < 0.004f * hypot(ax, ay) * hypot(bx, by) || chord < 1f) {
            isArc = false
            length = chord.coerceAtLeast(1f)
            ux = (bx - ax) / length
            uy = (by - ay) / length
        } else {
            isArc = true
            val a2 = ax * ax + ay * ay
            val b2 = bx * bx + by * by
            ox = (a2 * by - b2 * ay) / d
            oy = (b2 * ax - a2 * bx) / d
            radius = hypot(ox, oy)
            thA = atan2(ay - oy, ax - ox)
            thM = atan2(-oy, -ox)
            val thB = atan2(by - oy, bx - ox)
            val dAM = wrap(thM - thA)
            val dMB = wrap(thB - thM)
            dir = if (dAM != 0f) sign(dAM) else sign(dMB)
            sM = abs(dAM) * radius
            length = (abs(dAM) + abs(dMB)) * radius
            // M での外向き（中心 → M）が上を向いていれば、上側＝外側
            upSign = if (-oy < 0f) 1f else -1f
        }
    }

    /** s の位置（範囲の外は芯を延ばした所）。 */
    override fun point(s: Float, out: FloatArray) {
        if (!isArc) {
            out[0] = ax + ux * s
            out[1] = ay + uy * s
        } else {
            val th = thA + dir * s / radius
            out[0] = ox + radius * cos(th)
            out[1] = oy + radius * sin(th)
        }
    }

    /** 点 (x, y) を芯へ落とす。out[0] = s、out[1] = n（上側が正）。 */
    override fun project(x: Float, y: Float, out: FloatArray) {
        if (!isArc) {
            val px = x - ax
            val py = y - ay
            out[0] = px * ux + py * uy
            // 上向きの法線（y が負の側）
            var nx = uy
            var ny = -ux
            if (ny > 0f) { nx = -nx; ny = -ny }
            out[1] = px * nx + py * ny
        } else {
            val phi = atan2(y - oy, x - ox)
            val u = wrap(phi - thM) * dir
            out[0] = sM + u * radius
            out[1] = (hypot(x - ox, y - oy) - radius) * upSign
        }
    }

    /** 芯の向き（ラジアン、s が増える向き）。 */
    override fun angle(s: Float): Float =
        if (!isArc) atan2(uy, ux) else thA + dir * s / radius + dir * (PI / 2).toFloat()

    /** 帯の通り道（s0〜s1）を Path に足す。 */
    override fun addTo(path: android.graphics.Path, s0: Float, s1: Float, tmp: FloatArray) {
        point(s0, tmp)
        path.moveTo(tmp[0], tmp[1])
        if (!isArc) {
            point(s1, tmp)
            path.lineTo(tmp[0], tmp[1])
        } else {
            val r = android.graphics.RectF(ox - radius, oy - radius, ox + radius, oy + radius)
            val start = Math.toDegrees((thA + dir * s0 / radius).toDouble()).toFloat()
            val sweep = Math.toDegrees((dir * (s1 - s0) / radius).toDouble()).toFloat()
            path.arcTo(r, start, sweep, false)
        }
    }

    private fun wrap(a: Float): Float {
        var v = a
        while (v > PI) v -= (2 * PI).toFloat()
        while (v <= -PI) v += (2 * PI).toFloat()
        return v
    }
}
