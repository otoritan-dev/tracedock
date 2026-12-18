package io.github.okayokay312.tracedock

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * インストール後の初期設定。1 画面＝1 設定のウィザード。
 *
 * v2.1：
 * - 最初（ステップ 0）で言語を選ぶ。選んだらその場でウィザードとアプリに反映する
 * - 「未使用のアプリを管理する」を OFF にする画面を足した（OS から状態が読めるので自動で次へ）
 * - 制限付きの設定は「右上の︙ → 2 番目の『制限付きの設定を許可』」まで図に描く
 * - 自動起動はメーカー別。ColorOS は「自動起動」が無いので、バッテリーの中の道順を案内する
 * - 最後に操作（なぞる・掴む・放す）と編集の入口を 1 回だけ案内する
 */
class SetupActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var root: LinearLayout
    private lateinit var kit: Kit
    private var step: Setup.Step? = null
    private var awaiting = false
    private var advancing = false
    /** 1 画面だけ見せて閉じる（更新した人に操作の案内だけ出すとき）。 */
    private var single = false
    private var lastOpened: Setup.Opened? = null
    private var art: StepArtView? = null
    private var chipBox: LinearLayout? = null
    private var mainButton: TextView? = null

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Lang.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        kit = Kit(this)
        prefs.setupShown = true
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Ui.BG)
            isFillViewport = true
        }
        applySystemBarPadding(scroll)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(kit.px(20f), kit.px(10f), kit.px(20f), kit.px(18f))
        }
        scroll.addView(root)
        setContentView(scroll)
        single = intent.getBooleanExtra(EXTRA_SINGLE, false)
        val saved = savedInstanceState?.getString(STATE_STEP)
        step = when {
            saved == STEP_FINISH -> null
            saved != null -> Setup.Step.valueOf(saved)
            else -> intent.getStringExtra(EXTRA_STEP)?.let { Setup.Step.valueOf(it) } ?: Setup.firstIncomplete(this)
        }
        awaiting = savedInstanceState?.getBoolean(STATE_AWAITING) ?: false
        show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_STEP, step?.name ?: STEP_FINISH)
        outState.putBoolean(STATE_AWAITING, awaiting)
    }

    override fun onResume() {
        super.onResume()
        DockService.screenShown(this)
        check()
        root.postDelayed({ check() }, 600)
        root.postDelayed({ check() }, 2000)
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

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        check()
    }

    private val selfReport get() = step == Setup.Step.AUTOSTART

    /** 戻ってきたら済んだかを見て、済んでいれば少し見せてから次へ。 */
    private fun check() {
        val s = step ?: return
        if (s == Setup.Step.LANGUAGE || s == Setup.Step.GESTURES) return
        val ok = Setup.done(this, s)
        art?.done = ok && s != Setup.Step.RESTRICTED
        chipBox?.let { setChip(it, ok, s) }
        if (s == Setup.Step.AUTOSTART && awaiting) mainButton?.text = getString(R.string.autostart_confirm)
        if (ok && awaiting && !advancing && !selfReport) {
            advancing = true
            root.postDelayed({ advancing = false; next() }, 800)
        }
    }

    private fun next() {
        val s = step ?: return
        awaiting = false
        lastOpened = null
        if (single) { finish(); return }
        val list = Setup.steps(this)
        // 済んでいる手順は飛ばす（操作の案内は済んでいても一度は見せる対象なので、済なら飛ばす）
        val after = { st: Setup.Step -> list.drop(list.indexOf(st) + 1).firstOrNull { !Setup.done(this, it) } }
        step = when (s) {
            Setup.Step.RESTRICTED -> if (Setup.done(this, Setup.Step.OVERLAY)) after(Setup.Step.OVERLAY) else Setup.Step.OVERLAY
            else -> after(s)
        }
        show()
    }

    private fun back() {
        val s = step
        awaiting = false
        lastOpened = null
        val list = Setup.steps(this)
        step = when (s) {
            null -> list.last()
            Setup.Step.RESTRICTED -> Setup.Step.OVERLAY
            else -> list.getOrNull(list.indexOf(s) - 1) ?: return
        }
        show()
    }

    // ---- 画面 ----

    private fun show() {
        root.removeAllViews()
        art = null
        chipBox = null
        mainButton = null
        val s = step
        header(s)
        when (s) {
            null -> showFinish()
            Setup.Step.LANGUAGE -> showLanguage()
            else -> showStep(s)
        }
    }

    /** 上：題・何番目か・「あとで」、その下に項目ごとのアイコンの列（済は緑、今は青）。 */
    private fun header(s: Setup.Step?) {
        val list = Setup.steps(this)
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val pos = when (s) {
            null -> list.size
            Setup.Step.RESTRICTED -> list.indexOf(Setup.Step.OVERLAY) + 1
            else -> list.indexOf(s) + 1
        }
        bar.addView(kit.text(getString(R.string.setup_title) + "  ·  " + getString(R.string.setup_step_of, pos, list.size), 14f, Ui.SUB, bold = true),
            LinearLayout.LayoutParams(0, -2, 1f))
        bar.addView(flat(getString(if (single) R.string.finish_close else R.string.setup_later)) { finish() })
        root.addView(bar)
        if (single) return
        val icons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, kit.px(4f), 0, kit.px(6f))
        }
        list.forEachIndexed { i, st ->
            val current = i + 1 == pos && s != null
            val ok = Setup.done(this, st)
            val fg = when { current -> Color.WHITE; ok -> Ui.OK; else -> Ui.SUB }
            val bg = when { current -> Ui.ACCENT; ok -> Ui.OK_SOFT; else -> Ui.MUTED }
            icons.addView(kit.icon(if (ok && !current) Glyph.Kind.CHECK else Setup.icon(st), fg, bg, if (current) 34f else 28f))
            if (i < list.size - 1) {
                icons.addView(View(this).apply { setBackgroundColor(if (ok) Ui.OK else Ui.LINE) },
                    LinearLayout.LayoutParams(0, kit.px(2f), 1f).apply { setMargins(kit.px(3f), 0, kit.px(3f), 0) })
            }
        }
        root.addView(icons)
    }

    private fun artCard(s: Setup.Step): StepArtView {
        val a = StepArtView(this).apply {
            step = s
            captions = when (s) {
                Setup.Step.RESTRICTED -> listOf(getString(R.string.restricted_s1), getString(R.string.restricted_s2), getString(R.string.restricted_s3))
                Setup.Step.GESTURES -> listOf(getString(R.string.gesture_s1), getString(R.string.gesture_s2), getString(R.string.gesture_s3))
                else -> emptyList()
            }
            innerLabel = when (s) {
                Setup.Step.RESTRICTED -> getString(R.string.restricted_menu_item)
                Setup.Step.UNUSED -> getString(R.string.unused_toggle)
                else -> ""
            }
            done = s != Setup.Step.RESTRICTED && s != Setup.Step.GESTURES && Setup.done(this@SetupActivity, s)
        }
        val card = kit.card(12f)
        card.addView(a, LinearLayout.LayoutParams(-1, -2))
        root.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = kit.px(8f) })
        return a
    }

    private fun titleAndBody(title: String, body: String) {
        root.addView(kit.text(title, 25f, Ui.TEXT, bold = true).apply { setPadding(0, kit.px(18f), 0, kit.px(8f)) })
        root.addView(kit.text(body, 16.5f, Ui.TEXT).apply { setLineSpacing(0f, 1.25f) })
    }

    // ---- ステップ 0：言語 ----

    private fun showLanguage() {
        artCard(Setup.Step.LANGUAGE)
        titleAndBody(getString(R.string.lang_title), getString(R.string.lang_body))
        val cur = Lang.current(this)
        val chosen = prefs.langChosen
        val options = listOf("" to getString(R.string.lang_system)) + Lang.OPTIONS
        val grid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, kit.px(12f), 0, 0)
        }
        for (rowStart in options.indices step 2) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (k in rowStart until minOf(rowStart + 2, options.size)) {
                val (tag, name) = options[k]
                val sel = chosen && tag == cur
                // v2.2.4（016）：✓ は字の左に寄せて「✓＋字」のまとまりで真ん中に置く（ボタンの左端に張り付けない）
                val cell = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER
                    minimumHeight = kit.px(58f)
                    setPadding(kit.px(12f), kit.px(8f), kit.px(12f), kit.px(8f))
                    background = Ui.pressable(if (sel) Ui.ACCENT_SOFT else Color.WHITE, 16 * resources.displayMetrics.density,
                        if (sel) Ui.ACCENT else Ui.LINE, (if (sel) 2f else 1f) * resources.displayMetrics.density)
                    if (sel) {
                        val g = ImageView(this@SetupActivity).apply { setImageDrawable(Glyph(Glyph.Kind.CHECK, Ui.ACCENT)) }
                        addView(g, LinearLayout.LayoutParams(kit.px(20f), kit.px(20f)).apply { marginEnd = kit.px(8f) })
                    }
                    addView(kit.text(name, 17f, if (sel) Ui.ACCENT else Ui.TEXT, bold = true).apply { gravity = Gravity.CENTER })
                    setOnClickListener {
                        prefs.langChosen = true
                        if (tag == Lang.current(this@SetupActivity)) show() else Lang.set(this@SetupActivity, tag)
                        // Android 13 以降は OS が画面を作り直す（ここは同じ手順で戻ってくる）
                        if (android.os.Build.VERSION.SDK_INT >= 33) root.postDelayed({ if (!isDestroyed) show() }, 300)
                    }
                }
                row.addView(cell, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(kit.px(4f), kit.px(4f), kit.px(4f), kit.px(4f)) })
            }
            if (row.childCount == 1) row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
            grid.addView(row)
        }
        root.addView(grid)
        spacer()
        mainButton = kit.button(getString(R.string.setup_next), Glyph.Kind.CHEVRON) {
            prefs.langChosen = true
            next()
        }
        root.addView(mainButton, LinearLayout.LayoutParams(-1, -2))
    }

    // ---- 各設定 ----

    private fun showStep(s: Setup.Step) {
        art = artCard(s)
        val (title, body) = when (s) {
            Setup.Step.OVERLAY -> getString(R.string.overlay_title) to getString(R.string.overlay_body)
            Setup.Step.RESTRICTED -> getString(R.string.restricted_title) to getString(R.string.restricted_body)
            Setup.Step.BATTERY -> getString(R.string.battery_title) to getString(R.string.battery_body)
            Setup.Step.AUTOSTART -> getString(Setup.autostartTitle(this)) to getString(
                if (Setup.maker(this) == Setup.Maker.COLOROS) R.string.autostart_body_coloros else R.string.autostart_body)
            Setup.Step.UNUSED -> getString(R.string.unused_title) to getString(R.string.unused_body)
            Setup.Step.NOTIFY -> getString(R.string.notify_title) to getString(R.string.notify_body)
            Setup.Step.GESTURES -> getString(R.string.gesture_title) to getString(R.string.gesture_body)
            Setup.Step.LANGUAGE -> "" to ""
        }
        titleAndBody(title, body)
        if (s == Setup.Step.AUTOSTART) showPath()
        if (s != Setup.Step.RESTRICTED && s != Setup.Step.GESTURES) {
            chipBox = LinearLayout(this).apply { setPadding(0, kit.px(14f), 0, 0) }
            setChip(chipBox!!, Setup.done(this, s), s)
            root.addView(chipBox)
        }

        spacer()

        val label = when (s) {
            Setup.Step.OVERLAY -> R.string.overlay_button
            Setup.Step.RESTRICTED -> R.string.restricted_button
            Setup.Step.BATTERY -> R.string.battery_button
            Setup.Step.AUTOSTART -> if (awaiting) R.string.autostart_confirm else R.string.autostart_button
            Setup.Step.UNUSED -> R.string.unused_button
            Setup.Step.NOTIFY -> R.string.notify_button
            Setup.Step.GESTURES -> R.string.gesture_button
            Setup.Step.LANGUAGE -> R.string.setup_next
        }
        val kind = when (s) {
            Setup.Step.GESTURES -> Glyph.Kind.CHECK
            Setup.Step.AUTOSTART -> if (awaiting) Glyph.Kind.CHECK else Glyph.Kind.GEAR
            Setup.Step.NOTIFY -> Glyph.Kind.BELL
            else -> Glyph.Kind.GEAR
        }
        val already = s != Setup.Step.RESTRICTED && s != Setup.Step.GESTURES && Setup.done(this, s)
        mainButton = if (already) kit.button(getString(R.string.setup_next), Glyph.Kind.CHEVRON) { next() }
        else kit.button(getString(label), kind) { onMain(s) }
        root.addView(mainButton, LinearLayout.LayoutParams(-1, -2))

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, kit.px(6f), 0, 0)
        }
        if (!single && Setup.steps(this).indexOf(s) != 0) row.addView(flat(getString(R.string.setup_back)) { back() })
        row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        when (s) {
            Setup.Step.RESTRICTED -> row.addView(flat(getString(R.string.restricted_done)) { next() })
            Setup.Step.AUTOSTART -> if (awaiting) row.addView(flat(getString(R.string.autostart_reopen)) { lastOpened = Setup.openAutoStart(this); show() })
            else -> {}
        }
        if (s != Setup.Step.GESTURES) row.addView(flat(getString(R.string.setup_skip)) { skip(s) })
        root.addView(row)

        if (s == Setup.Step.OVERLAY && !Setup.done(this, s)) {
            root.addView(flat(getString(R.string.overlay_stuck)) {
                awaiting = false
                step = Setup.Step.RESTRICTED
                show()
            }.apply {
                setTextColor(Ui.ACCENT)
                val g = Glyph(Glyph.Kind.INFO, Ui.ACCENT)
                g.setBounds(0, 0, kit.px(18f), kit.px(18f))
                setCompoundDrawablesRelative(g, null, null, null)
                compoundDrawablePadding = kit.px(6f)
            }, LinearLayout.LayoutParams(-1, -2))
        }
    }

    /** 自動起動の道順（メーカー別）。番号つきの縦の列。ボタンで開ける所まで印を付ける。 */
    private fun showPath() {
        val path = Setup.autostartPath(this)
        val coloros = Setup.maker(this) == Setup.Maker.COLOROS
        val card = kit.card(12f)
        card.addView(kit.text(getString(R.string.path_heading), 13.5f, Ui.SUB, bold = true).apply { setPadding(kit.px(4f), 0, 0, kit.px(6f)) })
        path.forEachIndexed { i, label ->
            val last = i == path.size - 1
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(kit.px(4f), kit.px(5f), kit.px(4f), kit.px(5f))
            }
            val n = kit.text("${i + 1}", 13f, if (last) Color.WHITE else Ui.ACCENT, bold = true).apply {
                gravity = Gravity.CENTER
                background = Ui.rounded(if (last) Ui.ACCENT else Ui.ACCENT_SOFT, 13 * resources.displayMetrics.density)
            }
            row.addView(n, LinearLayout.LayoutParams(kit.px(26f), kit.px(26f)))
            row.addView(kit.text(label, 15.5f, if (last) Ui.ACCENT else Ui.TEXT, bold = last).apply { setPadding(kit.px(12f), 0, 0, 0) },
                LinearLayout.LayoutParams(0, -2, 1f))
            // ColorOS は「バッテリー」まではボタンで開く
            if (coloros && i == 1) row.addView(kit.chip(getString(R.string.path_button_reaches), Ui.OK, Ui.OK_SOFT))
            card.addView(row)
        }
        val note = when (lastOpened) {
            Setup.Opened.APP_INFO -> R.string.autostart_fallback
            Setup.Opened.BATTERY_SCREEN -> R.string.autostart_opened_battery
            else -> if (coloros) R.string.autostart_note_coloros else R.string.autostart_unknown
        }
        card.addView(kit.text(getString(note), 13f, Ui.SUB).apply { setPadding(kit.px(4f), kit.px(8f), 0, 0) })
        root.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = kit.px(14f) })
    }

    private fun onMain(s: Setup.Step) {
        when (s) {
            Setup.Step.OVERLAY -> { awaiting = true; Overlay.openSettings(this) }
            Setup.Step.RESTRICTED -> { awaiting = true; Overlay.openAppInfo(this) }
            Setup.Step.BATTERY -> { awaiting = true; Setup.openBattery(this) }
            Setup.Step.AUTOSTART -> {
                if (awaiting) {
                    prefs.autoStartConfirmed = true
                    prefs.setSkipped(s.key, false)
                    next()
                } else {
                    awaiting = true
                    lastOpened = Setup.openAutoStart(this)
                    if (lastOpened == Setup.Opened.APP_INFO) Toast.makeText(this, R.string.autostart_fallback, Toast.LENGTH_LONG).show()
                    show()
                }
            }
            Setup.Step.UNUSED -> { awaiting = true; Setup.openUnused(this) }
            Setup.Step.NOTIFY -> {
                awaiting = true
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
            }
            Setup.Step.GESTURES -> { prefs.gestureTipSeen = true; next() }
            Setup.Step.LANGUAGE -> next()
        }
    }

    private fun skip(s: Setup.Step) {
        if (s == Setup.Step.RESTRICTED) {
            prefs.setSkipped(Setup.Step.OVERLAY.key, true)
            step = Setup.Step.OVERLAY
            next()
            return
        }
        prefs.setSkipped(s.key, true)
        next()
    }

    private fun setChip(box: LinearLayout, ok: Boolean, s: Setup.Step) {
        box.removeAllViews()
        val c = when {
            ok -> kit.chip(getString(R.string.setup_done_chip), Color.WHITE, Ui.OK, Glyph.Kind.CHECK)
            s == Setup.Step.AUTOSTART -> kit.chip(getString(R.string.setup_self_report_chip), Ui.WARN, Ui.WARN_SOFT, Glyph.Kind.INFO)
            else -> kit.chip(getString(R.string.setup_todo_chip), Ui.SUB, Ui.MUTED)
        }
        box.addView(c)
    }

    private fun showFinish() {
        root.addView(kit.text(getString(R.string.finish_title), 26f, Ui.TEXT, bold = true).apply { setPadding(0, kit.px(14f), 0, kit.px(10f)) })
        val card = kit.card(10f)
        for (st in Setup.steps(this)) {
            val ok = Setup.done(this, st)
            val title = when (st) {
                Setup.Step.AUTOSTART -> getString(Setup.autostartTitle(this))
                else -> getString(stepTitle(st))
            }
            val state = kit.chip(getString(if (ok) R.string.status_done else if (prefs.isSkipped(st.key)) R.string.status_skipped else R.string.status_not_yet),
                if (ok) Ui.OK else Ui.SUB, if (ok) Ui.OK_SOFT else Ui.MUTED)
            card.addView(kit.row(Setup.icon(st), if (ok) Ui.OK else Ui.SUB, title, null, state) {
                step = st; awaiting = false; show()
            })
        }
        root.addView(card, LinearLayout.LayoutParams(-1, -2))
        root.addView(kit.text(getString(R.string.finish_body), 14f, Ui.SUB).apply { setPadding(kit.px(4f), kit.px(12f), 0, 0) })
        spacer()
        root.addView(kit.button(getString(R.string.finish_start), Glyph.Kind.PLAY) {
            if (!Overlay.granted(this)) {
                Toast.makeText(this, R.string.toast_overlay_first, Toast.LENGTH_LONG).show()
                step = Setup.Step.OVERLAY
                show()
            } else {
                DockService.start(this)
                finish()
            }
        }, LinearLayout.LayoutParams(-1, -2))
        // 同僚の設定を QR で受け取る（登録ごと省ける）
        root.addView(kit.button(getString(R.string.qr_receive), Glyph.Kind.QR, primary = false) {
            startActivity(Intent(this, QrActivity::class.java).putExtra(QrActivity.EXTRA_MODE, QrActivity.MODE_RECEIVE))
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = kit.px(10f) })
        if (TileAdder.supported()) {
            root.addView(kit.button(getString(R.string.tile_add), Glyph.Kind.TILE, primary = false) {
                TileAdder.request(this, glove = false) {}
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = kit.px(10f) })
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, kit.px(6f), 0, 0)
        }
        row.addView(flat(getString(R.string.setup_back)) { back() })
        row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        row.addView(flat(getString(R.string.finish_close)) { finish() })
        root.addView(row)
    }

    // ---- 部品 ----

    private fun spacer() {
        root.addView(View(this), LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(View(this), LinearLayout.LayoutParams(-1, kit.px(22f)))
    }

    private fun flat(label: String, onClick: () -> Unit) = kit.text(label, 15f, Ui.SUB, bold = true).apply {
        setPadding(kit.px(12f), kit.px(12f), kit.px(12f), kit.px(12f))
        background = Ui.pressable(Color.TRANSPARENT, 12 * resources.displayMetrics.density)
        setOnClickListener { onClick() }
    }

    companion object {
        const val EXTRA_STEP = "step"
        const val EXTRA_SINGLE = "single"
        private const val STATE_STEP = "step"
        private const val STATE_AWAITING = "awaiting"
        private const val STEP_FINISH = "FINISH"

        fun stepTitle(s: Setup.Step) = when (s) {
            Setup.Step.LANGUAGE -> R.string.lang_title
            Setup.Step.OVERLAY -> R.string.overlay_title
            Setup.Step.RESTRICTED -> R.string.restricted_title
            Setup.Step.BATTERY -> R.string.battery_title
            Setup.Step.AUTOSTART -> R.string.autostart_title
            Setup.Step.UNUSED -> R.string.unused_title
            Setup.Step.NOTIFY -> R.string.notify_title
            Setup.Step.GESTURES -> R.string.gesture_title
        }
    }
}
