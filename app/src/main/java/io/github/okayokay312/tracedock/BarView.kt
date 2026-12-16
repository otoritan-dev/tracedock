package io.github.okayokay312.tracedock

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.view.View
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * バー全体（窓 1 枚）。帯・アプリのボタン・空き枠・枠形編集の取っ手を描き、位置の計算も持つ。
 *
 * v2.1：
 * - 帯は Track（真ん中を原点にした芯）に沿って描く。端を持ち上げると円弧に曲がる（D）
 * - 描く位置は「画面上の真ん中の点（ax, ay）」で持ち、窓の位置を引いて描く。移動中は窓を画面いっぱいに広げ、
 *   窓は動かさずに描く位置だけを毎フレーム変える（A1：窓の作り直しを待たないので指に遅れない）
 * - 移動中だけ、編集の受け皿（丸）を描く（A4）。常駐の「編集」ボタンは無くした
 *
 * v2.2：
 * - 縦置き。芯・取っ手・当たりは「横置きの形（手元の座標）」のまま計算し、画面へ出す時だけ 90 度回す
 *   （左の辺寄りは開いた側が右、右の辺寄りは鏡写しにして開いた側が左。どちらも上から下へ並ぶ）。アイコンと字は回さない
 * - 中心の丸（取っ手）。上下（縦置きは左右）に引くと、両端を止めたまま中心が持ち上がって弧になる
 * - 使っていない時に薄くする（faded）、枠内の色（bandRgb）、壁にくっついた時のぷるんとした揺れ（bump）
 *
 * v2.2.1：
 * - 編集に入った直後、アイコンが 1 つ持ち上がって隣と入れ替わり、また戻る見本（playReorderDemo）。1 つずつ掴めることの手がかり
 *
 * v2.2.2（008）：
 * - 編集中の勝手な動き（見本・アイコンの揺れ・＋の明滅）をやめ、色で状態を示す。青い地＝動かせる、白く光る＝選んでいる（押している）。
 *   赤はゴミ箱（外す）の色なので、選んでいる印には使わない
 *
 * 並べ方は 2 通り。収まるときは帯を等分して指の下を拡大（指を追う方式）。収まらないときはカルーセル。
 */
class BarView(context: Context) : View(context) {

    enum class Kind { APP, EMPTY }

    class Item(val kind: Kind, val slot: Int, val pkg: String?, var icon: Drawable?)

    private val dp = resources.displayMetrics.density

    var items: List<Item> = emptyList()
        set(v) {
            field = v
            hl = FloatArray(v.size)
            offset = clampOffset(offset)
            invalidate()
        }
    var editing = false
        set(v) { if (field != v) { field = v; dirty = true; invalidate() } }
    var addLabel = ""
    var opacityPct = 70
    /** 枠内の色（不透明度は opacityPct）。 */
    var bandRgb = BandColors.ALL[0]
        set(v) { field = v; invalidate() }
    /** ボタンの大きさ（設定値）と間隔。px。 */
    var buttonPx = 52f
        set(v) { if (field != v) { field = v; dirty = true } }
    var gapPx = 8f
    /** 雨・手袋モード：当たりを広く、帯の外の判定をゆるく。 */
    var glove = false
    /** タッチの有効範囲（v2.2.2・010）：帯の縁から外へ、指をボタンの上と見なす距離（px、開いた側。壁の側は半分）。 */
    var touchReachPx = Prefs.TOUCH_REACH_DEFAULT * dp
    /** 運転中ロック：薄く描いて鍵を出す。 */
    var locked = false
        set(v) { field = v; invalidate() }
    /** 画面の中の見本（設定画面のプレビュー）。窓の位置ではなく、この View の真ん中に描く。 */
    var preview = false
    /** 見本を縮めずに実寸で描く（設定画面：横にずらして見る）。 */
    var previewNatural = false

    /** 向き：ORIENT_H 横／ORIENT_VL 縦・開いた側が右（左の辺寄り）／ORIENT_VR 縦・開いた側が左（右の辺寄り）。 */
    var orient = ORIENT_H
        set(v) { if (field != v) { field = v; dirty = true; invalidate() } }
    val vertical get() = orient != ORIENT_H

    /** 使っていない時の薄さ。faded を true にするとゆっくり薄く、false にするとすぐ戻る。 */
    var faded = false
        set(v) { if (field != v) { field = v; invalidate() } }
    /** 薄くした時の濃さ（%）。 */
    var fadeLevelPct = 35
        set(v) { field = v; invalidate() }
    private var dim = 0f

    /** 画面上の真ん中の点（芯の M）。 */
    var ax = 0f
    var ay = 0f
    /** 描く位置のずれ（吸着の時にすっと寄せるため。毎フレーム 0 へ戻る）。 */
    private var glideX = 0f
    private var glideY = 0f

    /** 長押しで掴んでいる間は帯の縁を光らせる。 */
    var grabbed = false
        set(v) { field = v; invalidate() }
    var selected = -1
        set(v) { field = v; invalidate() }
    var dragIndex = -1
        set(v) { field = v; invalidate() }
    var outside = false
        set(v) { field = v; invalidate() }
    /** 枠形編集で掴んでいる取っ手（HANDLE_LEFT・HANDLE_RIGHT・HANDLE_MID、0 は無し）。 */
    var activeHandle = 0
        set(v) { field = v; invalidate() }

