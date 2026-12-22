package io.github.okayokay312.tracedock

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable

/**
 * 画面で使う線画のアイコン（24 の升目に 2 の線で描く）。外部の画像や部品に頼らず、どの画面でも同じ線の太さ・角の丸みにそろえる。
 * bg を渡すと丸い下地の上に小さめに描く（アプリのアイコンと並べるとき用）。
 */
class Glyph(
    val kind: Kind,
    var color: Int,
    private val bg: Int? = null,
    /** true なら点いている（ライトの光・振動の波など）を描く。 */
    var on: Boolean = false,
) : Drawable() {

    enum class Kind {
        PLAY, STOP, EDIT, GRID, GEAR, VIBRATE, RELEASE, PASS, SIZE, SPACING, OPACITY, MOVE, LENGTH, CURVE,
        GLOVE, CAR, QR, CAMERA, IMAGE, GLOBE, TILE, PREVIEW, TORCH, WIFI, VOLUME, INTERNET, CHECK, PLUS, TRASH,
        LOCK, BATTERY, LAYERS, BELL, POWER, HAND, INFO, SHARE, RESET, CHEVRON, SHIELD, CLOSE, HOURGLASS, SWIPE,
        ROTATE, PALETTE, FADE, ARCH, MAGNET, HOME, GLASS,
    }

    private val st = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 2f
    }
    private val fl = Paint(Paint.ANTI_ALIAS_FLAG)
    private val p = Path()
    private val r = RectF()
    private var alphaV = 255

    override fun draw(canvas: Canvas) {
        val b = bounds
        val size = minOf(b.width(), b.height()).toFloat()
        if (size <= 0) return
        canvas.save()
        canvas.translate(b.exactCenterX() - size / 2f, b.exactCenterY() - size / 2f)
        if (bg != null) {
            fl.color = bg
            fl.alpha = alphaV * android.graphics.Color.alpha(bg) / 255
            canvas.drawCircle(size / 2f, size / 2f, size / 2f, fl)
            val inner = size * 0.58f
            canvas.translate((size - inner) / 2f, (size - inner) / 2f)
            canvas.scale(inner / 24f, inner / 24f)
        } else {
            canvas.scale(size / 24f, size / 24f)
        }
        st.color = color
        st.alpha = alphaV * android.graphics.Color.alpha(color) / 255
        fl.color = color
        fl.alpha = st.alpha
        paint(canvas)
        canvas.restore()
    }

    private fun line(c: Canvas, x0: Float, y0: Float, x1: Float, y1: Float) = c.drawLine(x0, y0, x1, y1, st)
    private fun rr(c: Canvas, l: Float, t: Float, rt: Float, bt: Float, rad: Float, fill: Boolean = false) {
        r.set(l, t, rt, bt)
        c.drawRoundRect(r, rad, rad, if (fill) fl else st)
    }
    private fun circle(c: Canvas, x: Float, y: Float, rad: Float, fill: Boolean = false) = c.drawCircle(x, y, rad, if (fill) fl else st)
    private fun arc(c: Canvas, l: Float, t: Float, rt: Float, bt: Float, start: Float, sweep: Float) {
        r.set(l, t, rt, bt)
        c.drawArc(r, start, sweep, false, st)
    }
    private fun poly(c: Canvas, vararg xy: Float, close: Boolean = false, fill: Boolean = false) {
        p.reset()
        p.moveTo(xy[0], xy[1])
        var i = 2
        while (i < xy.size) { p.lineTo(xy[i], xy[i + 1]); i += 2 }
        if (close) p.close()
        c.drawPath(p, if (fill) fl else st)
    }

    /** 指先（丸い先＋軸）。 */
    private fun finger(c: Canvas, x: Float, y: Float) {
        rr(c, x - 2.6f, y - 2.6f, x + 2.6f, y + 8f, 2.6f)
    }

    private fun paint(c: Canvas) {
        when (kind) {
            Kind.PLAY -> poly(c, 8f, 5f, 19f, 12f, 8f, 19f, close = true, fill = true)
            Kind.STOP -> rr(c, 6.5f, 6.5f, 17.5f, 17.5f, 2.5f, fill = true)
            Kind.EDIT -> {
                poly(c, 4f, 20f, 5f, 15.5f, 15.5f, 5f, 19f, 8.5f, 8.5f, 19f, close = true)
                line(c, 13f, 7.5f, 16.5f, 11f)
            }
            Kind.GRID -> for (i in 0..1) for (j in 0..1) rr(c, 4f + i * 9f, 4f + j * 9f, 11f + i * 9f, 11f + j * 9f, 2f)
            Kind.GEAR -> {
                circle(c, 12f, 12f, 3f)
                for (k in 0 until 8) {
                    val a = Math.toRadians(k * 45.0)
                    val cs = Math.cos(a).toFloat()
                    val sn = Math.sin(a).toFloat()
                    line(c, 12f + cs * 6.5f, 12f + sn * 6.5f, 12f + cs * 9f, 12f + sn * 9f)
                }
                circle(c, 12f, 12f, 6.5f)
            }
            Kind.VIBRATE -> {
                rr(c, 8f, 4f, 16f, 20f, 2f)
                line(c, 4.5f, 8f, 4.5f, 16f)
                line(c, 19.5f, 8f, 19.5f, 16f)
                if (on) { line(c, 1.5f, 10f, 1.5f, 14f); line(c, 22.5f, 10f, 22.5f, 14f) }
            }
            Kind.RELEASE -> { // 指を離す（指が上へ離れる・点線の跡）
                rr(c, 3f, 15f, 21f, 20f, 2.5f)
                finger(c, 12f, 4f)
                line(c, 12f, 13.5f, 12f, 13.6f)
            }
            Kind.PASS -> { // なぞって通り過ぎる（横の矢印）
                rr(c, 3f, 15f, 21f, 20f, 2.5f)
                line(c, 4f, 8f, 19f, 8f)
                poly(c, 16f, 5f, 19f, 8f, 16f, 11f)
            }
            Kind.SIZE -> {
                rr(c, 3f, 9f, 10f, 16f, 2f)
                rr(c, 12f, 5f, 21f, 14f + 2f, 2.5f)
            }
            Kind.SPACING -> {
                rr(c, 3f, 8f, 8f, 16f, 1.5f)
                rr(c, 16f, 8f, 21f, 16f, 1.5f)
                line(c, 10f, 12f, 14f, 12f)
                poly(c, 11.5f, 10.5f, 10f, 12f, 11.5f, 13.5f)
                poly(c, 12.5f, 10.5f, 14f, 12f, 12.5f, 13.5f)
            }
            Kind.OPACITY -> {
                circle(c, 12f, 12f, 8f)
                p.reset(); r.set(4f, 4f, 20f, 20f); p.arcTo(r, 90f, 180f); p.close()
                c.drawPath(p, fl)
            }
            Kind.MOVE -> {
                line(c, 12f, 3f, 12f, 21f); line(c, 3f, 12f, 21f, 12f)
                poly(c, 9.5f, 5.5f, 12f, 3f, 14.5f, 5.5f); poly(c, 9.5f, 18.5f, 12f, 21f, 14.5f, 18.5f)
                poly(c, 5.5f, 9.5f, 3f, 12f, 5.5f, 14.5f); poly(c, 18.5f, 9.5f, 21f, 12f, 18.5f, 14.5f)
            }
            Kind.LENGTH -> {
                rr(c, 6f, 9f, 18f, 15f, 3f)
                line(c, 2f, 12f, 4f, 12f); line(c, 20f, 12f, 22f, 12f)
                poly(c, 3.5f, 10f, 1.8f, 12f, 3.5f, 14f); poly(c, 20.5f, 10f, 22.2f, 12f, 20.5f, 14f)
            }
            Kind.CURVE -> {
                arc(c, 3f, 6f, 21f, 30f, 200f, 140f)
                circle(c, 4.2f, 13.5f, 1.6f, fill = true); circle(c, 19.8f, 13.5f, 1.6f, fill = true)
            }
            Kind.GLOVE -> { // しずく＋手
                p.reset(); p.moveTo(7f, 3f); p.cubicTo(7f, 3f, 3f, 8f, 3f, 10.5f); p.cubicTo(3f, 13f, 5f, 14.5f, 7f, 14.5f)
                p.cubicTo(9f, 14.5f, 11f, 13f, 11f, 10.5f); p.cubicTo(11f, 8f, 7f, 3f, 7f, 3f); c.drawPath(p, st)
                rr(c, 13f, 8f, 21f, 21f, 3.5f)
                line(c, 15.5f, 8f, 15.5f, 5f); line(c, 18.5f, 8f, 18.5f, 5f)
            }
            Kind.CAR -> {
                poly(c, 3f, 15f, 4.5f, 9.5f, 7f, 6.5f, 17f, 6.5f, 19.5f, 9.5f, 21f, 15f)
                rr(c, 2.5f, 12f, 21.5f, 17.5f, 2f)
                circle(c, 7f, 18.5f, 1.8f, fill = true); circle(c, 17f, 18.5f, 1.8f, fill = true)
            }
            Kind.QR -> {
                for ((x, y) in listOf(3f to 3f, 14f to 3f, 3f to 14f)) {
                    rr(c, x, y, x + 7f, y + 7f, 1.2f); rr(c, x + 2.5f, y + 2.5f, x + 4.5f, y + 4.5f, 0.5f, fill = true)
                }
                rr(c, 14f, 14f, 16.5f, 16.5f, 0.5f, fill = true); rr(c, 18.5f, 18.5f, 21f, 21f, 0.5f, fill = true)
                rr(c, 18.5f, 14f, 21f, 16.5f, 0.5f, fill = true); rr(c, 14f, 18.5f, 16.5f, 21f, 0.5f, fill = true)
            }
            Kind.CAMERA -> {
                rr(c, 3f, 7f, 21f, 19f, 2.5f)
                poly(c, 8f, 7f, 9.5f, 4.5f, 14.5f, 4.5f, 16f, 7f)
                circle(c, 12f, 13f, 3.5f)
            }
            Kind.IMAGE -> {
                rr(c, 3f, 4f, 21f, 20f, 2.5f)
                circle(c, 8.5f, 9.5f, 1.8f, fill = true)
                poly(c, 3.5f, 17f, 9f, 12.5f, 13f, 16f, 16f, 13.5f, 20.5f, 17.5f)
            }
            Kind.GLOBE, Kind.INTERNET -> {
                circle(c, 12f, 12f, 9f)
                line(c, 3f, 12f, 21f, 12f)
                r.set(7.5f, 3f, 16.5f, 21f); c.drawOval(r, st)
            }
            Kind.TILE -> {
                rr(c, 3f, 3f, 11f, 11f, 2.5f, fill = true); rr(c, 13f, 3f, 21f, 11f, 2.5f)
                rr(c, 3f, 13f, 11f, 21f, 2.5f); rr(c, 13f, 13f, 21f, 21f, 2.5f)
            }
            Kind.PREVIEW -> {
                rr(c, 6f, 3f, 18f, 14f, 3f)
                rr(c, 9f, 5.5f, 15f, 11.5f, 1.5f, fill = true)
                rr(c, 2f, 17f, 22f, 21f, 2f)
                line(c, 12f, 14f, 12f, 17f)
            }
            Kind.TORCH -> {
                poly(c, 8f, 3f, 16f, 3f, 16f, 7f, 14f, 10f, 14f, 21f, 10f, 21f, 10f, 10f, 8f, 7f, close = true)
                line(c, 8f, 7f, 16f, 7f)
                if (on) {
                    circle(c, 12f, 13.5f, 1.2f, fill = true)
                    line(c, 4f, 2f, 5.5f, 3.5f); line(c, 20f, 2f, 18.5f, 3.5f)
                }
            }
            Kind.WIFI -> {
                arc(c, 2f, 6f, 22f, 26f, 225f, 90f)
                arc(c, 6f, 10f, 18f, 22f, 225f, 90f)
                circle(c, 12f, 18.5f, 1.6f, fill = true)
            }
            Kind.VOLUME -> {
                poly(c, 3f, 9.5f, 7f, 9.5f, 12f, 5f, 12f, 19f, 7f, 14.5f, 3f, 14.5f, close = true)
                arc(c, 10f, 8f, 18f, 16f, -60f, 120f)
                arc(c, 9f, 4f, 21f, 20f, -60f, 120f)
            }
            Kind.CHECK -> poly(c, 5f, 12.5f, 10f, 17.5f, 19f, 7f)
            Kind.PLUS -> { line(c, 12f, 5f, 12f, 19f); line(c, 5f, 12f, 19f, 12f) }
            Kind.CLOSE -> { line(c, 6f, 6f, 18f, 18f); line(c, 18f, 6f, 6f, 18f) }
            Kind.TRASH -> {
                line(c, 4f, 6.5f, 20f, 6.5f); line(c, 9.5f, 3.5f, 14.5f, 3.5f)
                poly(c, 6f, 6.5f, 7f, 20.5f, 17f, 20.5f, 18f, 6.5f)
                line(c, 10f, 10.5f, 10f, 17f); line(c, 14f, 10.5f, 14f, 17f)
            }
            Kind.LOCK -> {
                rr(c, 5f, 10.5f, 19f, 20.5f, 2.5f)
                arc(c, 8f, 4f, 16f, 14f, 180f, 180f)
                line(c, 8f, 9f, 8f, 10.5f); line(c, 16f, 9f, 16f, 10.5f)
                circle(c, 12f, 15.5f, 1.4f, fill = true)
            }
            Kind.BATTERY -> {
                rr(c, 7f, 4.5f, 17f, 21f, 2f)
                line(c, 10f, 2.5f, 14f, 2.5f)
                rr(c, 9.5f, 11f, 14.5f, 18.5f, 1f, fill = true)
            }
            Kind.LAYERS -> {
                rr(c, 6f, 2.5f, 18f, 21.5f, 2.5f)
                rr(c, 2.5f, 14f, 21.5f, 18f, 2f, fill = true)
            }
            Kind.BELL -> {
                p.reset(); p.moveTo(5f, 17f); p.lineTo(19f, 17f); p.lineTo(17.5f, 15f); p.lineTo(17.5f, 10.5f)
                p.cubicTo(17.5f, 4f, 6.5f, 4f, 6.5f, 10.5f); p.lineTo(6.5f, 15f); p.close(); c.drawPath(p, st)
                arc(c, 10f, 17.5f, 14f, 21f, 0f, 180f)
            }
            Kind.POWER -> {
                arc(c, 4f, 4.5f, 20f, 20.5f, -50f, 280f)
                line(c, 12f, 3f, 12f, 11f)
            }
            Kind.HAND, Kind.SWIPE -> { // 帯の上を指がなぞる
                rr(c, 2f, 14f, 22f, 20f, 3f)
                finger(c, 12f, 5f)
                if (kind == Kind.SWIPE) { line(c, 4f, 8f, 7f, 8f); line(c, 17f, 8f, 20f, 8f) }
            }
            Kind.INFO -> { circle(c, 12f, 12f, 9f); line(c, 12f, 11f, 12f, 16.5f); circle(c, 12f, 7.7f, 1.1f, fill = true) }
            Kind.SHARE -> {
                circle(c, 17.5f, 5.5f, 2.5f); circle(c, 6.5f, 12f, 2.5f); circle(c, 17.5f, 18.5f, 2.5f)
                line(c, 8.7f, 10.7f, 15.3f, 6.8f); line(c, 8.7f, 13.3f, 15.3f, 17.2f)
            }
            Kind.RESET -> {
                arc(c, 4f, 4f, 20f, 20f, -80f, 300f)
                poly(c, 12.5f, 1.5f, 14.8f, 4f, 12.3f, 6.5f)
            }
            Kind.CHEVRON -> poly(c, 9f, 5f, 16f, 12f, 9f, 19f)
            Kind.SHIELD -> {
                poly(c, 12f, 2.5f, 20f, 5.5f, 20f, 11f, 12f, 21.5f, 4f, 11f, 4f, 5.5f, close = true)
                poly(c, 8.5f, 11.5f, 11f, 14f, 15.5f, 9f)
            }
            Kind.ROTATE -> { // 横の帯 → 縦の帯（回す矢印）
                rr(c, 2.5f, 15f, 13.5f, 20f, 2f)
                rr(c, 16f, 3f, 21f, 14f, 2f)
                arc(c, 4f, 4f, 16f, 16f, 180f, 80f)
                poly(c, 9.2f, 2.6f, 11.4f, 4.4f, 9.4f, 6.6f)
            }
            Kind.PALETTE -> {
                p.reset(); p.moveTo(12f, 3f); p.cubicTo(6.5f, 3f, 3f, 7f, 3f, 12f); p.cubicTo(3f, 17f, 7f, 21f, 12f, 21f)
                p.cubicTo(14f, 21f, 14.5f, 19.5f, 13.5f, 18f); p.cubicTo(12.5f, 16.5f, 13.5f, 15f, 15.5f, 15f)
                p.cubicTo(19f, 15f, 21f, 13.5f, 21f, 11f); p.cubicTo(21f, 6.5f, 17f, 3f, 12f, 3f); c.drawPath(p, st)
                circle(c, 7.8f, 11.5f, 1.5f, fill = true); circle(c, 10.5f, 7.3f, 1.5f, fill = true); circle(c, 15.5f, 8f, 1.5f, fill = true)
            }
            Kind.GLASS -> { // 2.2.33（068）：薄く透けた帯に、斜めの光の筋 2 本
                val a = fl.alpha
                fl.alpha = a / 4
                rr(c, 2.5f, 6.5f, 21.5f, 17.5f, 5.5f, fill = true)
                fl.alpha = a
                rr(c, 2.5f, 6.5f, 21.5f, 17.5f, 5.5f)
                line(c, 7f, 14.5f, 10.5f, 9.5f)
                line(c, 10.5f, 14.5f, 12.5f, 11.5f)
            }
            Kind.FADE -> { // 濃い四角から薄い四角へ
                rr(c, 2.5f, 7.5f, 10.5f, 15.5f, 2f, fill = true)
                rr(c, 13.5f, 7.5f, 21.5f, 15.5f, 2f)
                val a = fl.alpha
                fl.alpha = a / 3
                rr(c, 13.5f, 7.5f, 21.5f, 15.5f, 2f, fill = true)
                fl.alpha = a
                line(c, 6.5f, 19.5f, 17.5f, 19.5f)
            }
            Kind.ARCH -> { // 中心を持ち上げた弧と上下の矢印
                arc(c, 3f, 9f, 21f, 27f, 200f, 140f)
                line(c, 12f, 3f, 12f, 8f)
                poly(c, 10f, 5f, 12f, 3f, 14f, 5f)
            }
            Kind.MAGNET -> { // 壁にくっつく
                line(c, 3f, 3f, 3f, 21f)
                rr(c, 6f, 8f, 13f, 16f, 2f, fill = true)
                line(c, 15.5f, 12f, 21f, 12f)
                poly(c, 18f, 9.5f, 15.5f, 12f, 18f, 14.5f)
            }
            Kind.HOME -> { // 家（屋根と壁、戸口）
                poly(c, 3f, 11.5f, 12f, 3.5f, 21f, 11.5f)
                poly(c, 5.5f, 9.5f, 5.5f, 20f, 18.5f, 20f, 18.5f, 9.5f)
                poly(c, 10f, 20f, 10f, 14.5f, 14f, 14.5f, 14f, 20f)
            }
            Kind.HOURGLASS -> {
                line(c, 6f, 3f, 18f, 3f); line(c, 6f, 21f, 18f, 21f)
                poly(c, 7f, 3f, 7f, 6f, 12f, 12f, 7f, 18f, 7f, 21f)
                poly(c, 17f, 3f, 17f, 6f, 12f, 12f, 17f, 18f, 17f, 21f)
                poly(c, 9.5f, 19.5f, 12f, 16.5f, 14.5f, 19.5f, close = true, fill = true)
            }
        }
    }

    override fun setAlpha(alpha: Int) { alphaV = alpha; invalidateSelf() }
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
    override fun getIntrinsicWidth() = -1
    override fun getIntrinsicHeight() = -1
}
