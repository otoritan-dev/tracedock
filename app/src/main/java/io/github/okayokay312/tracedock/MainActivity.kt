package io.github.okayokay312.tracedock

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.view.View
import android.widget.Toast

/**
 * ホーム（C：作り替え）。上から
 * - バーの状態：本物と同じ描き方の見本と、大きな開始／停止
 * - 登録したアプリ：10 枠をアイコンで。押すと選ぶ画面（続けて登録できる）。「並べ替え・外す」はバーの編集モードへ（アプリ画面からの編集の入口）
 * - 初期設定の進み具合（済んでいれば小さく）
 * - 使い方：なぞる・掴む・放す
 * - プレビュー（2.2.34・056）・設定・QR・タイルへの入口
 * - 配置プリセット 3 枠（2.2.32・067：設定の奥から移した）
 */
class MainActivity : Activity() {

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
            setPadding(kit.px(16f), kit.px(12f), kit.px(16f), kit.px(28f))
        }
        scroll.addView(col)
        setContentView(scroll)
        if (savedInstanceState == null) {
            when {
                // 初めて開いたときは初期設定のウィザードから
                !prefs.setupShown -> startActivity(Intent(this, SetupActivity::class.java))
                // v2 から更新した人には、新しい編集の入口だけを 1 回案内する
                !prefs.gestureTipSeen -> startActivity(Intent(this, SetupActivity::class.java)
                    .putExtra(SetupActivity.EXTRA_STEP, Setup.Step.GESTURES.name)
                    .putExtra(SetupActivity.EXTRA_SINGLE, true))
            }
        }
    }

    // v2.2.9（035）：アプリを開いている間は、ホームでも本物のバーを隠す（DockService.screenShown）
    override fun onResume() {
        super.onResume()
        DockService.screenShown(this)
        build()
        // 設定画面から戻った直後は許可が反映されていない端末があるので、少し置いてもう一度
        col.postDelayed({ if (!isDestroyed) build() }, 700)
        // v2.2.3：新しい版を確かめる（設定で ON の時・前回から 12 時間空いた時だけ。つながらなくても何も出さない）
        Updater.autoCheck(this) { r -> if (r is Updater.Result.Newer && !isDestroyed) build() }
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

    private fun build() {
        col.removeAllViews()
        // 題
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(ImageView(this).apply { setImageResource(R.mipmap.ic_launcher) }, LinearLayout.LayoutParams(kit.px(40f), kit.px(40f)))
        top.addView(kit.text(getString(R.string.app_name), 24f, Ui.TEXT, bold = true).apply { setPadding(kit.px(10f), 0, 0, 0) },
            LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(kit.icon(Glyph.Kind.GEAR, Ui.SUB, null, 26f).apply {
            setPadding(kit.px(2f), kit.px(2f), kit.px(2f), kit.px(2f))
            background = Ui.pressable(Color.TRANSPARENT, 20 * resources.displayMetrics.density)
            setOnClickListener { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) }
        }, LinearLayout.LayoutParams(kit.px(40f), kit.px(40f)))
        col.addView(top)
        col.addView(kit.text(getString(R.string.main_lead), 14f, Ui.SUB).apply { setPadding(kit.px(2f), kit.px(6f), 0, kit.px(14f)) })

        updateCard()
        hero()
        apps()
        // v2.2.2（011）：初期設定が済んでいれば、上の方に残さず一番下に 1 行で畳む（設定し直しの入口として）
        val setupDone = Setup.doneCount(this) == Setup.steps(this).size
        if (!setupDone) setupCard()
        howto()
        links()
        presets()
        if (setupDone) setupCard()
        col.addView(kit.text(getString(R.string.main_footer, appVersion()), 12f, Ui.SUB).apply {
            gravity = Gravity.CENTER
            setPadding(0, kit.px(14f), 0, 0)
        })
    }

    /**
     * バーの状態と開始／停止。暗い背景の上に本物と同じ見本。
     *
     * v2.2.2（009）：有効／停止で枠の位置と大きさが跳ばないように、
     * - 状態の字（動作中／停止中と説明）は両方を重ねて置き、見せる方だけを切り替える（行数が違ってもカードの高さが変わらない）
     * - 見本の枠の高さは固定。動作中は見本の絵を止め（隠し）、「本物が画面に出ています」の一言にする（本物のバーと二重に見せない）
     * - 押した時はカードの中だけを切り替える（ホーム全体を組み立て直さない）。有効にする時は先に見本を止めてから本物を出し、
     *   止める時は本物が消えてから見本を出す
     */
    private fun hero() {
        val d = resources.displayMetrics.density
        val card = kit.card(18f).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.rgb(30, 38, 58), Color.rgb(18, 22, 32))).apply {
                cornerRadius = 24 * d
            }
        }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val st = FrameLayout(this)
        fun state(on: Boolean) = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(kit.chip(getString(if (on) R.string.main_running else R.string.main_stopped),
                if (on) Color.rgb(140, 240, 180) else Color.rgb(200, 205, 215),
                if (on) Color.argb(60, 60, 200, 120) else Color.argb(50, 255, 255, 255)), LinearLayout.LayoutParams(-2, -2))
            addView(kit.text(getString(if (on) R.string.main_running_sub else R.string.main_stopped_sub), 13f, Color.argb(200, 255, 255, 255))
                .apply { setPadding(kit.px(2f), kit.px(8f), kit.px(8f), 0) })
        }
        val onState = state(true)
        val offState = state(false)
        st.addView(onState, FrameLayout.LayoutParams(-1, -2))
        st.addView(offState, FrameLayout.LayoutParams(-1, -2))
        row.addView(st, LinearLayout.LayoutParams(0, -2, 1f))
        // 大きな丸い開始／停止
        val btn = ImageView(this).apply { background = Ui.pressable(Color.TRANSPARENT, 40 * d) }
        row.addView(btn, LinearLayout.LayoutParams(kit.px(68f), kit.px(68f)))
        card.addView(row)
        // 見本の枠（高さ固定）。中に見本の絵と、動作中の一言を重ねる
        val frame = FrameLayout(this)
        val preview = Previews.bar(this, prefs.slots.filterNotNull(), prefs)
        val u = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        preview.measure(View.MeasureSpec.makeMeasureSpec(resources.displayMetrics.widthPixels, View.MeasureSpec.AT_MOST), u)
        frame.addView(preview, FrameLayout.LayoutParams(-1, -1))
        val live = kit.text(getString(R.string.main_preview_live), 13.5f, Color.argb(220, 255, 255, 255), bold = true).apply {
            gravity = Gravity.CENTER
            setPadding(kit.px(16f), kit.px(8f), kit.px(16f), kit.px(8f))
            background = Ui.rounded(Color.argb(28, 255, 255, 255), 18 * d, Color.argb(90, 255, 255, 255), 1.5f * d)
            val g = Glyph(Glyph.Kind.CHECK, Color.rgb(140, 240, 180))
            g.setBounds(0, 0, kit.px(18f), kit.px(18f))
            setCompoundDrawablesRelative(g, null, null, null)
            compoundDrawablePadding = kit.px(8f)
        }
        frame.addView(live, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        card.addView(frame, LinearLayout.LayoutParams(-1, preview.measuredHeight).apply { topMargin = kit.px(14f) })
        col.addView(card, kit.cardLp())

        fun show(on: Boolean, previewOn: Boolean) {
            onState.visibility = if (on) View.VISIBLE else View.INVISIBLE
            offState.visibility = if (on) View.INVISIBLE else View.VISIBLE
            btn.setImageDrawable(Glyph(if (on) Glyph.Kind.STOP else Glyph.Kind.PLAY, Color.WHITE, if (on) Ui.DANGER else Ui.OK))
            btn.contentDescription = getString(if (on) R.string.stop else R.string.start)
            preview.visibility = if (previewOn) View.VISIBLE else View.INVISIBLE
            live.visibility = if (previewOn) View.INVISIBLE else View.VISIBLE
        }
        show(DockService.running, !DockService.running)
        btn.setOnClickListener {
            if (DockService.running) {
                // 止める：字とボタンはすぐ。見本は本物が消えてから出す
                startService(Intent(this, DockService::class.java).setAction(DockService.ACTION_STOP))
                show(on = false, previewOn = false)
                fun waitGone(n: Int) {
                    card.postDelayed({
                        if (isDestroyed) return@postDelayed
                        if (DockService.running && n > 0) waitGone(n - 1) else show(DockService.running, !DockService.running)
                    }, 50)
                }
                waitGone(30)
            } else if (!Overlay.granted(this)) {
                Toast.makeText(this, R.string.toast_overlay_first, Toast.LENGTH_LONG).show()
                startActivity(Intent(this, SetupActivity::class.java))
            } else {
                // 出す：先に見本を止めてから本物を出す（一瞬でも二重にしない）
                show(on = true, previewOn = false)
                DockService.start(this)
            }
        }
    }

    /** v2.2.3：新しい版がある時だけ、一番上に知らせる。「入れる」で入手→インストール、「後で」でこの版の知らせを閉じる。 */
    private fun updateCard() {
        val r = Updater.pending(this) ?: return
        if (prefs.updateDismissed == r.version) return
        val card = kit.card(14f)
        card.addView(kit.row(Glyph.Kind.BELL, Ui.ACCENT, getString(R.string.upd_card_title, r.version), getString(R.string.upd_card_sub)))
        val btns = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            isBaselineAligned = false
            setPadding(0, kit.px(8f), 0, 0)
        }
        btns.addView(kit.button(getString(R.string.upd_later), null, primary = false) {
            prefs.updateDismissed = r.version
            build()
        }, LinearLayout.LayoutParams(0, -1, 1f).apply { marginEnd = kit.px(8f) })
        btns.addView(kit.button(getString(R.string.upd_install), Glyph.Kind.CHEVRON) { UpdateUi.start(this, r) },
            LinearLayout.LayoutParams(0, -1, 1f))
        card.addView(btns)
        col.addView(card, kit.cardLp())
    }

    /** 登録したアプリ（10 枠）。 */
    private fun apps() {
        val slots = prefs.slots
        val n = slots.count { it != null }
        val card = kit.card(14f)
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(kit.text(getString(R.string.main_apps_heading), 17f, Ui.TEXT, bold = true), LinearLayout.LayoutParams(0, -2, 1f))
        head.addView(kit.chip("$n / ${Prefs.SLOT_COUNT}", Ui.ACCENT, Ui.ACCENT_SOFT))
        card.addView(head)
        val pm = packageManager
        for (r in 0 until 2) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, kit.px(10f), 0, 0) }
            for (k in 0 until 5) {
                val i = r * 5 + k
                val id = slots[i]
                val cell = FrameLayout(this).apply {
                    background = Ui.pressable(if (id == null) Ui.MUTED else Color.TRANSPARENT, 16 * resources.displayMetrics.density)
                    setPadding(kit.px(6f), kit.px(6f), kit.px(6f), kit.px(6f))
                }
                val img = ImageView(this)
                when {
                    id == null && i == n -> img.setImageDrawable(Glyph(Glyph.Kind.PLUS, Ui.ACCENT, Ui.ACCENT_SOFT))
                    id == null -> img.setImageDrawable(null)
                    Toggles.isToggle(id) -> img.setImageDrawable(Toggles.icon(id))
                    else -> img.setImageDrawable(try { pm.getApplicationIcon(id) } catch (_: Exception) { getDrawable(android.R.drawable.sym_def_app_icon) })
                }
                cell.addView(img, FrameLayout.LayoutParams(-1, kit.px(44f)))
                if (id != null || i == n) cell.setOnClickListener { openPicker(if (id == null) n else i) }
                row.addView(cell, LinearLayout.LayoutParams(0, kit.px(56f), 1f).apply { setMargins(kit.px(3f), 0, kit.px(3f), 0) })
            }
            card.addView(row)
        }
        // v2.2：ラベルは 1 行（収まらなければ字を小さく）。字の大きさが違っても 2 つの背の高さと上下の位置をそろえる
        val btns = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            isBaselineAligned = false
            setPadding(0, kit.px(14f), 0, 0)
        }
        btns.addView(kit.button(getString(R.string.main_add_apps), Glyph.Kind.PLUS, primary = false) {
            openPicker(minOf(n, Prefs.SLOT_COUNT - 1))
        }, LinearLayout.LayoutParams(0, -1, 1f).apply { marginEnd = kit.px(8f) })
        btns.addView(kit.button(getString(R.string.main_edit_on_bar), Glyph.Kind.EDIT, primary = false) { editOnBar() },
            LinearLayout.LayoutParams(0, -1, 1f))
        card.addView(btns)
        col.addView(card, kit.cardLp())
    }

    private fun openPicker(slot: Int) {
        startActivity(Intent(this, PickerActivity::class.java).putExtra(PickerActivity.EXTRA_SLOT, slot))
    }

    /** アプリ画面からの編集の入口：バーを編集モードにする（ホームへ戻ってバーで並べ替える）。 */
    private fun editOnBar() {
        if (!Overlay.granted(this)) {
            Toast.makeText(this, R.string.toast_overlay_first, Toast.LENGTH_LONG).show()
            return
        }
        DockService.start(this, DockService.ACTION_EDIT)
        Toast.makeText(this, R.string.main_edit_started, Toast.LENGTH_LONG).show()
        moveTaskToBack(true)
    }

    /** 初期設定の進み具合。全部済んでいれば 1 行だけ（ホームの一番下に置く）。 */
    private fun setupCard() {
        val list = Setup.steps(this)
        val n = Setup.doneCount(this)
        val all = n == list.size
        val card = kit.card(if (all) 6f else 14f)
        val sub = getString(R.string.main_setup_progress, n, list.size)
        card.addView(kit.row(Glyph.Kind.SHIELD, if (all) Ui.OK else Ui.WARN, getString(if (all) R.string.setup_redo else R.string.setup_title), sub, null) {
            startActivity(Intent(this, SetupActivity::class.java))
        })
        if (!all) {
            val icons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(kit.px(4f), kit.px(4f), 0, kit.px(8f)) }
            for (st in list) {
                val ok = Setup.done(this, st)
                icons.addView(kit.icon(if (ok) Glyph.Kind.CHECK else Setup.icon(st), if (ok) Ui.OK else Ui.SUB, if (ok) Ui.OK_SOFT else Ui.MUTED, 30f),
                    LinearLayout.LayoutParams(kit.px(30f), kit.px(30f)).apply { marginEnd = kit.px(6f) })
            }
            card.addView(icons)
            card.addView(kit.button(getString(R.string.main_setup_continue), Glyph.Kind.CHEVRON) {
                startActivity(Intent(this, SetupActivity::class.java))
            }, LinearLayout.LayoutParams(-1, -2))
        }
        col.addView(card, kit.cardLp())
    }

    /** 使い方：3 つの動作（なぞる・掴む・放す）。 */
    private fun howto() {
        val card = kit.card(14f)
        card.addView(kit.text(getString(R.string.main_howto_heading), 17f, Ui.TEXT, bold = true).apply { setPadding(0, 0, 0, kit.px(6f)) })
        val items = listOf(
            Triple(Glyph.Kind.SWIPE, R.string.howto_trace, R.string.howto_trace_sub),
            Triple(Glyph.Kind.MOVE, R.string.howto_grab, R.string.howto_grab_sub),
            Triple(Glyph.Kind.EDIT, R.string.howto_release, R.string.howto_release_sub),
        )
        for ((k, t, s) in items) card.addView(kit.row(k, Ui.ACCENT, getString(t), getString(s)))
        card.addView(kit.text(getString(R.string.howto_more), 13f, Ui.SUB).apply { setPadding(kit.px(4f), kit.px(6f), 0, 0) })
        col.addView(card, kit.cardLp())
    }

    private fun links() {
        val card = kit.card(8f)
        // 2.2.34（056）：プレビュー（見て学ぶ「使い方」と、細部を決める「設定」の間。触って調整する）
        card.addView(kit.row(Glyph.Kind.PREVIEW, Ui.ACCENT, getString(R.string.preview_title), getString(R.string.preview_sub)) {
            startActivity(Intent(this, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_PAGE, SettingsActivity.PAGE_PREVIEW))
        })
        card.addView(kit.divider())
        card.addView(kit.row(Glyph.Kind.GEAR, Ui.ACCENT, getString(R.string.settings_title), getString(R.string.settings_sub)) {
            startActivity(Intent(this, SettingsActivity::class.java))
        })
        card.addView(kit.divider())
        card.addView(kit.row(Glyph.Kind.QR, Color.rgb(120, 80, 210), getString(R.string.qr_share), getString(R.string.qr_share_sub)) {
            startActivity(Intent(this, QrActivity::class.java).putExtra(QrActivity.EXTRA_MODE, QrActivity.MODE_SHARE))
        })
        card.addView(kit.divider())
        card.addView(kit.row(Glyph.Kind.CAMERA, Color.rgb(120, 80, 210), getString(R.string.qr_receive), getString(R.string.qr_receive_sub)) {
            startActivity(Intent(this, QrActivity::class.java).putExtra(QrActivity.EXTRA_MODE, QrActivity.MODE_RECEIVE))
        })
        card.addView(kit.divider())
        card.addView(kit.row(Glyph.Kind.TILE, Ui.OK, getString(R.string.tile_add), getString(
            if (TileAdder.supported()) R.string.tile_add_sub else R.string.tile_add_manual)) {
            if (TileAdder.supported()) TileAdder.request(this, glove = false) { ok ->
                if (ok) Toast.makeText(this, R.string.tile_added, Toast.LENGTH_SHORT).show()
            } else Toast.makeText(this, R.string.tile_add_manual, Toast.LENGTH_LONG).show()
        })
        col.addView(card, kit.cardLp())
    }

    /**
     * 2.2.31（064）の配置プリセット 3 枠。2.2.32（067）で設定「バーの見た目」の奥から、ホームの「通知パネルにタイルを置く」の下の別枠へ移した。
     * 空き枠：押すと今の配置と形を登録。登録済み：押すとその配置と形に切り替え、長押しで上書き・空にする。
     * 保存先（Prefs の preset_1〜3）は変えていない。
     */
    private fun presets() {
        val d = resources.displayMetrics.density
        val card = kit.card(14f)
        card.addView(kit.row(Glyph.Kind.LAYERS, Ui.ACCENT, getString(R.string.preset_title), getString(R.string.preset_sub)))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, kit.px(4f), 0, 0) }
        for (i in 0 until Prefs.PRESET_COUNT) {
            val info = prefs.presetInfo(i)
            val b = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(kit.px(4f), kit.px(10f), kit.px(4f), kit.px(10f))
                if (info == null) {
                    background = Ui.pressable(Color.WHITE, 16 * d, Ui.LINE, d)
                    addView(kit.icon(Glyph.Kind.PLUS, Ui.SUB, null, 36f))
                    addView(kit.text(getString(R.string.preset_name, i + 1), 12.5f, Ui.SUB, bold = true).apply { gravity = Gravity.CENTER; setPadding(0, kit.px(6f), 0, 0) })
                    addView(kit.text(getString(R.string.preset_empty), 11.5f, Ui.SUB).apply { gravity = Gravity.CENTER })
                    contentDescription = getString(R.string.preset_name, i + 1) + " " + getString(R.string.preset_empty)
                    setOnClickListener { registerPreset(i, getString(R.string.preset_saved, i + 1)) }
                } else {
                    background = Ui.pressable(Ui.ACCENT_SOFT, 16 * d, Ui.ACCENT, 2 * d)
                    addView(kit.icon(if (info.first) Glyph.Kind.ROTATE else Glyph.Kind.LENGTH, Ui.ACCENT, Color.WHITE, 36f))
                    addView(kit.text(getString(R.string.preset_name, i + 1), 12.5f, Ui.TEXT, bold = true).apply { gravity = Gravity.CENTER; setPadding(0, kit.px(6f), 0, 0) })
                    val sub = presetWhere(info.first, info.second)
                    addView(kit.text(sub, 11.5f, Ui.ACCENT).apply { gravity = Gravity.CENTER })
                    contentDescription = getString(R.string.preset_name, i + 1) + " " + sub
                    setOnClickListener {
                        if (prefs.applyPreset(i)) {
                            refreshDock()
                            build()
                            Toast.makeText(this@MainActivity, getString(R.string.preset_applied, i + 1), Toast.LENGTH_SHORT).show()
                        }
                    }
                    setOnLongClickListener { presetMenu(i); true }
                }
            }
            row.addView(b, LinearLayout.LayoutParams(0, -1, 1f).apply { setMargins(if (i == 0) 0 else kit.px(4f), 0, if (i == Prefs.PRESET_COUNT - 1) 0 else kit.px(4f), 0) })
        }
        card.addView(row)
        col.addView(card, kit.cardLp())
    }

    private fun registerPreset(i: Int, done: String) {
        prefs.savePreset(i)
        build()
        Toast.makeText(this, done, Toast.LENGTH_SHORT).show()
    }

    /** 登録済みの枠の長押し：今の配置で上書き／この枠を空にする／やめる。 */
    private fun presetMenu(i: Int) {
        val items = arrayOf(getString(R.string.preset_overwrite), getString(R.string.picker_remove))
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.preset_name, i + 1))
            .setItems(items) { _, which ->
                if (which == 0) registerPreset(i, getString(R.string.preset_overwritten, i + 1))
                else {
                    prefs.clearPreset(i)
                    build()
                    Toast.makeText(this, getString(R.string.preset_cleared, i + 1), Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(R.string.qr_cancel, null)
            .show()
    }

    /** 枠の添え書き：向きと付いている壁（例「横・下」「縦・右」）。壁に付いていなければ向きだけ。 */
    private fun presetWhere(vertical: Boolean, snap: Int): String {
        val o = getString(if (vertical) R.string.orient_v else R.string.orient_h)
        val w = when {
            snap and Prefs.SNAP_LEFT != 0 -> getString(R.string.tr_snap_l)
            snap and Prefs.SNAP_RIGHT != 0 -> getString(R.string.tr_snap_r)
            snap and Prefs.SNAP_BOTTOM != 0 -> getString(R.string.tr_snap_b)
            else -> null
        }
        return if (w == null) o else "$o・$w"
    }

    private fun refreshDock() {
        if (DockService.running) startService(Intent(this, DockService::class.java).setAction(DockService.ACTION_REFRESH))
    }

    private fun appVersion(): String = try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: ""
    } catch (_: Exception) {
        ""
    }
}