    /** 移動中だけ出る編集の受け皿（画面の座標）。 */
    var receptacle: RectF? = null
        set(v) { field = v; invalidate() }
    var receptacleHot = false
        set(v) { if (field != v) { field = v; invalidate() } }
    var receptacleLabel = ""

    // ---- 形 ----

    /** 帯の長さ（弦の長さ、両端の余白込み）と、両端の持ち上げ（px、開いた側が正）。 */
    private var bandW = 200f
    private var liftL = 0f
    private var liftR = 0f
    private var dirty = true
    lateinit var track: Track
        private set
    private val bandPath = Path()
    private val bandFill = Path()
    /** 画面の向きに回した帯。 */
    private val bandFillS = Path()
    private val orientMatrix = Matrix()
    /** 真ん中の点から見た、帯（と取っ手）の外枠（画面の向き）。 */
    private val box = RectF()
    private val localBox = RectF()
    private val tmp = FloatArray(2)
    private val tmp2 = FloatArray(2)

    fun configure(bandW: Float, liftL: Float, liftR: Float) {
        if (this.bandW == bandW && this.liftL == liftL && this.liftR == liftR && !dirty) return
        this.bandW = bandW
        this.liftL = liftL
        this.liftR = liftR
        dirty = true
        invalidate()
    }

    val bandLength get() = bandW
    val liftLeft get() = liftL
    val liftRight get() = liftR

    val pad get() = 6 * dp
    val bandH get() = buttonPx + pad * 2
    val handleR get() = 17 * dp

    /** 手元の座標（横置きの形）→ 画面の向き。 */
    fun toScreen(x: Float, y: Float, out: FloatArray) {
        when (orient) {
            ORIENT_VL -> { out[0] = -y; out[1] = x }
            ORIENT_VR -> { out[0] = y; out[1] = x }
            else -> { out[0] = x; out[1] = y }
        }
    }

    /** 画面の向き → 手元の座標。 */
    fun toLocal(x: Float, y: Float, out: FloatArray) {
        when (orient) {
            ORIENT_VL -> { out[0] = y; out[1] = -x }
            ORIENT_VR -> { out[0] = y; out[1] = x }
            else -> { out[0] = x; out[1] = y }
        }
    }

    private fun ensure() {
        if (!dirty) return
        dirty = false
        val l = max(1f, bandW - pad * 2)
        val lim = l * MAX_LIFT
        track = Track(l, liftL.coerceIn(-lim, lim), liftR.coerceIn(-lim, lim))
        val h = bandH
        val s0 = h / 2f - pad
        val s1 = track.length - s0
        bandPath.reset()
        if (s1 > s0) track.addTo(bandPath, s0, s1, tmp)
        else { track.point(track.length / 2f, tmp); bandPath.moveTo(tmp[0], tmp[1]); bandPath.lineTo(tmp[0] + 0.01f, tmp[1]) }
        strokeFor.strokeWidth = h
        bandFill.reset()
        strokeFor.getFillPath(bandPath, bandFill)
        when (orient) {
            ORIENT_VL -> orientMatrix.setValues(floatArrayOf(0f, -1f, 0f, 1f, 0f, 0f, 0f, 0f, 1f))
            ORIENT_VR -> orientMatrix.setValues(floatArrayOf(0f, 1f, 0f, 1f, 0f, 0f, 0f, 0f, 1f))
            else -> orientMatrix.reset()
        }
        bandFill.transform(orientMatrix, bandFillS)
        // 外枠：芯を細かく見て帯の太さ分ふくらませる。編集中は取っ手も入れる
        localBox.setEmpty()
        val n = 24
        var first = true
        for (k in 0..n) {
            val s = s0 + (max(s1, s0) - s0) * k / n
            track.point(s, tmp)
            if (first) { localBox.set(tmp[0], tmp[1], tmp[0], tmp[1]); first = false } else localBox.union(tmp[0], tmp[1])
        }
        localBox.inset(-h / 2f, -h / 2f)
        if (editing) {
            for (side in HANDLES) {
                handleLocal(side, tmp)
                localBox.union(tmp[0] - handleR, tmp[1] - handleR, tmp[0] + handleR, tmp[1] + handleR)
            }
        }
        orientMatrix.mapRect(box, localBox)
    }

    private val strokeFor = Paint().apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    /** 真ん中の点から見た外枠（窓の大きさを決める）。画面の向き。 */
    fun bounds(out: RectF) { ensure(); out.set(box) }

    /** 芯の上の M（真ん中の点）の位置。 */
    private fun sMid(): Float { track.project(0f, 0f, tmp2); return tmp2[0] }

