package io.github.okayokay312.tracedock

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import kotlin.math.roundToInt

/** 画面の色と部品の背景。 */
object Ui {
    val BG = Color.rgb(243, 245, 249)
    val CARD = Color.WHITE
    val TEXT = Color.rgb(27, 30, 39)
    val SUB = Color.rgb(95, 102, 117)
    val LINE = Color.rgb(221, 226, 234)
    val ACCENT = Color.rgb(24, 112, 220)
    val ACCENT_SOFT = Color.rgb(228, 239, 253)
    val OK = Color.rgb(30, 140, 80)
    val OK_SOFT = Color.rgb(222, 243, 230)
    val WARN = Color.rgb(222, 132, 20)
    val WARN_SOFT = Color.rgb(253, 239, 219)
    val DANGER = Color.rgb(205, 60, 60)
    val DARK = Color.rgb(22, 26, 36)
    val MUTED = Color.rgb(234, 237, 243)

    fun rounded(fill: Int, radius: Float, stroke: Int = 0, strokeW: Float = 0f) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = radius
        if (strokeW > 0) setStroke(strokeW.toInt().coerceAtLeast(1), stroke)
    }

    /** 押すと波紋が出る背景。 */
    fun pressable(fill: Int, radius: Float, stroke: Int = 0, strokeW: Float = 0f): Drawable =
        RippleDrawable(ColorStateList.valueOf(Color.argb(40, 24, 112, 220)), rounded(fill, radius, stroke, strokeW), rounded(Color.WHITE, radius))
}

/**
 * 画面の部品（C：デザインの作り替え）。設定・ホーム・ウィザード・アプリ選択で同じ見た目にそろえる。
 * 白いカード、丸い色の下地に線のアイコン、押せる行、プレビューつきの選択肢。
 */
class Kit(private val c: Context) {
    private val d = c.resources.displayMetrics.density
    fun px(v: Float) = (v * d).roundToInt()

