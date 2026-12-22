package io.github.okayokay312.tracedock

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibratorManager
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * 設定（C：作り替え）。位置・長さ・曲げはバーを直接触って決めるので、ここには「触って決められない物」だけを置く。
 * どの項目もアイコンと見本で分かるようにし、文字の羅列にしない。
 *
 * v2.2.2（012）：階層を 1 段だけ設けた。入口の画面に 3 つの分類を並べ、押すとその分類の画面（同じ Activity、EXTRA_PAGE）。
 * 2.2.22（051）：分類は「何を決めるか」で分け、項目名は「何が変わるか」を書く（数値の仕組み・内部の言葉は出さない）。
 * - バーの見た目（目で見て決める物）：ボタンの大きさと間隔・枠の色・使っていない時（薄くするまでと薄さ）・位置と形
 * - 操作の感覚（指で触って決める物）：起動と合図／流れる並びの手触り（感度・倍率・寄る動き・タップ寄せ 038・ループ 040）／触れる範囲
 * - 安全と管理（アプリの扱い）：運転中ロック・言語・更新の確認・困った時（初期設定・なぞりの記録・不具合の報告）・このアプリについて
 * 値はどれも同じ設定のキーのまま（移し替えは無い。なぞりの倍率も実験版の "exp_gain" のまま）。
 */
class SettingsActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var kit: Kit
    private lateinit var col: LinearLayout

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Lang.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        kit = Kit(this)
        val scroll = ScrollView(this).apply { setBackgroundColor(Ui.BG) }
        col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(kit.px(16f), kit.px(10f), kit.px(16f), kit.px(28f))
        }
        scroll.addView(col)
        if (previewMode) {
            // 2.2.34（056）：題とバーは上に固定し、下の調整リストだけをスクロールする
            val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Ui.BG) }
            // 2.2.36（070）：全体を 1 枚の枠に入れ、その上に大きなプレビューの吹き出しを重ねる（触れない。本物の吹き出しと同じ絵）
            val stage = FrameLayout(this).apply { setBackgroundColor(Ui.BG) }
            applySystemBarPadding(stage)
            stage.addView(root, FrameLayout.LayoutParams(-1, -1))
            this.stage = stage
            fixed = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(Ui.BG)
                elevation = 4 * resources.displayMetrics.density
                setPadding(kit.px(16f), kit.px(10f), kit.px(16f), kit.px(4f))
            }
            root.addView(fixed, LinearLayout.LayoutParams(-1, -2))
            root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
            setContentView(stage)
        } else {
            applySystemBarPadding(scroll)
            setContentView(scroll)
        }
        build()
    }

    /**
     * 2.2.34（056）：プレビューモード。設定の新しい入口（ホームの「使い方」と「設定」の間）。上に本物と同じ描き方・同じ設定のバーを
     * 固定し（指で試せる。PreviewTouch）、下に全部の調整項目を並べてスクロールする。項目は設定画面と同じ組み立て・同じ Prefs
     * （どちらで変えても同じ値）。各カードの見本の代わりに、上の固定のバーがその場で変わる。設定画面はそのまま残す。
     */
    private val previewMode get() = intent.getStringExtra(EXTRA_PAGE) == PAGE_PREVIEW
    /** プレビューモードの上の固定の欄（題・バー・下の 1 行）。 */
    private lateinit var fixed: LinearLayout
    /** プレビューモードの画面全体の枠（大きなプレビューの吹き出しを重ねる所）。 */
    private var stage: FrameLayout? = null

    private fun build() {
        col.removeAllViews()
        slots.clear()
        pinnedTouch?.release()
        pinnedBox = null
        pinnedBar = null
        pinnedStatus = null
        pinnedCancel = null
        hidePinnedBubble()
        previewHeight = measurePreviewHeight()
        takeLengthBase()
        val head = if (previewMode) fixed.also { it.removeAllViews() } else col
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(kit.icon(Glyph.Kind.CHEVRON, Ui.TEXT, null, 26f).apply {
            rotation = 180f
            background = Ui.pressable(Color.TRANSPARENT, 20 * resources.displayMetrics.density)
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(kit.px(40f), kit.px(40f)))
        val page = intent.getStringExtra(EXTRA_PAGE)
        val title = when (page) {
            PAGE_LOOKS -> R.string.set_cat_looks
            PAGE_FEEL -> R.string.set_cat_feel
            PAGE_OTHER -> R.string.set_cat_other
            PAGE_TRACE -> R.string.trace_title
            PAGE_PREVIEW -> R.string.preview_title
            else -> R.string.settings_title
        }
        top.addView(kit.text(getString(title), 24f, Ui.TEXT, bold = true).apply { setPadding(kit.px(6f), 0, 0, 0) },
            LinearLayout.LayoutParams(0, -2, 1f))
        head.addView(top)

        when (page) {
            PAGE_LOOKS -> { looks(); shape() }
            PAGE_FEEL -> { launchFeel(); carouselFeel(); touchRange() }
            PAGE_TRACE -> traceLog()
            PAGE_OTHER -> { safety(); language(); update(); help(); about() }
            PAGE_PREVIEW -> {
                pinnedPanel()
                col.addView(kit.text(getString(R.string.pv_lead), 12.5f, Ui.SUB).apply { setPadding(kit.px(4f), kit.px(2f), kit.px(4f), kit.px(2f)) })
                group(R.string.set_cat_looks); looks(); shape()
                group(R.string.set_cat_feel); launchFeel(); carouselFeel(); touchRange()
                // 2.2.36（072）：バーの見え方・手触りに効かない「安全と管理（運転中のロック）」と「言語」は設定画面だけに置く
                // 2.2.37（074）：「更新」もプレビューに置かない（設定画面の「安全と管理」には残す）
                group(R.string.set_cat_other); more()
            }
            else -> categories()
        }
        updatePreview()
    }

    /** 入口の画面：3 つの分類（押すとその分類の画面へ）。 */
    private fun categories() {
        col.addView(View(this), LinearLayout.LayoutParams(-1, kit.px(10f)))
        val cats = listOf(
            Triple(PAGE_LOOKS, Glyph.Kind.PALETTE, R.string.set_cat_looks to R.string.set_cat_looks_sub),
            Triple(PAGE_FEEL, Glyph.Kind.HAND, R.string.set_cat_feel to R.string.set_cat_feel_sub),
            Triple(PAGE_OTHER, Glyph.Kind.GEAR, R.string.set_cat_other to R.string.set_cat_other_sub),
        )
        for ((page, kind, t) in cats) {
            val card = kit.card(8f)
            card.addView(kit.row(kind, Ui.ACCENT, getString(t.first), getString(t.second)) {
                startActivity(Intent(this, SettingsActivity::class.java).putExtra(EXTRA_PAGE, page))
            })
            col.addView(card, kit.cardLp())
        }
    }

    override fun onRestart() {
        super.onRestart()
        // 言語を変えて戻った時など、分類の名前を今の言語で出し直す
        if (intent.getStringExtra(EXTRA_PAGE).let { it == null || it == PAGE_TRACE || it == PAGE_PREVIEW }) build()
    }

    // ---- 起動と合図（2.2.22・051：起動のタイミング・振動・大きなプレビュー） ----

    private fun launchFeel() {
        col.addView(kit.section(getString(R.string.set_sec_operation)))
        val card = kit.card(14f)
        card.addView(kit.text(getString(R.string.set_timing), 15f, Ui.TEXT, bold = true).apply { setPadding(kit.px(4f), 0, 0, kit.px(8f)) })
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val opts = listOf(
            Triple(Glyph.Kind.RELEASE, R.string.set_timing_release, R.string.set_timing_release_sub),
            Triple(Glyph.Kind.PASS, R.string.set_timing_pass, R.string.set_timing_pass_sub),
        )
        val cells = mutableListOf<LinearLayout>()
        fun paint() {
            cells.forEachIndexed { i, c ->
                val on = (i == 1) == prefs.launchOnPass
                c.background = Ui.pressable(if (on) Ui.ACCENT_SOFT else Color.WHITE, 16 * resources.displayMetrics.density,
                    if (on) Ui.ACCENT else Ui.LINE, (if (on) 2f else 1f) * resources.displayMetrics.density)
            }
        }
        opts.forEachIndexed { i, (k, t, s) ->
            val c = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(kit.px(10f), kit.px(12f), kit.px(10f), kit.px(12f))
                addView(kit.icon(k, Ui.ACCENT, null, 48f))
                addView(kit.text(getString(t), 15f, Ui.TEXT, bold = true).apply { gravity = Gravity.CENTER; setPadding(0, kit.px(6f), 0, kit.px(2f)) })
                addView(kit.text(getString(s), 12f, Ui.SUB).apply { gravity = Gravity.CENTER })
                setOnClickListener { prefs.launchOnPass = i == 1; paint(); refreshDock() }
            }
            cells += c
            row.addView(c, LinearLayout.LayoutParams(0, -1, 1f).apply { setMargins(kit.px(3f), 0, kit.px(3f), 0) })
        }
        paint()
        card.addView(row)
        card.addView(kit.text(getString(R.string.set_timing_note), 12f, Ui.SUB).apply { setPadding(kit.px(4f), kit.px(8f), 0, kit.px(10f)) })

        // 振動（なし・弱・強）。選ぶとその強さで 1 回鳴らす
        card.addView(kit.row(Glyph.Kind.VIBRATE, Ui.ACCENT, getString(R.string.set_vibrate), getString(R.string.set_vibrate_sub)))
        card.addView(kit.segmented(
            listOf(null to getString(R.string.vib_off), null to getString(R.string.vib_light), null to getString(R.string.vib_strong)),
            prefs.vibLevel
        ) { i ->
            prefs.vibLevel = i
            if (i > 0) tryVibrate(i)
        }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(kit.px(4f), 0, kit.px(4f), kit.px(8f)) })
        card.addView(kit.divider())
        card.addView(kit.row(Glyph.Kind.PREVIEW, Ui.ACCENT, getString(R.string.set_preview), getString(R.string.set_preview_sub),
            kit.switch(prefs.bigPreview) { prefs.bigPreview = it }))
        col.addView(card, kit.cardLp())
    }

    // ---- 流れる並びの手触り（2.2.22・051：感度 036・倍率 043・寄る動き・タップ寄せ 038・ループ 040） ----
    // どれもアプリが帯に並びきらず、帯が横に流れる並び（カルーセル）の時だけ効く。本物のバーは触れるたびに設定を読むので、
    // 感度・倍率・寄る動き・タップ寄せは知らせが要らない。ループは描き方が変わるので、切り替えたらバーを組み直す

    private fun carouselFeel() {
        col.addView(kit.section(getString(R.string.feel_sec_carousel)))
        val card = kit.card(14f)
        card.addView(kit.text(getString(R.string.feel_carousel_note), 12.5f, Ui.SUB).apply { setPadding(kit.px(4f), 0, kit.px(4f), kit.px(8f)) })
        // なぞりの感度（v2.2.9・036）：目盛りは SWIPE_PCT_STEP 刻み
        val st = Prefs.SWIPE_PCT_STEP
        card.addView(kit.slider(Glyph.Kind.SWIPE, getString(R.string.set_swipe), Prefs.SWIPE_PCT_MIN / st, Prefs.SWIPE_PCT_MAX / st,
            prefs.swipePct / st, { getString(R.string.set_swipe_value, it * st) }, null, { prefs.swipePct = it * st }) {})
        card.addView(kit.text(getString(R.string.set_swipe_note, Prefs.SWIPE_PCT_DEFAULT), 12.5f, Ui.SUB).apply {
            setPadding(kit.px(4f), 0, kit.px(4f), kit.px(8f))
        })
        card.addView(kit.divider())
        // なぞりの倍率（2.2.17・043 の実験を 2.2.22 で正式に）。感度と掛け算になる
        card.addView(kit.row(Glyph.Kind.LENGTH, Ui.ACCENT, getString(R.string.set_gain), getString(R.string.set_gain_sub)))
        card.addView(kit.segmented(
            Prefs.GAINS.map { null to getString(R.string.set_gain_value, it) },
            prefs.swipeGain
        ) { i -> prefs.swipeGain = i }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(kit.px(4f), 0, kit.px(4f), kit.px(8f)) })
        card.addView(kit.divider())
        // 中心へ寄る動き（2.2.13 の実験の 4 候補を 2.2.15 で正式な設定に）。性格を名前で選ぶ（数値は出さない）
        card.addView(kit.row(Glyph.Kind.MAGNET, Ui.ACCENT, getString(R.string.settle_section), getString(R.string.settle_sub)))
        card.addView(kit.segmented(
            listOf(null to getString(R.string.settle_a), null to getString(R.string.settle_b),
                null to getString(R.string.settle_c), null to getString(R.string.settle_d)),
            prefs.settleMode
        ) { i -> prefs.settleMode = i }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(kit.px(4f), 0, kit.px(4f), kit.px(8f)) })
        card.addView(kit.text(getString(R.string.settle_note), 12f, Ui.SUB).apply { setPadding(kit.px(4f), 0, kit.px(4f), kit.px(8f)) })
        card.addView(kit.divider())
        // タップ寄せ（038）：既定 ON
        card.addView(kit.row(Glyph.Kind.HAND, Ui.ACCENT, getString(R.string.set_tap_settle), getString(R.string.set_tap_settle_sub),
            kit.switch(prefs.tapSettle) { prefs.tapSettle = it }))
        card.addView(kit.divider())
        // ループ表示（040）：既定 OFF
        card.addView(kit.row(Glyph.Kind.RESET, Ui.ACCENT, getString(R.string.set_loop), getString(R.string.set_loop_sub),
            kit.switch(prefs.loopView) { prefs.loopView = it; pinnedBar?.loop = it; refreshDock() }))
        col.addView(card, kit.cardLp())
    }

    // ---- 触れる範囲（タッチの有効範囲 010・027、雨・手袋モード） ----

    private fun touchRange() {
        col.addView(kit.section(getString(R.string.feel_sec_touch)))
        val card = kit.card(14f)
        // タッチの有効範囲（v2.2.2・010）：帯の縁から外へ何 dp まで、指をボタンの上と見なすか
        // v2.2.7（027）：有効範囲を黄色の帯で見せる。目盛りを動かすと、その場で帯の広がりが変わる。
        // v2.2.8（025）：設定画面では本物のバーを隠すので、帯はいつも目盛りの下の見本の周りに出す
        card.addView(kit.slider(Glyph.Kind.HAND, getString(R.string.set_reach), Prefs.TOUCH_REACH_MIN, Prefs.TOUCH_REACH_MAX, prefs.touchReachDp,
            { getString(R.string.set_reach_value, it) }, null, { prefs.touchReachDp = it; updateReachSample() }) { refreshDock() })
        card.addView(kit.text(getString(R.string.set_reach_note, Prefs.TOUCH_REACH_DEFAULT), 12.5f, Ui.SUB).apply {
            setPadding(kit.px(4f), 0, kit.px(4f), kit.px(8f))
        })
        if (!previewMode) reachSample(card)
        card.addView(kit.divider())
        card.addView(kit.row(Glyph.Kind.GLOVE, Color.rgb(40, 140, 210), getString(R.string.set_glove), getString(R.string.set_glove_sub),
            kit.switch(prefs.glove) { prefs.glove = it; updateReachSample(); refreshDock() }))
        if (TileAdder.supported()) {
            card.addView(kit.text(getString(R.string.set_glove_tile), 13f, Ui.ACCENT, bold = true).apply {
                setPadding(kit.px(58f), 0, 0, kit.px(8f))
                setOnClickListener { TileAdder.request(this@SettingsActivity, glove = true) { ok -> if (ok) Toast.makeText(this@SettingsActivity, R.string.tile_added, Toast.LENGTH_SHORT).show() } }
            })
        }
        col.addView(card, kit.cardLp())
    }

    // ---- タッチの有効範囲の見本（v2.2.7・027。v2.2.8・025 から、バーが動いている時も） ----

    private var reachSampleView: BarView? = null

    private fun reachSample(card: LinearLayout) {
        val d = resources.displayMetrics.density
        // v2.2.9（037）：上の見本と同じ横一直線（有効範囲の広がりも、まっすぐな帯の上下で見るのがいちばん分かりやすい）
        val v = Previews.bar(this, prefs.slots.filterNotNull(), prefs, straight = true, count = sampleCount)
        val maxReach = Prefs.TOUCH_REACH_MAX * d * 1.6f
        // 有効範囲がいちばん広い時でも見本の枠に収まるよう、帯の長さを縮めておく
        val w = minOf(v.bandLength, resources.displayMetrics.widthPixels - 80 * d - 2 * maxReach)
        v.configure(w, 0f, 0f)
        v.glove = prefs.glove
        v.showReach = true
        // 枠の高さは、いちばん広い有効範囲で決めて固定する（目盛りを動かしても画面が動かない。002）
        v.touchReachPx = Prefs.TOUCH_REACH_MAX * d
        v.glove = true
        val u = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        v.measure(u, u)
        val h = v.measuredHeight
        v.glove = prefs.glove
        v.touchReachPx = prefs.touchReachDp * d
        reachSampleView = v
        card.addView(v, LinearLayout.LayoutParams(-1, h).apply { setMargins(0, 0, 0, kit.px(8f)) })
    }

    private fun updateReachSample() {
        pinnedBar?.let { b ->
            // プレビューモード：上のバーの周りに、少しの間だけ有効範囲の帯を出す
            b.touchReachPx = prefs.touchReachDp * resources.displayMetrics.density
            b.glove = prefs.glove
            b.showReach = true
            b.invalidate()
            handler.removeCallbacks(hideReach)
            handler.postDelayed(hideReach, REACH_SHOW_MS)
        }
        val v = reachSampleView ?: return
        v.touchReachPx = prefs.touchReachDp * resources.displayMetrics.density
        v.glove = prefs.glove
        v.invalidate()
    }

    // ---- なぞりの記録（v2.2.5・021。2.2.22 から入口は「困った時」） ----

    /** 直近の記録（新しい順）。失敗の直後に画面写しで共有できるよう、1 件を 1 枚の札にまとめる。 */
    private fun traceLog() {
        col.addView(kit.text(getString(R.string.trace_note), 13f, Ui.SUB).apply { setPadding(kit.px(4f), kit.px(8f), kit.px(4f), kit.px(10f)) })
        val list = TraceLog.read(this)
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(kit.text(if (list.isEmpty()) getString(R.string.trace_empty) else getString(R.string.trace_count, list.size), 13.5f, Ui.SUB, bold = true)
            .apply { setPadding(kit.px(4f), 0, 0, 0) }, LinearLayout.LayoutParams(0, -2, 1f))
        if (list.isNotEmpty()) head.addView(kit.text(getString(R.string.trace_clear), 13.5f, Ui.DANGER, bold = true).apply {
            setPadding(kit.px(10f), kit.px(8f), kit.px(6f), kit.px(8f))
            setOnClickListener { TraceLog.clear(this@SettingsActivity); build() }
        })
        col.addView(head, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = kit.px(8f) })
        val date = java.text.SimpleDateFormat("MM/dd HH:mm:ss.SSS", java.util.Locale.ROOT)
        for (e in list) {
            val card = kit.card(12f)
            val (label, color) = traceResult(e.result)
            val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            top.addView(kit.text(label, 15f, color, bold = true), LinearLayout.LayoutParams(0, -2, 1f))
            top.addView(kit.text(date.format(java.util.Date(e.time)), 12.5f, Ui.SUB))
            card.addView(top)
            val lines = mutableListOf<String>()
            val tb = listOfNotNull(
                e.bubble.takeIf { it.isNotEmpty() }?.let { getString(R.string.tr_bubble) + "：" + it },
                e.target.takeIf { it.isNotEmpty() }?.let { getString(R.string.tr_target) + "：" + it },
            )
            if (tb.isNotEmpty()) lines += tb.joinToString(" → ")
            lines += getString(R.string.tr_release, e.x, e.y, e.bandOffsetDp, e.edgeDp, e.liftShiftDp)
            val layout = mutableListOf(when (e.orient) { "vl" -> getString(R.string.tr_vl); "vr" -> getString(R.string.tr_vr); else -> getString(R.string.tr_h) })
            if (e.snap == 0) layout += getString(R.string.tr_snap_none) else {
                if (e.snap and Prefs.SNAP_LEFT != 0) layout += getString(R.string.tr_snap_l)
                if (e.snap and Prefs.SNAP_RIGHT != 0) layout += getString(R.string.tr_snap_r)
                if (e.snap and Prefs.SNAP_BOTTOM != 0) layout += getString(R.string.tr_snap_b)
            }
            layout += getString(if (e.carousel) R.string.tr_carousel else R.string.tr_follow)
            lines += getString(R.string.tr_layout) + "：" + layout.joinToString(" ・ ")
            val timing = mutableListOf(getString(R.string.tr_timing, e.durMs, e.moves, e.idleMs))
            if (e.inBackZone) timing += getString(R.string.tr_back_zone)
            if (e.wentOutside) timing += getString(R.string.tr_went_out)
            if (e.pointers > 1) timing += getString(R.string.tr_fingers, e.pointers)
            if (e.note.isNotEmpty()) timing += e.note
            lines += timing.joinToString(" ・ ")
            card.addView(kit.text(lines.joinToString("\n"), 12.5f, Ui.TEXT).apply { setPadding(0, kit.px(4f), 0, 0) })
            // v2.2.7（028）：この記録を報告文へ入れて、報告の画面を開く
            card.addView(kit.text(getString(R.string.trace_to_report), 13.5f, Ui.ACCENT, bold = true).apply {
                setPadding(0, kit.px(8f), kit.px(10f), kit.px(2f))
                setOnClickListener {
                    startActivity(Intent(this@SettingsActivity, ReportActivity::class.java).putExtra(ReportActivity.EXTRA_TRACE_TIME, e.time))
                }
            })
            col.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = kit.px(8f) })
        }
    }

    private fun traceResult(r: String): Pair<String, Int> = when (r) {
        TraceLog.LAUNCH -> getString(R.string.tr_launch) to Ui.OK
        TraceLog.TAP -> getString(R.string.tr_tap) to Ui.OK
        TraceLog.PASSED -> getString(R.string.tr_passed) to Ui.OK
        TraceLog.LAUNCH_FAIL -> getString(R.string.tr_launch_fail) to Ui.DANGER
        TraceLog.OUTSIDE -> getString(R.string.tr_outside) to Ui.WARN
        TraceLog.CANCEL -> getString(R.string.tr_cancel) to Ui.DANGER
        TraceLog.NO_TARGET -> getString(R.string.tr_no_target) to Ui.WARN
        TraceLog.TAP_SHORT -> getString(R.string.tr_tap_short) to Ui.SUB
        TraceLog.TAP_CENTER -> getString(R.string.tr_tap_center) to Ui.SUB
        TraceLog.GRAB -> getString(R.string.tr_grab) to Ui.SUB
        TraceLog.INTERRUPT -> getString(R.string.tr_interrupt) to Ui.DANGER
        else -> r to Ui.SUB
    }

    private fun tryVibrate(level: Int) {
        try {
            val vib = if (Build.VERSION.SDK_INT >= 31) getSystemService(VibratorManager::class.java).defaultVibrator
            else @Suppress("DEPRECATION") getSystemService(VIBRATOR_SERVICE) as android.os.Vibrator
            Haptics.play(vib, level, 1)
        } catch (_: Exception) {}
    }

    // ---- プレビューモードの固定のバー（2.2.34・056） ----
    //
    // 本物と同じ描き方・同じ設定（登録したアプリ・長さ・曲げ・色・ガラス・濃さ・薄くする動き・触れる範囲）で描き、指で試せる。
    // 下に吸着して帯が壁に沿っている時は、本物も帯がまっすぐになるので、まっすぐに描く。向きは画面の上の欄に収めるため横で見せる。
    // 欄の高さは画面を開いた時に決めて固定する（大きさの目盛りを動かしても、指の下のリストがずれないように）。

    private var pinnedBox: FrameLayout? = null
    private var pinnedBar: BarView? = null
    private var pinnedStatus: TextView? = null
    private var pinnedTouch: PreviewTouch? = null
    private var pinnedHeight = 0
    private val hideReach = Runnable { pinnedBar?.let { it.showReach = false; it.invalidate() } }

    private fun pinnedPanel() {
        val d = resources.displayMetrics.density
        val box = FrameLayout(this).apply {
            background = Backdrop(d)
            clipToOutline = true
            outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
        }
        pinnedHeight = measurePinnedHeight()
        fixed.addView(box, LinearLayout.LayoutParams(-1, pinnedHeight).apply { topMargin = kit.px(6f) })
        pinnedBox = box
        // 下の 1 行：2.2.35（069）からは、どのアプリを選んでも・試した結果に関わらず、いつも同じ 1 文だけ（アプリ名は出さない）。高さは固定
        val status = kit.text(getString(R.string.pv_hint), 13f, Ui.SUB).apply {
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(kit.px(4f), 0, kit.px(4f), 0)
        }
        fixed.addView(status, LinearLayout.LayoutParams(-1, kit.px(STATUS_DP)))
        pinnedStatus = status
        // 2.2.36（069 の続き）：帯の外で離した時（キャンセル）だけ、案内文とは別のこの行に知らせを出す。他の知らせは出さない。
        // 行の高さは空の時も取っておく（出たり消えたりで下のリストが動かないように）
        val cancel = kit.text("", 13f, Ui.DANGER, bold = true).apply {
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 1
            setPadding(kit.px(4f), 0, kit.px(4f), 0)
        }
        fixed.addView(cancel, LinearLayout.LayoutParams(-1, kit.px(CANCEL_DP)))
        pinnedCancel = cancel
        pinnedTouch = PreviewTouch(this, prefs) { onPreviewStatus(it) }
        updatePinned()
    }

    private var pinnedCancel: TextView? = null
    private val clearCancel = Runnable { pinnedCancel?.text = "" }

    /** 上のバーを触った知らせ。案内文の 1 行は変えない（069）。キャンセルの行（069 の続き）と大きなプレビュー（070）だけ。 */
    private fun onPreviewStatus(st: PreviewTouch.Status) {
        when (st) {
            is PreviewTouch.Status.Began -> { handler.removeCallbacks(clearCancel); pinnedCancel?.text = "" }
            is PreviewTouch.Status.Selecting -> pinnedBubble(st)
            is PreviewTouch.Status.Canceled -> pinnedCancel?.let { t ->
                fitOneLine(t, getString(R.string.pv_cancel), 13f, 10f)
                handler.removeCallbacks(clearCancel)
                handler.postDelayed(clearCancel, CANCEL_SHOW_MS)
            }
            is PreviewTouch.Status.Ended -> hidePinnedBubble()
            is PreviewTouch.Status.Result -> {}
        }
    }

    /** 1 行に収まるよう、字を minSp まで小さくして入れる。 */
    private fun fitOneLine(t: TextView, s: String, sp: Float, minSp: Float) {
        val w = t.width - t.paddingLeft - t.paddingRight
        var size = sp
        t.textSize = size
        while (w > 0 && size > minSp && t.paint.measureText(s) > w) { size -= 0.5f; t.textSize = size }
        t.text = s
    }

    // ---- 大きなプレビュー（2.2.36・070）：本物（DockService.showBubble・updateBubble）と同じ決め方・同じ絵 ----

    private var pinnedBubbleView: PreviewBubbleView? = null
    private val bandBox = android.graphics.RectF()

    private fun pinnedBubble(st: PreviewTouch.Status.Selecting) {
        if (!prefs.bigPreview) { hidePinnedBubble(); return }
        val v = pinnedBubbleView ?: showPinnedBubble() ?: return
        val item = st.item
        if (item == null || item.kind != BarView.Kind.APP) {
            if (st.outside && v.icon != null) v.cancelLabel = getString(R.string.bubble_cancel)
            else v.visibility = View.INVISIBLE
            return
        }
        v.cancelLabel = null
        v.icon = if (item.pkg == Toggles.BRIGHTNESS) Brightness.icon(Brightness.next(this).takeIf { Brightness.canWrite(this) }, !Brightness.canWrite(this))
        else item.icon?.constantState?.newDrawable()?.mutate() ?: item.icon
        v.label = pinnedTouch?.labelOf(item) ?: ""
        v.visibility = View.VISIBLE
    }

    /**
     * 吹き出しを上のバーの上に置く。本物と同じ大きさ（BUBBLE_W_DP×BUBBLE_H_DP）がバーの上に入らない時は、入るまで縮める
     * （BUBBLE_MIN_SCALE まで）。それでも入らない時は、本物と同じくバーの下に出す。
     */
    private fun showPinnedBubble(): PreviewBubbleView? {
        val st = stage ?: return null
        val b = pinnedBar ?: return null
        val d = resources.displayMetrics.density
        b.bounds(bandBox)
        val sl = IntArray(2).also { st.getLocationInWindow(it) }
        val bl = IntArray(2).also { b.getLocationInWindow(it) }
        val left0 = bl[0] - sl[0] - st.paddingLeft
        val top0 = bl[1] - sl[1] - st.paddingTop
        val bandTop = top0 + b.height / 2f - bandBox.height() / 2f
        val bandBottom = top0 + b.height / 2f + bandBox.height() / 2f
        val gap = BUBBLE_GAP_DP * d
        val scale = ((bandTop - gap) / (BUBBLE_H_DP * d)).coerceAtMost(1f)
        val above = scale >= BUBBLE_MIN_SCALE
        val k = if (above) scale else 1f
        val w = (BUBBLE_W_DP * d * k).toInt()
        val h = (BUBBLE_H_DP * d * k).toInt()
        val y = if (above) (bandTop - gap - h).toInt() else (bandBottom + gap).toInt()
        val x = (left0 + b.width / 2f - w / 2f).toInt().coerceIn(0, maxOf(0, st.width - st.paddingLeft - st.paddingRight - w))
        val v = PreviewBubbleView(this).apply { visibility = View.INVISIBLE }
        st.addView(v, FrameLayout.LayoutParams(w, h).apply { leftMargin = x; topMargin = y })
        pinnedBubbleView = v
        return v
    }

    private fun hidePinnedBubble() {
        pinnedBubbleView?.let { stage?.removeView(it) }
        pinnedBubbleView = null
    }

    private fun pinnedStraight() =
        prefs.snapEdge and BarView.alongWalls(if (prefs.vertical) BarView.ORIENT_VL else BarView.ORIENT_H) != 0

    /** 欄の中で使える帯の長さ（px）。 */
    private fun pinnedRoom(): Float {
        val d = resources.displayMetrics.density
        return resources.displayMetrics.widthPixels - fixed.paddingLeft - fixed.paddingRight - 24 * d
    }

    /** 上のバーを今の設定で描き直す（流れる並びの位置はそのまま）。 */
    private fun updatePinned() {
        val box = pinnedBox ?: return
        val old = pinnedBar
        val d = resources.displayMetrics.density
        val v = Previews.bar(this, prefs.slots.filterNotNull(), prefs, natural = true, straight = pinnedStraight())
        val room = pinnedRoom()
        if (v.bandLength > room) v.configure(room, v.liftLeft, v.liftRight)
        v.previewTouch = true
        v.fadeLevelPct = prefs.fadeLevelPct
        v.touchReachPx = prefs.touchReachDp * d
        v.glove = prefs.glove
        v.loop = prefs.loopView
        v.showReach = old?.showReach == true
        v.faded = old?.faded == true
        if (old != null && old.items.size == v.items.size) v.setCenterNow(old.centerIndex.coerceAtLeast(0))
        v.setOnTouchListener(pinnedTouch)
        box.removeAllViews()
        box.addView(v, FrameLayout.LayoutParams(-1, -1))
        pinnedBar = v
    }

    /** 欄の高さ：大きさの目盛りの最大でも、今の長さ・曲げのバーと有効範囲の帯（2.2.36・073）が収まる高さ（画面の高さの PINNED_MAX_FRAC まで）。 */
    private fun measurePinnedHeight(): Int {
        val d = resources.displayMetrics.density
        val ids = prefs.slots.filterNotNull()
        val straight = pinnedStraight()
        var best = 0
        for (size in intArrayOf(prefs.buttonSizeDp, SIZE_MAX)) {
            val st = Share.Settings(ids, 0f, 0f, prefs.lengthDp, prefs.liftLDp, prefs.liftRDp, size, prefs.spacingDp, prefs.bgOpacityPct,
                0, false, false, false, color = prefs.bandColor)
            val v = Previews.bar(this, ids, null, st, natural = true, straight = straight)
            val room = resources.displayMetrics.widthPixels - kit.px(32f) - 24 * d
            if (v.bandLength > room) v.configure(room, v.liftLeft, v.liftRight)
            // 2.2.36（073）：大きさの目盛りの最大でも、有効範囲の帯（いちばん広い有効範囲・雨手袋）まで収まる高さにする
            v.showReach = true
            v.glove = true
            v.touchReachPx = Prefs.TOUCH_REACH_MAX * d
            val u = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            v.measure(u, u)
            best = maxOf(best, v.measuredHeight)
        }
        val cap = (resources.displayMetrics.heightPixels * PINNED_MAX_FRAC).toInt()
        return best.coerceIn(kit.px(72f), maxOf(kit.px(72f), cap))
    }

    /** プレビューモードのリストの大きな区切り（設定の入口の 3 分類の名前）。 */
    private fun group(title: Int) {
        col.addView(kit.text(getString(title), 18f, Ui.TEXT, bold = true).apply { setPadding(kit.px(4f), kit.px(14f), 0, 0) })
    }

    /** プレビューモードの最後：調整ではない物（困った時・このアプリについて）は設定へ。 */
    private fun more() {
        col.addView(View(this), LinearLayout.LayoutParams(-1, kit.px(8f)))
        val card = kit.card(8f)
        card.addView(kit.row(Glyph.Kind.GEAR, Ui.ACCENT, getString(R.string.settings_title), getString(R.string.pv_more_sub)) {
            startActivity(Intent(this, SettingsActivity::class.java))
        })
        col.addView(card, kit.cardLp())
    }

    // ---- 見た目（見本つき） ----
    //
    // v2.2：見本は本物と同じ長さ・同じ倍率で描く（縮めない）。間隔を広げると帯が伸び、枠に収まらなければ横にずらして見る。
    // 見本は「見た目」「枠の色」「使っていない時」の各カードの上に 1 つずつ置き、動かす目盛りと見本が同時に見えるようにした。
    // どの設定も、動かすと見本の絵が変わる（数値だけが変わる設定を残さない）。

    // v2.2.1：見本の枠とカードの大きさは固定し、変わるのは見本の中身だけにする（目盛りを動かしている指の下で、
    // 目盛りやカードがずれないように）。枠の高さは、大きさ・間隔の目盛りの端から端までで一番高くなる見本に合わせる。
    // 「横にずらすと端まで見られます」は消さずに見えなくするだけ（出たり消えたりで下の目盛りが動かないように）。

    private class PreviewSlot(val scroll: HorizontalScrollView, val note: TextView, val fade: Boolean) {
        var bar: BarView? = null
    }

    private val slots = mutableListOf<PreviewSlot>()
    private val handler = Handler(Looper.getMainLooper())
    private var fadeCaption: TextView? = null
    /** 薄さの目盛りを動かしている間は、見本を薄くした状態で見せる。 */
    private var showFaded = false
    private val fadeRun = Runnable { setPreviewFaded(true) }

    /** 見本の置き場：下にしま模様（濃さ・透け具合が分かるように）、その上に実寸の見本。はみ出したら横にずらせる。 */
    private fun previewSlot(card: LinearLayout, fade: Boolean = false) {
        val d = resources.displayMetrics.density
        val box = FrameLayout(this).apply {
            background = Backdrop(d)
            clipToOutline = true
            outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
            setPadding(0, kit.px(10f), 0, kit.px(10f))
        }
        val scroll = HorizontalScrollView(this).apply {
            isFillViewport = true
            isHorizontalScrollBarEnabled = true
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        box.addView(scroll, FrameLayout.LayoutParams(-1, previewHeight, Gravity.CENTER))
        // v2.2.9（037）：枠はカードの左右の余白まで広げる（決まった数のアイコンが、大きさ・間隔の最大でも収まるように。sampleCount）
        card.addView(box, LinearLayout.LayoutParams(-1, -2).apply { setMargins(-card.paddingLeft, 0, -card.paddingRight, 0) })
        val note = kit.text(getString(R.string.preview_overflow), 12f, Ui.SUB).apply {
            setPadding(kit.px(4f), kit.px(4f), kit.px(4f), 0)
            visibility = View.INVISIBLE
        }
        card.addView(note)
        slots += PreviewSlot(scroll, note, fade)
    }

    private fun updatePreview() {
        updatePinned()
        val ids = prefs.slots.filterNotNull()
        for (slot in slots) {
            val v = Previews.bar(this, ids, prefs, natural = true, straight = true, count = sampleCount)
            v.fadeLevelPct = prefs.fadeLevelPct
            slot.scroll.removeAllViews()
            slot.scroll.addView(v, FrameLayout.LayoutParams(-2, -1))
            slot.bar = v
            // はみ出したら、真ん中を見せて「横にずらせる」と書く
            slot.scroll.post {
                val over = v.width > slot.scroll.width + 1
                slot.note.visibility = if (over) View.VISIBLE else View.INVISIBLE
                if (over) slot.scroll.scrollTo((v.width - slot.scroll.width) / 2, 0)
            }
        }
        setPreviewFaded(showFaded)
        restartFade()
    }

    /** 見本の枠の高さ（px）。build と onResume で決め直す（目盛りを動かしている間は変えない）。 */
    private var previewHeight = 0

    /**
     * v2.2.9（037 の追記）：設定画面の見本に並べるアイコンの数。登録数や大きさ・間隔に関係なく、端末の画面幅だけで決まる。
     * 大きさ・間隔がどちらも最大の時でも見本の枠（画面幅から左右の余白を引いた幅）に収まる数で、SAMPLE_MAX 個を上限、
     * SAMPLE_MIN 個を下限とする（下限は間隔が見える最小の数。とても狭い画面でだけ、最大の組み合わせで枠をはみ出す）。
     * 長さはこの数にちょうどにするので、小さい・狭い組み合わせでも間がスカスカにならない。
     */
    private val sampleCount: Int by lazy {
        val d = resources.displayMetrics.density
        val boxW = resources.displayMetrics.widthPixels - col.paddingLeft - col.paddingRight
        var n = SAMPLE_MAX
        while (n > SAMPLE_MIN) {
            val need = BarView.neededWidth(n, SIZE_MAX * d, GAP_MAX * d, d) + 24 * d   // 24dp は見本の左右の余白（BarView.onMeasure）
            if (need <= boxW) break
            n--
        }
        n
    }

    /**
     * 大きさ・間隔の目盛りの端から端までで、一番高くなる見本の高さ。形は横一直線（v2.2.9・037）、アイコンは sampleCount 個で測る。
     */
    private fun measurePreviewHeight(): Int {
        val ids = prefs.slots.filterNotNull()
        var best = 0
        for (size in intArrayOf(SIZE_MIN, (SIZE_MIN + SIZE_MAX) / 2, SIZE_MAX)) for (gap in intArrayOf(GAP_MIN, GAP_MAX)) {
            val st = Share.Settings(ids, 0f, 0f, 0, 0, 0, size, gap, prefs.bgOpacityPct,
                0, false, false, false, color = prefs.bandColor)
            val v = Previews.bar(this, ids, null, st, natural = true, straight = true, count = sampleCount)
            val u = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            v.measure(u, u)
            best = maxOf(best, v.measuredHeight)
        }
        return best
    }

    override fun onPause() {
        super.onPause()
        DockService.screenHidden(this)
    }

    // v2.2.12（041）：ホームへ払って閉じた時に、onPause の後で待たずにバーを戻せるよう、最前面とフォーカスの出入りを知らせる
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        DockService.screenFocus(this, hasFocus)
    }

    @android.annotation.TargetApi(29)
    override fun onTopResumedActivityChanged(isTopResumedActivity: Boolean) {
        super.onTopResumedActivityChanged(isTopResumedActivity)
        DockService.screenTop(this, isTopResumedActivity)
    }

    override fun onResume() {
        super.onResume()
        DockService.screenShown(this)
        // バーの上で長さを変えて戻ってきた時だけ、枠の高さを合わせ直す
        takeLengthBase()
        val h = measurePreviewHeight()
        if (h != previewHeight) {
            previewHeight = h
            for (slot in slots) slot.scroll.layoutParams = slot.scroll.layoutParams.apply { height = h }
            updatePreview()
        }
        // プレビューモード：本物のバーで形を変えて戻ってきた時に、上のバーを合わせ直す
        pinnedBox?.let { box ->
            val ph = measurePinnedHeight()
            if (ph != pinnedHeight) { pinnedHeight = ph; box.layoutParams = box.layoutParams.apply { height = ph } }
            updatePinned()
        }
    }

    private fun setPreviewFaded(on: Boolean) {
        for (slot in slots) if (slot.fade) slot.bar?.faded = on
        pinnedBar?.faded = on
    }

    /** 触った：見本の濃さを戻し、設定の秒数で数え直す（本物と同じ動き）。 */
    private fun restartFade() {
        handler.removeCallbacks(fadeRun)
        if (!showFaded) setPreviewFaded(false)
        val sec = prefs.fadeSec
        if (sec > 0 && !showFaded) handler.postDelayed(fadeRun, sec * 1000L)
        fadeCaption?.text = if (sec > 0) getString(R.string.fade_caption_on, sec) else getString(R.string.fade_caption_off)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) restartFade()
        // プレビューモード：本物と同じく、指を離してから数え始める（長くなぞっている途中で薄くならない）
        if (previewMode && (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL)) restartFade()
        return super.dispatchTouchEvent(ev)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        pinnedTouch?.release()
        super.onDestroy()
    }

    /**
     * 自分で長さを決めている時は、間隔・大きさを変えた分だけ長さも伸び縮みさせる
     * （長さが決まったままだとボタンを等分して置くので、間隔を変えても見た目が変わらなかった）。
     */
    private fun shiftLength() {
        if (lenBase <= 0) return
        val n = maxOf(1, prefs.slots.count { it != null })
        val minDp = prefs.buttonSizeDp + prefs.spacingDp + 12
        // v2.2.1：画面を開いた時の長さ・大きさ・間隔から毎回計算し直す（目盛りを端まで振って戻しても、長さが元に戻るように。
        // v2.2 は差分を積み上げていたので、下限で止まった分がずれて残った）
        // v2.2.7（024）：端のアイコンを丸い端の内側に収めるために足す長さ（BarView.endExtra）の増減も合わせる
        val ends = if (n > 1) 2 * (endExtraDp(prefs.buttonSizeDp, prefs.spacingDp) - endExtraDp(sizeBase, gapBase)) else 0
        prefs.lengthDp = maxOf(minDp, lenBase + n * ((prefs.buttonSizeDp - sizeBase) + (prefs.spacingDp - gapBase)) + ends)
    }

    private fun endExtraDp(size: Int, gap: Int): Int {
        val d = resources.displayMetrics.density
        return Math.round(BarView.endExtra(size * d, gap * d, d) / d)
    }

    /** 長さの計算の基準（画面を開いた時・バーで形を変えて戻ってきた時・長さを戻した時に取り直す）。 */
    private var lenBase = 0
    private var sizeBase = 0
    private var gapBase = 0

    private fun takeLengthBase() {
        lenBase = prefs.lengthDp
        sizeBase = prefs.buttonSizeDp
        gapBase = prefs.spacingDp
    }

    private fun looks() {
        col.addView(kit.section(getString(R.string.set_sec_looks)))
        val card = kit.card(14f)
        if (!previewMode) {
            previewSlot(card)
            card.addView(View(this), LinearLayout.LayoutParams(-1, kit.px(6f)))
        }
        card.addView(kit.slider(Glyph.Kind.SIZE, getString(R.string.set_size), "dp", SIZE_MIN, SIZE_MAX, prefs.buttonSizeDp,
            { prefs.buttonSizeDp = it; shiftLength(); updatePreview() }) { refreshDock() })
        card.addView(kit.slider(Glyph.Kind.SPACING, getString(R.string.set_spacing), "dp", GAP_MIN, GAP_MAX, prefs.spacingDp,
            { prefs.spacingDp = it; shiftLength(); updatePreview() }) { refreshDock() })
        col.addView(card, kit.cardLp())
        color()
        fade()
    }

    /**
     * 枠の色（v2.2）：見本の丸を押して選ぶ＋濃さ。
     * 2.2.33（068）：色の派生として「ガラス風」の切り替え。入れると選んだ色のガラス版（薄い塗り＋後ろのぼかし＋光の縁）になり、
     * 見本の丸も透ける。色と濃さはそのまま効く。切ると従来のべた塗り
     */
    private fun color() {
        col.addView(kit.section(getString(R.string.set_sec_color)))
        val card = kit.card(14f)
        if (!previewMode) previewSlot(card)
        card.addView(kit.row(Glyph.Kind.PALETTE, Ui.ACCENT, getString(R.string.set_color), getString(R.string.set_color_sub)))
        val d = resources.displayMetrics.density
        val swatches = mutableListOf<ImageView>()
        fun paint() {
            swatches.forEachIndexed { i, iv ->
                val on = i == prefs.bandColor
                val c = BandColors.of(i)
                val bg = if (prefs.bandGlass) Color.argb(GLASS_SWATCH_ALPHA, Color.red(c), Color.green(c), Color.blue(c)) else c
                iv.setImageDrawable(Glyph(Glyph.Kind.CHECK, if (on) Color.WHITE else Color.TRANSPARENT, bg))
                iv.background = if (on) Ui.rounded(Color.WHITE, 30 * d, Ui.ACCENT, 3 * d) else null
                val p = kit.px(if (on) 4f else 3f)
                iv.setPadding(p, p, p, p)
            }
        }
        val perRow = 5
        BandColors.ALL.indices.chunked(perRow).forEach { chunk ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(kit.px(4f), kit.px(4f), kit.px(4f), kit.px(4f)) }
            for (i in chunk) {
                val iv = ImageView(this).apply {
                    contentDescription = getString(R.string.set_color) + " ${i + 1}"
                    setOnClickListener { prefs.bandColor = i; paint(); updatePreview(); refreshDock() }
                }
                swatches += iv
                row.addView(iv, LinearLayout.LayoutParams(0, kit.px(48f), 1f).apply { setMargins(kit.px(4f), 0, kit.px(4f), 0) })
            }
            repeat(perRow - chunk.size) { row.addView(View(this), LinearLayout.LayoutParams(0, kit.px(48f), 1f).apply { setMargins(kit.px(4f), 0, kit.px(4f), 0) }) }
            card.addView(row)
        }
        paint()
        val blur = Build.VERSION.SDK_INT >= 31 && (getSystemService(WINDOW_SERVICE) as android.view.WindowManager).isCrossWindowBlurEnabled
        card.addView(kit.row(Glyph.Kind.GLASS, Ui.ACCENT, getString(R.string.set_glass),
            getString(if (blur) R.string.set_glass_sub else R.string.set_glass_noblur),
            kit.switch(prefs.bandGlass) { prefs.bandGlass = it; paint(); updatePreview(); refreshDock() }))
        card.addView(kit.slider(Glyph.Kind.OPACITY, getString(R.string.set_opacity), "%", 0, 100, prefs.bgOpacityPct,
            { prefs.bgOpacityPct = it; updatePreview() }) { refreshDock() })
        col.addView(card, kit.cardLp())
    }

    /** 使っていない時に薄くする（v2.2）。見本は本物と同じく、さわらない秒数がたつと薄くなる。 */
    private fun fade() {
        col.addView(kit.section(getString(R.string.set_sec_fade)))
        val card = kit.card(14f)
        if (!previewMode) previewSlot(card, fade = true)
        val cap = kit.text("", 12.5f, Ui.ACCENT, bold = true).apply { setPadding(kit.px(4f), kit.px(6f), kit.px(4f), kit.px(4f)) }
        fadeCaption = cap
        card.addView(cap)
        // 「N 秒さわらないと…」と「薄くなりません」で行数が違っても、下の目盛りが動かないよう、長い方の行数に固定する
        cap.post {
            val w = cap.width - cap.paddingLeft - cap.paddingRight
            if (w <= 0) return@post
            val texts = (1..Prefs.FADE_MAX_SEC).map { getString(R.string.fade_caption_on, it) } + getString(R.string.fade_caption_off)
            val lines = texts.maxOf {
                android.text.StaticLayout.Builder.obtain(it, 0, it.length, cap.paint, w)
                    .setLineSpacing(cap.lineSpacingExtra, cap.lineSpacingMultiplier).build().lineCount
            }
            cap.minLines = lines
        }
        // 2.2.22（051）：薄くするまでの秒数も、ここ（薄さと見本の隣）へ。2.2.21 までは「動作とその他」に分かれていた
        card.addView(kit.slider(Glyph.Kind.HOURGLASS, getString(R.string.set_fade), 0, Prefs.FADE_MAX_SEC, prefs.fadeSec,
            { if (it == 0) getString(R.string.set_fade_off) else getString(R.string.set_fade_sec, it) }, null,
            { prefs.fadeSec = it; restartFade() }) { refreshDock() })
        card.addView(kit.slider(Glyph.Kind.FADE, getString(R.string.set_fade_level), Prefs.FADE_LEVEL_MIN, Prefs.FADE_LEVEL_MAX, prefs.fadeLevelPct,
            { "$it%" },
            { showFaded = true; handler.removeCallbacks(fadeRun); setPreviewFaded(true) },
            { prefs.fadeLevelPct = it; for (s in slots) s.bar?.fadeLevelPct = it; pinnedBar?.fadeLevelPct = it }) {
            showFaded = false
            restartFade()
            refreshDock()
        })
        card.addView(kit.text(getString(R.string.set_fade_note), 12.5f, Ui.SUB).apply { setPadding(kit.px(4f), kit.px(2f), kit.px(4f), kit.px(4f)) })
        col.addView(card, kit.cardLp())
    }

    /**
     * 困った時（2.2.22・051）：初期設定のやり直し（v2.2.2・011）・なぞりの記録（v2.2.5・021）・不具合の報告（v2.2.7・028）を 1 枚に。
     * 報告は報告文を作るだけで、送るのは利用者がコピー・共有を選んだ時。
     */
    private fun help() {
        col.addView(kit.section(getString(R.string.set_sec_help)))
        val card = kit.card(8f)
        val n = Setup.doneCount(this)
        val all = Setup.steps(this).size
        card.addView(kit.row(Glyph.Kind.SHIELD, if (n == all) Ui.OK else Ui.WARN, getString(R.string.setup_redo),
            getString(R.string.main_setup_progress, n, all)) {
            startActivity(Intent(this, SetupActivity::class.java))
        })
        card.addView(kit.divider())
        card.addView(kit.row(Glyph.Kind.SWIPE, Ui.ACCENT, getString(R.string.trace_title), getString(R.string.trace_sub)) {
            startActivity(Intent(this, SettingsActivity::class.java).putExtra(EXTRA_PAGE, PAGE_TRACE))
        })
        card.addView(kit.divider())
        card.addView(kit.row(Glyph.Kind.SHARE, Ui.ACCENT, getString(R.string.report_title), getString(R.string.report_entry_sub)) {
            startActivity(Intent(this, ReportActivity::class.java))
        })
        card.addView(kit.divider())
        card.addView(kit.row(Glyph.Kind.RESET, Ui.DANGER, getString(R.string.reset_all), getString(R.string.reset_all_sub)) { confirmResetAll() })
        col.addView(card, kit.cardLp())
    }

    /** 見本の下に敷く柄（明るい所と暗い所が交互の斜めじま）。帯の濃さと色の透け具合が分かる。 */
    private class Backdrop(private val d: Float) : android.graphics.drawable.Drawable() {
        private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        private val path = android.graphics.Path()

        override fun draw(canvas: android.graphics.Canvas) {
            val b = bounds
            path.reset()
            path.addRoundRect(android.graphics.RectF(b), 18 * d, 18 * d, android.graphics.Path.Direction.CW)
            canvas.save()
            canvas.clipPath(path)
            paint.color = Color.rgb(236, 240, 246)
            canvas.drawRect(b, paint)
            paint.color = Color.rgb(120, 132, 150)
            val w = 22 * d
            var x = b.left - b.height().toFloat()
            while (x < b.right) {
                val p = android.graphics.Path()
                p.moveTo(x, b.bottom.toFloat()); p.lineTo(x + w, b.bottom.toFloat())
                p.lineTo(x + w + b.height(), b.top.toFloat()); p.lineTo(x + b.height(), b.top.toFloat()); p.close()
                canvas.drawPath(p, paint)
                x += w * 2
            }
            canvas.restore()
        }

        override fun getOutline(outline: android.graphics.Outline) = outline.setRoundRect(bounds, 18 * d)
        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {}
        @Deprecated("Deprecated in Java")
        override fun getOpacity() = android.graphics.PixelFormat.OPAQUE
    }

    // ---- 位置と形 ----

    private fun shape() {
        col.addView(kit.section(getString(R.string.set_sec_shape)))
        val card = kit.card(14f)
        card.addView(kit.row(Glyph.Kind.MOVE, Ui.ACCENT, getString(R.string.set_shape_move), getString(R.string.set_shape_move_sub)))
        card.addView(kit.row(Glyph.Kind.CURVE, Ui.ACCENT, getString(R.string.set_shape_bend), getString(R.string.set_shape_bend_sub)))
        // 向き（v2.2）。バーの上では、編集中の受け皿の「縦にする／横にする」でも切り替えられる。
        // 2.2.36（071・案B）：プレビューには出さない（設定画面だけ。値の置き場は同じ）
        if (!previewMode) orientation(card)
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, kit.px(8f), 0, 0) }
        val btns = listOf(
            Triple(Glyph.Kind.RESET, R.string.reset_position) { prefs.posCx = -1f; prefs.posCy = -1f; prefs.snapEdge = 0 },
            Triple(Glyph.Kind.LENGTH, R.string.reset_length) { prefs.lengthDp = 0 },
            Triple(Glyph.Kind.CURVE, R.string.reset_curve) { prefs.liftLDp = 0; prefs.liftRDp = 0 },
        )
        btns.forEachIndexed { i, (k, t, act) ->
            val b = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(kit.px(4f), kit.px(10f), kit.px(4f), kit.px(10f))
                background = Ui.pressable(Color.WHITE, 16 * resources.displayMetrics.density, Ui.LINE, resources.displayMetrics.density)
                addView(kit.icon(k, Ui.ACCENT, Ui.ACCENT_SOFT, 36f))
                addView(kit.text(getString(t), 12.5f, Ui.TEXT, bold = true).apply { gravity = Gravity.CENTER; setPadding(0, kit.px(6f), 0, 0) })
                setOnClickListener {
                    act()
                    takeLengthBase()
                    refreshDock()
                    updatePreview()
                    Toast.makeText(this@SettingsActivity, R.string.set_reset_done, Toast.LENGTH_SHORT).show()
                }
            }
            row.addView(b, LinearLayout.LayoutParams(0, -1, 1f).apply { setMargins(if (i == 0) 0 else kit.px(4f), 0, if (i == 2) 0 else kit.px(4f), 0) })
        }
        card.addView(row)
        // 2.2.32（067）：配置プリセットはアプリのホーム画面へ移した（MainActivity.presets）
        col.addView(card, kit.cardLp())
    }

    private fun orientation(card: LinearLayout) {
        card.addView(kit.divider())
        card.addView(kit.row(Glyph.Kind.ROTATE, Ui.ACCENT, getString(R.string.set_orient), getString(R.string.set_orient_sub)))
        card.addView(kit.segmented(
            listOf(Glyph.Kind.LENGTH to getString(R.string.orient_h), Glyph.Kind.ROTATE to getString(R.string.orient_v)),
            if (prefs.vertical) 1 else 0
        ) { i ->
            val v = i == 1
            if (v != prefs.vertical) {
                // v2.2.10（034）：長さと曲げは向きごとに覚える。上限に使う壁の長さは画面の高さ・幅（dp）
                val m = resources.displayMetrics
                prefs.switchOrientation(v, left = false, roomDp = ((if (v) m.heightPixels else m.widthPixels) / m.density).toInt())
                refreshDock()
                updatePinned()
            }
        }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(kit.px(4f), 0, kit.px(4f), kit.px(6f)) })
    }

    /**
     * 2.2.31（065）：設定をはじめに戻す。確認を出してから、設定の値だけを戻す（Prefs.resetSettings）。
     * 登録したアプリと並び・配置プリセット・言語は残す。
     */
    private fun confirmResetAll() {
        AlertDialog.Builder(this)
            .setTitle(R.string.reset_all_title)
            .setMessage(R.string.reset_all_body)
            .setPositiveButton(R.string.reset_all_ok) { _, _ ->
                if (prefs.motionLock) MotionLock.disable(this)
                prefs.resetSettings()
                takeLengthBase()
                refreshDock()
                build()
                Toast.makeText(this, R.string.set_reset_done, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.qr_cancel, null)
            .show()
    }

    // ---- 安全（運転中ロック） ----

    private fun safety() {
        col.addView(kit.section(getString(R.string.set_sec_safety)))
        val card = kit.card(14f)
        val available = MotionLock.available(this)
        val sw = kit.switch(prefs.motionLock && MotionLock.granted(this)) { on ->
            if (!on) {
                prefs.motionLock = false
                MotionLock.disable(this)
            } else if (MotionLock.granted(this)) {
                prefs.motionLock = true
                MotionLock.enable(this)
            } else {
                requestPermissions(arrayOf(MotionLock.permission()), REQ_MOTION)
            }
        }
        sw.isEnabled = available
        val sub = getString(if (available) R.string.set_motion_sub else R.string.set_motion_unavailable)
        val r = kit.row(Glyph.Kind.CAR, Ui.DANGER, getString(R.string.set_motion), sub, sw)
        // 試験用（デバッグ版だけ）：長押しで「移動中」を作って見た目を確かめる
        if ((applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            r.setOnLongClickListener {
                val p = Prefs(this)
                MotionLock.apply(this, !p.moving)
                Toast.makeText(this, "debug: moving=${p.moving}", Toast.LENGTH_SHORT).show()
                true
            }
        }
        card.addView(r)
        card.addView(kit.text(getString(R.string.set_motion_note), 12.5f, Ui.SUB).apply { setPadding(kit.px(58f), 0, kit.px(4f), kit.px(4f)) })
        col.addView(card, kit.cardLp())
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_MOTION) {
            val ok = grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED
            prefs.motionLock = ok
            if (ok) MotionLock.enable(this) else Toast.makeText(this, R.string.set_motion_denied, Toast.LENGTH_LONG).show()
            build()
        }
    }

    // ---- 言語 ----

    private fun language() {
        col.addView(kit.section(getString(R.string.set_sec_language)))
        val card = kit.card(8f)
        card.addView(kit.row(Glyph.Kind.GLOBE, Ui.ACCENT, getString(R.string.lang_title), Lang.label(this)) { chooseLanguage() })
        col.addView(card, kit.cardLp())
    }

    private fun chooseLanguage() {
        val options = listOf("" to getString(R.string.lang_system)) + Lang.OPTIONS
        val cur = Lang.current(this)
        AlertDialog.Builder(this)
            .setTitle(R.string.lang_title)
            .setSingleChoiceItems(options.map { it.second }.toTypedArray(), options.indexOfFirst { it.first == cur }.coerceAtLeast(0)) { d, which ->
                d.dismiss()
                prefs.langChosen = true
                Lang.set(this, options[which].first)
                refreshDock()
            }
            .show()
    }

    // ---- 更新の確認（v2.2.3） ----

    private fun update() {
        col.addView(kit.section(getString(R.string.upd_sec)))
        val card = kit.card(14f)
        val sw = kit.switch(prefs.updateAuto) { on -> prefs.updateAuto = on }
        card.addView(kit.row(Glyph.Kind.BELL, Ui.ACCENT, getString(R.string.upd_auto), getString(R.string.upd_auto_sub), sw))
        card.addView(kit.divider())
        val pend = Updater.pending(this)
        // 結果は行の中の字で示す（トーストを続けて出すと Android 14 以降で後の方が出ないことがあるため）
        val status = when {
            pend != null -> getString(R.string.upd_status_newer, pend.version)
            updState == UPD_CHECKING -> getString(R.string.upd_checking)
            updState == UPD_FAILED -> getString(R.string.upd_status_failed)
            prefs.updateLastCheck == 0L -> getString(R.string.upd_status_never)
            else -> getString(R.string.upd_status_latest, Updater.currentVersion(this)) + " ・ " + lastChecked()
        }
        val now = kit.row(Glyph.Kind.RESET, Ui.ACCENT, getString(if (pend != null) R.string.upd_install else R.string.upd_now), status) {
            val p = Updater.pending(this)
            if (p != null) { UpdateUi.start(this, p); return@row }
            if (updState == UPD_CHECKING) return@row
            updState = UPD_CHECKING
            build()
            Updater.check(this) { r ->
                if (isDestroyed) return@check
                updState = if (r == Updater.Result.Failed) UPD_FAILED else 0
                if (r is Updater.Result.Newer) prefs.updateDismissed = ""
                build()
            }
        }
        card.addView(now)
        card.addView(kit.text(getString(R.string.upd_note), 12.5f, Ui.SUB).apply { setPadding(kit.px(58f), 0, kit.px(4f), kit.px(4f)) })
        col.addView(card, kit.cardLp())
    }

    /** 手動の確認の途中・失敗（画面を開いている間だけ覚える）。 */
    private var updState = 0

    private fun lastChecked(): String =
        android.text.format.DateFormat.getDateFormat(this).format(java.util.Date(prefs.updateLastCheck)) + " " +
            android.text.format.DateFormat.getTimeFormat(this).format(java.util.Date(prefs.updateLastCheck))

    // ---- このアプリについて ----

    private fun about() {
        col.addView(kit.section(getString(R.string.set_sec_about)))
        val card = kit.card(8f)
        val v = try { packageManager.getPackageInfo(packageName, 0).versionName ?: "" } catch (_: Exception) { "" }
        card.addView(kit.row(Glyph.Kind.INFO, Ui.SUB, "TraceDock $v", getString(R.string.about_license)))
        card.addView(kit.divider())
        card.addView(kit.row(Glyph.Kind.SHIELD, Ui.OK, getString(R.string.about_privacy), getString(R.string.about_privacy_sub)))
        col.addView(card, kit.cardLp())
    }

    private fun refreshDock() {
        if (DockService.running) startService(Intent(this, DockService::class.java).setAction(DockService.ACTION_REFRESH))
    }

    companion object {
        const val EXTRA_PAGE = "page"
        const val PAGE_LOOKS = "looks"
        const val PAGE_FEEL = "feel"
        const val PAGE_OTHER = "other"
        const val PAGE_TRACE = "trace"
        /** 2.2.34（056）：プレビューモード。 */
        const val PAGE_PREVIEW = "preview"
        /** 有効範囲の目盛り・雨手袋を触った後、上のバーに有効範囲の帯を出しておく時間。 */
        private const val REACH_SHOW_MS = 1800L
        private const val REQ_MOTION = 21
        private const val UPD_CHECKING = 1
        private const val UPD_FAILED = 2
        private const val SIZE_MIN = 36
        /** 2.2.33（068）：ガラス風の時の見本の丸の濃さ（0〜255）。 */
        private const val GLASS_SWATCH_ALPHA = 120
        private const val SIZE_MAX = 80
        private const val GAP_MIN = 0
        private const val GAP_MAX = 32
        private const val SAMPLE_MAX = 3
        private const val SAMPLE_MIN = 2
        /** プレビューモードの下の 1 行の高さ（dp。2 行まで）と、上の欄の高さの上限（画面の高さに対する割合）。 */
        private const val STATUS_DP = 38f
        private const val PINNED_MAX_FRAC = 0.34f
        /** 2.2.36（069 の続き）：キャンセルの知らせの行の高さ（dp）と、出しておく時間。 */
        private const val CANCEL_DP = 22f
        private const val CANCEL_SHOW_MS = 5000L
        /** 2.2.36（070）：大きなプレビューの吹き出し（本物の DockService と同じ大きさ）・バーとの間・上に入れる時に縮める下限。 */
        private const val BUBBLE_W_DP = 150
        private const val BUBBLE_H_DP = 140
        private const val BUBBLE_GAP_DP = 8
        private const val BUBBLE_MIN_SCALE = 0.6f
    }
}