    /**
     * 取っ手の中心（手元の座標）。両端の丸は帯の端の上、中心の丸は M の上。どれも開いた側に載せる
     * （横に足すと、画面幅いっぱいの帯で画面の外に出るため）。
     */
    private fun handleLocal(side: Int, out: FloatArray) {
        val s = when (side) {
            HANDLE_LEFT -> handleR * 0.4f
            HANDLE_RIGHT -> track.length - handleR * 0.4f
            else -> sMid()
        }
        track.point(s, out)
        // 開いた側の法線（芯の向きから 90 度。手元の座標の上側を向く方）
        val a = track.angle(s)
        var nx = sin(a)
        var ny = -cos(a)
        if (ny > 0f) { nx = -nx; ny = -ny }
        val off = bandH / 2f + handleR * (if (side == HANDLE_MID) 0.75f else 0.55f)
        out[0] += nx * off
        out[1] += ny * off
    }

    /** 取っ手の中心（真ん中の点から見た位置、画面の向き）。 */
    fun handleCenter(side: Int, out: FloatArray) {
        ensure()
        handleLocal(side, tmp)
        toScreen(tmp[0], tmp[1], out)
    }

    /** 芯の両端（手元の座標。真ん中の点が原点）。 */
    fun endLocal(side: Int, out: FloatArray) {
        ensure()
        track.point(if (side < 0) 0f else track.length, out)
    }

    // ---- 並び ----

    private val strip get() = track.length
    private val cellW get() = if (items.isEmpty()) 0f else strip / items.size
    /** 等分した枠に、間隔を必ず残してボタンを置く（v2.2：間隔の設定がそのまま隙間になる）。 */
    private val fitIcon get() = min(buttonPx, cellW - gapPx)
    private val minIcon get() = max(MIN_ICON_DP * dp, buttonPx * 0.55f)

    /** 帯の長さに対してボタンが最小の大きさを下回るなら、カルーセル式。 */
    val carousel: Boolean get() { ensure(); return items.size > 1 && fitIcon < minIcon }

    private val step get() = buttonPx * 0.78f + gapPx * 0.5f

    /** カルーセルのずれ（0 で先頭が中心）。 */
    var offset = 0f
        private set
    private var offsetTarget = Float.NaN

    val centerIndex: Int
        get() = if (items.isEmpty()) -1 else (offset / step).roundToInt().coerceIn(0, items.size - 1)

    private fun clampOffset(v: Float) = v.coerceIn(0f, max(0f, (items.size - 1) * step))

    fun setOffsetNow(v: Float) {
        offset = clampOffset(v)
        offsetTarget = Float.NaN
        invalidate()
    }

    fun setCenterNow(i: Int) = setOffsetNow(i * step)

    fun scrollTo(i: Int) {
        offsetTarget = clampOffset(i * step)
        invalidate()
    }

    fun snap() = scrollTo(centerIndex)

    /** i 番目の芯の上の位置。 */
    fun itemS(i: Int): Float {
        ensure()
        return if (carousel) strip / 2f + i * step - offset else cellW * (i + 0.5f)
    }

    /** 画面の点を、真ん中の点から見た手元の座標にして芯へ落とす（out[0] = s, out[1] = n）。 */
    fun projectRaw(rawX: Float, rawY: Float, out: FloatArray) {
        ensure()
        toLocal(rawX - ax, rawY - ay, tmp2)
        track.project(tmp2[0], tmp2[1], out)
    }

    /** (s) にある項目（無ければ -1）。current を渡すと、その項目から少し外れても離さない（雨・手袋モード）。 */
    fun itemAtS(s: Float, current: Int = -1): Int {
        if (items.isEmpty() || s < -gapPx * 1.5f || s > strip + gapPx * 1.5f) return -1
        if (glove && current in items.indices) {
            val keep = (if (carousel) step else cellW) * 0.5f + GLOVE_HYSTERESIS_DP * dp
            if (abs(s - itemS(current)) <= keep) return current
        }
        var best = -1
        var bestD = Float.MAX_VALUE
        for (i in items.indices) {
            val d = abs(s - itemS(i))
            if (d < bestD) { bestD = d; best = i }
        }
        var reach = if (carousel) step * 0.6f else cellW * 0.5f + gapPx
        if (glove) reach *= 1.3f
        return if (bestD <= reach) best else -1
    }

    /**
     * 帯の上下（指の余裕込み）に入っているか。雨・手袋モードは広く。
     * v2.2.2（010）：余裕は設定の「タッチの有効範囲」（開いた側はそのまま、壁の側は半分）。
     * v2.2.1 までは開いた側にボタンの大きさ×0.7、壁の側に×0.3 で固定だった（縦置きで指が離れていても選ばれる、の指摘）
     */
    fun inBandN(n: Float): Boolean {
        val k = if (glove) 1.6f else 1f
        return n <= bandH / 2f + touchReachPx * k && n >= -(bandH / 2f + touchReachPx * 0.5f * k)
    }

    /** 枠形編集の取っ手（編集中だけ）。HANDLE_LEFT・HANDLE_RIGHT・HANDLE_MID、0 は無し。いちばん近い丸を選ぶ。 */
    fun hitHandle(rawX: Float, rawY: Float): Int {
        if (!editing) return 0
        ensure()
        var best = 0
        var bestD = handleR * 1.5f
        for (side in HANDLES) {
            handleCenter(side, tmp)
            val d = kotlin.math.hypot(rawX - ax - tmp[0], rawY - ay - tmp[1])
            if (d < bestD) { bestD = d; best = side }
        }
        return best
    }