    fun card(padDp: Float = 16f): LinearLayout = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL
        background = Ui.rounded(Ui.CARD, 22 * d)
        elevation = 1.5f * d
        val p = px(padDp)
        setPadding(p, p, p, p)
    }

    fun cardLp() = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = px(14f) }

    fun icon(kind: Glyph.Kind, tint: Int, bg: Int?, sizeDp: Float = 40f): ImageView = ImageView(c).apply {
        setImageDrawable(Glyph(kind, tint, bg))
        layoutParams = LinearLayout.LayoutParams(px(sizeDp), px(sizeDp))
    }

    fun text(s: CharSequence, size: Float, color: Int = Ui.TEXT, bold: Boolean = false): TextView = TextView(c).apply {
        text = s
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(Typeface.DEFAULT, Typeface.BOLD)
        setLineSpacing(0f, 1.15f)
    }

    /** 区切りの見出し（カードの上の小さな字）。 */
    fun section(s: String): TextView = text(s, 13.5f, Ui.SUB, bold = true).apply {
        setPadding(px(6f), px(18f), 0, px(8f))
        letterSpacing = 0.04f
    }

    /**
     * 1 行：左に色の下地つきアイコン、題と説明、右に部品（スイッチなど）か「›」。
     */
    fun row(kind: Glyph.Kind, color: Int, title: String, sub: String? = null, trailing: View? = null, onClick: (() -> Unit)? = null): LinearLayout =
        LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = px(60f)
            setPadding(px(4f), px(8f), px(4f), px(8f))
            if (onClick != null) {
                background = Ui.pressable(Color.TRANSPARENT, 14 * d)
                setOnClickListener { onClick() }
            }
            addView(icon(kind, color, soft(color), 40f))
            val col = LinearLayout(c).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(px(14f), 0, px(8f), 0)
                addView(text(title, 16f, Ui.TEXT, bold = true))
                if (sub != null) addView(text(sub, 13f, Ui.SUB).apply { setPadding(0, px(2f), 0, 0) })
            }
            addView(col, LinearLayout.LayoutParams(0, -2, 1f))
            when {
                trailing != null -> addView(trailing)
                onClick != null -> addView(icon(Glyph.Kind.CHEVRON, Ui.SUB, null, 20f))
            }
        }

    /** 色の薄い版（アイコンの下地）。 */
    fun soft(color: Int): Int = Color.argb(34, Color.red(color), Color.green(color), Color.blue(color))

    @SuppressLint("UseSwitchCompatOrMaterialCode")
    fun switch(checked: Boolean, onChange: (Boolean) -> Unit): Switch = Switch(c).apply {
        isChecked = checked
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        thumbTintList = ColorStateList(states, intArrayOf(Ui.ACCENT, Color.WHITE))
        trackTintList = ColorStateList(states, intArrayOf(Color.argb(120, 24, 112, 220), Color.rgb(190, 196, 206)))
        setOnCheckedChangeListener { _, v -> onChange(v) }
    }

    /** 横並びの選択肢（アイコン＋字）。選んでいる物は色つき。 */
    fun segmented(options: List<Pair<Glyph.Kind?, String>>, selected: Int, onSelect: (Int) -> Unit): LinearLayout {
        val bar = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            background = Ui.rounded(Ui.MUTED, 16 * d)
            setPadding(px(4f), px(4f), px(4f), px(4f))
        }
        val cells = mutableListOf<TextView>()
        fun paint(sel: Int) {
            cells.forEachIndexed { i, t ->
                val on = i == sel
                t.setTextColor(if (on) Ui.ACCENT else Ui.SUB)
                t.background = if (on) Ui.rounded(Color.WHITE, 12 * d) else null
                t.elevation = if (on) 1f * d else 0f
                (t.compoundDrawablesRelative[1] as? Glyph)?.color = if (on) Ui.ACCENT else Ui.SUB
                t.invalidate()
            }
        }
        options.forEachIndexed { i, (kind, label) ->
            val t = text(label, 13.5f, Ui.SUB, bold = true).apply {
                gravity = Gravity.CENTER
                setPadding(px(4f), px(8f), px(4f), px(8f))
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                if (kind != null) {
                    val g = Glyph(kind, Ui.SUB)
                    g.setBounds(0, 0, px(22f), px(22f))
                    setCompoundDrawablesRelative(null, g, null, null)
                    compoundDrawablePadding = px(4f)
                }
                setOnClickListener { paint(i); onSelect(i) }
            }
            cells += t
            bar.addView(t, LinearLayout.LayoutParams(0, -1, 1f))
        }
        paint(selected)
        return bar
    }

    /**
     * ボタン。primary は塗り、そうでなければ枠だけ。
     * v2.2：ラベルは折り返さない（1 行に収まらなければ字を小さくする。並べたボタンの背の高さがそろう）。
     */
    fun button(label: String, kind: Glyph.Kind? = null, primary: Boolean = true, onClick: () -> Unit): TextView =
        OneLineText(c).apply {
            text = label
            textSize = if (primary) 17f else 15f
            setTextColor(if (primary) Color.WHITE else Ui.ACCENT)
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER
            minHeight = px(if (primary) 58f else 48f)
            setPadding(px(14f), px(10f), px(14f), px(10f))
            background = if (primary) Ui.pressable(Ui.ACCENT, 18 * d) else Ui.pressable(Color.WHITE, 16 * d, Ui.LINE, 1.2f * d)
            if (kind != null) {
                val g = Glyph(kind, if (primary) Color.WHITE else Ui.ACCENT)
                g.setBounds(0, 0, px(22f), px(22f))
                setCompoundDrawablesRelative(g, null, null, null)
                compoundDrawablePadding = px(10f)
                // v2.2.7（②）：絵と字のまとまりをボタンの真ん中に（16 か所のボタンすべて）
                centerWithIcon = true
            }
            setOnClickListener { onClick() }
        }

    /** 目盛り：アイコン・題・値、その下にスライダー。 */
    fun slider(kind: Glyph.Kind, label: String, unit: String, min: Int, max: Int, value: Int,
               onChange: (Int) -> Unit, onStop: () -> Unit): LinearLayout =
        slider(kind, label, min, max, value, { "$it$unit" }, null, onChange, onStop)

    /** 目盛り（値の見せ方と、触り始めの合図を選べる版）。 */
    fun slider(kind: Glyph.Kind, label: String, min: Int, max: Int, value: Int, fmt: (Int) -> String,
               onStart: (() -> Unit)?, onChange: (Int) -> Unit, onStop: () -> Unit): LinearLayout {
        val box = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(4f), px(6f), px(4f), px(4f))
        }
        val head = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(icon(kind, Ui.ACCENT, Ui.ACCENT_SOFT, 34f))
        head.addView(text(label, 15f, Ui.TEXT, bold = true).apply { setPadding(px(12f), 0, 0, 0) }, LinearLayout.LayoutParams(0, -2, 1f))
        val v = text("", 15f, Ui.ACCENT, bold = true).apply {
            // v2.2.1：数値の幅で見出しの折り返しが変わって目盛りが上下しないよう、一番広い値の幅に固定する
            gravity = Gravity.END
            minWidth = (min..max).maxOf { paint.measureText(fmt(it)) }.let { kotlin.math.ceil(it).toInt() + px(2f) }
        }
        head.addView(v)
        fun show(x: Int) { v.text = fmt(x) }
        show(value)
        box.addView(head)
        box.addView(SeekBar(c).apply {
            this.max = max - min
            progress = (value - min).coerceIn(0, max - min)
            progressTintList = ColorStateList.valueOf(Ui.ACCENT)
            thumbTintList = ColorStateList.valueOf(Ui.ACCENT)
            setPadding(px(16f), px(10f), px(16f), px(6f))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    show(p + min)
                    if (fromUser) onChange(p + min)
                }
                override fun onStartTrackingTouch(s: SeekBar?) { onStart?.invoke() }
                override fun onStopTrackingTouch(s: SeekBar?) = onStop()
            })
        })
        return box
    }

    /** 札（状態の表示）。 */
    fun chip(s: String, fg: Int, bg: Int, kind: Glyph.Kind? = null): TextView = text(s, 13.5f, fg, bold = true).apply {
        background = Ui.rounded(bg, 30 * d)
        setPadding(px(12f), px(6f), px(12f), px(6f))
        gravity = Gravity.CENTER_VERTICAL
        if (kind != null) {
            val g = Glyph(kind, fg)
            g.setBounds(0, 0, px(16f), px(16f))
            setCompoundDrawablesRelative(g, null, null, null)
            compoundDrawablePadding = px(6f)
        }
    }

    fun divider(): View = View(c).apply {
        setBackgroundColor(Ui.LINE)
        layoutParams = LinearLayout.LayoutParams(-1, maxOf(1, px(0.8f))).apply { setMargins(px(58f), px(2f), 0, px(2f)) }
    }
}

