package io.github.okayokay312.tracedock

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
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
 * - 2.2.33（068）：枠の色のガラス版（glass）。選んだ色の薄い塗り＋上から差す淡い光＋縁の細い光の線。後ろのぼかしは
 *   バーの窓では掛けられない（窓の中だけ描く）ので、DockService が帯の下に置くぼかしの窓（GlassBackdrop）が受け持つ
 *
 * v2.2.1：
 * - 編集に入った直後、アイコンが 1 つ持ち上がって隣と入れ替わり、また戻る見本（playReorderDemo）。1 つずつ掴めることの手がかり
 *
 * v2.2.2（008）：
 * - 編集中の勝手な動き（見本・アイコンの揺れ・＋の明滅）をやめ、色で状態を示す。青い地＝動かせる、白く光る＝選んでいる（押している）。
 *   赤はゴミ箱（外す）の色なので、選んでいる印には使わない
 *
 * v2.2.4（014・017）：
 * - 青い地（動かせる）と、選んでいる物の青く太い枠はやめた。合図は白い光だけ。押した物の周りに、何もない所から
 *   白い形（v2.2.2 の選んでいる時の形）が徐々に広がる（約 0.3 秒）。離すとすっと消える（約 0.12 秒）
 * - 編集中の＋の空き枠・掴んだ帯の縁・掴んだ取っ手も青をやめた（白・灰）
 * - 壁への吸い付き（018）：吸着中も保存した曲げのまま描き、壁の側だけを PRESS_DP 押し付けて切る（壁に沿う所が平らに付く）。
 *   v2.2.1〜v2.2.3 の「吸着中は真っ直ぐ」はやめた
 *
 * v2.2.6（023）：
 * - 壁に押し当てた所は、切らずに芯ごと折る。壁に触れた点から先が壁に沿って折れ、触れていない所は保存した曲げのまま（fold）
 *
 * v2.2.8（030・031）：
 * - 沿う壁（縦置きは左右、横置きは下）は、深さではなく「帯の長さのうち壁に沿う割合」（foldAlong）で折る。吸着しただけで
 *   半分（FOLD_SNAP）、押し込むほど広がり、押し切ると帯全体が壁に沿ってまっすぐ。保存した曲げは変えない
 *
 * v2.2.7（024・D）：
 * - アイコン（＋の空き枠も）が帯の縁で切れないよう、置く大きさを帯の形から決める（fitSize）。両端は丸い端の分だけ内側へ寄せ
 *   （endInset）、曲げて傾いた所・壁で折れた所では、回さないアイコンの角が帯の縁に掛からない大きさまで縮める
 *
 * 2.2.18（046）：
 * - 沿う壁の折れは「触れた所（壁にいちばん近い点）」をその場に留めて広げる（stickAnchor）。触れた点から上下（左右）へ
 *   順に壁に貼り付いていき、帯の片方の端だけが跳ばない（2.2.17 までは芯の始めの側を留めていたので、折れが増えると
 *   終わりの側の端が一度に動いた）。壁の線も折れる前の帯のいちばん壁寄りの所のまま
 * - 離した後に折れの割合が替わる時（吸着）は、一度に替えず STICK_MS で貼り付けていく（startStick）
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
            lastS = lastS.copyOf(v.size).also { a -> for (k in a.indices) if (k >= lastS.size) a[k] = Float.NaN }
            lastSize = lastSize.copyOf(v.size)
            dirty = true
            offset = clampOffset(offset)
            invalidate()
        }
    var editing = false
        set(v) {
            if (field == v) return
            // v2.2.7（B）：編集に入る瞬間は、並び・帯の長さを今の形から移す（＋の空き枠と取っ手はその間に出す）
            if (v) beginLayoutTransition() else editT = 0f
            field = v
            dirty = true
            invalidate()
        }
    /** 編集の見た目の出かた（0〜1。取っ手・アイコンの縮み。v2.2.7・B）。 */
    private var editT = 0f
    /**
     * 取っ手で長さ・曲げを変えている間は、並べ方（カルーセルか等分か）を掴んだ時のまま止める（v2.2.7・C）。
     * null は止めない。離した時に null に戻すと、並べ方が替わる時は beginLayoutTransition で移す。
     */
    var layoutLock: Boolean? = null
        set(v) { if (field != v) { field = v; dirty = true; invalidate() } }
    var addLabel = ""
    var opacityPct = 70
    /** 枠内の色（不透明度は opacityPct）。 */
    var bandRgb = BandColors.ALL[0]
        set(v) { field = v; invalidate() }
    /** 2.2.33（068）：枠の色のガラス版（薄い塗り＋光の縁）。べた塗りの時は false。 */
    var glass = false
        set(v) { if (field != v) { field = v; glassLevel = -1f; invalidate() } }
    /**
     * ガラス版で、帯の見え方の濃さ（薄くした分・窓を変える間の隠しを掛けた 0〜1）が変わった時に呼ぶ。
     * 後ろのぼかしの窓を同じだけ薄くするため（DockService）。
     */
    var onGlassLevel: ((Float) -> Unit)? = null
    private var glassLevel = -1f
    private var drawReveal = 1f
    /** ボタンの大きさ（設定値）と間隔。px。 */
    var buttonPx = 52f
        set(v) { if (field != v) { field = v; dirty = true } }
    var gapPx = 8f
        set(v) { if (field != v) { field = v; dirty = true } }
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
    /**
     * 2.2.34（056）：プレビューモードの固定のバー。見本のまま指で試せるよう、描いた位置（この View の中の真ん中の点）を
     * ax・ay に入れる（触れた点は View の中の座標で projectRaw へ渡す）。
     */
    var previewTouch = false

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
    lateinit var track: Core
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
    private val tmp3 = FloatArray(2)
    private val gripPt = FloatArray(2)

    fun configure(bandW: Float, liftL: Float, liftR: Float) {
        if (this.bandW == bandW && this.liftL == liftL && this.liftR == liftR && !dirty) return
        this.bandW = bandW
        this.liftL = liftL
        this.liftR = liftR
        dirty = true
        invalidate()
    }

    /**
     * 壁への押し当て（Prefs.SNAP_* の組み合わせ）。0 以外の時は、曲げたままの帯を、その壁の側へ押し当てた形にする。
     * v2.2.6（023）：壁に触れた点から先は、芯ごと壁に沿って折れる（滑らかな曲線ではなく折れ）。壁に触れていない所は
     * 保存した曲げのまま。外枠（bounds）は押し当てた後の形なので、外枠の端を壁にそろえると、折れた所が壁にぴったり付く。
     * v2.2.8（030・031）：沿う壁（縦置きは左右、横置きは下）は、帯の長さのうち壁に沿わせる割合 foldAlong（0〜1）で折る。
     * 1 で帯全体が壁に沿ってまっすぐ。角で一緒に付いた壁（縦置きの下、横置きの左右）は、今まで通り深さ（pressDepthX・
     * pressDepthB、px）で、沿う壁で折った後の形の端から折る。
     * （v2.2.4〜v2.2.5 は、芯は動かさず帯の外形だけを壁の線で切っていた。v2.2.6〜v2.2.7 は沿う壁も深さで折っていた）
     */
    var press = 0
        set(v) { if (field != v) { field = v; dirty = true; invalidate() } }
    var foldAlong = FOLD_SNAP
        set(v) { if (field != v) { field = v; if (press != 0) { dirty = true; invalidate() } } }
    /**
     * 沿う壁の長さ（px。0 は限りなし）。まっすぐにすると帯は曲げた時より長くなる（弧の長さ）ので、大きく曲げた帯は
     * 画面に入りきらない。その時は、壁に沿う範囲を、帯が壁の長さに入る所までにとどめる（残りは曲げたまま。v2.2.8）。
     */
    var alongRoom = 0f
        set(v) { if (field != v) { field = v; if (press != 0) { dirty = true; invalidate() } } }
    var pressDepthX = PRESS_DP * dp
        set(v) { if (field != v) { field = v; if (press != 0) { dirty = true; invalidate() } } }
    var pressDepthB = PRESS_DP * dp
        set(v) { if (field != v) { field = v; if (press != 0) { dirty = true; invalidate() } } }
    private val bandBoxS = RectF()
    private val foldOutline = Path()
    /** 押し当てていない時の芯（曲げの設定そのもの）。取っ手で長さ・曲げを変える計算はこちらで行う。 */
    private lateinit var base: Track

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

    /**
     * 形を組み立てる。v2.2.7（B）：帯の長さを移している間は、描く形は移っている途中の長さ、外枠（bounds：窓の大きさ・
     * 吸着の位置を決める）は移った後の長さで作る（途中の外枠で位置を決めると、移り終えた時に壁から離れる）。
     */
    private fun ensure() {
        if (!dirty) return
        dirty = false
        val w = if (transAt != 0L && !fromW.isNaN()) fromW + (bandW - fromW) * transE else bandW
        // 2.2.18（046）：貼り付けている途中は、描く形は途中の折れ、外枠は貼り付け終えた形
        val fa = if (stickAt != 0L) stickFromV + (foldAlong - stickFromV) * stickE else foldAlong
        if (w != bandW || fa != foldAlong) {
            build(bandW, foldAlong)
            finalBox.set(box)
            build(w, fa)
        } else {
            build(bandW, foldAlong)
            finalBox.set(box)
        }
    }

    private fun build(bandW: Float, fa: Float) {
        val l = max(1f, bandW - pad * 2)
        val lim = l * MAX_LIFT
        base = Track(l, liftL.coerceIn(-lim, lim), liftR.coerceIn(-lim, lim))
        track = base
        val h = bandH
        val s0 = h / 2f - pad
        val s1 = base.length - s0
        when (orient) {
            ORIENT_VL -> orientMatrix.setValues(floatArrayOf(0f, -1f, 0f, 1f, 0f, 0f, 0f, 0f, 1f))
            ORIENT_VR -> orientMatrix.setValues(floatArrayOf(0f, 1f, 0f, 1f, 0f, 0f, 0f, 0f, 1f))
            else -> orientMatrix.reset()
        }
        // 外枠（押し当てる前）：芯を細かく見て帯の太さ分ふくらませる
        localBox.setEmpty()
        val n = 24
        for (k in 0..n) {
            val s = s0 + (max(s1, s0) - s0) * k / n
            base.point(s, tmp)
            if (k == 0) localBox.set(tmp[0], tmp[1], tmp[0], tmp[1]) else localBox.union(tmp[0], tmp[1])
        }
        localBox.inset(-h / 2f, -h / 2f)
        orientMatrix.mapRect(bandBoxS, localBox)
        val folded = press != 0 && s1 > s0
        if (folded) track = fold(s0, s1, h, fa)
        bandS0 = s0
        bandS1 = s1
        layoutEnds()

        bandPath.reset()
        if (s1 > s0) track.addTo(bandPath, s0, s1, tmp)
        else { track.point(track.length / 2f, tmp); bandPath.moveTo(tmp[0], tmp[1]); bandPath.lineTo(tmp[0] + 0.01f, tmp[1]) }
        strokeFor.strokeWidth = h
        bandFill.reset()
        strokeFor.getFillPath(bandPath, bandFill)
        bandFill.transform(orientMatrix, bandFillS)
        if (folded) {
            // 折れ目で帯の太さが重なる所を 1 つの輪郭にまとめる（掴んだ時の白い縁が帯の中に線を引かないように）
            foldOutline.reset()
            foldOutline.op(bandFillS, Path.Op.UNION)
            bandFillS.set(foldOutline)
            bandFillS.computeBounds(box, true)
        } else box.set(bandBoxS)
        // 編集中は取っ手も入れる。2.2.19（048）：移動の掴み点は入れない（背骨側の壁へ吸着する・押し当てる時に、掴み点ではなく
        // 帯が壁に付くように。掴み点は画面に収まらない時は帯の背の上に置くので、編集中の画面いっぱいの窓から欠けない）
        if (editing) {
            for (side in HANDLES) {
                handleLocal(side, tmp)
                toScreen(tmp[0], tmp[1], tmp2)
                box.union(tmp2[0] - handleR, tmp2[1] - handleR, tmp2[0] + handleR, tmp2[1] + handleR)
            }
        }
    }

    /**
     * 壁に押し当てた芯（v2.2.6・023、v2.2.8・030・031）。押し当てていない芯を細かい折れ線にして画面の向きで見て、
     * 壁の線を越える部分を、壁に沿って折る。折った部分の長さは越えた部分の芯の長さと同じ（アイコンの並びが変わらない）。
     * 壁に沿って進む向きは、開いた側が壁の反対（画面の内側）を向く向き。途中で壁を越えて戻る所（弧のふくらみ）は、
     * 越えた所が壁に沿ってまっすぐになり、その先は同じ形のままつながる。
     * - 沿う壁：壁の線は「帯の長さの foldAlong の割合が越える所」。1 なら壁からいちばん遠い点まで越え、全体がまっすぐ
     * - 角で一緒に付いた壁：沿う壁で折った後の形の端から、深さ（pressDepthX・pressDepthB）の分だけ内側
     */
    private fun fold(s0: Float, s1: Float, h: Float, foldAlong: Float): Core {
        val m = FOLD_SAMPLES
        var p = FloatArray((m + 1) * 2)
        for (k in 0..m) {
            base.point(s0 + (s1 - s0) * k / m, tmp)
            toScreen(tmp[0], tmp[1], tmp2)
            p[2 * k] = tmp2[0]
            p[2 * k + 1] = tmp2[1]
        }
        val along = alongWalls(orient)
        val a = press and along
        if (a != 0) {
            // 沿う壁の向きの軸（下の壁なら x、左右の壁なら y）
            val axisA = if (a == Prefs.SNAP_BOTTOM) 0 else 1
            val p0 = p
            // 2.2.29（061）：横置きで両端が下の壁の側へ下がった弧（∩）は、端から折ると両端だけが平らになり、真ん中が弧の
            // まま盛り上がる。この時は折らずに、弧全体を沿う割合の分だけ均一に浅くする（1 でまっすぐ。芯の長さは同じ）
            // 2.2.30（023）：縦置きの左右の壁も同じ。手元の座標の +y が押し当てた壁の側を向くか（縦置きは、動かしている間に
            // 開いた側を壁へ向けたまま反対の壁へ運ぶと、+y が壁の反対を向く。032）で、両端が壁の側へ寄っているかを見る
            val toWall = if (orient == ORIENT_H || (orient == ORIENT_VR) == (a == Prefs.SNAP_RIGHT)) 1f else -1f
            val ea = base.ay * toWall
            val eb = base.by * toWall
            val flatten = ea >= 0f && eb >= 0f && (ea > 0f || eb > 0f)
            fun folded(f: Float) = if (flatten) flattened(s0, s1, f) else foldWall(p0, a, foldDepthOf(p0, a, f))
            var q = folded(foldAlong)
            if (alongRoom > 0f && spanOf(q, axisA) + h > alongRoom) {
                // 壁の長さに入る所までの割合を探す（沿う割合が大きいほど帯は壁に沿って長くなる）
                var lo = 0f
                var hi = foldAlong
                repeat(12) {
                    val mid = (lo + hi) / 2f
                    if (spanOf(folded(mid), axisA) + h <= alongRoom) lo = mid else hi = mid
                }
                q = folded(lo)
            }
            p = q
            // 2.2.18（046）：触れた所をその場に留める（そこから順に壁に貼り付いていく）
            stickAnchor(p0, p, a)
        }
        val c = press and along.inv() and (Prefs.SNAP_LEFT or Prefs.SNAP_RIGHT or Prefs.SNAP_BOTTOM)
        if (c and (Prefs.SNAP_LEFT or Prefs.SNAP_RIGHT) != 0) {
            val w = c and (Prefs.SNAP_LEFT or Prefs.SNAP_RIGHT)
            p = foldWall(p, w, min(pressDepthX, spanOf(p, 0) - 1f * dp))
        }
        if (c and Prefs.SNAP_BOTTOM != 0) p = foldWall(p, Prefs.SNAP_BOTTOM, min(pressDepthB, spanOf(p, 1) - 1f * dp))
        // 前後の余白（s0 の手前・s1 の先）を足して、芯の長さと s の始まりを押し当てる前とそろえる
        val q = FloatArray(p.size + 4)
        System.arraycopy(p, 0, q, 2, p.size)
        extend(p, 0, 2, s0, q, 0)
        extend(p, p.size - 2, p.size - 4, s0, q, q.size - 2)
        for (i in 0 until q.size / 2) {
            toLocal(q[2 * i], q[2 * i + 1], tmp)
            q[2 * i] = tmp[0]
            q[2 * i + 1] = tmp[1]
        }
        return PolyTrack(q)
    }

    /**
     * 2.2.18（046）：折った折れ線 p を平行に動かし、折る前の折れ線 p0 で最初に壁に触れる所を、折った後もその場所に留める。
     * - 壁の線（帯のいちばん壁寄りの所）は、折る前と同じ所
     * - 壁に沿う向きは、触れる所（壁にいちばん近い点）の芯の上の位置を合わせる。折れは芯の長さを変えないので、同じ芯の
     *   長さの所を比べる。壁に近い点が離れて 2 か所以上ある時（左右対称の弧の両端など、同時に触れる）は、その最初と最後の
     *   真ん中（両側へ半分ずつ貼り付いていく）。まっすぐな帯は真ん中
     */
    private fun stickAnchor(p0: FloatArray, p: FloatArray, wall: Int) {
        val axis = if (wall == Prefs.SNAP_BOTTOM) 1 else 0
        val along = 1 - axis
        val outward = if (wall == Prefs.SNAP_LEFT) -1f else 1f
        val cnt = p0.size / 2
        var ext0 = -Float.MAX_VALUE
        for (i in 0 until cnt) ext0 = max(ext0, p0[2 * i + axis] * outward)
        var i1 = -1
        var i2 = -1
        for (i in 0 until cnt) {
            if (p0[2 * i + axis] * outward < ext0 - TIE_DP * dp) continue
            if (i1 < 0) i1 = i
            i2 = i
        }
        val lc = (arcAt(p0, i1) + arcAt(p0, i2)) / 2f
        pointAtArc(p0, lc, gripT)
        val want = gripT[along]
        pointAtArc(p, lc, gripT)
        val dAlong = want - gripT[along]
        var ext1 = -Float.MAX_VALUE
        for (i in 0 until p.size / 2) ext1 = max(ext1, p[2 * i + axis] * outward)
        val dPerp = (ext0 - ext1) * outward
        for (i in 0 until p.size / 2) { p[2 * i + along] += dAlong; p[2 * i + axis] += dPerp }
    }

    /**
     * 2.2.29（061）：押し当てていない芯の曲げを (1 - f) 倍に浅くした芯を、s0〜s1 の折れ線（画面の向き、FOLD_SAMPLES + 1 点）に
     * する。弦を延ばして芯の長さを押し当てていない芯とそろえる（アイコンの並び・s の始まりが変わらない）。
     */
    private fun flattened(s0: Float, s1: Float, f: Float): FloatArray {
        val k = 1f - f.coerceIn(0f, 1f)
        val ll = -base.ay * k
        val lr = -base.by * k
        val want = base.length
        var lo = base.bx - base.ax
        var hi = max(lo, want)
        var t = Track(hi, ll, lr)
        if (t.length < want) hi = want * 2f
        repeat(20) {
            val mid = (lo + hi) / 2f
            if (Track(mid, ll, lr).length < want) lo = mid else hi = mid
        }
        t = Track(hi, ll, lr)
        val m = FOLD_SAMPLES
        val p = FloatArray((m + 1) * 2)
        for (j in 0..m) {
            t.point(s0 + (s1 - s0) * j / m, tmp)
            toScreen(tmp[0], tmp[1], tmp2)
            p[2 * j] = tmp2[0]
            p[2 * j + 1] = tmp2[1]
        }
        return p
    }

    /** 折れ線 p の始めから点 k までの長さ。 */
    private fun arcAt(p: FloatArray, k: Int): Float {
        var l = 0f
        for (i in 1..k) l += kotlin.math.hypot(p[2 * i] - p[2 * i - 2], p[2 * i + 1] - p[2 * i - 1])
        return l
    }

    /** 折れ線 p の始めから長さ l の所の点。 */
    private fun pointAtArc(p: FloatArray, l: Float, out: FloatArray) {
        var acc = 0f
        out[0] = p[0]
        out[1] = p[1]
        for (i in 1 until p.size / 2) {
            val sl = kotlin.math.hypot(p[2 * i] - p[2 * i - 2], p[2 * i + 1] - p[2 * i - 1])
            if (acc + sl >= l) {
                val t = if (sl < 1e-4f) 0f else (l - acc) / sl
                out[0] = p[2 * i - 2] + (p[2 * i] - p[2 * i - 2]) * t
                out[1] = p[2 * i - 1] + (p[2 * i + 1] - p[2 * i - 1]) * t
                return
            }
            acc += sl
            out[0] = p[2 * i]
            out[1] = p[2 * i + 1]
        }
    }

    // ---- 貼り付け（2.2.18・046） ----

    /** 貼り付けの始まりの割合・始めた時刻（0 は貼り付けていない）・進み（0〜1、なめらか）。 */
    private var stickFromV = 0f
    private var stickAt = 0L
    private var stickT = 0f
    private var stickE = 1f

    /**
     * 今の折れ（沿う壁に沿う割合）を、from から foldAlong へ STICK_MS で移す。離して吸着した時、触れた所から順に壁へ
     * 貼り付いていく（一度に揃って端が跳ばない）。沿う壁に押し当てていない時・替わらない時は何もしない。
     */
    fun startStick(from: Float) {
        if (press and alongWalls(orient) == 0 || abs(from - foldAlong) < 0.005f) { stickAt = 0L; return }
        stickFromV = from.coerceIn(0f, 1f)
        stickAt = SystemClock.uptimeMillis()
        stickT = 0f
        stickE = 0f
        dirty = true
        invalidate()
    }

    /** 貼り付けを止めて、貼り付け終えた形にする（途中で掴んだ時）。 */
    fun endStick() {
        if (stickAt == 0L) return
        stickAt = 0L
        stickE = 1f
        dirty = true
        invalidate()
    }

    /**
     * 今描いている帯の芯の、壁に沿う向き（縦置きは y、横置きは x）の範囲（画面の向き、真ん中の点から。out[0] が小さい方）。
     * 2.2.18（046）：離した時に開く側が替わる時（032）、前後で帯の端をそろえるのに使う。
     */
    fun alongSpan(out: FloatArray) {
        ensure()
        val axis = if (vertical) 1 else 0
        var lo = Float.MAX_VALUE
        var hi = -Float.MAX_VALUE
        val n = 48
        for (k in 0..n) {
            track.point(bandS0 + (bandS1 - bandS0) * k / n, tmp)
            toScreen(tmp[0], tmp[1], tmp2)
            lo = min(lo, tmp2[axis]); hi = max(hi, tmp2[axis])
        }
        out[0] = lo
        out[1] = hi
    }

    /**
     * 2.2.18（046）：沿う壁に押し当てた今の形で、芯の壁に沿う長さが want 以上になる、今より大きい中でいちばん小さい
     * 折れの割合（1 でも届かなければ 1）。foldAlong をその値にして返す。
     */
    fun foldForSpan(want: Float): Float {
        endStick()
        val sp = FloatArray(2)
        alongSpan(sp)
        if (sp[1] - sp[0] >= want) return foldAlong
        var lo = foldAlong
        var hi = 1f
        foldAlong = hi
        alongSpan(sp)
        if (sp[1] - sp[0] < want) return foldAlong
        repeat(12) {
            val mid = (lo + hi) / 2f
            foldAlong = mid
            alongSpan(sp)
            if (sp[1] - sp[0] >= want) hi = mid else lo = mid
        }
        foldAlong = hi
        return hi
    }

    /** 描く位置だけを (x, y) から今の (ax, ay) へすっと移す（吸着で数 px 寄る時）。 */
    fun glideFrom(x: Float, y: Float) {
        glideX += x - ax
        glideY += y - ay
        invalidate()
    }

    /** 折れ線 p の軸 axis（0 = x、1 = y）の幅。 */
    private fun spanOf(p: FloatArray, axis: Int): Float {
        var lo = Float.MAX_VALUE
        var hi = -Float.MAX_VALUE
        for (i in 0 until p.size / 2) { val v = p[2 * i + axis]; lo = min(lo, v); hi = max(hi, v) }
        return hi - lo
    }

    /**
     * 帯の長さのうち frac の割合が壁の線を越える深さ（壁にいちばん近い点から測る）。点は芯に沿って等しい間隔なので、
     * 壁からの距離を並べた frac の所の値。frac = 1 は壁からいちばん遠い点の距離（その点だけ残り、全体が壁に沿う）。
     */
    private fun foldDepthOf(p: FloatArray, wall: Int, frac: Float): Float {
        val f = frac.coerceIn(0f, 1f)
        if (f <= 0f) return 0f
        val axis = if (wall == Prefs.SNAP_BOTTOM) 1 else 0
        val outward = if (wall == Prefs.SNAP_LEFT) -1f else 1f
        val cnt = p.size / 2
        var ext = if (outward > 0f) -Float.MAX_VALUE else Float.MAX_VALUE
        for (i in 0 until cnt) { val v = p[2 * i + axis]; ext = if (outward > 0f) max(ext, v) else min(ext, v) }
        val dist = FloatArray(cnt) { (ext - p[2 * it + axis]) * outward }
        dist.sort()
        val at = f * (cnt - 1)
        val i0 = at.toInt().coerceAtMost(cnt - 1)
        val i1 = min(i0 + 1, cnt - 1)
        return dist[i0] + (dist[i1] - dist[i0]) * (at - i0)
    }

    /** 折れ線 p（画面の向き）を、壁 wall の側で、いちばん壁に近い所から深さ d の線で折る。 */
    private fun foldWall(p: FloatArray, wall: Int, d: Float): FloatArray {
        if (d <= 0f) return p
        // 開いた側は、進む向き (tx, ty) に対して openSign * (ty, -tx)。縦置きで開いた側が左の時は鏡写しなので逆
        val openSign = if (orient == ORIENT_VR) -1f else 1f
        val axis = if (wall == Prefs.SNAP_BOTTOM) 1 else 0
        val outward = if (wall == Prefs.SNAP_LEFT) -1f else 1f
        var ext = if (outward > 0f) -Float.MAX_VALUE else Float.MAX_VALUE
        for (i in 0 until p.size / 2) { val v = p[2 * i + axis]; ext = if (outward > 0f) max(ext, v) else min(ext, v) }
        val limit = ext - outward * d
        // 2.2.18（046）：沿う壁（縦置きの左右・横置きの下）では、壁に沿って進む向きは芯の進む向き（縦置きは上から下、
        // 横置きは左から右）そのもの。2.2.17 までは開いた側から決めていたので、032（運んでいる間は開く側を替えない）で
        // 開いた側を壁に向けたまま反対の壁へ運ぶと向きが逆になり、触れた瞬間に端が折り返して大きく跳んでいた。
        // 角で一緒に付く壁（縦置きの下）は、画面の内側へ向かう向き（左右の壁に押し当てていればその壁から離れる向き）
        if (wall and alongWalls(orient) != 0) {
            return when (wall) {
                Prefs.SNAP_LEFT -> foldAt(p, 0, limit, -1f, 0f, 1f)
                Prefs.SNAP_RIGHT -> foldAt(p, 0, limit, 1f, 0f, 1f)
                else -> foldAt(p, 1, limit, 1f, 1f, 0f)
            }
        }
        val inward = when {
            wall != Prefs.SNAP_BOTTOM -> 0f
            press and Prefs.SNAP_LEFT != 0 -> 1f
            press and Prefs.SNAP_RIGHT != 0 -> -1f
            else -> openSign
        }
        return when (wall) {
            Prefs.SNAP_LEFT -> foldAt(p, 0, limit, -1f, 0f, openSign)
            Prefs.SNAP_RIGHT -> foldAt(p, 0, limit, 1f, 0f, -openSign)
            else -> foldAt(p, 1, limit, 1f, inward, 0f)
        }
    }

    /** 折れ線 p の端の点 (i) から、隣 (j) と反対の向きへ len だけ延ばした点を out[o] に置く。 */
    private fun extend(p: FloatArray, i: Int, j: Int, len: Float, out: FloatArray, o: Int) {
        var dx = p[i] - p[j]
        var dy = p[i + 1] - p[j + 1]
        val dl = kotlin.math.hypot(dx, dy)
        if (dl < 1e-4f) { dx = 0f; dy = 0f } else { dx /= dl; dy /= dl }
        out[o] = p[i] + dx * len
        out[o + 1] = p[i + 1] + dy * len
    }

    /**
     * 折れ線 p（画面の向き）を、軸 axis（0 = x、1 = y）の線 limit で折る。outward が 1 なら limit より大きい側が壁の向こう、
     * -1 なら小さい側。(tx, ty) は壁に沿って進む向き（芯が始めから終わりへ進む向き）。
     */
    private fun foldAt(p: FloatArray, axis: Int, limit: Float, outward: Float, tx: Float, ty: Float): FloatArray {
        val cnt = p.size / 2
        fun beyond(i: Int) = (p[2 * i + axis] - limit) * outward > 0f
        if ((0 until cnt).none { beyond(it) }) return p
        val r = ArrayList<Float>(p.size + 8)
        fun add(x: Float, y: Float) { r.add(x); r.add(y) }
        // 区間 a→b が limit を横切る点
        fun cross(a: Int, b: Int, o: FloatArray) {
            val va = p[2 * a + axis] - limit
            val vb = p[2 * b + axis] - limit
            val t = if (va == vb) 0f else va / (va - vb)
            o[0] = p[2 * a] + (p[2 * b] - p[2 * a]) * t
            o[1] = p[2 * a + 1] + (p[2 * b + 1] - p[2 * a + 1]) * t
        }
        val c1 = FloatArray(2)
        val c2 = FloatArray(2)
        var offX = 0f
        var offY = 0f
        var i = 0
        while (i < cnt) {
            if (!beyond(i)) { add(p[2 * i] + offX, p[2 * i + 1] + offY); i++; continue }
            var j = i
            while (j + 1 < cnt && beyond(j + 1)) j++
            val hasIn = i > 0
            val hasOut = j < cnt - 1
            if (!hasIn && !hasOut) {
                // 全部が壁の向こう（深すぎる）：壁の線へ寄せるだけ
                for (k in i..j) { if (axis == 0) add(limit, p[2 * k + 1]) else add(p[2 * k], limit) }
                break
            }
            if (hasIn) cross(i - 1, i, c1) else { c1[0] = p[2 * i]; c1[1] = p[2 * i + 1] }
            if (hasOut) cross(j, j + 1, c2) else { c2[0] = p[2 * j]; c2[1] = p[2 * j + 1] }
            // 壁の向こうに出た部分の芯の長さ
            var len = 0f
            var px = c1[0]
            var py = c1[1]
            for (k in i..j) { len += kotlin.math.hypot(p[2 * k] - px, p[2 * k + 1] - py); px = p[2 * k]; py = p[2 * k + 1] }
            len += kotlin.math.hypot(c2[0] - px, c2[1] - py)
            when {
                hasIn && hasOut -> {
                    // ふくらみ：触れた点から壁に沿ってまっすぐ、その先は同じ形のままずらしてつなぐ
                    add(c1[0] + offX, c1[1] + offY)
                    val ex = c1[0] + tx * len
                    val ey = c1[1] + ty * len
                    add(ex + offX, ey + offY)
                    offX += ex - c2[0]
                    offY += ey - c2[1]
                }
                hasIn -> {
                    // 終わりの側：触れた点から先が壁に沿って折れる
                    add(c1[0] + offX, c1[1] + offY)
                    add(c1[0] + tx * len + offX, c1[1] + ty * len + offY)
                }
                else -> {
                    // 始めの側：壁に沿って来て、触れた点で折れて離れていく
                    add(c2[0] - tx * len, c2[1] - ty * len)
                    add(c2[0], c2[1])
                }
            }
            i = j + 1
        }
        return FloatArray(r.size) { r[it] }
    }

    private val strokeFor = Paint().apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    /** 真ん中の点から見た外枠（窓の大きさを決める）。画面の向き。 */
    fun bounds(out: RectF) { ensure(); out.set(finalBox) }
    private val finalBox = RectF()

    // ---- 並びの移り（v2.2.7・B・C） ----

    /** 最後に描いた各項目の芯の上の位置と大きさ（描かなかった物は NaN）。 */
    private var lastS = FloatArray(0)
    private var lastSize = FloatArray(0)
    /** 移りの始まりの位置・大きさ・帯の長さ。 */
    private var fromS = FloatArray(0)
    private var fromSize = FloatArray(0)
    private var fromW = Float.NaN
    /** 移りを始めた時刻（0 は移っていない）と、今の進み（0〜1、なめらか）。 */
    private var transAt = 0L
    private var transT = 0f
    private var transE = 1f

    /**
     * 今描いている並び・帯の長さから、次に組み立てた形へ TRANSITION_MS で移す。編集に入る瞬間（B）と、取っ手を離して
     * 並べ方が替わる時（C）に使う。新しく増えた項目（編集の＋の空き枠）は、その間に小さい所から出る。
     */
    fun beginLayoutTransition() {
        if (lastS.isEmpty()) return // まだ一度も描いていない
        fromS = lastS.copyOf()
        fromSize = lastSize.copyOf()
        fromW = if (transAt != 0L && !this.fromW.isNaN()) this.fromW + (bandW - this.fromW) * transE else bandW
        transAt = SystemClock.uptimeMillis()
        transT = 0f
        transE = 0f
        dirty = true
        invalidate()
    }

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
        outside(s, bandH / 2f + handleR * (if (side == HANDLE_MID) 0.75f else 0.55f), out)
    }

    /** 芯の上の s から、開いた側へ off だけ出た点（手元の座標）。 */
    private fun outside(s: Float, off: Float, out: FloatArray) {
        track.point(s, out)
        // 開いた側の法線（芯の向きから 90 度。手元の座標の上側を向く方）
        val a = track.angle(s)
        var nx = sin(a)
        var ny = -cos(a)
        // 折った芯（v2.2.6）は進む向きの左手がそのまま開いた側（壁に沿う所で、手元の上下と向きが合わないため裏返さない）
        if (ny > 0f && track === base) { nx = -nx; ny = -ny }
        out[0] += nx * off
        out[1] += ny * off
    }

    /** 取っ手の中心（真ん中の点から見た位置、画面の向き）。 */
    fun handleCenter(side: Int, out: FloatArray) {
        ensure()
        handleLocal(side, tmp)
        toScreen(tmp[0], tmp[1], out)
    }

    /**
     * 2.2.16（045）：移動の掴み点（編集中だけ）。その外は今まで通り取っ手・アイテム（並べ替え・外す・選ぶ画面）と帯。
     * 2.2.20（049）：置き場所の規則は 1 つ。帯の真ん中（M）の背骨側（開いた側＝取っ手の丸がある側の反対）の帯の縁に、
     * 丸の中心を置く（帯に半分埋まる）。吸着・浮遊・縦置き・横置き・カルーセル・等分で替えない
     * （2.2.19・048 の「離れている時は帯の外、吸着時は帯の背の上」の切り替えはやめた。帯の外の掴み点は編集中の
     * 受け付ける範囲の外で、触れても反応しなかった）。
     * 真ん中がアイテムの丸に掛かる時（カルーセルの中心のアイテムなど）は、同じ縁の上で、掛からない所のうち真ん中に
     * いちばん近い所へずらす。画面の端（壁に吸着して背骨側が壁に付いた時）や外せない端のジェスチャー（下端のホーム・
     * 上端の通知）で丸が欠ける時だけ、欠けない所まで内側へ寄せる（最大で半径の分＝帯の中に収まる所まで）。
     * 運んでいる間は置き場所を替えない（指の下から逃げないように）。
     * 大きさ：見た目の半径 GRIP_R_DP。当たりは中心から GRIP_HIT_DP の円のうち、アイテムの丸（描いた大きさ）の中を除いた所
     * （見た目の丸の中は常に当たり）。帯の縁から外へは GRIP_HIT_DP まで出る（受け付ける範囲は DockService が掴み点を先に見る）
     */
    val gripR get() = GRIP_R_DP * dp
    private val gripHitR get() = GRIP_HIT_DP * dp
    /** 掴み点の置き場所（芯の上の位置と、芯から背骨側への距離）。運んでいる間は替えない。 */
    private var gripS = Float.NaN
    private var gripOff = 0f
    private val gripT = FloatArray(2)
    /** 端のジェスチャーから外している掴み点の当たり（窓の座標）。 */
    private val gripExcl = Rect()
    private val gripExclSet = Rect()
    /** 描く時の窓の座標へのずれ（onDraw で決める）。 */
    private var drawTx = 0f
    private var drawTy = 0f

    /** 掴み点の中心（手元の座標）。 */
    private fun gripLocal(out: FloatArray) {
        if ((activeHandle != HANDLE_MOVE && !preview) || gripS.isNaN()) pickGrip()
        // 背骨側は開いた側の反対：outside に負の距離を渡す
        outside(gripS.coerceIn(0f, track.length), -gripOff, out)
    }

    private fun pickGrip() {
        val r = gripR
        val sm = sMid()
        val edge = bandH / 2f
        var sw = Int.MAX_VALUE
        var sh = Int.MAX_VALUE
        if (!preview) {
            val wm = context.getSystemService(android.view.WindowManager::class.java)
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                val b = wm.maximumWindowMetrics.bounds
                sw = b.width(); sh = b.height()
            } else {
                val dm = android.util.DisplayMetrics()
                @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(dm)
                sw = dm.widthPixels; sh = dm.heightPixels
            }
        }
        // 外せない端のジェスチャー（下端のホーム・上端の通知。setSystemGestureExclusionRects でも外せない）の幅
        var mL = 0
        var mT = 0
        var mR = 0
        var mB = 0
        if (!preview && android.os.Build.VERSION.SDK_INT >= 29) {
            rootWindowInsets?.mandatorySystemGestureInsets?.let { mL = it.left; mT = it.top; mR = it.right; mB = it.bottom }
        }
        // 画面の端から丸が欠けず、外せない端のジェスチャーにも掛からない所か（上は通知の帯の分も空ける）
        fun onScreen(s: Float, off: Float): Boolean {
            if (sw == Int.MAX_VALUE) return true
            outside(s, -off, gripT)
            toScreen(gripT[0], gripT[1], tmp3)
            val x = ax + tmp3[0]
            val y = ay + tmp3[1]
            return x >= mL + r && x <= sw - mR - r && y >= max(mT.toFloat(), 24 * dp) + r && y <= sh - mB - r
        }
        // 描いたアイテムの丸に掛からないか（1dp 空ける）
        fun clear(s: Float, off: Float): Boolean {
            outside(s, -off, gripT)
            val gx = gripT[0]
            val gy = gripT[1]
            for (i in lastS.indices) {
                val si = lastS[i]
                if (si.isNaN() || i == dragIndex) continue
                track.point(si, tmp3)
                if (kotlin.math.hypot(gx - tmp3[0], gy - tmp3[1]) < lastSize.getOrElse(i) { 0f } / 2f + r + 1f * dp) return false
            }
            return true
        }
        // 背骨側の縁（半分埋まる）。画面の端などで欠ける時だけ、欠けない所まで内側へ（半径の分まで）
        val step = 1f * dp
        var off = edge
        while (off > edge - r && !onScreen(sm, off)) off -= step
        if (off < edge - r) off = edge - r
        gripOff = off
        // 縁に沿って、真ん中にいちばん近い掛からない所
        val lo = bandS0
        val hi = bandS1
        var k = 0
        var found = Float.NaN
        while (true) {
            val a = sm - k * step
            val b = sm + k * step
            if (a < lo && b > hi) break
            if (a >= lo && clear(a, off) && onScreen(a, off)) { found = a; break }
            if (b <= hi && clear(b, off) && onScreen(b, off)) { found = b; break }
            k++
        }
        gripS = if (found.isNaN()) sm else found
    }

    /** 移動の掴み点の中心（真ん中の点から見た位置、画面の向き）。 */
    fun gripCenter(out: FloatArray) {
        ensure()
        gripLocal(gripPt)
        toScreen(gripPt[0], gripPt[1], out)
    }

    /**
     * 2.2.19（048）：掴み点が、帯から左右どちらの画面の端の側にあるか（-1 左、1 右、0 上下の向き）。
     * 掴み点から運んで背骨側の左右の壁へ寄せる時、指が画面の端に着いても帯が壁に届き、押し切れるように使う。
     * 2.2.20（049）：掴み点は常に帯の縁（または縁より内側）なので、帯の縁から掴み点までの距離 gripReach は 0 以下
     */
    fun gripSpineSideX(): Int {
        if (!editing || items.isEmpty() || gripS.isNaN()) return 0
        val s = gripS.coerceIn(0f, track.length)
        outside(s, -1f, gripT)
        toScreen(gripT[0], gripT[1], tmp3)
        track.point(s, gripT)
        toScreen(gripT[0], gripT[1], tmp2)
        val dx = tmp3[0] - tmp2[0]
        val dy = tmp3[1] - tmp2[1]
        return if (abs(dx) > abs(dy)) (if (dx < 0f) -1 else 1) else 0
    }
    val gripReach get() = max(0f, gripOff - bandH / 2f)

    /** 画面の点が移動の掴み点の当たりの中か（編集中だけ）。掴み点の丸の中、またはその周りでアイテムの丸の外。 */
    fun hitGrip(rawX: Float, rawY: Float): Boolean {
        if (!editing || items.isEmpty() || dragIndex >= 0) return false
        gripCenter(tmp3)
        val px = rawX - ax
        val py = rawY - ay
        val d = kotlin.math.hypot(px - tmp3[0], py - tmp3[1])
        if (d <= gripR) return true
        if (d > gripHitR) return false
        // アイテムの丸（描いた大きさ）の中は、アイテムの方（045 の切り分け：アイテムから動かせば運搬）
        for (i in lastS.indices) {
            val si = lastS[i]
            if (si.isNaN()) continue
            track.point(si, gripT)
            toScreen(gripT[0], gripT[1], tmp2)
            if (kotlin.math.hypot(px - tmp2[0], py - tmp2[1]) < lastSize.getOrElse(i) { 0f } / 2f) return false
        }
        return true
    }

    /** 芯の両端（手元の座標。真ん中の点が原点）。 */
    fun endLocal(side: Int, out: FloatArray) {
        ensure()
        // 取っ手で長さ・曲げを変える計算は、押し当てる前の芯で行う
        base.point(if (side < 0) 0f else base.length, out)
    }

    // ---- 並び ----

    /** 並べる長さは押し当てる前の芯で決める（壁に押し当てても並び方・大きさが変わらない）。 */
    private val strip get() = base.length
    /** v2.2.7（024）：両端は endInset だけ内側へ寄せてから等分する（カルーセルは寄せない）。 */
    private val cellW get() = if (items.isEmpty()) 0f else (strip - 2 * endInset) / items.size
    /** 等分した枠に、間隔を必ず残してボタンを置く（v2.2：間隔の設定がそのまま隙間になる）。 */
    private val fitIcon get() = min(buttonPx, cellW - gapPx)
    private val minIcon get() = max(MIN_ICON_DP * dp, buttonPx * 0.55f)

    /** 帯の長さに対してボタンが最小の大きさを下回るなら、カルーセル式。 */
    val carousel: Boolean get() { ensure(); return layoutLock ?: carouselRaw() }
    /** 寄せる前の等分で決める（寄せの計算がカルーセルかどうかに依るため）。 */
    private fun carouselRaw() = items.size > 1 && min(buttonPx, strip / items.size - gapPx) < minIcon

    private val step get() = buttonPx * 0.78f + gapPx * 0.5f

    /** カルーセルのずれ（0 で先頭が中心）。 */
    var offset = 0f
        private set
    private var offsetTarget = Float.NaN

    val centerIndex: Int
        get() = when {
            items.isEmpty() -> -1
            looping -> Math.floorMod((offset / step).roundToInt(), items.size)
            else -> (offset / step).roundToInt().coerceIn(0, items.size - 1)
        }

    /**
     * 2.2.22（051・040）：ループ表示。カルーセルの最後のアイテムの先に先頭が（先頭の手前に最後が）続いて見え、そのままなぞって回れる。
     * 帯のずれ（offset）は端で止めず、1 周（items.size × step）ごとに同じ並びになる。描く時・当たりを調べる時は、各アイテムの
     * 1 周ずつずらした写しのうち近い物を使う。編集中は使わない（並べ替え・掴み点の切り分けは今まで通り 1 か所ずつ）。
     */
    var loop = false
        set(v) { if (field != v) { field = v; if (!v) offset = clampOffset(offset); invalidate() } }
    private val looping get() = loop && !editing && carousel && items.size > 1
    /** 1 周の長さ（芯の上の px）。 */
    private val lap get() = items.size * step

    private fun clampOffset(v: Float) = if (looping) v else v.coerceIn(0f, max(0f, (items.size - 1) * step))

    /** ループの時、止まった帯のずれを 0〜1 周の間へ戻す（見た目は同じ。寄せの目標も同じだけずらす）。 */
    private fun wrapOffset() {
        if (!looping) return
        val l = lap
        val k = Math.floor((offset / l).toDouble()).toFloat()
        if (k == 0f) return
        offset -= k * l
        if (!offsetTarget.isNaN()) offsetTarget -= k * l
    }

    /** 帯のずれを、動かせる範囲に収めた値（setOffsetNow と同じ。2.2.13：離した時の速さの計測に使う）。 */
    fun clampedOffset(v: Float) = clampOffset(v)

    // ---- 寄せの動き（2.2.13・実験。M-14 離した後の寄せ／M-15 タップの寄せ） ----
    // A（settleMode 0）は 2.2.12 までと同じ（毎コマ残りの 14/s ずつ寄せる）。B〜D はバネ（質量 1、k と ζ は Prefs.SETTLE_*）。
    // バネは帯のずれ（offset＝描画の値）だけを動かし、窓の位置には触れない。積分は解析解（コマの間隔は MAX_FRAME_S まで）。
    // 起動するアプリは離した時に決まっている（015）。見た目の行き過ぎで隣が中心に来て見えないよう、目標の先の側は
    // SPRING_OVER_KNEE から SPRING_OVER_MAX（step に対する割合）へなめらかに頭打ちにする（バネの状態はそのまま）

    /** 寄せの動き（Prefs.SETTLE_A〜D）。触れた時に DockService が設定から入れる。 */
    var settleMode = 0
    /** バネの状態：目標からのずれ（頭打ちにする前）と速さ（px/s）。 */
    private var springX = 0f
    private var springV = 0f
    /** 目標の手前の側（動き出した側）の符号と、両側の頭打ちの膝・上限（px）。 */
    private var springSide = 1f
    private var kneeNear = 0f
    private var limitNear = 0f
    private var kneeFar = 0f
    private var limitFar = 0f
    /** バネを最後に進めた時刻。バネは自分の時計で進める（描き直しが止まっていた間の分を最初のコマで飛ばさない）。 */
    private var springAt = 0L
    /** 寄せの途中で指が触れて止めた（離した時に、なぞり・タップが寄せ先を決めていなければ近い方へ寄せる）。 */
    private var caught = false
    /** 寄せの途中で触れて止めている所か。 */
    val isCaught get() = caught

    private val spring get() = settleMode != Prefs.SETTLE_A

    fun setOffsetNow(v: Float) {
        offset = clampOffset(v)
        offsetTarget = Float.NaN
        springV = 0f
        caught = false
        invalidate()
    }

    fun setCenterNow(i: Int) = setOffsetNow(i * step)

    /** i 番目を中心へ寄せる。バネの時は、いま動いている速さを引き継ぐ（止まっていれば初速 0。M-15）。 */
    fun scrollTo(i: Int) = settleTo(i, if (spring) shownVelocity() else 0f)

    /** i 番目を中心へ寄せる。v は帯のずれの初速（px/s。離した瞬間の実測。M-14）。A では使わない。 */
    fun settleTo(i: Int, v: Float) {
        caught = false
        // ループの時は、i 番目の写しのうち、いまの帯のずれにいちばん近い所へ寄せる（遠回りしない）
        val t = if (looping) i * step + Math.round((offset - i * step) / lap) * lap else clampOffset(i * step)
        if (!spring) {
            offsetTarget = t
            invalidate()
            return
        }
        startSpring(t, offset - t, v)
    }

    fun snap() = scrollTo(centerIndex)

    /** 寄せの途中で触れた時、その場で止める（2.2.13・バネの時だけ。A は今まで通り止めない）。 */
    fun catchScroll() {
        if (!spring || offsetTarget.isNaN()) return
        offsetTarget = Float.NaN
        springV = 0f
        caught = true
    }

    /** 止めたまま、なぞりもタップの寄せも始まらずに指が離れた時：近い方へ寄せる。 */
    fun releaseCatch() {
        if (caught && offsetTarget.isNaN()) snap()
        caught = false
    }

    private fun startSpring(target: Float, d: Float, v: Float) {
        offsetTarget = target
        springAt = SystemClock.uptimeMillis()
        springX = d
        springV = v
        // 手前の側は今のずれまでそのまま（動き出しで跳ばない）、それより外は上限まで。先の側は膝から頭打ち
        springSide = if (d != 0f) Math.signum(d) else if (v != 0f) -Math.signum(v) else 1f
        kneeNear = abs(d)
        limitNear = max(kneeNear + 0.02f * step, SPRING_NEAR_MAX * step)
        kneeFar = SPRING_OVER_KNEE * step
        limitFar = SPRING_OVER_MAX * step
        invalidate()
    }

    private fun sat(x: Float): Float {
        val near = x * springSide >= 0f
        val knee = if (near) kneeNear else kneeFar
        val lim = if (near) limitNear else limitFar
        val a = abs(x)
        if (a <= knee || lim <= knee) return x
        return Math.signum(x) * (knee + (lim - knee) * kotlin.math.tanh((a - knee) / (lim - knee)))
    }

    private fun satSlope(x: Float): Float {
        val near = x * springSide >= 0f
        val knee = if (near) kneeNear else kneeFar
        val lim = if (near) limitNear else limitFar
        val a = abs(x)
        if (a <= knee || lim <= knee) return 1f
        val th = kotlin.math.tanh((a - knee) / (lim - knee))
        return 1f - th * th
    }

    /** 見えている帯の速さ（px/s）。 */
    private fun shownVelocity(): Float = if (offsetTarget.isNaN()) 0f else springV * satSlope(springX)

    /** バネを dt 秒進める（解析解。減衰比 1 未満と 1 ちょうど）。 */
    private fun stepSpring(dt: Float) {
        val k = Prefs.settleStiffness(settleMode)
        val z = Prefs.settleDamping(settleMode)
        val w = kotlin.math.sqrt(k)
        val x0 = springX
        val v0 = springV
        val e = kotlin.math.exp(-z * w * dt)
        if (z >= 1f) {
            val c = v0 + w * x0
            springX = e * (x0 + c * dt)
            springV = e * (v0 - w * c * dt)
        } else {
            val wd = w * kotlin.math.sqrt(1f - z * z)
            val cs = cos(wd * dt)
            val sn = sin(wd * dt)
            val bb = (v0 + z * w * x0) / wd
            springX = e * (x0 * cs + bb * sn)
            springV = e * (v0 * cs - (x0 * wd + z * w * bb) * sn)
        }
    }

    /** i 番目の芯の上の位置。 */
    fun itemS(i: Int): Float {
        ensure()
        return if (carousel) nearS(strip / 2f + i * step - offset, strip / 2f) else endInset + cellW * (i + 0.5f)
    }

    /** ループの時、芯の上の位置 s0 の写し（1 周ずつずらした所）のうち、near にいちばん近い物。ループでなければ s0 のまま。 */
    private fun nearS(s0: Float, near: Float): Float = if (!looping) s0 else s0 - Math.round((s0 - near) / lap) * lap

    /** i 番目の芯の上の位置（ループの時は s にいちばん近い写し）。 */
    private fun itemSNear(i: Int, s: Float): Float = if (looping) nearS(strip / 2f + i * step - offset, s) else itemS(i)

    /** 画面の点を、真ん中の点から見た手元の座標にして芯へ落とす（out[0] = s, out[1] = n）。 */
    fun projectRaw(rawX: Float, rawY: Float, out: FloatArray) {
        ensure()
        toLocal(rawX - ax, rawY - ay, tmp2)
        track.project(tmp2[0], tmp2[1], out)
    }

    /**
     * (s) にある項目（無ければ -1）。current を渡すと、その項目から少し外れても離さない（雨・手袋モード）。
     * v2.2.7（027）：芯に沿って選べる範囲は、タッチの有効範囲（帯の端の先の広がりまで）と同じ。等分の並びでは、その中なら
     * いちばん近いアプリ（v2.2.6 までは帯の端から間隔の 1.5 倍まで、かつ枠の幅の半分＋間隔まで）
     */
    fun itemAtS(s: Float, current: Int = -1): Int {
        ensure()
        if (items.isEmpty() || s < reachS0() || s > reachS1()) return -1
        if (glove && current in items.indices) {
            val keep = (if (carousel) step else cellW) * 0.5f + GLOVE_HYSTERESIS_DP * dp
            if (abs(s - itemSNear(current, s)) <= keep) return current
        }
        var best = -1
        var bestD = Float.MAX_VALUE
        for (i in items.indices) {
            val d = abs(s - itemSNear(i, s))
            if (d < bestD) { bestD = d; best = i }
        }
        if (!carousel) return best
        var reach = step * 0.6f
        if (glove) reach *= 1.3f
        return if (bestD <= reach) best else -1
    }

    /**
     * 帯の上下（指の余裕込み）に入っているか。雨・手袋モードは広く。
     * v2.2.2（010）：余裕は設定の「タッチの有効範囲」（開いた側はそのまま、壁の側は半分）。
     * v2.2.1 までは開いた側にボタンの大きさ×0.7、壁の側に×0.3 で固定だった（縦置きで指が離れていても選ばれる、の指摘）
     */
    fun inBandN(n: Float, extraPx: Float = 0f): Boolean {
        val k = if (glove) 1.6f else 1f
        return n <= bandH / 2f + touchReachPx * k + extraPx && n >= -(bandH / 2f + touchReachPx * 0.5f * k + extraPx)
    }

    // ---- タッチの有効範囲（v2.2.7・027） ----

    /** 有効範囲の広がり（px）。設定の値。雨・手袋モードは 1.6 倍（inBandN と同じ）。 */
    private val reachPx get() = touchReachPx * (if (glove) 1.6f else 1f)

    /**
     * 芯に沿った有効範囲（s の下限・上限）。帯の両端の丸の先から、さらに有効範囲の広がりの分まで。
     * 開いた側・壁の側の広がりは inBandN。この 2 つで「指をバーの上と見なす所」を決める（判定にも、見せる帯にも同じ数を使う）。
     */
    private fun reachS0() = -(pad + reachPx)
    private fun reachS1() = track.length + pad + reachPx

    /** 画面の点がタッチの有効範囲の中か（触れ始めの判定。v2.2.7・027）。 */
    fun inReach(rawX: Float, rawY: Float): Boolean {
        projectRaw(rawX, rawY, tmp)
        return tmp[0] >= reachS0() && tmp[0] <= reachS1() && inBandN(tmp[1])
    }

    /** 有効範囲が外枠（bounds）から外へ広がる最大の量（px）。窓をこの分だけ広げる。 */
    fun reachMargin(reach: Float = reachPx): Float = reach

    /** 有効範囲を見せるか（設定の「タッチの有効範囲」を開いている間だけ。v2.2.7・027）。触れる所は変えない（見せるだけ）。 */
    var showReach = false
        set(v) { if (field != v) { field = v; invalidate() } }
    private val reachPath = Path()
    private val reachLocal = Path()
    private val reachFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(70, 255, 200, 40) }
    private val reachEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.argb(230, 255, 200, 40)
    }

    /**
     * 有効範囲の形（画面の向き、真ん中の点が原点）。芯を細かく見て、開いた側へ「帯の太さの半分＋広がり」、壁の側へ
     * 「帯の太さの半分＋広がりの半分」の所を結ぶ（inBandN・inReach と同じ数）。曲げ・壁での折れにも沿う。
     */
    /**
     * 芯の点 (px, py) から法線の向きへ want だけ離した所が、芯へ投影しても同じ距離（判定と同じ数）になるか確かめ、
     * ならなければ（深い曲げの内側で、曲げの中心を越える時）なる所まで詰める。描く縁が折り返さないように。
     */
    private fun reachOffset(px: Float, py: Float, nx: Float, ny: Float, want: Float): Float {
        fun ok(o: Float): Boolean {
            track.project(px + nx * o, py + ny * o, tmp2)
            return abs(tmp2[1] - o) <= 1.5f * dp
        }
        if (ok(want)) return want
        var lo = 0f
        var hi = want
        repeat(8) {
            val mid = (lo + hi) / 2f
            if (ok(mid)) lo = mid else hi = mid
        }
        return lo
    }

    private fun buildReach() {
        reachLocal.reset()
        val m = 64
        val s0 = reachS0()
        val s1 = reachS1()
        val outer = bandH / 2f + reachPx
        val inner = -(bandH / 2f + reachPx * 0.5f)
        val xs = FloatArray((m + 1) * 2)
        val ys = FloatArray((m + 1) * 2)
        for (k in 0..m) {
            val s = s0 + (s1 - s0) * k / m
            track.point(s, tmp)
            val a = track.angle(s)
            var nx = sin(a)
            var ny = -cos(a)
            // 開いた側（n が正）の向きを、芯への投影で確かめてそろえる
            track.project(tmp[0] + nx, tmp[1] + ny, tmp2)
            if (tmp2[1] < 0f) { nx = -nx; ny = -ny }
            val px = tmp[0]
            val py = tmp[1]
            val o = reachOffset(px, py, nx, ny, outer)
            val i = reachOffset(px, py, nx, ny, inner)
            xs[k] = px + nx * o; ys[k] = py + ny * o
            xs[2 * m + 1 - k] = px + nx * i; ys[2 * m + 1 - k] = py + ny * i
        }
        reachLocal.moveTo(xs[0], ys[0])
        for (k in 1 until xs.size) reachLocal.lineTo(xs[k], ys[k])
        reachLocal.close()
        reachLocal.transform(orientMatrix, reachPath)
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

    // ---- アイコンの収まり（v2.2.7・024） ----

    /** 帯の通り道の始まりと終わり（芯の上の s）。帯はこの間を太さの分ふくらませ、両端を丸くした形。 */
    private var bandS0 = 0f
    private var bandS1 = 0f
    /** 等分して並べる時、両端で内側へ寄せる量（芯の長さ方向、px）。 */
    private var endInset = 0f
    private val fitP = FloatArray(2)
    private val fitC = FloatArray(2)

    /**
     * 等分して並べる時の両端の寄せ（endInset）を決める。帯の端は丸いので、等分の枠の真ん中に置くと、端のアイコンの角が
     * 丸い端の外へ出る（ボタンを大きくするほど出る。v2.2.6 までの 024 の見切れ）。まっすぐな帯として、端のアイコンの角の丸が
     * 丸い端の内側に収まる所まで、並べる範囲を内側へ寄せる。曲げで傾いた所・折れた所の収まりは、描く時に fitSize で見る。
     */
    private fun layoutEnds() {
        endInset = 0f
        val n = items.size
        if (n < 2 || (layoutLock ?: carouselRaw())) return // 1 個だけの時は真ん中に置くので寄せない
        val limit = strip / (2f * n)
        repeat(4) {
            val want = min(buttonPx, (strip - 2 * endInset) / n - gapPx)
            val need = bandS0 + capDepth(want)
            endInset = ((need - strip / (2f * n)) / (1f - 1f / n)).coerceIn(0f, limit)
        }
    }

    /** 大きさ size のアイコンの中心を、帯の丸い端の中心から何 px 内側に置けば、角の丸が端の内側に収まるか（まっすぐな帯）。 */
    private fun capDepth(size: Float): Float = capDepthOf(size, bandH / 2f, FIT_MARGIN_DP * dp)

    /** 手元の点 (x, y) が帯の内側か（帯の縁から margin だけ内側まで）。 */
    private fun insideBand(x: Float, y: Float, margin: Float): Boolean {
        val lim = bandH / 2f - margin
        if (bandS1 <= bandS0) {
            track.point(track.length / 2f, fitP)
            return kotlin.math.hypot(x - fitP[0], y - fitP[1]) <= lim
        }
        track.project(x, y, fitP)
        val s = fitP[0]
        if (s in bandS0..bandS1) return abs(fitP[1]) <= lim
        track.point(s.coerceIn(bandS0, bandS1), fitP)
        return kotlin.math.hypot(x - fitP[0], y - fitP[1]) <= lim
    }

    /**
     * 芯の s に置いた大きさ size のアイコンが帯の内側に収まるか。アイコンは回さないので、手元の座標でも軸にそろった
     * 角の丸い四角として見る（角の丸は ICON_CORNER。端末のアイコンの形が丸でも四角寄りでも切れないよう、四角寄りに見る）。
     */
    private fun iconFits(s: Float, size: Float): Boolean {
        track.point(s, fitC)
        val cx = fitC[0]
        val cy = fitC[1]
        val r = size / 2f
        val rc = r * ICON_CORNER
        val k = r - rc
        val m = FIT_MARGIN_DP * dp
        for (q in 0 until 4) {
            val sx = if (q == 0 || q == 3) -1f else 1f
            val sy = if (q < 2) -1f else 1f
            for (a in CORNER_COS.indices) {
                if (!insideBand(cx + sx * (k + rc * CORNER_COS[a]), cy + sy * (k + rc * CORNER_SIN[a]), m)) return false
            }
        }
        return true
    }

    /** 芯の s に置けるアイコンの大きさ（want を上限に、帯の内側に収まる大きさ）。 */
    private fun fitSize(s: Float, want: Float): Float {
        if (want <= 0f || iconFits(s, want)) return want
        var lo = 0f
        var hi = want
        repeat(7) {
            val mid = (lo + hi) / 2f
            if (iconFits(s, mid)) lo = mid else hi = mid
        }
        return lo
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

    // ---- 窓を変える間の隠し（v2.2.5・020） ----

    /** 0 以外の間は隠す。この時刻（uptimeMillis）から revealMs かけて戻す。 */
    private var revealAt = 0L
    private var revealMs = 1L

    /**
     * 窓の大きさ・位置を変える間だけ隠し、settleMs 待ってから fadeMs で戻す。
     * 戻す動きは onDraw の中で時刻から決める（指を動かし続けている間も、描くたびに必ず進む）。
     */
    fun hideWhileWindowChanges(settleMs: Long, fadeMs: Long) {
        revealAt = SystemClock.uptimeMillis() + settleMs
        revealMs = max(1L, fadeMs)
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
        // v2.2.7（027）：有効範囲を見せる見本は、その広がりの分も入れる
        val extra = if (showReach) 2 * reachPx else 0f
        val natural = (box.width() + 24 * dp + extra).roundToInt()
        val w = when {
            previewNatural && MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY -> MeasureSpec.getSize(widthMeasureSpec)
            previewNatural -> natural
            else -> MeasureSpec.getSize(widthMeasureSpec)
        }
        // 高さを決められた時（設定画面の固定の枠）はそれに従い、真ん中に描く（v2.2.1）
        val natH = (box.height() + 16 * dp + extra).roundToInt()
        val h = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) MeasureSpec.getSize(heightMeasureSpec) else natH
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        val dt = if (lastFrame == 0L) 0.016f else ((now - lastFrame).coerceIn(0, 50)) / 1000f
        lastFrame = now
        var animating = false
        // v2.2.7（B・C）：並びの移りと、編集の見た目の出かた。窓を変える間の隠し（revealAt）の後から始める
        val hidden = revealAt != 0L && now < revealAt
        // 進みは描いたコマごとに数え、1 コマで進むのは 1/30 秒まで（窓を足す間などに描画が止まっても、途中を飛ばさない）
        val adv = min(dt, MAX_FRAME_S) / (TRANSITION_MS / 1000f)
        if (transAt != 0L) {
            if (!hidden) transT += adv
            transE = smooth(transT.coerceIn(0f, 1f))
            if (transT >= 1f) { transAt = 0L; transE = 1f; fromW = Float.NaN }
            animating = true
            dirty = true
        }
        if (stickAt != 0L) {
            if (!hidden) stickT += min(dt, MAX_FRAME_S) / (STICK_MS / 1000f)
            stickE = smooth(stickT.coerceIn(0f, 1f))
            if (stickT >= 1f) { stickAt = 0L; stickE = 1f }
            animating = true
            dirty = true
        }
        val editTarget = if (editing) 1f else 0f
        if (editT != editTarget && !hidden) {
            editT = if (editTarget > editT) min(editTarget, editT + adv) else editTarget
            animating = true
        }
        ensure()

        for (i in hl.indices) {
            val target = if (i == selected) 1f else 0f
            if (editing) {
                // v2.2.4（014）：編集中の白い光は、切り替えずに一定の速さで広げる（消す方は速く）
                if (hl[i] != target) {
                    hl[i] = if (target > hl[i]) min(target, hl[i] + dt / EDIT_SPREAD_IN_S) else max(target, hl[i] - dt / EDIT_SPREAD_OUT_S)
                    animating = true
                }
            } else if (abs(hl[i] - target) > 0.01f) {
                hl[i] += (target - hl[i]) * min(1f, dt * 18f)
                animating = true
            } else hl[i] = target
        }
        if (!offsetTarget.isNaN() && spring) {
            // 2.2.13（実験 B〜D）：バネ。止まったら（ずれ 0.25px 未満・速さ 4px/s 未満）目標に置いてコマの計算をやめる
            stepSpring(((now - springAt).coerceIn(0L, 1000L) / 1000f).coerceAtMost(MAX_FRAME_S))
            springAt = now
            if (abs(springX) < 0.25f && abs(springV) < 4f) {
                offset = offsetTarget; offsetTarget = Float.NaN; springX = 0f; springV = 0f
                wrapOffset()
            } else offset = offsetTarget + sat(springX)
            animating = true
        } else if (!offsetTarget.isNaN()) {
            offset += (offsetTarget - offset) * min(1f, dt * 14f)
            if (abs(offsetTarget - offset) < 0.5f) { offset = offsetTarget; offsetTarget = Float.NaN; wrapOffset() }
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
            if (previewTouch) { ax = tx; ay = ty }
        } else {
            getLocationOnScreen(loc)
            tx = ax + glideX - loc[0]
            ty = ay + glideY - loc[1]
        }
        // 窓を変える間の隠し：待つ間は描かず、そのあと全体を薄い所から戻す
        var reveal = 1f
        if (revealAt != 0L) {
            reveal = ((now - revealAt).toFloat() / revealMs).coerceIn(0f, 1f)
            if (reveal >= 1f) revealAt = 0L else animating = true
            if (reveal <= 0f) { reportGlass(0f); postInvalidateOnAnimation(); return }
        }
        drawReveal = reveal
        val layer = if (reveal < 1f) canvas.saveLayerAlpha(null, (reveal * 255).toInt()) else -1
        // 2.2.26（057）：受け皿の上でもバーは指に付いたまま動くので、光っている間（指が丸の上）は丸をバーの上に描く
        receptacle?.let { if (!preview && !receptacleHot) drawReceptacle(canvas, it, loc) }
        drawTx = tx
        drawTy = ty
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
        receptacle?.let { if (!preview && receptacleHot) drawReceptacle(canvas, it, loc) }
        if (layer >= 0) canvas.restoreToCount(layer)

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
        if (showReach && !editing) {
            // v2.2.7（027）：タッチの有効範囲。帯の下に半透明の黄色で敷き、縁を点線で
            buildReach()
            canvas.drawPath(reachPath, reachFill)
            reachEdge.strokeWidth = 1.5f * dp
            reachEdge.pathEffect = DashPathEffect(floatArrayOf(6 * dp, 4 * dp), 0f)
            canvas.drawPath(reachPath, reachEdge)
        }
        if (glass) drawGlass(canvas, a, mul) else canvas.drawPath(bandFillS, bandPaint)
        if (grabbed) {
            // v2.2.4（014）：掴んだ合図の縁も白（青く囲わない）
            strokePaint.color = Color.argb(235, 255, 255, 255)
            strokePaint.strokeWidth = 3 * dp
            canvas.drawPath(bandFillS, strokePaint)
        }

        // 枠形編集の取っ手（丸いつまみ。どの向きにも引ける）。両端は長さと端の曲げ、中心は中心の持ち上げ
        if (editing && editT > 0.01f) {
            // v2.2.7（B）：編集に入る瞬間は、小さく薄い所から TRANSITION_MS で出す
            val e = smooth(editT)
            val hr = handleR * (0.5f + 0.5f * e)
            for (side in HANDLES) {
                handleCenter(side, tmp)
                // v2.2.4（014）：掴んでいる取っ手は青ではなく明るい灰色
                fillPaint.color = if (activeHandle == side) Color.argb(245, 120, 130, 150) else Color.argb(240, 60, 70, 90)
                fillPaint.alpha = (fillPaint.alpha * e).toInt()
                canvas.drawCircle(tmp[0], tmp[1], hr, fillPaint)
                strokePaint.color = Color.argb((200 * e).toInt(), 255, 255, 255)
                strokePaint.strokeWidth = 1.5f * dp
                canvas.drawCircle(tmp[0], tmp[1], hr, strokePaint)
                val g = (hr * 1.2f).roundToInt()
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
        fun place(i: Int, s: Float, grow: Float = 1f, fromSz: Float = Float.NaN) {
            lastS[i] = Float.NaN
            if (s < -step * 2 || s > strip + step * 2) return
            track.point(s, tmp2)
            toScreen(tmp2[0], tmp2[1], tmp)
            val cx = tmp[0]
            val cy = tmp[1]
            var alpha = if (outside || locked) 110 else 255
            var size: Float
            if (carousel) {
                val d = abs(s - strip / 2f) / step
                val t = smooth(max(0f, 1f - d))
                size = buttonPx * 0.6f + (min(buttonPx + pad, h - 2 * dp) - buttonPx * 0.6f) * t
                if (d > 1.6f) alpha = (alpha * (1f - min(1f, (d - 1.6f) / 1.4f))).toInt()
            } else {
                size = min(fit * (1f + 0.18f * hl.getOrElse(i) { 0f }), h - 2 * dp)
            }
            // v2.2.7（024・D）：帯の縁（丸い端・曲げて傾いた所・壁で折れた所）に掛からない大きさまで縮める。
            // カルーセルで端へ流れていく物は、縮みながら薄くなって消える（縁で切れて見えない）
            // 並びの移りの途中（B・C）：大きさも前の大きさから移す。新しく出た物は小さい所から
            if (!fromSz.isNaN() && fromSz > 0f) size = fromSz + (size - fromSz) * transE
            if (grow < 1f) { size *= grow; alpha = (alpha * grow).toInt() }
            val want = size
            size = fitSize(s, want)
            if (size < want * 0.75f) alpha = (alpha * max(0f, (size / want - 0.45f) / 0.3f)).toInt()
            if (alpha <= 0 || size < 2f) return
            lastS[i] = s
            lastSize[i] = size
            if (i == dragIndex) alpha = 70
            alpha = (alpha * mul).toInt()
            drawItem(canvas, i, items[i], cx, cy, size, alpha, now)
        }
        val moving = transAt != 0L
        if (looping && !moving) {
            // 2.2.22（040）：ループ表示。見える範囲（place の外は描かない）に入る写しを全部描く（アイテムが少ない時は、
            // 同じアイテムが両側に見えることがある。回っている輪の見え方のまま）
            val l = lap
            for (i in items.indices) {
                val s0 = strip / 2f + i * step - offset
                var k = Math.ceil(((-step * 2 - s0) / l).toDouble()).toInt()
                var drawn = Float.NaN
                var drawnSize = 0f
                while (s0 + k * l <= strip + step * 2) {
                    place(i, s0 + k * l)
                    if (!lastS[i].isNaN()) { drawn = lastS[i]; drawnSize = lastSize[i] }
                    k++
                }
                lastS[i] = drawn
                if (!drawn.isNaN()) lastSize[i] = drawnSize
            }
        } else for (i in items.indices) {
            val s = itemS(i)
            val from = fromS.getOrElse(i) { Float.NaN }
            if (!moving) { place(i, s); continue }
            if (from.isNaN()) {
                // 新しく出た物（＋の空き枠など）：その場で小さい所から出す
                place(i, s, transE)
            } else place(i, from + (s - from) * transE, 1f, fromSize.getOrElse(i) { 0f })
        }
        canvas.restore()

        // 2.2.16（045）：移動の掴み点。掴んでいる間は明るく（2.2.19・048：帯の真ん中の背骨側、小さく。2.2.20・049：帯に半分埋まる）
        if (editing && editT > 0.01f && items.isNotEmpty() && dragIndex < 0) {
            val e = smooth(editT)
            val gr = gripR * (0.5f + 0.5f * e)
            gripCenter(tmp)
            val on = activeHandle == HANDLE_MOVE
            fillPaint.color = if (on) Color.argb((215 * e).toInt(), 120, 130, 150) else Color.argb((150 * e).toInt(), 40, 46, 60)
            canvas.drawCircle(tmp[0], tmp[1], gr, fillPaint)
            strokePaint.color = Color.argb((210 * e).toInt(), 255, 255, 255)
            strokePaint.strokeWidth = 1.5f * dp
            canvas.drawCircle(tmp[0], tmp[1], gr, strokePaint)
            // 掴む所の印：2 列 × 3 段の点（両端の取っ手の矢印と見分けられるように）
            fillPaint.color = Color.argb((235 * e).toInt(), 255, 255, 255)
            for (cx in -1..1 step 2) for (cy in -1..1) canvas.drawCircle(tmp[0] + cx * gr * 0.2f, tmp[1] + cy * gr * 0.34f, max(gr * 0.11f, 0.9f * dp), fillPaint)
            // 2.2.19（048）：掴み点は壁ぎわに来るので、その当たりだけを端の「戻る」ジェスチャーから外す（外さないと、
            // 壁ぎわの掴み点に触れた時に戻るの操作になって掴めない）。2.2.20（049）：当たりの円を囲む四角
            val hr = gripHitR
            val l = tmp[0] - hr
            val t = tmp[1] - hr
            val r = tmp[0] + hr
            val bt = tmp[1] + hr
            gripExcl.set((l + drawTx).roundToInt(), (t + drawTy).roundToInt(), (r + drawTx).roundToInt(), (bt + drawTy).roundToInt())
            if (gripExcl != gripExclSet && android.os.Build.VERSION.SDK_INT >= 29) {
                gripExclSet.set(gripExcl)
                systemGestureExclusionRects = listOf(Rect(gripExcl))
            }
        } else if (!gripExclSet.isEmpty && android.os.Build.VERSION.SDK_INT >= 29) {
            gripExclSet.setEmpty()
            systemGestureExclusionRects = emptyList()
        }

        if (locked) {
            track.point(sMid(), tmp2)
            toScreen(tmp2[0], tmp2[1], tmp)
            val g = (h * 0.62f).roundToInt()
            lockGlyph.setBounds((tmp[0] - g / 2).roundToInt(), (tmp[1] - g / 2).roundToInt(), (tmp[0] + g / 2).roundToInt(), (tmp[1] + g / 2).roundToInt())
            lockGlyph.draw(canvas)
        }
    }

    /**
     * 2.2.33（068）：ガラス版の帯。iPhone のウィジェットのすりガラスにならい、
     * - 塗り：選んだ色を、べた塗りの GLASS_TINT の濃さで（「背景の濃さ」の目盛りはそのまま効く）
     * - 上から差す淡い光：帯の上側を白く少し明るく、下へ向かって消える
     * - 縁：濃い線ではなく、細い白い光の線（上ほど明るい）。帯の内側に引く
     * 後ろのぼかしは窓の外（GlassBackdrop）。ぼかせない端末・ぼかしを止めている間も、この 3 つだけで見えるようにしてある
     */
    private fun drawGlass(canvas: Canvas, a: Int, mul: Float) {
        bandPaint.alpha = (a * GLASS_TINT).toInt()
        canvas.drawPath(bandFillS, bandPaint)
        bandFillS.computeBounds(glassBox, true)
        if (glassTop != glassBox.top || glassBottom != glassBox.bottom) {
            glassTop = glassBox.top
            glassBottom = glassBox.bottom
            val mid = glassTop + (glassBottom - glassTop) * 0.6f
            glassSheen.shader = LinearGradient(0f, glassTop, 0f, mid, Color.argb(255, 255, 255, 255), Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP)
            glassRim.shader = LinearGradient(0f, glassTop, 0f, glassBottom, Color.argb(255, 255, 255, 255), Color.argb(110, 255, 255, 255), Shader.TileMode.CLAMP)
        }
        glassSheen.alpha = (GLASS_SHEEN_ALPHA * mul).toInt()
        canvas.drawPath(bandFillS, glassSheen)
        canvas.save()
        canvas.clipPath(bandFillS)
        glassRim.alpha = (GLASS_RIM_ALPHA * mul).toInt()
        glassRim.strokeWidth = GLASS_RIM_DP * dp * 2 // 半分は帯の外（切る）なので、内側に GLASS_RIM_DP
        canvas.drawPath(bandFillS, glassRim)
        canvas.restore()
        reportGlass(mul * drawReveal)
    }

    private fun reportGlass(level: Float) {
        if (!glass || preview) return
        if (abs(level - glassLevel) < 0.02f && !(level != glassLevel && (level <= 0f || level >= 1f))) return
        glassLevel = level
        onGlassLevel?.invoke(level)
    }

    /** ガラス版の後ろのぼかしの濃さ（0〜1）。まだ描いていなければ 1。 */
    val glassShown get() = if (glassLevel < 0f) 1f else glassLevel

    /**
     * 2.2.33（068）：後ろをぼかす範囲（画面の座標）。帯がまっすぐな時だけ true（窓の背景ぼかしは角の丸い長方形しか
     * 切り抜けないので、曲げた帯・壁で折った帯では帯の外までぼけてしまう。その時は塗りと光の縁だけ）。
     */
    fun glassRect(out: RectF): Boolean {
        ensure()
        bandFillS.computeBounds(out, true)
        if (out.isEmpty || min(out.width(), out.height()) > bandH + 1.5f) return false
        out.offset(ax, ay)
        return true
    }

    private val glassBox = RectF()
    private var glassTop = Float.NaN
    private var glassBottom = Float.NaN
    private val glassSheen = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glassRim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }

    /** 編集の受け皿：移動中だけ。指が乗ると色が変わって大きくなる。 */
    private fun drawReceptacle(canvas: Canvas, r: RectF, loc: IntArray) {
        val cx = r.centerX() - loc[0]
        val cy = r.centerY() - loc[1]
        val rad = r.width() / 2f * (if (receptacleHot) 1.15f else 1f)
        fillPaint.color = if (receptacleHot) Color.argb(250, 30, 170, 100) else Color.argb(235, 30, 34, 44)
        canvas.drawCircle(cx, cy, rad, fillPaint)
        // v2.2.7（①）：点線は水色ではなく白（編集中の合図は白にそろえる）。上に乗った時は今まで通り緑に白の実線
        strokePaint.color = if (receptacleHot) Color.WHITE else Color.argb(230, 255, 255, 255)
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
            // v2.2.4（014・017）：青い地・青い枠は描かない。押している物だけ、白い形がアイコンの縁から広がる。
            // 最終形（on = 1）は v2.2.2 の「選んでいる」の形のまま（白い光の輪＋白い角丸の地＋白い縁）
            val on = if (i == dragIndex) 0f else glow
            if (on > 0.004f) {
                val e = smooth(on) // 出だしも終わりもそっと（徐々に広がる）
                val r = size * (0.5f + 0.45f * e)
                glowPaint.shader = RadialGradient(cx, cy, r,
                    intArrayOf(Color.argb((235 * e * alpha / 255f).toInt(), 255, 255, 255), Color.argb(0, 255, 255, 255)),
                    floatArrayOf(0.55f, 1f), Shader.TileMode.CLAMP)
                canvas.drawCircle(cx, cy, r, glowPaint)
                val s = size * (0.86f + 0.26f * e)
                rect.set(cx - s / 2f, cy - s / 2f, cx + s / 2f, cy + s / 2f)
                fillPaint.color = Color.argb((255 * e * alpha / 255f).toInt(), 255, 255, 255)
                canvas.drawRoundRect(rect, s * 0.28f, s * 0.28f, fillPaint)
                strokePaint.color = Color.argb((230 * e * alpha / 255f).toInt(), 255, 255, 255)
                strokePaint.strokeWidth = 3f * dp * e
                canvas.drawRoundRect(rect, s * 0.28f, s * 0.28f, strokePaint)
            }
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
                    // v2.2.7（B）：編集に入る時の縮みは、出かた（editT）に合わせてなめらかに
                    val half = size / 2f * (1f - 0.14f * smooth(editT))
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
                // v2.2.4（017）：編集中の空き枠も白の点線（編集中の画面に青い縁を出さない）。編集の外（1 つも無い時）は今まで通り
                val rgb = if (editing) Color.WHITE else Color.rgb(120, 220, 255)
                fillPaint.color = Color.argb((40 + 50 * pulse).toInt() * alpha / 255 / (if (editing) 2 else 1), Color.red(rgb), Color.green(rgb), Color.blue(rgb))
                rect.set(l, t, l + s, t + s)
                canvas.drawRoundRect(rect, s * 0.26f, s * 0.26f, fillPaint)
                strokePaint.color = Color.argb(a * (if (editing) 200 else 255) / 255, Color.red(rgb), Color.green(rgb), Color.blue(rgb))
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

    /** i 番目の白い光の広がり（0〜1）。持ち上げたアイコン（DragIconView）を同じ所から続けるため。 */
    fun spreadOf(i: Int): Float = hl.getOrElse(i) { 0f }

    companion object {
        const val MIN_ICON_DP = 28
        /** 2.2.33（068）：ガラス版の塗りの濃さ（べた塗りの何倍か）・上の光・縁の光の濃さ（0〜255）・縁の太さ（dp）。 */
        private const val GLASS_TINT = 0.55f
        private const val GLASS_SHEEN_ALPHA = 60
        private const val GLASS_RIM_ALPHA = 170
        private const val GLASS_RIM_DP = 1.2f
        /** アイコンの角の丸（四角の半分の大きさに対する割合）。0 で真四角、1 で丸。収まりは四角寄りで見る（v2.2.7・024）。 */
        private const val ICON_CORNER = 0.4f
        /** アイコンと帯の縁の間に必ず残す余白（dp）。 */
        private const val FIT_MARGIN_DP = 1.5f
        private val CORNER_COS = floatArrayOf(1f, 0.7071f, 0f)
        private val CORNER_SIN = floatArrayOf(0f, 0.7071f, 1f)

        /**
         * 大きさ size のアイコンの中心を、帯の丸い端の中心から何 px 内側に置けば、角の丸が端の内側に収まるか（まっすぐな帯、
         * 太さの半分 halfH、縁との余白 margin）。負なら端の中心より外に置いても収まる。
         */
        fun capDepthOf(size: Float, halfH: Float, margin: Float): Float {
            val r = size / 2f
            val rc = r * ICON_CORNER
            val k = r - rc
            val room = halfH - margin - rc
            if (room <= k) return k
            return k - kotlin.math.sqrt(room * room - k * k)
        }
        private const val GLOVE_HYSTERESIS_DP = 10
        private const val BUMP_MS = 380f
        /**
         * 壁に吸い付いた時に押し当てる深さの既定（dp。v2.2.4・018）。v2.2.6（023）：曲げた帯は、この深さの分だけ壁に
         * 沿って折れる。壁へさらに押し込んで離すと、その深さを覚える（Prefs.pressXDp・pressBDp）。
         * v2.2.8：角で一緒に付いた壁（縦置きの下、横置きの左右）だけに使う。沿う壁は FOLD_SNAP・foldAlong
         */
        const val PRESS_DP = 8f
        /**
         * 沿う壁（縦置きは左右、横置きは下）に吸着した時に、帯の長さのうち壁に沿わせる割合の最小（v2.2.8・030）。
         * 押し込まずに離して吸着した時はこの割合。押し込んで離した時は、離した時の割合（Prefs.foldPct）を覚える。
         */
        const val FOLD_SNAP = 0.5f
        /** 縦置きは左右、横置きは下が「沿う壁」。 */
        fun alongWalls(orient: Int) = if (orient == ORIENT_H) Prefs.SNAP_BOTTOM else Prefs.SNAP_LEFT or Prefs.SNAP_RIGHT
        /** 押し当てた芯を折る時に、押し当てる前の芯を何本の線に分けて見るか。 */
        private const val FOLD_SAMPLES = 96
        /** 端の持ち上げの上限（芯の横幅に対する割合）。 */
        const val MAX_LIFT = 0.7f
        val ACCENT = Color.rgb(90, 200, 255)
        /** 編集中の白い光が広がりきるまで／消えるまで（秒。v2.2.4・014）。 */
        private const val EDIT_SPREAD_IN_S = 0.30f
        private const val EDIT_SPREAD_OUT_S = 0.12f
        /** 並びの移り・編集の見た目の出かたの長さ（ms。v2.2.7・B・C）。 */
        private const val TRANSITION_MS = 150f
        /** 2.2.18（046）：離して吸着した時に、触れた所から壁へ貼り付けていく時間。 */
        private const val STICK_MS = 220f
        /** 2.2.18（047）：移動の掴み点と帯の縁・真ん中の丸との間（dp）。 */
        /** 2.2.19（048）：掴み点の見た目の半径と当たりの半径（dp）。 */
        private const val GRIP_R_DP = 8f
        private const val GRIP_HIT_DP = 12f
        /** 2.2.18（046）：壁にいちばん近い点と同じと見なす差（dp）。 */
        private const val TIE_DP = 1.5f
        private const val MAX_FRAME_S = 1f / 30f
        /** 2.2.13（実験）：バネの見た目の行き過ぎの頭打ち（step に対する割合）。手前の側の上限・先の側の膝と上限。 */
        private const val SPRING_NEAR_MAX = 0.48f
        private const val SPRING_OVER_KNEE = 0.30f
        private const val SPRING_OVER_MAX = 0.45f

        const val ORIENT_H = 0
        const val ORIENT_VL = 1
        const val ORIENT_VR = 2

        const val HANDLE_LEFT = -1
        const val HANDLE_RIGHT = 1
        const val HANDLE_MID = 2
        /** 2.2.16（045）：移動の掴み点（取っ手の並び HANDLES には入れない。activeHandle で掴んでいる間を示すだけ）。 */
        const val HANDLE_MOVE = 3
        private val HANDLES = intArrayOf(HANDLE_LEFT, HANDLE_MID, HANDLE_RIGHT)

        /** 登録数 n をボタンの大きさのまま並べるのに要る帯の幅（自動の長さ）。 */
        fun neededWidth(n: Int, buttonPx: Float, gapPx: Float, dp: Float): Float =
            6 * dp * 2 + max(1, n) * (buttonPx + gapPx) + (if (n > 1) 2 * endExtra(buttonPx, gapPx, dp) else 0f)

        /**
         * v2.2.7（024）：端のアイコンを丸い端の内側に収めるため、帯の両端に足す長さ（px）。等分の枠の真ん中は丸い端の中心から
         * 間隔の半分だけ内側なので、それで足りない分（ボタンが大きく間隔が狭い時）。
         */
        fun endExtra(buttonPx: Float, gapPx: Float, dp: Float): Float =
            max(0f, capDepthOf(buttonPx, buttonPx / 2f + 6 * dp, FIT_MARGIN_DP * dp) - gapPx / 2f)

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
    /** v2.2.4（014）：白い光の広がりの始まり（バーの上で広がり始めていた分から続ける）。 */
    var spreadFrom = 0f
        set(v) { field = v; spreadAt = SystemClock.uptimeMillis() }
    private var spreadAt = SystemClock.uptimeMillis()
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
        // 白い光：何もない所から最終形へ広がる（バーの上で始まっていればその続きから）
        val sp = min(1f, spreadFrom + (SystemClock.uptimeMillis() - spreadAt) / 1000f / SPREAD_S)
        if (sp < 1f) animating = true
        val e = sp * sp * (3 - 2 * sp)
        canvas.save()
        canvas.rotate(tilt, c, c)
        canvas.scale(scale, scale, c, c)
        if (e > 0.004f) {
            val gr = c * (0.55f + 0.45f * e)
            glow.shader = RadialGradient(
                c, c, gr, intArrayOf(Color.argb((200 * e).toInt(), 255, 255, 255), Color.argb(0, 255, 255, 255)),
                floatArrayOf(0.55f, 1f), Shader.TileMode.CLAMP
            )
            canvas.drawCircle(c, c, gr, glow)
        }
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
        private const val SPREAD_S = 0.30f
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
        // v2.2.7（①）：手がかりの一言は水色ではなく白。白だけでは目立たないので、太字のまま字を 1 段上げる（12.5 → 13.5dp）
        text.textSize = (if (tip.isNotEmpty()) 13.5f else 11.5f) * dp
        text.color = if (tip.isNotEmpty()) Color.WHITE else Color.argb(220, 255, 255, 255)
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