    // ---- 吸着の見せ方 ----

    /** 描く位置を (x, y) へ移す。いま描いている所からすっと寄せる。 */
    fun glideTo(x: Float, y: Float) {
        glideX += ax - x
        glideY += ay - y
        ax = x
        ay = y
        invalidate()
    }

    private var bumpEdge = 0
    private var bumpStart = 0L

    /** 壁にくっついた時の揺れ（スライムのように、壁の側へつぶれて戻る）。edge は Prefs.SNAP_*。 */
    fun bump(edge: Int) {
        bumpEdge = edge
        bumpStart = SystemClock.uptimeMillis()
        invalidate()
    }

    // ---- 描画 ----

    private var hl = FloatArray(0)
    private var lastFrame = 0L
    private val loc = IntArray(2)
    private val bandPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val rect = RectF()
    private val lockGlyph = Glyph(Glyph.Kind.LOCK, Color.WHITE, Color.argb(230, 200, 60, 60))
    private val moveGlyph = Glyph(Glyph.Kind.MOVE, Color.WHITE)
    private val archGlyph = Glyph(Glyph.Kind.ARCH, Color.WHITE)
    private val editGlyph = Glyph(Glyph.Kind.EDIT, Color.WHITE)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (!preview) return super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        ensure()
        val natural = (box.width() + 24 * dp).roundToInt()
        val w = when {
            previewNatural && MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY -> MeasureSpec.getSize(widthMeasureSpec)
            previewNatural -> natural
            else -> MeasureSpec.getSize(widthMeasureSpec)
        }
        // 高さを決められた時（設定画面の固定の枠）はそれに従い、真ん中に描く（v2.2.1）
        val natH = (box.height() + 16 * dp).roundToInt()
        val h = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) MeasureSpec.getSize(heightMeasureSpec) else natH
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        ensure()
        val now = SystemClock.uptimeMillis()
        val dt = if (lastFrame == 0L) 0.016f else ((now - lastFrame).coerceIn(0, 50)) / 1000f
        lastFrame = now
        var animating = false

        for (i in hl.indices) {
            val target = if (i == selected) 1f else 0f
            if (abs(hl[i] - target) > 0.01f) {
                hl[i] += (target - hl[i]) * min(1f, dt * 18f)
                animating = true
            } else hl[i] = target
        }
        if (!offsetTarget.isNaN()) {
            offset += (offsetTarget - offset) * min(1f, dt * 14f)
            if (abs(offsetTarget - offset) < 0.5f) { offset = offsetTarget; offsetTarget = Float.NaN }
            animating = true
        }
        // 薄く：ゆっくり（約 0.6 秒）。戻す：すぐ（約 0.1 秒）
        val dimTarget = if (faded && !editing && !locked) 1f else 0f
        if (dim != dimTarget) {
            dim = if (dimTarget > dim) min(dimTarget, dim + dt / 0.6f) else max(dimTarget, dim - dt / 0.1f)
            animating = true
        }
        if (glideX != 0f || glideY != 0f) {
            val k = 1f - min(1f, dt * 16f)
            glideX *= k
            glideY *= k
            if (abs(glideX) < 0.5f && abs(glideY) < 0.5f) { glideX = 0f; glideY = 0f }
            animating = true
        }

        // 窓の位置を引いて、画面上の (ax, ay) に描く
        val tx: Float
        val ty: Float
        if (preview) {
            tx = width / 2f - box.centerX()
            ty = height / 2f - box.centerY()
        } else {
            getLocationOnScreen(loc)
            tx = ax + glideX - loc[0]
            ty = ay + glideY - loc[1]
            receptacle?.let { drawReceptacle(canvas, it, loc) }
        }
        canvas.save()
        canvas.translate(tx, ty)
        if (bumpEdge != 0) {
            val t = (now - bumpStart) / BUMP_MS
            if (t >= 1f) bumpEdge = 0 else {
                // つぶれて、少し揺れて戻る
                val k = 0.16f * (1f - t) * (1f - t) * cos(t * 3f * PI.toFloat())
                when (bumpEdge) {
                    Prefs.SNAP_LEFT -> canvas.scale(1f - k, 1f + k * 0.5f, box.left, box.centerY())
                    Prefs.SNAP_RIGHT -> canvas.scale(1f - k, 1f + k * 0.5f, box.right, box.centerY())
                    else -> canvas.scale(1f + k * 0.5f, 1f - k, box.centerX(), box.bottom)
                }
                animating = true
            }
        }
        drawBar(canvas, now)
        canvas.restore()

        if (animating) postInvalidateOnAnimation()
    }

    /** 薄くした分の掛け率（1 で元のまま）。 */
    private fun fadeMul(): Float = 1f - dim * (1f - fadeLevelPct.coerceIn(0, 100) / 100f)

    private fun drawBar(canvas: Canvas, now: Long) {
        val h = bandH
        val mul = fadeMul()
        // 帯
        val a = (opacityPct.coerceIn(0, 100) * 255 / 100 * mul).toInt()
        bandPaint.color = Color.argb(a, Color.red(bandRgb), Color.green(bandRgb), Color.blue(bandRgb))
        canvas.drawPath(bandFillS, bandPaint)
        if (grabbed) {
            strokePaint.color = ACCENT
            strokePaint.strokeWidth = 3 * dp
            canvas.drawPath(bandFillS, strokePaint)
        }

        // 枠形編集の取っ手（丸いつまみ。どの向きにも引ける）。両端は長さと端の曲げ、中心は中心の持ち上げ
        if (editing) {
            for (side in HANDLES) {
                handleCenter(side, tmp)
                fillPaint.color = if (activeHandle == side) ACCENT else Color.argb(240, 60, 70, 90)
                canvas.drawCircle(tmp[0], tmp[1], handleR, fillPaint)
                strokePaint.color = Color.argb(200, 255, 255, 255)
                strokePaint.strokeWidth = 1.5f * dp
                canvas.drawCircle(tmp[0], tmp[1], handleR, strokePaint)
                val g = (handleR * 1.2f).roundToInt()
                val glyph = if (side == HANDLE_MID) archGlyph else moveGlyph
                canvas.save()
                // 中心の丸の矢印は、引く向き（開いた側）を指す
                if (side == HANDLE_MID) canvas.rotate(when (orient) { ORIENT_VL -> 90f; ORIENT_VR -> -90f; else -> 0f }, tmp[0], tmp[1])
                glyph.setBounds((tmp[0] - g / 2).roundToInt(), (tmp[1] - g / 2).roundToInt(), (tmp[0] + g / 2).roundToInt(), (tmp[1] + g / 2).roundToInt())
                glyph.draw(canvas)
                canvas.restore()
            }
        }

        // ボタン（帯の中だけに描く。アイコンは回さない）
        canvas.save()
        canvas.clipPath(bandFillS)
        val carousel = carousel
        val fit = max(fitIcon, minIcon * 0.5f)
        fun place(i: Int, s: Float) {
            if (s < -step * 2 || s > strip + step * 2) return
            track.point(s, tmp2)
            toScreen(tmp2[0], tmp2[1], tmp)
            val cx = tmp[0]
            val cy = tmp[1]
            var alpha = if (outside || locked) 110 else 255
            val size: Float
            if (carousel) {
                val d = abs(s - strip / 2f) / step
                val t = smooth(max(0f, 1f - d))
                size = buttonPx * 0.6f + (min(buttonPx + pad, h - 2 * dp) - buttonPx * 0.6f) * t
                if (d > 1.6f) alpha = (alpha * (1f - min(1f, (d - 1.6f) / 1.4f))).toInt()
            } else {
                size = min(fit * (1f + 0.18f * hl.getOrElse(i) { 0f }), h - 2 * dp)
            }
            if (i == dragIndex) alpha = 70
            alpha = (alpha * mul).toInt()
            drawItem(canvas, i, items[i], cx, cy, size, alpha, now)
        }
        for (i in items.indices) place(i, itemS(i))
        canvas.restore()

        if (locked) {
            track.point(sMid(), tmp2)
            toScreen(tmp2[0], tmp2[1], tmp)
            val g = (h * 0.62f).roundToInt()
            lockGlyph.setBounds((tmp[0] - g / 2).roundToInt(), (tmp[1] - g / 2).roundToInt(), (tmp[0] + g / 2).roundToInt(), (tmp[1] + g / 2).roundToInt())
            lockGlyph.draw(canvas)
        }
    }

    /** 編集の受け皿：移動中だけ。指が乗ると色が変わって大きくなる。 */
    private fun drawReceptacle(canvas: Canvas, r: RectF, loc: IntArray) {
        val cx = r.centerX() - loc[0]
        val cy = r.centerY() - loc[1]
        val rad = r.width() / 2f * (if (receptacleHot) 1.15f else 1f)
        fillPaint.color = if (receptacleHot) Color.argb(250, 30, 170, 100) else Color.argb(235, 30, 34, 44)
        canvas.drawCircle(cx, cy, rad, fillPaint)
        strokePaint.color = if (receptacleHot) Color.WHITE else ACCENT
        strokePaint.strokeWidth = 2.5f * dp
        strokePaint.pathEffect = if (receptacleHot) null else DashPathEffect(floatArrayOf(6 * dp, 4 * dp), 0f)
        canvas.drawCircle(cx, cy, rad - 2 * dp, strokePaint)
        strokePaint.pathEffect = null
        val g = (rad * 0.8f).roundToInt()
        editGlyph.setBounds((cx - g / 2).roundToInt(), (cy - g / 2 - rad * 0.12f).roundToInt(), (cx + g / 2).roundToInt(), (cy + g / 2 - rad * 0.12f).roundToInt())
        editGlyph.draw(canvas)
        if (receptacleLabel.isNotEmpty()) {
            textPaint.textSize = 12.5f * dp
            val tw = textPaint.measureText(receptacleLabel)
            val maxW = rad * 1.7f
            if (tw > maxW) textPaint.textSize *= maxW / tw
            canvas.drawText(receptacleLabel, cx, cy + rad * 0.62f, textPaint)
        }
    }

    private fun drawItem(canvas: Canvas, i: Int, item: Item, cx: Float, cy: Float, size: Float, alpha: Int, now: Long) {
        val glow = hl.getOrElse(i) { 0f }
        if (editing && item.kind == Kind.APP) {
            // v2.2.2（008）：編集中のアイコンは青い地（動かせる）。押している物は白く光る（選んでいる）
            val s = size * 1.12f
            rect.set(cx - s / 2f, cy - s / 2f, cx + s / 2f, cy + s / 2f)
            val on = if (i == dragIndex) 0f else glow
            if (on > 0.01f) {
                val r = size * 0.95f
                glowPaint.shader = RadialGradient(cx, cy, r,
                    intArrayOf(Color.argb((235 * on).toInt(), 255, 255, 255), Color.argb(0, 255, 255, 255)),
                    floatArrayOf(0.55f, 1f), Shader.TileMode.CLAMP)
                canvas.drawCircle(cx, cy, r, glowPaint)
            }
            fillPaint.color = blend(EDIT_MOVABLE, Color.WHITE, on, alpha)
            canvas.drawRoundRect(rect, s * 0.28f, s * 0.28f, fillPaint)
            strokePaint.color = Color.argb(alpha * 230 / 255, 255, 255, 255)
            strokePaint.strokeWidth = (1.5f + 1.5f * on) * dp
            canvas.drawRoundRect(rect, s * 0.28f, s * 0.28f, strokePaint)
        } else if (glow > 0.01f && i != dragIndex) {
            val a = (glow * 200).toInt().coerceIn(0, 255)
            val r = size * 0.72f
            glowPaint.shader = RadialGradient(
                cx, cy, r,
                intArrayOf(Color.argb(a, 120, 220, 255), Color.argb(0, 120, 220, 255)),
                floatArrayOf(0.5f, 1f), Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, r, glowPaint)
        }
        when (item.kind) {
            Kind.APP -> {
                item.icon?.let {
                    // 編集中は地の内側に少し小さく
                    val half = size / 2f * (if (editing) 0.86f else 1f)
                    it.setBounds((cx - half).toInt(), (cy - half).toInt(), (cx + half).toInt(), (cy + half).toInt())
                    it.alpha = alpha
                    it.draw(canvas)
                }
            }
            Kind.EMPTY -> {
                val pulse = if (editing) 0.75f else 1f // v2.2.2（008）：明滅はやめ、止まった濃さで
                val s = size * 0.9f
                val l = cx - s / 2f
                val t = cy - s / 2f
                val a = ((150 + 105 * pulse) * alpha / 255).toInt()
                fillPaint.color = Color.argb((40 + 50 * pulse).toInt() * alpha / 255, 120, 220, 255)
                rect.set(l, t, l + s, t + s)
                canvas.drawRoundRect(rect, s * 0.26f, s * 0.26f, fillPaint)
                strokePaint.color = Color.argb(a, 120, 220, 255)
                strokePaint.strokeWidth = 2 * dp
                strokePaint.pathEffect = DashPathEffect(floatArrayOf(5 * dp, 4 * dp), 0f)
                canvas.drawRoundRect(rect, s * 0.26f, s * 0.26f, strokePaint)
                strokePaint.pathEffect = null
                strokePaint.strokeWidth = 3 * dp
                strokePaint.color = Color.argb(alpha, 255, 255, 255)
                val py = t + s * 0.40f
                val arm = s * 0.17f
                canvas.drawLine(cx - arm, py, cx + arm, py, strokePaint)
                canvas.drawLine(cx, py - arm, cx, py + arm, strokePaint)
                if (addLabel.isNotEmpty()) {
                    textPaint.textSize = s * 0.2f
                    val tw = textPaint.measureText(addLabel)
                    if (tw > s * 0.9f) textPaint.textSize *= s * 0.9f / tw
                    textPaint.alpha = alpha
                    canvas.drawText(addLabel, cx, t + s * 0.86f, textPaint)
                    textPaint.alpha = 255
                }
            }
        }
    }

    private fun smooth(t: Float) = t * t * (3 - 2 * t)

    /** a から b へ t（0〜1）だけ寄せた色に、alpha を掛ける。 */
    private fun blend(a: Int, b: Int, t: Float, alpha: Int): Int {
        fun ch(x: Int, y: Int) = (x + (y - x) * t).roundToInt()
        val al = ch(Color.alpha(a), Color.alpha(b)) * alpha / 255
        return Color.argb(al, ch(Color.red(a), Color.red(b)), ch(Color.green(a), Color.green(b)), ch(Color.blue(a), Color.blue(b)))
    }

    companion object {
        const val MIN_ICON_DP = 28
        private const val GLOVE_HYSTERESIS_DP = 10
        private const val BUMP_MS = 380f
        /** 端の持ち上げの上限（芯の横幅に対する割合）。 */
        const val MAX_LIFT = 0.7f
        val ACCENT = Color.rgb(90, 200, 255)
        /** 編集中の「動かせる」の地（v2.2.2・008）。どの枠内の色の上でも見える明るい青。 */
        val EDIT_MOVABLE = Color.argb(235, 38, 132, 255)

        const val ORIENT_H = 0
        const val ORIENT_VL = 1
        const val ORIENT_VR = 2

        const val HANDLE_LEFT = -1
        const val HANDLE_RIGHT = 1
        const val HANDLE_MID = 2
        private val HANDLES = intArrayOf(HANDLE_LEFT, HANDLE_MID, HANDLE_RIGHT)

        /** 登録数 n をボタンの大きさのまま並べるのに要る帯の幅（自動の長さ）。 */
        fun neededWidth(n: Int, buttonPx: Float, gapPx: Float, dp: Float): Float =
            6 * dp * 2 + max(1, n) * (buttonPx + gapPx)

        /** 枠形編集で縮められる下限（ボタン 1 個）。 */
        fun minWidth(buttonPx: Float, gapPx: Float, dp: Float): Float = neededWidth(1, buttonPx, gapPx, dp)
    }
}