/**
 * 1 行で表示する字（v2.2：ホームの「アプリを選ぶ」が「ぶ」だけ次の行に落ちて背が高くなっていたため）。
 * 幅に収まらない時は、折り返さずに字を小さくする（元の 60% まで。それでも入らなければ末尾を「…」）。
 */
class OneLineText(c: Context) : TextView(c) {
    private var base = 0f

    /**
     * v2.2.7（②）：左に付けた絵と字を 1 つのまとまりにして、ボタンの真ん中に置く（v2.2.4・016 の言語選択と同じ作り）。
     * 幅を決められた時、左右の余白を「余った幅の半分」にそろえる（v2.2.6 までは絵がボタンの左端、字が真ん中で離れて見えた）。
     */
    var centerWithIcon = false
    /** 左右の余白の最小（作った時の余白）。 */
    private var minPadH = -1

    init {
        maxLines = 1
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.END
    }

    override fun setTextSize(size: Float) {
        super.setTextSize(size)
        base = textSize
    }

    private val probe = android.graphics.Paint()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (base == 0f) base = textSize
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED) return
        val icon = if (centerWithIcon) compoundDrawablesRelative[0] else null
        if (icon != null && minPadH < 0) minPadH = paddingLeft
        // 元の大きさで測って、収まる大きさを決める。今と同じなら何もしない（測り直しを繰り返さない）。
        // まとまりを真ん中に置く時は、広げた余白ではなく作った時の余白で測る（余白を広げた分で字を縮めない）
        val iconW = if (icon != null) icon.bounds.width() + compoundDrawablePadding else 0
        val avail = if (icon != null) measuredWidth - minPadH * 2 - iconW else measuredWidth - totalPaddingLeft - totalPaddingRight
        probe.set(paint)
        probe.textSize = base
        val need = probe.measureText(text.toString())
        val target = if (avail > 0 && need > avail) kotlin.math.max(base * 0.6f, base * avail / need * 0.98f) else base
        var again = false
        if (kotlin.math.abs(textSize - target) > 0.5f) {
            super.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, target)
            again = true
        }
        if (icon != null) {
            probe.textSize = textSize
            val group = iconW + kotlin.math.ceil(probe.measureText(text.toString())).toInt()
            val side = kotlin.math.max(minPadH, (measuredWidth - group) / 2)
            if (side != paddingLeft || side != paddingRight) {
                setPadding(side, paddingTop, side, paddingBottom)
                again = true
            }
        }
        if (again) super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}

