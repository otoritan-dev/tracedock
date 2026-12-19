package io.github.okayokay312.tracedock

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import kotlin.concurrent.thread

/**
 * アプリを選ぶ画面（v2.1：続けて登録できる）。
 *
 * - 上に今のバーの並びを出す。入れる先（枠）は青い輪。並びのアイコンを押すと、その枠の入れ替えに切り替わる
 * - 下のグリッドで選ぶと枠に入り、画面は閉じずに次の空き枠へ進む（v2 は 1 つ選ぶたびに閉じていた＝A2）
 * - ✓ の付いたアプリをもう一度押すと外れる。終わったら「完了」
 * - v2.2.2（007）：並びで選んでいる枠（青い輪）の右上に ×。押すとその枠の登録を外す（説明文を読まなくても消し方が分かるように）
 * - 一番上に端末のスイッチ（ライト等・B4）
 */
class PickerActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var kit: Kit
    private var all: List<LaunchableApp> = emptyList()
    private var shown: List<LaunchableApp> = emptyList()
    private var target = 0
    private var countView: TextView? = null
    private var searchBox: EditText? = null
    private lateinit var titleView: TextView
    private lateinit var strip: LinearLayout
    private lateinit var stripScroll: HorizontalScrollView
    private lateinit var togglesRow: LinearLayout
    private lateinit var doneButton: TextView
    private lateinit var adapter: BaseAdapter
    private var regSet: Set<String> = emptySet()
    private val iconCache = HashMap<String, android.graphics.drawable.Drawable>()

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Lang.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        kit = Kit(this)
        val slot = savedInstanceState?.getInt(STATE_TARGET) ?: intent.getIntExtra(EXTRA_SLOT, -1)
        if (slot !in 0 until Prefs.SLOT_COUNT) { finish(); return }
        target = slot.coerceAtMost(registered().size)

        val d = resources.displayMetrics.density
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.BG)
        }
        applySystemBarPadding(root)

        // 題と「完了」
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(kit.px(18f), kit.px(14f), kit.px(12f), kit.px(2f))
        }
        titleView = kit.text("", 21f, Ui.TEXT, bold = true)
        head.addView(titleView, LinearLayout.LayoutParams(0, -2, 1f))
        doneButton = kit.text(getString(R.string.picker_done), 15f, Color.WHITE, bold = true).apply {
            background = Ui.pressable(Ui.OK, 20 * d)
            setPadding(kit.px(16f), kit.px(9f), kit.px(16f), kit.px(9f))
            val g = Glyph(Glyph.Kind.CHECK, Color.WHITE)
            g.setBounds(0, 0, kit.px(18f), kit.px(18f))
            setCompoundDrawablesRelative(g, null, null, null)
            compoundDrawablePadding = kit.px(6f)
            setOnClickListener { finish() }
        }
        head.addView(doneButton)
        root.addView(head)
        root.addView(kit.text(getString(R.string.picker_hint), 13f, Ui.SUB).apply { setPadding(kit.px(18f), 0, kit.px(18f), kit.px(8f)) })

        // 今のバーの並び（暗い帯の上にアイコン）
        // v2.2.7（024）：枠ごとに × の分（上に X_DP/2）を取っているので、帯の上の余白はその分だけ削り、上下をそろえる。
        // 横にずらした時に端のアイコン・＋の枠が帯の丸い端の外へ出ないよう、帯の形で切る（clipToOutline）
        strip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(kit.px(STRIP_SIDE_DP), kit.px(STRIP_V_DP), kit.px(STRIP_SIDE_DP), kit.px(STRIP_V_DP + X_DP / 2f))
        }
        stripScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            background = Ui.rounded(Ui.DARK, 34 * d)
            clipToOutline = true
            isHorizontalFadingEdgeEnabled = true
            setFadingEdgeLength(kit.px(28f))
            addView(strip)
        }
        root.addView(stripScroll, LinearLayout.LayoutParams(-1, -2).apply { setMargins(kit.px(14f), 0, kit.px(14f), kit.px(10f)) })

        val search = EditText(this).apply {
            hint = getString(R.string.picker_search)
            setSingleLine()
            textSize = 16f
            background = Ui.rounded(Color.WHITE, 16 * d, Ui.LINE, 1 * d)
            setPadding(kit.px(14f), kit.px(11f), kit.px(14f), kit.px(11f))
        }
        root.addView(search, LinearLayout.LayoutParams(-1, -2).apply { setMargins(kit.px(14f), 0, kit.px(14f), 0) })

        // 端末のスイッチ（検索中は隠す）
        togglesRow = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(kit.px(12f), kit.px(10f), kit.px(12f), 0)
        }
        togglesRow.addView(kit.text(getString(R.string.picker_toggles), 13f, Ui.SUB, bold = true))
        // v2.2.23（054）：6 個を 1 列に並べる（v2.2.21・050 の「収まらない時は 2 段に折る」はやめた）。
        // 升・アイコン・名前を小さくして区画の高さを抑える。名前は 1 行で、入らない時は字を小さくする
        val tRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (id in Toggles.all(this)) {
            val cell = cell(Toggles.icon(id), Toggles.label(this, id), TOGGLE_ICON_DP, compact = true).apply {
                setOnClickListener { pick(id, this) }
                tag = id
            }
            tRow.addView(cell, LinearLayout.LayoutParams(0, -2, 1f))
        }
        togglesRow.addView(tRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = kit.px(4f) })
        root.addView(togglesRow)

        countView = kit.text(getString(R.string.picker_loading), 12f, Ui.SUB).apply { setPadding(kit.px(18f), kit.px(8f), kit.px(18f), kit.px(2f)) }
        root.addView(countView)

        val grid = GridView(this).apply {
            numColumns = GridView.AUTO_FIT
            columnWidth = kit.px(84f)
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
            verticalSpacing = kit.px(4f)
            setPadding(kit.px(8f), 0, kit.px(8f), kit.px(16f))
            clipToPadding = false
            selector = Ui.rounded(Color.argb(40, 40, 120, 200), 16 * d)
        }
        root.addView(grid, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)

        adapter = object : BaseAdapter() {
            override fun getCount() = shown.size
            override fun getItem(position: Int) = shown[position]
            override fun getItemId(position: Int) = position.toLong()
            override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
                val app = shown[position]
                val name = if (app.label == app.appLabel) app.label else "${app.label}\n${app.appLabel}"
                val c = (convertView as? LinearLayout) ?: cell(null, "", 54f).apply { layoutParams = AbsListView.LayoutParams(-1, -2) }
                bindCell(c, app.icon, name, app.pkg in regSet)
                return c
            }
        }
        grid.adapter = adapter
        grid.setOnItemClickListener { _, view, position, _ -> pick(shown[position].pkg, view) }
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) = filter(s?.toString().orEmpty())
        })
        searchBox = search
        refreshTop()
        load()
        if (needsInstalledAppsPermission()) requestPermissions(arrayOf(PERM_INSTALLED_APPS), 1)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_TARGET, target)
    }

    override fun onResume() {
        super.onResume()
        DockService.screenShown(this)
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


    private fun registered(): List<String> = prefs.slots.filterNotNull()

    /** 選んだ：未登録なら入れる先へ入れて次の空き枠へ。登録済みなら外す。 */
    private fun pick(id: String, view: View?) {
        val list = registered().toMutableList()
        val at = list.indexOf(id)
        if (at >= 0) {
            list.removeAt(at)
            if (at < target) target--
            target = target.coerceIn(0, list.size)
        } else {
            when {
                target < list.size -> list[target] = id
                list.size < Prefs.SLOT_COUNT -> list.add(id)
                else -> { Toast.makeText(this, R.string.picker_full, Toast.LENGTH_SHORT).show(); return }
            }
            target = list.size // 次の空き枠
        }
        prefs.slots = list
        view?.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        if (DockService.running) startService(Intent(this, DockService::class.java).setAction(DockService.ACTION_REFRESH))
        refreshTop()
        adapter.notifyDataSetChanged()
        if (at < 0 && target >= Prefs.SLOT_COUNT) Toast.makeText(this, R.string.picker_full, Toast.LENGTH_SHORT).show()
    }

    /** 並びの × ：その枠の登録を外す。入れる先はその場所のまま（後ろの登録が詰まって来るか、空き枠になる）。 */
    private fun removeAt(i: Int, view: View?) {
        // 外すと次の登録が同じ場所へ詰まり、× も同じ所に出る。二度押し・押し続けで次々に外れないよう、少しの間は受け付けない
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastRemoveAt < REMOVE_GUARD_MS) return
        lastRemoveAt = now
        val list = registered().toMutableList()
        if (i !in list.indices) return
        list.removeAt(i)
        target = i.coerceIn(0, list.size)
        prefs.slots = list
        view?.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        if (DockService.running) startService(Intent(this, DockService::class.java).setAction(DockService.ACTION_REFRESH))
        refreshTop()
        adapter.notifyDataSetChanged()
    }

    private var lastRemoveAt = 0L

    private fun iconOf(id: String) = iconCache.getOrPut(id) {
        if (Toggles.isToggle(id)) Toggles.icon(id)
        else try { packageManager.getApplicationIcon(id) } catch (_: Exception) { getDrawable(android.R.drawable.sym_def_app_icon)!! }
    }

    /** 題・並び・スイッチの印を今の状態に合わせる。 */
    private fun refreshTop() {
        val list = registered()
        regSet = list.toSet()
        titleView.text = when {
            target >= Prefs.SLOT_COUNT -> getString(R.string.picker_title_full)
            target < list.size -> getString(R.string.picker_title_replace, target + 1)
            else -> getString(R.string.picker_title_add, target + 1)
        }
        doneButton.text = getString(R.string.picker_done_n, list.size)
        strip.removeAllViews()
        val size = kit.px(46f)
        val d = resources.displayMetrics.density
        list.forEachIndexed { i, id ->
            // 右上の × の分だけ上と右に余白を取る（× がアイコンに少し重なる）
            val f = FrameLayout(this).apply {
                setPadding(0, kit.px(X_DP / 2f), kit.px(X_DP / 2f), 0)
                val ring = FrameLayout(this@PickerActivity).apply {
                    setPadding(kit.px(4f), kit.px(4f), kit.px(4f), kit.px(4f))
                    if (i == target) background = Ui.rounded(Color.TRANSPARENT, 14 * d, Ui.ACCENT, 3 * d)
                    addView(ImageView(this@PickerActivity).apply { setImageDrawable(iconOf(id)) }, FrameLayout.LayoutParams(size, size))
                }
                addView(ring)
                setOnClickListener { target = i; refreshTop(); adapter.notifyDataSetChanged() }
            }
            val cell = FrameLayout(this).apply { addView(f) }
            if (i == target) {
                // 選んでいる枠の × ：1 回押すと、この枠の登録を外す（後ろの登録は 1 つずつ前へ詰まる）
                cell.addView(badge(Glyph(Glyph.Kind.CLOSE, Color.WHITE, Ui.DANGER)).apply {
                    contentDescription = getString(R.string.picker_remove)
                    setOnClickListener { v -> removeAt(i, v) }
                }, FrameLayout.LayoutParams(kit.px(X_DP), kit.px(X_DP), Gravity.TOP or Gravity.END))
            }
            strip.addView(cell, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = kit.px(2f) })
        }
        if (list.size < Prefs.SLOT_COUNT) {
            // 空き枠（＋）。入れる先なら青い輪。v2.2.7（024）：アプリの枠と同じ作り（× の分の余白は輪の外）にし、
            // 青い輪が × の余白まで縦に伸びて帯の端からはみ出さないようにした
            val plus = FrameLayout(this).apply {
                setPadding(0, kit.px(X_DP / 2f), kit.px(X_DP / 2f), 0)
                addView(FrameLayout(this@PickerActivity).apply {
                    setPadding(kit.px(4f), kit.px(4f), kit.px(4f), kit.px(4f))
                    if (target >= list.size) background = Ui.rounded(Color.TRANSPARENT, 14 * d, Ui.ACCENT, 3 * d)
                    addView(ImageView(this@PickerActivity).apply {
                        setImageDrawable(Glyph(Glyph.Kind.PLUS, Color.WHITE, Color.argb(70, 120, 220, 255)))
                    }, FrameLayout.LayoutParams(size, size))
                })
                setOnClickListener { target = list.size; refreshTop(); adapter.notifyDataSetChanged() }
            }
            strip.addView(plus)
        }
        strip.post {
            val v = strip.getChildAt(target.coerceAtMost(strip.childCount - 1)) ?: return@post
            stripScroll.smoothScrollTo((v.left - stripScroll.width / 2 + v.width / 2).coerceAtLeast(0), 0)
        }
        // スイッチの ✓
        val reg = list.toSet()
        for (r in 1 until togglesRow.childCount) {
            val tRow = togglesRow.getChildAt(r) as LinearLayout
            for (k in 0 until tRow.childCount) {
                val c = tRow.getChildAt(k) as? LinearLayout ?: continue
                val id = c.tag as String
                bindCell(c, Toggles.icon(id), Toggles.label(this, id), id in reg)
            }
        }
    }

    /** 並びの × とグリッドの ✓ の丸（v2.2.7・026：同じ大きさ・同じ作り。白い縁の中に色の丸）。 */
    private fun badge(g: Glyph, dp: Float = X_DP): ImageView = ImageView(this).apply {
        setImageDrawable(g)
        background = Ui.rounded(Color.WHITE, dp * resources.displayMetrics.density)
        val p = kit.px(2f)
        setPadding(p, p, p, p)
    }

    /**
     * グリッドの 1 マス（アイコン・名前・登録済みの ✓）。
     * v2.2.7（026）：アイコンの枠を中身の大きさにして真ん中に置く（v2.2.6 までは枠がマスの幅いっぱいに広がり、アイコンが左に
     * 寄って名前の真ん中とずれ、✓ もマスの右端に付いていた）。名前の段は 2 行の高さで固定し、アプリ名と別名は別の行
     * （改行を入れた 1 つの文では省略の「…」が効かず、3 行目が下の段に食い込んでいた）。
     */
    private fun cell(icon: android.graphics.drawable.Drawable?, name: String, iconDp: Float, compact: Boolean = false): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            // v2.2.23（054）：端末のスイッチの升（compact）は、余白・✓・名前を詰めて 1 列に 6 個入る大きさにする
            if (compact) setPadding(kit.px(1f), kit.px(4f), kit.px(1f), kit.px(4f)) else setPadding(0, kit.px(8f), 0, kit.px(6f))
            val m = kit.px(if (compact) 4f else 5f)
            val badgeDp = if (compact) CHECK_SMALL_DP else X_DP
            val f = FrameLayout(this@PickerActivity)
            f.addView(ImageView(this@PickerActivity).apply { setImageDrawable(icon) }, FrameLayout.LayoutParams(kit.px(iconDp), kit.px(iconDp)).apply { setMargins(m, m, m, m) })
            f.addView(badge(Glyph(Glyph.Kind.CHECK, Color.WHITE, Ui.OK), badgeDp).apply { visibility = View.GONE },
                FrameLayout.LayoutParams(kit.px(badgeDp), kit.px(badgeDp), Gravity.END or Gravity.TOP))
            addView(f, LinearLayout.LayoutParams(-2, -2))
            val names = LinearLayout(this@PickerActivity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(kit.px(if (compact) 0f else 4f), kit.px(if (compact) 1f else 2f), kit.px(if (compact) 0f else 4f), 0)
                tag = compact
            }
            fun line() = kit.text("", if (compact) 11f else 12f, Ui.TEXT).apply {
                gravity = Gravity.CENTER
                ellipsize = TextUtils.TruncateAt.END
            }
            val main = line()
            if (compact) {
                // 1 行に収まらない名前（「インターネット」など）は 8sp まで字を小さくする
                main.maxLines = 1
                main.setAutoSizeTextTypeUniformWithConfiguration(8, 11, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
                names.addView(main, LinearLayout.LayoutParams(-1, main.lineHeight + kit.px(1f)))
                names.addView(line().apply { visibility = View.GONE }, LinearLayout.LayoutParams(-1, -2))
                addView(names, LinearLayout.LayoutParams(-1, -2))
            } else {
                names.addView(main, LinearLayout.LayoutParams(-1, -2))
                names.addView(line().apply { maxLines = 1 }, LinearLayout.LayoutParams(-1, -2))
                addView(names, LinearLayout.LayoutParams(-1, main.lineHeight * 2 + kit.px(2f)))
            }
            bindName(this, name)
        }

    /** 名前の段：「名前」だけなら 2 行まで、「名前\n別名」なら 1 行ずつ。 */
    private fun bindName(c: LinearLayout, name: String) {
        val names = c.getChildAt(1) as LinearLayout
        val main = names.getChildAt(0) as TextView
        val sub = names.getChildAt(1) as TextView
        val parts = name.split('\n', limit = 2)
        main.text = parts[0]
        main.maxLines = if (parts.size > 1 || names.tag == true) 1 else 2
        sub.text = parts.getOrElse(1) { "" }
        sub.visibility = if (parts.size > 1) View.VISIBLE else View.GONE
    }

    private fun bindCell(c: LinearLayout, icon: android.graphics.drawable.Drawable?, name: String, on: Boolean) {
        val f = c.getChildAt(0) as FrameLayout
        (f.getChildAt(0) as ImageView).setImageDrawable(icon)
        f.getChildAt(1).visibility = if (on) View.VISIBLE else View.GONE
        bindName(c, name)
        val names = c.getChildAt(1) as LinearLayout
        (names.getChildAt(0) as TextView).setTextColor(if (on) Ui.OK else Ui.TEXT)
        (names.getChildAt(1) as TextView).setTextColor(if (on) Ui.OK else Ui.SUB)
        val r = if ((names.tag as? Boolean) == true) 12f else 16f
        c.background = if (on) Ui.rounded(Ui.OK_SOFT, r * resources.displayMetrics.density) else null
    }

    private fun load() {
        thread {
            val apps = Apps.loadLaunchable(this)
            runOnUiThread {
                all = apps
                filter(searchBox?.text?.toString().orEmpty())
            }
        }
    }

    private fun needsInstalledAppsPermission(): Boolean = try {
        packageManager.getPermissionInfo(PERM_INSTALLED_APPS, 0)
        checkSelfPermission(PERM_INSTALLED_APPS) != android.content.pm.PackageManager.PERMISSION_GRANTED
    } catch (_: Exception) {
        false
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        load()
    }

    private fun filter(q: String) {
        val key = Apps.normalize(q)
        shown = if (key.isEmpty()) all else all.filter { it.searchKey.contains(key) }
        togglesRow.visibility = if (key.isEmpty()) View.VISIBLE else View.GONE
        adapter.notifyDataSetChanged()
        countView?.text = if (key.isEmpty()) getString(R.string.picker_count_all, all.size)
        else getString(R.string.picker_count_filtered, shown.size, all.size)
    }

    companion object {
        const val EXTRA_SLOT = "slot"
        /** 並びの × の大きさ（dp）。 */
        private const val X_DP = 24f
        /** v2.2.23（054）：端末のスイッチの升（1 列に 6 個）のアイコンと ✓ の大きさ */
        private const val TOGGLE_ICON_DP = 30f
        private const val CHECK_SMALL_DP = 18f
        /** 並びの帯の左右の余白と、上下の余白（× の分を除いた所。v2.2.7・024）。 */
        private const val STRIP_SIDE_DP = 14f
        private const val STRIP_V_DP = 6f
        /** × で外した直後、次の × を受け付けない時間（ms）。 */
        private const val REMOVE_GUARD_MS = 600L
        private const val STATE_TARGET = "target"
        private const val PERM_INSTALLED_APPS = "com.android.permission.GET_INSTALLED_APPS"
    }
}
