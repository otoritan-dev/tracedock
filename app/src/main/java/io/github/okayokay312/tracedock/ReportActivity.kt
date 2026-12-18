package io.github.okayokay312.tracedock

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * 不具合を報告する画面（v2.2.7・028）。
 *
 * - 起きたこと／再現の手順／期待した動き（任意）を分けて書く
 * - 自動で付く 3 つ（機種名・Android の版・TraceDock の版）は、項目ごとに外せる
 * - なぞりの記録を 1 件添えられる（記録の画面から選んで開く／この画面で直近から選ぶ）。添えた記録も外せる
 * - 下に、送る全文をそのまま出す（プレビュー＝送る本文。Report.text で作る）
 * - 送り方：コピー・共有。公開後は GitHub の起票画面も（Report.ISSUES_OPEN）。アプリが自分で送ることはしない
 * - 書いている間はバーを隠す（字や入力欄を塞がないように。なぞりの記録の画面と同じ）
 */
class ReportActivity : Activity() {

    private lateinit var kit: Kit
    private lateinit var what: EditText
    private lateinit var steps: EditText
    private lateinit var expected: EditText
    private lateinit var chkDevice: CheckBox
    private lateinit var chkAndroid: CheckBox
    private lateinit var chkApp: CheckBox
    private lateinit var traceBox: LinearLayout
    private lateinit var preview: TextView
    private var trace: TraceLog.Entry? = null

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Lang.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        kit = Kit(this)
        val d = resources.displayMetrics.density
        val t = savedInstanceState?.getLong(STATE_TRACE, 0L) ?: intent.getLongExtra(EXTRA_TRACE_TIME, 0L)
        if (t != 0L) trace = TraceLog.read(this).firstOrNull { it.time == t }