/**
 * ドラッグ中に指を追うアイコン（触れない窓）。v2.2.2（008）：選んでいる印の白い光。
 * v2.2.2（013）：ゴミ箱（受け皿）の上に入った瞬間に 1 回だけ「くらっと傾いて縮む」。上にいる間はその姿で止まり、揺れ続けない。
 * 抜けるとすっと元の姿へ戻る。振動はしない（振動は枠を動かす合図に使っているため）。
 */
class DragIconView(context: Context) : View(context) {
    var icon: Drawable? = null
    var hot = false
        set(v) {
            if (field == v) return
            field = v
            changedAt = SystemClock.uptimeMillis()
            fromK = k
            invalidate()
        }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private var changedAt = 0L
    /** 今の「ゴミ箱へ落ちかけ」の度合い（0＝普段、1＝ゴミ箱の上）。 */
    private var k = 0f
    private var fromK = 0f

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val c = w / 2f
        val t = (SystemClock.uptimeMillis() - changedAt).toFloat()
        var tilt: Float
        var animating: Boolean
        if (hot) {
            // 入った瞬間の 1 回：傾きが行き過ぎて戻り、止まる（約 0.42 秒）
            val u = (t / HOT_MS).coerceIn(0f, 1f)
            k = fromK + (1f - fromK) * (1f - (1f - u) * (1f - u))
            tilt = -HOT_TILT * k - 10f * sin(u * PI.toFloat() * 2f) * (1f - u)
            animating = u < 1f
        } else {
            val u = (t / BACK_MS).coerceIn(0f, 1f)
            k = fromK * (1f - u)
            tilt = -HOT_TILT * k
            animating = u < 1f
        }
        val scale = 1f - 0.28f * k
        canvas.save()
        canvas.rotate(tilt, c, c)
        canvas.scale(scale, scale, c, c)
        glow.shader = RadialGradient(
            c, c, c, intArrayOf(Color.argb(200, 255, 255, 255), Color.argb(0, 255, 255, 255)),
            floatArrayOf(0.55f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(c, c, c, glow)
        val s = w * 0.78f
        icon?.let {
            it.setBounds((c - s / 2).toInt(), (c - s / 2).toInt(), (c + s / 2).toInt(), (c + s / 2).toInt())
            it.alpha = (255 * (1f - 0.25f * k)).toInt()
            it.draw(canvas)
        }
        canvas.restore()
        if (animating) postInvalidateOnAnimation()
    }

    companion object {
        private const val HOT_MS = 420f
        private const val BACK_MS = 140f
        private const val HOT_TILT = 16f
    }
}

/** なぞっている間、選んでいるアプリを大きく見せる吹き出し（B5。触れない窓）。 */
class PreviewBubbleView(context: Context) : View(context) {
    var icon: Drawable? = null
        set(v) { field = v; invalidate() }
    var label = ""
        set(v) { field = v; invalidate() }
    /** 帯の外へ出た（離すとキャンセル）ときは薄く「キャンセル」を出す。 */
    var cancelLabel: String? = null
        set(v) { field = v; invalidate() }

    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val rect = RectF()

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val cancel = cancelLabel != null
        paint.color = if (cancel) Color.argb(220, 70, 74, 84) else Color.argb(240, 20, 24, 32)
        rect.set(0f, 0f, w, h)
        canvas.drawRoundRect(rect, 26 * dp, 26 * dp, paint)
        val s = h * 0.56f
        val cx = w / 2f
        val top = h * 0.1f
        icon?.let {
            it.setBounds((cx - s / 2).toInt(), top.toInt(), (cx + s / 2).toInt(), (top + s).toInt())
            it.alpha = if (cancel) 90 else 255
            it.draw(canvas)
        }
        val t = cancelLabel ?: label
        text.textSize = 16 * dp
        val tw = text.measureText(t)
        if (tw > w - 16 * dp) text.textSize *= (w - 16 * dp) / tw
        canvas.drawText(t, cx, h * 0.86f, text)
    }
}

