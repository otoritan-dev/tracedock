package io.github.okayokay312.tracedock

import android.app.Activity
import android.app.AlertDialog
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Toast

/**
 * 更新の知らせから入れるまで（ホームと設定で共通）。
 * 1. このアプリからのインストールが許されていなければ、その設定の画面へ案内する
 * 2. 落とす（進み具合と「やめる」）
 * 3. 今のアプリと同じ物か見てから、Android のインストールの画面へ
 */
object UpdateUi {

    fun start(a: Activity, r: Updater.Release) {
        if (!Updater.canInstall(a)) {
            AlertDialog.Builder(a)
                .setTitle(R.string.upd_allow_title)
                .setMessage(R.string.upd_allow_body)
                .setPositiveButton(R.string.upd_allow_open) { _, _ ->
                    try { a.startActivity(Updater.unknownSourcesSettings(a)) } catch (_: Exception) {}
                }
                .setNegativeButton(R.string.upd_later, null)
                .show()
            return
        }
        val kit = Kit(a)
        val bar = ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100; isIndeterminate = false }
        val label = kit.text(a.getString(R.string.upd_downloading, 0), 14f, Ui.SUB)
        val box = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(kit.px(24f), kit.px(12f), kit.px(24f), 0)
            addView(label)
            addView(bar, LinearLayout.LayoutParams(-1, -2).apply { topMargin = kit.px(10f) })
        }
        val cancel = Updater.Cancel()
        val dlg = AlertDialog.Builder(a)
            .setTitle(a.getString(R.string.upd_card_title, r.version))
            .setView(box)
            .setCancelable(false)
            .setNegativeButton(R.string.upd_cancel) { _, _ -> cancel.cancelled = true }
            .show()
        Updater.download(a, r, cancel, { pct ->
            bar.progress = pct
            label.text = a.getString(R.string.upd_downloading, pct)
        }) { file, fail ->
            if (dlg.isShowing) try { dlg.dismiss() } catch (_: Exception) {}
            if (a.isDestroyed) return@download
            when {
                file != null -> try {
                    Updater.install(a, file)
                } catch (_: Exception) {
                    Toast.makeText(a, a.getString(R.string.upd_install_failed, ""), Toast.LENGTH_LONG).show()
                }
                fail == Updater.Fail.MISMATCH -> AlertDialog.Builder(a)
                    .setMessage(R.string.upd_bad_file).setPositiveButton(android.R.string.ok, null).show()
                else -> Toast.makeText(a, R.string.upd_failed_dl, Toast.LENGTH_LONG).show()
            }
        }
    }
}
