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
 * - バーの見た目：大きさ・間隔・枠の色と濃さ・薄くした時の濃さ・向きと長さ
 * - 操作の感覚：起動のタイミング・振動・タッチの有効範囲（010）・大きなプレビュー・雨・手袋モード
 * - 動作とその他：薄くするまでの秒数・運転中ロック・言語・更新の確認（v2.2.3）・初期設定の入口（011）・このアプリについて
 * 値はどれも同じ設定のキーのまま（移し替えは無い）。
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
        applySystemBarPadding(scroll)
        col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(kit.px(16f), kit.px(10f), kit.px(16f), kit.px(28f))
        }
        scroll.addView(col)
        setContentView(scroll)
        build()
    }

    private fun build() {
        col.removeAllViews()
        slots.clear()
        previewHeight = measurePreviewHeight()
        takeLengthBase()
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
            else -> R.string.settings_title
        }
        top.addView(kit.text(getString(title), 24f, Ui.TEXT, bold = true).apply { setPadding(kit.px(6f), 0, 0, 0) },
            LinearLayout.LayoutParams(0, -2, 1f))
        col.addView(top)

        when (page) {
            PAGE_LOOKS -> { looks(); shape() }
            PAGE_FEEL -> operation()
            PAGE_OTHER -> { fadeTime(); safety(); language(); update(); setupEntry(); about() }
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
        if (intent.getStringExtra(EXTRA_PAGE) == null) build()
    }

    // ---- 操作 ----

    private fun operation() {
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
        // タッチの有効範囲（v2.2.2・010）：帯の縁から外へ何 dp まで、指をボタンの上と見なすか
        card.addView(kit.slider(Glyph.Kind.HAND, getString(R.string.set_reach), Prefs.TOUCH_REACH_MIN, Prefs.TOUCH_REACH_MAX, prefs.touchReachDp,
            { getString(R.string.set_reach_value, it) }, null, { prefs.touchReachDp = it }) { refreshDock() })
        card.addView(kit.text(getString(R.string.set_reach_note, Prefs.TOUCH_REACH_DEFAULT), 12.5f, Ui.SUB).apply {
            setPadding(kit.px(4f), 0, kit.px(4f), kit.px(8f))
        })
        card.addView(kit.divider())
        card.addView(kit.row(Glyph.Kind.PREVIEW, Ui.ACCENT, getString(R.string.set_preview), getString(R.string.set_preview_sub),
            kit.switch(prefs.bigPreview) { prefs.bigPreview = it }))
        card.addView(kit.divider())
        card.addView(kit.row(Glyph.Kind.GLOVE, Color.rgb(40, 140, 210), getString(R.string.set_glove), getString(R.string.set_glove_sub),
            kit.switch(prefs.glove) { prefs.glove = it; refreshDock() }))
        if (TileAdder.supported()) {
            card.addView(kit.text(getString(R.string.set_glove_tile), 13f, Ui.ACCENT, bold = true).apply {
                setPadding(kit.px(58f), 0, 0, kit.px(8f))
                setOnClickListener { TileAdder.request(this@SettingsActivity, glove = true) { ok -> if (ok) Toast.makeText(this@SettingsActivity, R.string.tile_added, Toast.LENGTH_SHORT).show() } }
            })
        }
        col.addView(card, kit.cardLp())
    }

    private fun tryVibrate(level: Int) {
        try {
            val vib = if (Build.VERSION.SDK_INT >= 31) getSystemService(VibratorManager::class.java).defaultVibrator
            else @Suppress("DEPRECATION") getSystemService(VIBRATOR_SERVICE) as android.os.Vibrator
            Haptics.play(vib, level, 1)
        } catch (_: Exception) {}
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
        card.addView(box, LinearLayout.LayoutParams(-1, -2))
        val note = kit.text(getString(R.string.preview_overflow), 12f, Ui.SUB).apply {
            setPadding(kit.px(4f), kit.px(4f), kit.px(4f), 0)
            visibility = View.INVISIBLE
        }
        card.addView(note)
        slots += PreviewSlot(scroll, note, fade)
    }

    private fun updatePreview() {
        val ids = prefs.slots.filterNotNull()
        for (slot in slots) {
            val v = Previews.bar(this, ids, prefs, natural = true)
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
     * 大きさ・間隔の目盛りの端から端までで、一番高くなる見本の高さ。曲げ・長さは今の値
     * （長さを自分で決めている時は、shiftLength と同じく大きさ・間隔に合わせて伸び縮みした長さ）で測る。
     */
    private fun measurePreviewHeight(): Int {
        val ids = prefs.slots.filterNotNull()
        val n = maxOf(1, ids.size)
        var best = 0
        for (size in intArrayOf(SIZE_MIN, (SIZE_MIN + SIZE_MAX) / 2, SIZE_MAX)) for (gap in intArrayOf(GAP_MIN, GAP_MAX)) {
            val len = if (prefs.lengthDp > 0)
                maxOf(size + gap + 12, prefs.lengthDp + n * ((size - prefs.buttonSizeDp) + (gap - prefs.spacingDp))) else 0
            val st = Share.Settings(ids, 0f, 0f, len, prefs.liftLDp, prefs.liftRDp, size, gap, prefs.bgOpacityPct,
                0, false, false, false, color = prefs.bandColor)
            val v = Previews.bar(this, ids, null, st, natural = true)
            val u = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            v.measure(u, u)
            best = maxOf(best, v.measuredHeight)
        }
        return best
    }

    override fun onResume() {
        super.onResume()
        // バーの上で曲げ・長さを変えて戻ってきた時だけ、枠の高さを合わせ直す
        takeLengthBase()
        val h = measurePreviewHeight()
        if (h != previewHeight) {
            previewHeight = h
            for (slot in slots) slot.scroll.layoutParams = slot.scroll.layoutParams.apply { height = h }
            updatePreview()
        }
    }

    private fun setPreviewFaded(on: Boolean) {
        for (slot in slots) if (slot.fade) slot.bar?.faded = on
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
        return super.dispatchTouchEvent(ev)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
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
        prefs.lengthDp = maxOf(minDp, lenBase + n * ((prefs.buttonSizeDp - sizeBase) + (prefs.spacingDp - gapBase)))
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
        previewSlot(card)
        card.addView(View(this), LinearLayout.LayoutParams(-1, kit.px(6f)))
        card.addView(kit.slider(Glyph.Kind.SIZE, getString(R.string.set_size), "dp", SIZE_MIN, SIZE_MAX, prefs.buttonSizeDp,
            { prefs.buttonSizeDp = it; shiftLength(); updatePreview() }) { refreshDock() })
        card.addView(kit.slider(Glyph.Kind.SPACING, getString(R.string.set_spacing), "dp", GAP_MIN, GAP_MAX, prefs.spacingDp,
            { prefs.spacingDp = it; shiftLength(); updatePreview() }) { refreshDock() })
        col.addView(card, kit.cardLp())
        color()
        fade()
    }

    /** 枠の色（v2.2）：見本の丸を押して選ぶ＋濃さ。 */
    private fun color() {
        col.addView(kit.section(getString(R.string.set_sec_color)))
        val card = kit.card(14f)
        previewSlot(card)
        card.addView(kit.row(Glyph.Kind.PALETTE, Ui.ACCENT, getString(R.string.set_color), getString(R.string.set_color_sub)))
        val d = resources.displayMetrics.density
        val swatches = mutableListOf<ImageView>()
        fun paint() {
            swatches.forEachIndexed { i, iv ->
                val on = i == prefs.bandColor
                iv.setImageDrawable(Glyph(Glyph.Kind.CHECK, if (on) Color.WHITE else Color.TRANSPARENT, BandColors.of(i)))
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
        card.addView(kit.slider(Glyph.Kind.OPACITY, getString(R.string.set_opacity), "%", 0, 100, prefs.bgOpacityPct,
            { prefs.bgOpacityPct = it; updatePreview() }) { refreshDock() })
        col.addView(card, kit.cardLp())
    }

    /** 使っていない時に薄くする（v2.2）。見本は本物と同じく、さわらない秒数がたつと薄くなる。 */
    private fun fade() {
        col.addView(kit.section(getString(R.string.set_sec_fade)))
        val card = kit.card(14f)
        previewSlot(card, fade = true)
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
        card.addView(kit.slider(Glyph.Kind.FADE, getString(R.string.set_fade_level), Prefs.FADE_LEVEL_MIN, Prefs.FADE_LEVEL_MAX, prefs.fadeLevelPct,
            { "$it%" },
            { showFaded = true; handler.removeCallbacks(fadeRun); setPreviewFaded(true) },
            { prefs.fadeLevelPct = it; for (s in slots) s.bar?.fadeLevelPct = it }) {
            showFaded = false
            restartFade()
            refreshDock()
        })
        card.addView(kit.text(getString(R.string.set_fade_note), 12.5f, Ui.SUB).apply { setPadding(kit.px(4f), kit.px(2f), kit.px(4f), kit.px(4f)) })
        col.addView(card, kit.cardLp())
    }

    /** 薄くするまでの秒数（v2.2.2：「動作とその他」へ。薄くした時の濃さと見本は「バーの見た目」）。 */
    private fun fadeTime() {
        col.addView(kit.section(getString(R.string.set_sec_fade)))
        val card = kit.card(14f)
        card.addView(kit.slider(Glyph.Kind.HOURGLASS, getString(R.string.set_fade), 0, Prefs.FADE_MAX_SEC, prefs.fadeSec,
            { if (it == 0) getString(R.string.set_fade_off) else getString(R.string.set_fade_sec, it) }, null,
            { prefs.fadeSec = it }) { refreshDock() })
        card.addView(kit.text(getString(R.string.set_fade_note), 12.5f, Ui.SUB).apply { setPadding(kit.px(4f), kit.px(2f), kit.px(4f), kit.px(4f)) })
        col.addView(card, kit.cardLp())
    }

    /** 初期設定の入口（v2.2.2・011）。端末を替えた時・許可が外れた時に設定し直す。 */
    private fun setupEntry() {
        col.addView(kit.section(getString(R.string.setup_title)))
        val card = kit.card(8f)
        val n = Setup.doneCount(this)
        val all = Setup.steps(this).size
        card.addView(kit.row(Glyph.Kind.SHIELD, if (n == all) Ui.OK else Ui.WARN, getString(R.string.setup_redo),
            getString(R.string.main_setup_progress, n, all)) {
            startActivity(Intent(this, SetupActivity::class.java))
        })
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
        // 向き（v2.2）。バーの上では、編集中の受け皿の「縦にする／横にする」でも切り替えられる
        card.addView(kit.divider())
        card.addView(kit.row(Glyph.Kind.ROTATE, Ui.ACCENT, getString(R.string.set_orient), getString(R.string.set_orient_sub)))
        card.addView(kit.segmented(
            listOf(Glyph.Kind.LENGTH to getString(R.string.orient_h), Glyph.Kind.ROTATE to getString(R.string.orient_v)),
            if (prefs.vertical) 1 else 0
        ) { i ->
            val v = i == 1
            if (v != prefs.vertical) {
                prefs.switchOrientation(v, left = false)
                refreshDock()
            }
        }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(kit.px(4f), 0, kit.px(4f), kit.px(6f)) })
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
        col.addView(card, kit.cardLp())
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
        private const val REQ_MOTION = 21
        private const val UPD_CHECKING = 1
        private const val UPD_FAILED = 2
        private const val SIZE_MIN = 36
        private const val SIZE_MAX = 80
        private const val GAP_MIN = 0
        private const val GAP_MAX = 32
    }
}