/**
 * 編集中だけ出る受け皿（v2.2 で 2 段に）。上の段：ゴミ箱の絵と「ここへ入れると外す」、操作の一言。
 * 下の段：「縦にする／横にする」と「完了」。アイコンを上に運ぶと赤くなる。下の段のボタンは押せる（この窓は触れる）。
 */
class TrashPanelView(context: Context) : View(context) {
    var title = ""
    var hint = ""
    var doneLabel = ""
    /** 向きの切り替え（v2.2）。空なら出さない。 */
    var rotateLabel = ""
    /** 編集に入った直後の手がかり（v2.2.1）。空でなければ、操作の一言の代わりに目立つ色で出す。 */
    var tip = ""
    var hot = false
        set(v) { if (field != v) { field = v; invalidate() } }
    var donePressed = false
        set(v) { if (field != v) { field = v; invalidate() } }
    var rotatePressed = false
        set(v) { if (field != v) { field = v; invalidate() } }

    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val rect = RectF()
    private val trash = Glyph(Glyph.Kind.TRASH, Color.WHITE)
    private val check = Glyph(Glyph.Kind.CHECK, Color.WHITE)
    private val rotate = Glyph(Glyph.Kind.ROTATE, Color.WHITE)

    /** 「完了」と「縦／横」の当たり（この View の座標）。 */
    val doneRect = RectF()
    val rotateRect = RectF()

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        paint.color = if (hot) Color.argb(250, 200, 40, 50) else Color.argb(240, 30, 34, 44)
        rect.set(0f, 0f, w, h)
        canvas.drawRoundRect(rect, 20 * dp, 20 * dp, paint)
        stroke.color = if (hot) Color.WHITE else Color.argb(200, 255, 120, 120)
        stroke.strokeWidth = 2 * dp
        stroke.pathEffect = if (hot) null else DashPathEffect(floatArrayOf(6 * dp, 4 * dp), 0f)
        rect.inset(3 * dp, 3 * dp)
        canvas.drawRoundRect(rect, 17 * dp, 17 * dp, stroke)
        stroke.pathEffect = null

