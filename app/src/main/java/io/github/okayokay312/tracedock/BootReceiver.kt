package io.github.okayokay312.tracedock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings

/** 端末の再起動・アプリの更新のあと、動かしていたドックを戻す。 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (!Prefs(context).running || !Overlay.granted(context)) return
        try {
            DockService.start(context)
        } catch (_: Exception) {
            // 端末側で起動が止められた場合は、アプリを開けば戻る
        }
    }
}
