package io.github.okayokay312.tracedock

import android.net.Uri
import android.os.Build
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 不具合の報告文（v2.2.7・028）。
 *
 * - アプリは何も送らない。報告文は利用者がコピー・共有・GitHub の起票を選んだ時だけ外へ出る
 * - 自動で付けるのは 機種名・Android の版・TraceDock の版 の 3 つだけ（どれも外せる）。登録しているアプリの一覧や、
 *   端末を特定する識別子（端末 ID・広告 ID・シリアル等）は付けない
 * - 画面のプレビューと、実際に送る本文は、同じ関数（text・issueBody）で作る（食い違わない）
 * - 見出しは英語、利用者が書いた本文はそのまま（海外の報告も同じ形で受ける）
 */
object Report {
    /**
     * GitHub の起票画面を出すか。公開前（リポジトリが非公開）は false：起票のリンクを出さず、コピー・共有だけ。
     * リポジトリを公開して Issues を受け付ける時に true にする。
     */
    const val ISSUES_OPEN = false
    val ISSUES_NEW = "https://github.com/${Updater.REPO}/issues/new"
    /** 起票画面のリンクの長さの上限（GitHub は約 8KB で切る。余裕を見て）。超える時は本文をコピーして空の起票画面を開く。 */
    const val MAX_URL = 7000

    class Form(
        val what: String,
        val steps: String,
        val expected: String,
        val withDevice: Boolean,
        val withAndroid: Boolean,
        val withApp: Boolean,
        val trace: TraceLog.Entry?,
    )

    fun device(): String = listOf(Build.MANUFACTURER, Build.MODEL).filter { it.isNotBlank() }.distinct().joinToString(" ")
    fun android(): String = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
    fun app(): String = "TraceDock ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"

    /** 題（起票の題・共有の件名）。書いた「起きたこと」の 1 行目から。 */
    fun title(f: Form): String {
        val first = f.what.trim().lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        val t = if (first.length > 70) first.take(69) + "…" else first
        return "[Bug] $t"
    }

    /** 本文（見出しは英語、書いた文はそのまま）。起票の本文はこれ。 */
    fun issueBody(f: Form): String = buildString {
        append("## What happened\n").append(f.what.trim()).append("\n\n")
        append("## Steps to reproduce\n").append(f.steps.trim().ifEmpty { "-" }).append("\n\n")
        if (f.expected.isNotBlank()) append("## Expected behavior\n").append(f.expected.trim()).append("\n\n")
        val env = listOfNotNull(
            if (f.withDevice) "- Device: ${device()}" else null,
            if (f.withAndroid) "- OS: ${android()}" else null,
            if (f.withApp) "- App: ${app()}" else null,
        )
        if (env.isNotEmpty()) append("## Environment\n").append(env.joinToString("\n")).append("\n\n")
        f.trace?.let { append("## Trace record\n").append(trace(it)).append("\n\n") }
        append("_Sent by the user from TraceDock's in-app report screen. Nothing is sent automatically._")
    }

    /** コピー・共有で送る全文（題＋本文）。画面のプレビューもこれをそのまま出す。 */
    fun text(f: Form): String = "# ${title(f)}\n\n${issueBody(f)}"

    /** なぞりの記録 1 件を、英語の見出しの行にする（記録の画面と同じ項目）。 */
    fun trace(e: TraceLog.Entry): String {
        val date = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT).format(Date(e.time))
        val snap = if (e.snap == 0) "none" else listOfNotNull(
            if (e.snap and Prefs.SNAP_LEFT != 0) "left" else null,
            if (e.snap and Prefs.SNAP_RIGHT != 0) "right" else null,
            if (e.snap and Prefs.SNAP_BOTTOM != 0) "bottom" else null,
        ).joinToString("+")
        return listOf(
            "- Time: $date",
            "- Result: ${e.result}",
            "- Mode: ${e.mode} / layout ${e.orient}, snap $snap, ${if (e.carousel) "carousel" else "follow"}",
            "- Bubble → target: ${e.bubble.ifEmpty { "-" }} → ${e.target.ifEmpty { "-" }}",
            "- Release: x=${e.x} y=${e.y}, band offset ${e.bandOffsetDp}dp, edge ${e.edgeDp}dp" +
                (if (e.inBackZone) " (in back-gesture zone)" else "") + ", lift shift ${e.liftShiftDp}dp",
            "- Timing: ${e.durMs}ms, ${e.moves} moves, idle ${e.idleMs}ms" +
                (if (e.wentOutside) ", went outside" else "") + (if (e.pointers > 1) ", ${e.pointers} fingers" else "") +
                (if (e.note.isNotEmpty()) ", note ${e.note}" else ""),
        ).joinToString("\n")
    }

    /**
     * GitHub の起票画面のリンク。長すぎる時は null（黙って切らない。呼ぶ側で全文をコピーして空の起票画面を開く）。
     */
    fun issueUrl(f: Form): String? {
        val u = Uri.parse(ISSUES_NEW).buildUpon()
            .appendQueryParameter("title", title(f))
            .appendQueryParameter("body", issueBody(f))
            .build().toString()
        return if (u.length <= MAX_URL) u else null
    }

    /** 本文を入れない起票画面（題だけ）。 */
    fun emptyIssueUrl(f: Form): String =
        Uri.parse(ISSUES_NEW).buildUpon().appendQueryParameter("title", title(f)).build().toString()
}