/** targetSdk 35 では画面がシステムバーの下まで広がるので、その分だけ内側に寄せる。 */
fun applySystemBarPadding(v: View) {
    v.setOnApplyWindowInsetsListener { view, insets ->
        if (Build.VERSION.SDK_INT >= 30) {
            val b = insets.getInsets(android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.ime())
            view.setPadding(b.left, b.top, b.right, b.bottom)
        } else {
            @Suppress("DEPRECATION")
            view.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
        }
        insets
    }
}

/** 初期設定の各項目の判定と、設定画面への入口。ウィザードとホーム画面の両方で使う。 */
object Setup {

    enum class Step(val key: String) {
        LANGUAGE("language"), OVERLAY("overlay"), RESTRICTED("restricted"), BATTERY("battery"),
        AUTOSTART("autostart"), UNUSED("unused"), NOTIFY("notify"), GESTURES("gestures"),
    }

    /** メーカーごとの「裏で動かし続ける」設定の作り（A3）。 */
    enum class Maker { COLOROS, MIUI, HUAWEI, VIVO, SAMSUNG, OTHER }

    fun maker(c: Context): Maker {
        val debuggable = (c.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val override = if (debuggable) Prefs(c).debugMaker else ""
        val m = override.ifEmpty { Build.MANUFACTURER }.lowercase()
        return when {
            m in listOf("oppo", "realme", "oneplus", "coloros") -> Maker.COLOROS
            m in listOf("xiaomi", "redmi", "poco", "miui") -> Maker.MIUI
            m in listOf("huawei", "honor") -> Maker.HUAWEI
            m in listOf("vivo", "iqoo") -> Maker.VIVO
            m == "samsung" -> Maker.SAMSUNG
            else -> Maker.OTHER
        }
    }

    /** 順に進む項目（制限付きの設定は、重ね表示が付かないときだけ寄る枝）。 */
    fun steps(c: Context): List<Step> = buildList {
        add(Step.LANGUAGE)
        add(Step.OVERLAY)
        add(Step.BATTERY)
        if (maker(c) != Maker.OTHER) add(Step.AUTOSTART)
        if (Build.VERSION.SDK_INT >= 30) add(Step.UNUSED)
        if (Build.VERSION.SDK_INT >= 33) add(Step.NOTIFY)
        add(Step.GESTURES)
    }

    /** 済んでいるか。自動起動は端末から読めないので、利用者の申告。 */
    fun done(c: Context, s: Step): Boolean = when (s) {
        Step.LANGUAGE -> Prefs(c).langChosen
        Step.OVERLAY -> Overlay.granted(c)
        Step.RESTRICTED -> Overlay.granted(c)
        Step.BATTERY -> c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)
        Step.AUTOSTART -> Prefs(c).autoStartConfirmed
        Step.UNUSED -> Build.VERSION.SDK_INT < 30 || unusedOff(c)
        Step.NOTIFY -> Build.VERSION.SDK_INT < 33 ||
            c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        Step.GESTURES -> Prefs(c).gestureTipSeen
    }