        val scroll = ScrollView(this).apply { setBackgroundColor(Ui.BG) }
        applySystemBarPadding(scroll)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(kit.px(16f), kit.px(10f), kit.px(16f), kit.px(28f))
        }
        scroll.addView(col)
        setContentView(scroll)

        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(kit.icon(Glyph.Kind.CHEVRON, Ui.TEXT, null, 26f).apply {
            rotation = 180f
            background = Ui.pressable(Color.TRANSPARENT, 20 * d)
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(kit.px(40f), kit.px(40f)))
        top.addView(kit.text(getString(R.string.report_title), 24f, Ui.TEXT, bold = true).apply { setPadding(kit.px(6f), 0, 0, 0) },
            LinearLayout.LayoutParams(0, -2, 1f))
        col.addView(top)
        col.addView(kit.text(getString(R.string.report_privacy), 13f, Ui.SUB).apply { setPadding(kit.px(4f), kit.px(8f), kit.px(4f), kit.px(12f)) })

        // 書く所
        val card = kit.card(14f)
        what = field(card, R.string.report_what, R.string.report_what_hint, 3)
        steps = field(card, R.string.report_steps, R.string.report_steps_hint, 3)
        expected = field(card, R.string.report_expected, R.string.report_expected_hint, 2)
        col.addView(card, kit.cardLp())

        // 自動で付く情報（外せる）
        col.addView(kit.section(getString(R.string.report_auto)))
        val auto = kit.card(10f)
        chkDevice = check(auto, getString(R.string.report_device), Report.device())
        chkAndroid = check(auto, getString(R.string.report_android), Report.android())
        chkApp = check(auto, getString(R.string.report_app), Report.app())
        col.addView(auto, kit.cardLp())

        // なぞりの記録
        col.addView(kit.section(getString(R.string.report_trace)))
        traceBox = kit.card(12f)
        col.addView(traceBox, kit.cardLp())

        // 送る全文（プレビュー＝送る本文）
        col.addView(kit.section(getString(R.string.report_preview)))
        preview = TextView(this).apply {
            textSize = 12.5f
            setTextColor(Ui.TEXT)
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            background = Ui.rounded(Color.WHITE, 14 * d, Ui.LINE, 1 * d)
            setPadding(kit.px(12f), kit.px(10f), kit.px(12f), kit.px(10f))
        }
        col.addView(preview, kit.cardLp())

        // 送り方
        val btns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btns.addView(kit.button(getString(R.string.report_copy), Glyph.Kind.LAYERS, primary = false) { copy() },
            LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = kit.px(8f) })
        btns.addView(kit.button(getString(R.string.report_share), Glyph.Kind.SHARE, primary = false) { share() },
            LinearLayout.LayoutParams(0, -2, 1f))
        col.addView(btns, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = kit.px(10f) })
        if (Report.ISSUES_OPEN) {
            col.addView(kit.button(getString(R.string.report_github), Glyph.Kind.CHEVRON) { openIssue() }, LinearLayout.LayoutParams(-1, -2))
            col.addView(kit.text(getString(R.string.report_github_note), 12.5f, Ui.SUB).apply { setPadding(kit.px(4f), kit.px(8f), kit.px(4f), 0) })
        } else {
            // 公開前：非公開のリポジトリへのリンクは出さない。コピーか共有で開発者へ
            col.addView(kit.text(getString(R.string.report_prepublic_note), 12.5f, Ui.SUB).apply { setPadding(kit.px(4f), kit.px(2f), kit.px(4f), 0) })
        }

        bindTrace()
        refresh()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(STATE_TRACE, trace?.time ?: 0L)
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


    private fun field(card: LinearLayout, label: Int, hint: Int, lines: Int): EditText {
        val d = resources.displayMetrics.density
        card.addView(kit.text(getString(label), 15f, Ui.TEXT, bold = true).apply { setPadding(kit.px(2f), kit.px(6f), 0, kit.px(6f)) })
        val e = EditText(this).apply {
            this.hint = getString(hint)
            textSize = 15f
            minLines = lines
            gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            background = Ui.rounded(Color.WHITE, 12 * d, Ui.LINE, 1 * d)
            setPadding(kit.px(12f), kit.px(10f), kit.px(12f), kit.px(10f))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) = refresh()
            })
        }
        card.addView(e, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = kit.px(8f) })
        return e
    }

    private fun check(card: LinearLayout, label: String, value: String): CheckBox {
        val c = CheckBox(this).apply {
            isChecked = true
            text = "$label：$value"
            textSize = 14f
            setTextColor(Ui.TEXT)
            setOnCheckedChangeListener { _, _ -> refresh() }
        }
        card.addView(c, LinearLayout.LayoutParams(-1, -2))
        return c
    }

    /** 添えた記録の欄：添えていれば中身と「外す」、無ければ「直近の記録から選ぶ」。 */
    private fun bindTrace() {
        traceBox.removeAllViews()
        val e = trace
        if (e == null) {
            traceBox.addView(kit.text(getString(R.string.report_trace_none), 13.5f, Ui.SUB).apply { setPadding(kit.px(2f), 0, 0, kit.px(6f)) })
        } else {
            traceBox.addView(kit.text(Report.trace(e), 12f, Ui.TEXT).apply { typeface = Typeface.MONOSPACE })
            traceBox.addView(kit.text(getString(R.string.report_trace_remove), 14f, Ui.DANGER, bold = true).apply {
                setPadding(kit.px(2f), kit.px(10f), kit.px(10f), kit.px(6f))
                setOnClickListener { trace = null; bindTrace(); refresh() }
            })
        }
        traceBox.addView(kit.text(getString(R.string.report_trace_pick), 14f, Ui.ACCENT, bold = true).apply {
            setPadding(kit.px(2f), kit.px(6f), kit.px(10f), kit.px(4f))
            setOnClickListener { pickTrace() }
        })
    }

    /** 直近の記録から選ぶ（新しい順。失敗した物が分かるよう、結果と時刻を並べる）。 */
    private fun pickTrace() {
        val list = TraceLog.read(this)
        if (list.isEmpty()) { Toast.makeText(this, R.string.trace_empty, Toast.LENGTH_SHORT).show(); return }
        val date = java.text.SimpleDateFormat("MM/dd HH:mm:ss", java.util.Locale.ROOT)
        val names = list.map { "${date.format(java.util.Date(it.time))}  ${TraceText.result(this, it.result)}" + (it.target.takeIf { t -> t.isNotEmpty() }?.let { t -> "（$t）" } ?: "") }
        AlertDialog.Builder(this)
            .setTitle(R.string.report_pick_title)
            .setItems(names.toTypedArray()) { _, i -> trace = list[i]; bindTrace(); refresh() }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun form() = Report.Form(
        what.text.toString(), steps.text.toString(), expected.text.toString(),
        chkDevice.isChecked, chkAndroid.isChecked, chkApp.isChecked, trace,
    )

    /** プレビューを送る全文に合わせる（送る時も同じ Report.text を使う）。 */
    private fun refresh() {
        preview.text = Report.text(form())
    }

    private fun ready(): Report.Form? {
        val f = form()
        if (f.what.isBlank()) {
            Toast.makeText(this, R.string.report_empty, Toast.LENGTH_SHORT).show()
            what.requestFocus()
            return null
        }
        return f
    }

    private fun copy() {
        val f = ready() ?: return
        clip(Report.text(f))
        Toast.makeText(this, R.string.report_copied, Toast.LENGTH_SHORT).show()
    }

    private fun clip(s: String) {
        val cm = getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText("TraceDock report", s))
    }

    private fun share() {
        val f = ready() ?: return
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, Report.title(f))
            putExtra(Intent.EXTRA_TEXT, Report.text(f))
        }
        try { startActivity(Intent.createChooser(send, getString(R.string.report_share))) } catch (_: Exception) {}
    }

    /** 公開後だけ：起票画面を本文入りで開く。長すぎる時は黙って切らず、本文をコピーして空の起票画面を開く。 */
    private fun openIssue() {
        val f = ready() ?: return
        val url = Report.issueUrl(f)
        if (url != null) { view(url); return }
        // 先に全文をコピーし、その旨を読んでもらってから（OK で）空の起票画面を開く
        clip(Report.issueBody(f))
        AlertDialog.Builder(this).setMessage(R.string.report_too_long)
            .setPositiveButton(android.R.string.ok) { _, _ -> view(Report.emptyIssueUrl(f)) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun view(url: String) {
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Exception) {}
    }

    companion object {
        const val EXTRA_TRACE_TIME = "trace_time"
        private const val STATE_TRACE = "trace"
    }
}

/** なぞりの記録の結果の名前（記録の画面と報告の画面で同じ言い方）。 */
object TraceText {
    fun result(c: Context, r: String): String = when (r) {
        TraceLog.LAUNCH -> c.getString(R.string.tr_launch)
        TraceLog.TAP -> c.getString(R.string.tr_tap)
        TraceLog.PASSED -> c.getString(R.string.tr_passed)
        TraceLog.LAUNCH_FAIL -> c.getString(R.string.tr_launch_fail)
        TraceLog.OUTSIDE -> c.getString(R.string.tr_outside)
        TraceLog.CANCEL -> c.getString(R.string.tr_cancel)
        TraceLog.NO_TARGET -> c.getString(R.string.tr_no_target)
        TraceLog.TAP_SHORT -> c.getString(R.string.tr_tap_short)
        TraceLog.TAP_CENTER -> c.getString(R.string.tr_tap_center)
        TraceLog.GRAB -> c.getString(R.string.tr_grab)
        TraceLog.INTERRUPT -> c.getString(R.string.tr_interrupt)
        else -> r
    }
}