        // 上の段
        val top = TOP_DP * dp
        val s = top * (if (hot) 0.56f else 0.46f)
        val cx = top * 0.55f
        trash.setBounds((cx - s / 2).toInt(), (top / 2 - s / 2 + 4 * dp).toInt(), (cx + s / 2).toInt(), (top / 2 + s / 2 + 4 * dp).toInt())
        trash.draw(canvas)
        val tx = top * 1.05f
        val maxW = w - tx - 14 * dp
        text.textAlign = Paint.Align.LEFT
        text.isFakeBoldText = true
        text.textSize = 15 * dp
        fitText(title, maxW)
        canvas.drawText(title, tx, top * 0.5f, text)
        val line = tip.ifEmpty { hint }
        text.isFakeBoldText = tip.isNotEmpty()
        text.textSize = (if (tip.isNotEmpty()) 12.5f else 11.5f) * dp
        text.color = if (tip.isNotEmpty()) BarView.ACCENT else Color.argb(220, 255, 255, 255)
        fitText(line, maxW)
        canvas.drawText(line, tx, top * 0.84f, text)
        text.color = Color.WHITE

        // 下の段：右に完了、その左に縦／横
        val bh = h - top - 12 * dp
        val bt = top
        doneRect.set(w - 12 * dp - BTN_DP * dp, bt, w - 12 * dp, bt + bh)
        pill(canvas, doneRect, if (donePressed) Color.rgb(60, 200, 130) else Color.rgb(30, 160, 95), check, doneLabel)
        if (rotateLabel.isNotEmpty()) {
            rotateRect.set(doneRect.left - 8 * dp - BTN_DP * 1.25f * dp, bt, doneRect.left - 8 * dp, bt + bh)
            pill(canvas, rotateRect, if (rotatePressed) Color.rgb(70, 90, 130) else Color.rgb(52, 64, 92), rotate, rotateLabel)
        } else rotateRect.setEmpty()
    }

    /** アイコンと字を横に並べた丸いボタン。 */
    private fun pill(canvas: Canvas, r: RectF, color: Int, g: Glyph, label: String) {
        paint.color = color
        canvas.drawRoundRect(r, r.height() / 2f, r.height() / 2f, paint)
        val gs = r.height() * 0.5f
        text.textAlign = Paint.Align.LEFT
        text.isFakeBoldText = true
        text.textSize = 13.5f * dp
        fitText(label, r.width() - gs - 26 * dp)
        val tw = text.measureText(label)
        val total = gs + 6 * dp + tw
        val left = r.centerX() - total / 2f
        g.setBounds(left.toInt(), (r.centerY() - gs / 2).toInt(), (left + gs).toInt(), (r.centerY() + gs / 2).toInt())
        g.draw(canvas)
        canvas.drawText(label, left + gs + 6 * dp, r.centerY() - (text.ascent() + text.descent()) / 2f, text)
    }

    private fun fitText(s: String, maxW: Float) {
        val w = text.measureText(s)
        if (w > maxW && maxW > 0) text.textSize *= maxW / w
    }

    companion object {
        /** 上の段の高さと、下の段のボタンの幅（dp）。全体の高さは HEIGHT_DP。 */
        const val TOP_DP = 64f
        const val BTN_DP = 104f
        const val HEIGHT_DP = 112
    }
}
