package io.github.okayokay312.tracedock

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.View
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 初期設定の各画面の絵。文字を減らすため、何をする画面かを絵で見せる。
 * - 制限付きの設定：アプリ情報 → 右上の︙ → 2 番目の「制限付きの設定を許可」を 3 枚の図で
 * - 未使用のアプリ：アプリ情報の中のスイッチを OFF にする図
 * - 操作の案内：なぞって離す／長押しで掴む／右の「編集」で放す、の 3 枚
 */
class StepArtView(context: Context) : View(context) {

    var step: Setup.Step? = null
        set(v) { field = v; requestLayout(); invalidate() }
    var done = false
        set(v) { field = v; invalidate() }
    /** 3 枚の図の見出し。 */
    var captions: List<String> = emptyList()
    /** 図の中に書く字（メニューの項目名・スイッチの名前・受け皿の字）。 */
    var innerLabel = ""

    private val dp = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Ui.TEXT }
    private val r = RectF()
    private val gray = Color.rgb(222, 226, 234)

    /** 3 枚の図の高さ：図（幅の 1.75 倍、180dp まで）＋見出し 2 行ぶん。 */
    private fun panelHeight(w: Float): Float {
        val pw = (w - 8 * dp) * 0.88f / 3f * 0.84f
        return min(pw * 1.75f, 180 * dp) + 66 * dp
    }

    private val threePanels get() = step == Setup.Step.RESTRICTED || step == Setup.Step.GESTURES

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = when {
            threePanels -> panelHeight(w.toFloat()).toInt()
            step == Setup.Step.UNUSED -> (200 * dp).toInt()
            else -> (150 * dp).toInt()
        }
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        when (val s = step) {
            Setup.Step.RESTRICTED -> drawPanels(canvas) { i, l, t, w, h -> drawPhone(canvas, i, l, t, w, h) }
            Setup.Step.GESTURES -> drawPanels(canvas) { i, l, t, w, h -> drawGesture(canvas, i, l, t, w, h) }
            Setup.Step.UNUSED -> drawUnused(canvas)
            null -> {}
            else -> drawSymbol(canvas, s)
        }
    }

    // ---- 1 枚の絵 ----

    private fun drawSymbol(c: Canvas, s: Setup.Step) {
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h / 2f
        val u = min(w, h) / 2.4f
        fill.color = Ui.ACCENT_SOFT
        c.drawCircle(cx, cy, u * 1.15f, fill)
        line.color = Ui.ACCENT
        line.strokeWidth = 3.5f * dp
        when (s) {
            Setup.Step.OVERLAY -> {
                r.set(cx - u * 0.5f, cy - u * 0.9f, cx + u * 0.5f, cy + u * 0.9f)
                c.drawRoundRect(r, u * 0.14f, u * 0.14f, line)
                fill.color = Color.argb(60, 24, 112, 220)
                r.set(cx - u * 0.38f, cy - u * 0.72f, cx + u * 0.38f, cy + u * 0.25f)
                c.drawRoundRect(r, u * 0.06f, u * 0.06f, fill)
                fill.color = Ui.DARK
                r.set(cx - u * 0.75f, cy + u * 0.36f, cx + u * 0.75f, cy + u * 0.62f)
                c.drawRoundRect(r, u * 0.13f, u * 0.13f, fill)
                val cols = intArrayOf(Color.rgb(240, 90, 80), Color.rgb(60, 170, 90), Ui.ACCENT, Color.rgb(250, 180, 40), Color.rgb(150, 90, 220))
                for (k in -2..2) { fill.color = cols[k + 2]; c.drawCircle(cx + k * u * 0.27f, cy + u * 0.49f, u * 0.08f, fill) }
            }
            else -> {
                val g = Glyph(Setup.icon(s), Ui.ACCENT)
                val gs = u * 1.3f
                g.setBounds((cx - gs / 2).roundToInt(), (cy - gs / 2).roundToInt(), (cx + gs / 2).roundToInt(), (cy + gs / 2).roundToInt())
                g.draw(c)
                if (s == Setup.Step.LANGUAGE) {
                    // 周りに各言語の字
                    tp.textSize = 15 * dp
                    tp.isFakeBoldText = true
                    tp.color = Ui.ACCENT
                    tp.textAlign = Paint.Align.CENTER
                    val marks = listOf("あ", "A", "中", "한", "Ñ")
                    for ((k, m) in marks.withIndex()) {
                        val a = Math.toRadians(-160.0 + k * 35.0)
                        val x = cx + (u * 1.55f) * Math.cos(a).toFloat()
                        val y = cy + (u * 1.0f) * Math.sin(a).toFloat() + u * 0.3f
                        fill.color = Color.WHITE
                        c.drawCircle(x, y - tp.textSize * 0.35f, tp.textSize * 0.95f, fill)
                        c.drawText(m, x, y, tp)
                    }
                    tp.textAlign = Paint.Align.LEFT
                }
            }
        }
        if (done) drawCheck(c, cx + u * 0.85f, cy + u * 0.75f, u * 0.32f)
    }

    private fun drawCheck(c: Canvas, x: Float, y: Float, rad: Float) {
        fill.color = Ui.OK
        c.drawCircle(x, y, rad, fill)
        line.color = Color.WHITE
        line.strokeWidth = rad * 0.22f
        val p = Path().apply {
            moveTo(x - rad * 0.45f, y)
            lineTo(x - rad * 0.1f, y + rad * 0.35f)
            lineTo(x + rad * 0.5f, y - rad * 0.35f)
        }
        c.drawPath(p, line)
    }

    // ---- 3 枚の図の並べ方 ----

    private fun drawPanels(c: Canvas, panel: (Int, Float, Float, Float, Float) -> Unit) {
        val m = 4 * dp
        val w = width.toFloat() - m * 2
        val gap = w * 0.06f
        val pw = (w - gap * 2) / 3f * 0.84f
        val arrowW = ((w - pw * 3) / 2f)
        val ph = min(pw * 1.75f, height - 62 * dp)
        val top = 4 * dp
        val capW = pw + arrowW * 0.7f
        for (i in 0 until 3) {
            val l = m + i * (pw + arrowW)
            panel(i, l, top, pw, ph)
            if (i < 2) drawArrow(c, l + pw + arrowW * 0.18f, l + pw + arrowW * 0.82f, top + ph / 2f)
            val cl = (l + pw / 2f - capW / 2f).coerceIn(0f, width - capW)
            drawCaption(c, i, cl, top + ph + 8 * dp, capW)
        }
    }

    // ---- 制限付きの設定 ----

    private fun phoneFrame(c: Canvas, l: Float, t: Float, w: Float, h: Float) {
        fill.color = Color.WHITE
        r.set(l, t, l + w, t + h)
        c.drawRoundRect(r, w * 0.12f, w * 0.12f, fill)
        line.color = Ui.LINE
        line.strokeWidth = 2 * dp
        c.drawRoundRect(r, w * 0.12f, w * 0.12f, line)
    }

    private fun drawPhone(c: Canvas, i: Int, l: Float, t: Float, w: Float, h: Float) {
        phoneFrame(c, l, t, w, h)
        val inset = w * 0.1f
        val il = l + inset
        val ir = l + w - inset
        fill.color = gray
        r.set(il, t + h * 0.08f, il + (ir - il) * 0.55f, t + h * 0.08f + w * 0.07f)
        c.drawRoundRect(r, w * 0.03f, w * 0.03f, fill)
        val dotsX = ir - w * 0.04f
        val dotsY = t + h * 0.115f
        fill.color = if (i == 1) Ui.ACCENT else Ui.SUB
        for (k in -1..1) c.drawCircle(dotsX, dotsY + k * w * 0.055f, w * 0.022f, fill)
        fill.color = Ui.ACCENT
        c.drawCircle(l + w / 2f, t + h * 0.3f, w * 0.13f, fill)
        fill.color = gray
        r.set(l + w * 0.3f, t + h * 0.4f, l + w * 0.7f, t + h * 0.4f + w * 0.06f)
        c.drawRoundRect(r, w * 0.03f, w * 0.03f, fill)
        for (k in 0 until 4) {
            val y = t + h * (0.52f + k * 0.1f)
            r.set(il, y, ir - w * 0.15f * (k % 2), y + w * 0.05f)
            c.drawRoundRect(r, w * 0.025f, w * 0.025f, fill)
        }
        line.color = Ui.ACCENT
        line.strokeWidth = 2.5f * dp
        when (i) {
            0 -> c.drawCircle(l + w / 2f, t + h * 0.3f, w * 0.19f, line)
            1 -> {
                c.drawCircle(dotsX, dotsY, w * 0.13f, line)
                drawFinger(c, dotsX - w * 0.05f, dotsY + w * 0.2f, w)
            }
            2 -> {
                // 出てきたメニュー。2 番目が「制限付きの設定を許可」
                fill.color = Color.argb(70, 0, 0, 0)
                r.set(l + 1 * dp, t + 1 * dp, l + w - 1 * dp, t + h - 1 * dp)
                c.drawRoundRect(r, w * 0.12f, w * 0.12f, fill)
                val ml = l + w * 0.12f
                val mr = l + w * 0.95f
                val mt = t + h * 0.07f
                val rowH = h * 0.15f
                fill.color = Color.WHITE
                r.set(ml, mt, mr, mt + rowH * 2 + h * 0.04f)
                c.drawRoundRect(r, w * 0.05f, w * 0.05f, fill)
                // 1 番目（灰色の行）
                numberBadge(c, ml + w * 0.1f, mt + h * 0.02f + rowH / 2f, w * 0.06f, "1", Ui.SUB)
                fill.color = gray
                r.set(ml + w * 0.2f, mt + h * 0.02f + rowH / 2f - w * 0.025f, mr - w * 0.1f, mt + h * 0.02f + rowH / 2f + w * 0.025f)
                c.drawRoundRect(r, w * 0.025f, w * 0.025f, fill)
                // 2 番目（強調。項目名を書く）
                val y2 = mt + h * 0.02f + rowH
                fill.color = Color.argb(50, 24, 112, 220)
                r.set(ml + w * 0.02f, y2, mr - w * 0.02f, y2 + rowH)
                c.drawRoundRect(r, w * 0.03f, w * 0.03f, fill)
                numberBadge(c, ml + w * 0.1f, y2 + rowH / 2f, w * 0.06f, "2", Ui.ACCENT)
                drawInnerText(c, innerLabel, ml + w * 0.19f, y2, mr - w * 0.04f - (ml + w * 0.19f), rowH, Ui.ACCENT)
                drawFinger(c, mr - w * 0.1f, y2 + rowH * 1.15f, w)
            }
        }
    }

    private fun numberBadge(c: Canvas, x: Float, y: Float, rad: Float, s: String, color: Int) {
        fill.color = color
        c.drawCircle(x, y, rad, fill)
        tp.color = Color.WHITE
        tp.textSize = rad * 1.4f
        tp.isFakeBoldText = true
        tp.textAlign = Paint.Align.CENTER
        c.drawText(s, x, y + rad * 0.5f, tp)
        tp.textAlign = Paint.Align.LEFT
    }

    /** 枠の中に収まるよう字を小さくして書く（2 行まで）。 */
    private fun drawInnerText(c: Canvas, s: String, l: Float, t: Float, w: Float, h: Float, color: Int) {
        if (s.isEmpty() || w <= 0) return
        tp.color = color
        tp.isFakeBoldText = true
        var size = h * 0.42f
        var layout: StaticLayout
        do {
            tp.textSize = size
            layout = StaticLayout.Builder.obtain(s, 0, s.length, tp, w.toInt().coerceAtLeast(1))
                .setMaxLines(2).setEllipsize(android.text.TextUtils.TruncateAt.END).build()
            size *= 0.9f
        } while (layout.height > h * 0.95f && size > 5 * dp)
        c.save()
        c.translate(l, t + (h - layout.height) / 2f)
        layout.draw(c)
        c.restore()
    }

    // ---- 未使用のアプリ ----

    private fun drawUnused(c: Canvas) {
        val h = height.toFloat()
        val w = min(width * 0.62f, h * 1.25f)
        val l = (width - w) / 2f
        val t = 6 * dp
        val ph = h - 12 * dp
        phoneFrame(c, l, t, w, ph)
        fill.color = Ui.ACCENT
        c.drawCircle(l + w * 0.14f, t + ph * 0.14f, w * 0.06f, fill)
        fill.color = gray
        r.set(l + w * 0.24f, t + ph * 0.12f, l + w * 0.6f, t + ph * 0.12f + w * 0.04f)
        c.drawRoundRect(r, w * 0.02f, w * 0.02f, fill)
        for (k in 0 until 2) {
            val y = t + ph * (0.3f + k * 0.12f)
            r.set(l + w * 0.08f, y, l + w * (0.75f - k * 0.15f), y + w * 0.035f)
            c.drawRoundRect(r, w * 0.02f, w * 0.02f, fill)
        }
        // 強調した行：「未使用のアプリを管理する」＋ OFF のスイッチ
        val rowT = t + ph * 0.56f
        val rowH = ph * 0.24f
        fill.color = Ui.ACCENT_SOFT
        r.set(l + w * 0.04f, rowT, l + w * 0.96f, rowT + rowH)
        c.drawRoundRect(r, w * 0.04f, w * 0.04f, fill)
        val swW = w * 0.17f
        val swH = swW * 0.55f
        val swL = l + w * 0.92f - swW
        val swT = rowT + rowH / 2f - swH / 2f
        drawInnerText(c, innerLabel, l + w * 0.08f, rowT, swL - l - w * 0.12f, rowH, Ui.TEXT)
        fill.color = Color.rgb(190, 196, 206)
        r.set(swL, swT, swL + swW, swT + swH)
        c.drawRoundRect(r, swH / 2f, swH / 2f, fill)
        fill.color = Color.WHITE
        c.drawCircle(swL + swH / 2f, swT + swH / 2f, swH * 0.4f, fill)
        tp.textSize = swH * 0.5f
        tp.color = Ui.SUB
        tp.isFakeBoldText = true
        c.drawText("OFF", swL + swW / 2f - tp.measureText("OFF") / 2f, swT - 4 * dp, tp)
        drawFinger(c, swL + swH * 0.6f, swT + swH * 1.3f, w * 0.75f)
        if (done) drawCheck(c, l + w + 18 * dp, t + ph * 0.2f, 16 * dp)
    }

    // ---- 操作の案内（A4） ----

    private fun drawGesture(c: Canvas, i: Int, l: Float, t: Float, w: Float, h: Float) {
        fill.color = Ui.ACCENT_SOFT
        r.set(l, t, l + w, t + h)
        c.drawRoundRect(r, w * 0.12f, w * 0.12f, fill)
        // 小さなバー
        val bh = w * 0.22f
        val bl = l + w * 0.08f
        val br = l + w * (if (i == 2) 0.62f else 0.92f)
        val bt = t + h * 0.62f
        fill.color = Ui.DARK
        r.set(bl, bt, br, bt + bh)
        c.drawRoundRect(r, bh / 2f, bh / 2f, fill)
        val cols = intArrayOf(Color.rgb(240, 90, 80), Color.rgb(60, 170, 90), Color.rgb(90, 160, 250), Color.rgb(250, 180, 40))
        val n = if (i == 2) 2 else 4
        for (k in 0 until n) {
            val cx = bl + (br - bl) * (k + 0.5f) / n
            fill.color = cols[k]
            val big = i == 0 && k == 2
            c.drawCircle(cx, bt + bh / 2f, bh * (if (big) 0.4f else 0.3f), fill)
        }
        line.color = Ui.ACCENT
        line.strokeWidth = 2.5f * dp
        when (i) {
            0 -> { // なぞって離す：指が横に滑り、3 番目で離す
                val y = bt - bh * 0.6f
                c.drawLine(bl + (br - bl) * 0.15f, y, bl + (br - bl) * 0.6f, y, line)
                c.drawLine(bl + (br - bl) * 0.6f, y, bl + (br - bl) * 0.52f, y - bh * 0.25f, line)
                c.drawLine(bl + (br - bl) * 0.6f, y, bl + (br - bl) * 0.52f, y + bh * 0.25f, line)
                drawFinger(c, bl + (br - bl) * 0.625f, bt + bh * 0.5f, w)
            }
            1 -> { // 長押しで掴む：縁が光り、上下左右へ動かせる
                line.strokeWidth = 3 * dp
                r.set(bl, bt, br, bt + bh)
                c.drawRoundRect(r, bh / 2f, bh / 2f, line)
                val g = Glyph(Glyph.Kind.MOVE, Ui.ACCENT)
                val gs = w * 0.36f
                val gx = (bl + br) / 2f
                val gy = t + h * 0.3f
                g.setBounds((gx - gs / 2).roundToInt(), (gy - gs / 2).roundToInt(), (gx + gs / 2).roundToInt(), (gy + gs / 2).roundToInt())
                g.draw(c)
                drawFinger(c, (bl + br) / 2f, bt + bh * 0.5f, w)
            }
            2 -> { // 右に出る「編集」の丸へ運んで放す
                val rx = l + w * 0.8f
                val ry = bt + bh / 2f
                val rad = w * 0.15f
                fill.color = Color.rgb(30, 170, 100)
                c.drawCircle(rx, ry, rad, fill)
                val g = Glyph(Glyph.Kind.EDIT, Color.WHITE)
                val gs = rad * 1.1f
                g.setBounds((rx - gs / 2).roundToInt(), (ry - gs / 2).roundToInt(), (rx + gs / 2).roundToInt(), (ry + gs / 2).roundToInt())
                g.draw(c)
                val y = t + h * 0.38f
                val p = Path().apply {
                    moveTo((bl + br) / 2f, bt - bh * 0.2f)
                    quadTo(l + w * 0.62f, y - h * 0.12f, rx, ry - rad * 1.2f)
                }
                line.color = Ui.ACCENT
                c.drawPath(p, line)
                c.drawLine(rx, ry - rad * 1.2f, rx - w * 0.07f, ry - rad * 1.6f, line)
                c.drawLine(rx, ry - rad * 1.2f, rx + w * 0.02f, ry - rad * 1.75f, line)
                drawFinger(c, rx + rad * 0.2f, ry + rad * 0.3f, w)
            }
        }
    }

    /** 指先（丸）。押す場所の目印。 */
    private fun drawFinger(c: Canvas, x: Float, y: Float, w: Float) {
        fill.color = Color.argb(150, 255, 170, 60)
        c.drawCircle(x, y, w * 0.09f, fill)
        line.color = Color.rgb(230, 130, 20)
        line.strokeWidth = 1.5f * dp
        c.drawCircle(x, y, w * 0.09f, line)
    }

    private fun drawArrow(c: Canvas, x0: Float, x1: Float, y: Float) {
        line.color = Ui.ACCENT
        line.strokeWidth = 3 * dp
        c.drawLine(x0, y, x1, y, line)
        val a = (x1 - x0) * 0.35f
        c.drawLine(x1, y, x1 - a, y - a, line)
        c.drawLine(x1, y, x1 - a, y + a, line)
    }

    private fun drawCaption(c: Canvas, i: Int, l: Float, t: Float, w: Float) {
        val s = "${i + 1}. " + captions.getOrElse(i) { "" }
        tp.textSize = 13 * dp
        tp.isFakeBoldText = true
        tp.color = if (i == 2) Ui.ACCENT else Ui.TEXT
        val layout = StaticLayout.Builder.obtain(s, 0, s.length, tp, w.toInt().coerceAtLeast(1))
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(3)
            .build()
        c.save()
        c.translate(l, t)
        layout.draw(c)
        c.restore()
    }
}