    /** 「未使用のアプリを管理する」（使われていないアプリの一時停止・許可の取り消し）が OFF か。 */
    private fun unusedOff(c: Context): Boolean = try {
        if (Build.VERSION.SDK_INT >= 30) c.packageManager.isAutoRevokeWhitelisted else true
    } catch (_: Exception) {
        false
    }

    fun doneCount(c: Context) = steps(c).count { done(c, it) }

    fun firstIncomplete(c: Context): Step? = steps(c).firstOrNull { !done(c, it) }

    fun icon(s: Step): Glyph.Kind = when (s) {
        Step.LANGUAGE -> Glyph.Kind.GLOBE
        Step.OVERLAY, Step.RESTRICTED -> Glyph.Kind.LAYERS
        Step.BATTERY -> Glyph.Kind.BATTERY
        Step.AUTOSTART -> Glyph.Kind.POWER
        Step.UNUSED -> Glyph.Kind.HOURGLASS
        Step.NOTIFY -> Glyph.Kind.BELL
        Step.GESTURES -> Glyph.Kind.SWIPE
    }

    @SuppressLint("BatteryLife")
    fun openBattery(c: Context) {
        val i = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${c.packageName}"))
        try { c.startActivity(i) } catch (_: Exception) {
            try { c.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } catch (_: Exception) {}
        }
    }

    /** 何が開いたか（案内の文を変える）。 */
    enum class Opened { TARGET, BATTERY_SCREEN, APP_INFO, NONE }

    /**
     * 裏で動かし続ける設定の入口（メーカー別）。
     * - ColorOS（実機で確認）：「自動起動」という項目は無い。設定の「バッテリー」を開き、そこから
     *   アプリのバッテリー使用状況 → TraceDock → バッテリー消費管理 → バックグラウンドアクティビティの許可、を手でたどる
     * - MIUI・Huawei・vivo：自動起動の管理画面（部品名は端末で違うので順に試す）
     * - 開けなければアプリ情報。どの場合も、画面に手順の道順を文で出す
     */
    fun openAutoStart(c: Context): Opened {
        fun tryStart(i: Intent): Boolean = try {
            c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
        } catch (_: Exception) { false }

        val comps = when (maker(c)) {
            Maker.COLOROS -> emptyList()
            Maker.MIUI -> listOf(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"))
            Maker.HUAWEI -> listOf(
                ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
                ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity"),
            )
            Maker.VIVO -> listOf(
                ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
                ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"),
            )
            else -> emptyList()
        }
        for (comp in comps) if (tryStart(Intent().setComponent(comp))) return Opened.TARGET
        if (maker(c) == Maker.COLOROS || maker(c) == Maker.SAMSUNG) {
            if (tryStart(Intent(Intent.ACTION_POWER_USAGE_SUMMARY))) return Opened.BATTERY_SCREEN
        }
        Overlay.openAppInfo(c)
        return Opened.APP_INFO
    }

    /** 「未使用のアプリを管理する」の画面（アプリ情報）。 */
    fun openUnused(c: Context) {
        val uri = Uri.parse("package:${c.packageName}")
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                c.startActivity(Intent(Intent.ACTION_AUTO_REVOKE_PERMISSIONS, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: Exception) {
            }
        }
        Overlay.openAppInfo(c)
    }

    /** メーカー別の手順の道順（「|」で区切った文字列のリソース）。 */
    fun autostartPath(c: Context): List<String> = c.getString(
        when (maker(c)) {
            Maker.COLOROS -> R.string.path_coloros
            Maker.MIUI -> R.string.path_miui
            Maker.HUAWEI -> R.string.path_huawei
            Maker.VIVO -> R.string.path_vivo
            Maker.SAMSUNG -> R.string.path_samsung
            Maker.OTHER -> R.string.path_other
        }
    ).split('|').map { it.trim() }

    fun autostartTitle(c: Context): Int = when (maker(c)) {
        Maker.COLOROS -> R.string.autostart_title_coloros
        Maker.SAMSUNG -> R.string.autostart_title_samsung
        else -> R.string.autostart_title
    }
}
