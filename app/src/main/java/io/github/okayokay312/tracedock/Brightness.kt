package io.github.okayokay312.tracedock

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.provider.Settings
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * 端末スイッチ「画面の明るさ」（v2.2.7・029）。
 *
 * - バーでなぞって選んでいる間は、吹き出しに「次に切り替わる明るさ」を出し、離した時にその明るさにする（スライダーは出さない）
 * - 段階は STEPS の順に循環する（自動 → 30% → 60% → 100% → 自動）。数字を手で決めると Android の「明るさの自動調整」は
 *   切れるので、循環に「自動」を必ず入れ、バーから自動へ戻せるようにしてある
 * - 明るさを変えるには「システム設定の変更」の特別な許可（WRITE_SETTINGS）が要る。許可が無い時は落ちずに、
 *   なぜ要るかの説明の画面（BrightnessPermActivity）を開く。アイコンには「許可が要る」の印を出す
 */
object Brightness {
    /** 循環の段階（実機で調整する値）。AUTO は自動調整、それ以外は % （システムの明るさ 0〜255 に対する割合）。 */
    const val AUTO = -1
    val STEPS = intArrayOf(AUTO, 30, 60, 100)

    fun canWrite(c: Context): Boolean = Settings.System.canWrite(c)

    /** 今の明るさ（AUTO か、STEPS の中でいちばん近い %）。読めなければ AUTO。 */
    fun current(c: Context): Int = try {
        val cr = c.contentResolver
        if (Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC) AUTO
        else {
            val pct = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS) * 100 / 255
            STEPS.filter { it != AUTO }.minByOrNull { abs(it - pct) } ?: AUTO
        }
    } catch (_: Exception) {
        AUTO
    }

    /** 次の段階（循環）。 */
    fun next(c: Context): Int {
        val i = STEPS.indexOf(current(c))
        return STEPS[(i + 1) % STEPS.size]
    }

    /** 段階の言い方（「自動」「60%」）。 */
    fun label(c: Context, step: Int): String = if (step == AUTO) c.getString(R.string.bright_auto) else "$step%"

    /** 吹き出しの字：許可があれば「明るさ → 次の段階」、無ければ「明るさ（許可が要る）」。 */
    fun preview(c: Context): String =
        if (canWrite(c)) c.getString(R.string.bright_preview, label(c, next(c)))
        else c.getString(R.string.bright_need_permission)

    /**
     * 離した時：許可があれば次の段階にする。無ければ説明の画面を開く（落ちない）。
     * 返す値は「何かした」か（起動の記録・振動に使う）。
     */
    fun cycle(c: Context): Boolean {
        if (!canWrite(c)) {
            c.startActivity(Intent(c, BrightnessPermActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return true
        }
        return apply(c, next(c))
    }

    fun apply(c: Context, step: Int): Boolean = try {
        val cr = c.contentResolver
        if (step == AUTO) {
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC)
        } else {
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, (step * 255 / 100).coerceIn(1, 255))
        }
        true
    } catch (_: Exception) {
        false
    }

    /** バー・一覧に出すアイコン。step が null なら段階の字を出さない（一覧）。noPermission なら灰色に「!」の印。 */
    fun icon(step: Int?, noPermission: Boolean = false): Drawable = Icon(step, noPermission)

    private class Icon(private val step: Int?, private val noPermission: Boolean) : Drawable() {
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
        private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        private var a = 255

        override fun draw(canvas: Canvas) {
            val b = bounds
            val s = minOf(b.width(), b.height()).toFloat()
            if (s <= 0f) return
            val cx = b.exactCenterX()
            val cy = b.exactCenterY()
            fill.color = if (noPermission) Color.rgb(120, 126, 138) else Color.rgb(225, 170, 20)
            fill.alpha = a
            canvas.drawCircle(cx, cy, s / 2f, fill)
            // 太陽：丸と 8 本の光。段階の字がある時は、字の分だけ上へ寄せる
            val sy = if (step != null) cy - s * 0.09f else cy
            val r = s * 0.13f
            line.color = Color.WHITE
            line.alpha = a
            line.strokeWidth = s * 0.055f
            fill.color = Color.WHITE
            fill.alpha = a
            canvas.drawCircle(cx, sy, r, fill)
            for (k in 0 until 8) {
                val t = k * Math.PI / 4
                val r0 = r * 1.55f
                val r1 = r * 2.25f
                canvas.drawLine(cx + (cos(t) * r0).toFloat(), sy + (sin(t) * r0).toFloat(),
                    cx + (cos(t) * r1).toFloat(), sy + (sin(t) * r1).toFloat(), line)
            }
            if (step != null) {
                text.textSize = s * 0.2f
                text.alpha = a
                canvas.drawText(if (step == AUTO) "A" else "$step", cx, cy + s * 0.36f, text)
            }
            if (noPermission) {
                // 右上に「!」の印
                val br = s * 0.17f
                val bx = cx + s * 0.33f
                val by = cy - s * 0.33f
                fill.color = Color.rgb(210, 60, 60)
                fill.alpha = a
                canvas.drawCircle(bx, by, br, fill)
                text.textSize = br * 1.5f
                canvas.drawText("!", bx, by + br * 0.52f, text)
            }
        }

        override fun setAlpha(alpha: Int) { a = alpha; invalidateSelf() }
        override fun setColorFilter(colorFilter: ColorFilter?) {}
        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }
}
