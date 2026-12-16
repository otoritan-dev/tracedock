package io.github.okayokay312.tracedock

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Process
import android.provider.Settings
import java.text.Normalizer

/** 枠に入れられるアプリ 1 つ。label はランチャーの表示名、appLabel はアプリ自体の名前（違うことがある）。 */
class LaunchableApp(
    val pkg: String,
    val label: String,
    val appLabel: String,
    val icon: Drawable,
    /** 検索に使う文字（表示名・アプリ名・パッケージ名・別名を正規化してつないだもの）。 */
    val searchKey: String,
)

object Apps {

    /**
     * ランチャーから起動できるアプリをすべて集める。
     * 1 つの取り方だと端末によって落ちるものがあるので、3 通りを合わせる。
     * - ランチャーの項目（LauncherApps。ホームアプリと同じ取り方）
     * - ACTION_MAIN＋CATEGORY_LAUNCHER の問い合わせ（無効化された部品も含めて見る）
     * - 入っている全アプリのうち、起動用の Intent が取れるもの（LAUNCHER 以外の入口しか持たないアプリ用）
     */
    fun loadLaunchable(context: Context): List<LaunchableApp> {
        val pm = context.packageManager
        val self = context.packageName
        // パッケージ名 → ランチャーの表示名（先に取れたものを使う。取れなければアプリ名）
        val found = LinkedHashMap<String, CharSequence?>()

        try {
            val la = context.getSystemService(LauncherApps::class.java)
            for (info in la.getActivityList(null, Process.myUserHandle())) {
                val pkg = info.componentName.packageName
                if (pkg !in found) found[pkg] = info.label
            }
        } catch (_: Exception) {
        }

        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val flags = PackageManager.MATCH_ALL or PackageManager.MATCH_DISABLED_COMPONENTS
        for (ri in queryActivities(pm, launcher, flags)) {
            val pkg = ri.activityInfo.packageName
            if (pkg !in found) found[pkg] = ri.loadLabel(pm)
        }

        for (ai in installedApps(pm)) {
            if (ai.packageName in found || !ai.enabled) continue
            if (pm.getLaunchIntentForPackage(ai.packageName) != null) found[ai.packageName] = null
        }

        found.remove(self)
        return found.mapNotNull { (pkg, launcherLabel) ->
            try {
                val ai = pm.getApplicationInfo(pkg, 0)
                val appLabel = pm.getApplicationLabel(ai).toString()
                val label = launcherLabel?.toString()?.takeIf { it.isNotBlank() } ?: appLabel
                val icon = pm.getApplicationIcon(ai)
                val key = listOf(label, appLabel, pkg, ALIASES[pkg].orEmpty()).joinToString(" ") { normalize(it) }
                LaunchableApp(pkg, label, appLabel, icon, key)
            } catch (_: Exception) {
                null
            }
        }.sortedWith(compareBy({ normalize(it.label) }, { it.pkg }))
    }

    /** 起動する。起動用 Intent が無いアプリは、ランチャーの項目から開く。 */
    fun launch(context: Context, pkg: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(pkg)
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            return try { context.startActivity(intent); true } catch (_: Exception) { false }
        }
        return try {
            val la = context.getSystemService(LauncherApps::class.java)
            val info = la.getActivityList(pkg, Process.myUserHandle()).firstOrNull() ?: return false
            la.startMainActivity(info.componentName, Process.myUserHandle(), null, null)
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * 検索用に文字をそろえる。全角／半角・大文字／小文字・ひらがな／カタカナ・空白・長音の違いを無くす。
     * 「ろけっとなう」「ロケット ナウ」「ﾛｹｯﾄﾅｳ」が同じになる。
     */
    fun normalize(s: String): String {
        val n = Normalizer.normalize(s, Normalizer.Form.NFKC).lowercase()
        val sb = StringBuilder(n.length)
        for (ch in n) {
            when {
                ch in 'ぁ'..'ゖ' -> sb.append(ch + 0x60) // ひらがな → カタカナ
                ch.isWhitespace() || ch == '・' || ch == '-' || ch == 'ー' || ch == '_' || ch == '.' -> {}
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * 端末の表示名と、呼び名が違うアプリの別名（検索用）。
     * Google マップは日本語の端末では「マップ」と出るので、「グーグル」「google」でも当たるようにする。
     */
    private val ALIASES = mapOf(
        "com.google.android.apps.maps" to "Googleマップ グーグルマップ google maps 地図",
    )

    @Suppress("DEPRECATION")
    private fun queryActivities(pm: PackageManager, intent: Intent, flags: Int) =
        try {
            if (Build.VERSION.SDK_INT >= 33) pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(flags.toLong()))
            else pm.queryIntentActivities(intent, flags)
        } catch (_: Exception) {
            emptyList()
        }

    @Suppress("DEPRECATION")
    private fun installedApps(pm: PackageManager) =
        try {
            if (Build.VERSION.SDK_INT >= 33) pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
            else pm.getInstalledApplications(0)
        } catch (_: Exception) {
            emptyList()
        }
}

/** 重ね表示（他のアプリの上に表示）の許可。 */
object Overlay {

    /**
     * 許可されているか。Settings.canDrawOverlays は、設定画面で許可した直後に古い値（false）を返す端末があるので、
     * AppOps の値も見る。
     */
    fun granted(context: Context): Boolean {
        if (Settings.canDrawOverlays(context)) return true
        return try {
            val ops = context.getSystemService(AppOpsManager::class.java)
            val mode = if (Build.VERSION.SDK_INT >= 29) {
                ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, Process.myUid(), context.packageName)
            } else {
                @Suppress("DEPRECATION")
                ops.checkOpNoThrow(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, Process.myUid(), context.packageName)
            }
            mode == AppOpsManager.MODE_ALLOWED
        } catch (_: Exception) {
            false
        }
    }

    /** このアプリ自体の重ね表示の設定ページを開く。開けなければ一覧、それも無ければアプリ情報。 */
    fun openSettings(context: Context) {
        val pkgUri = android.net.Uri.parse("package:${context.packageName}")
        // Android 11 以降、ACTION_MANAGE_OVERLAY_PERMISSION は Uri を付けても一覧を開く（OS の仕様）。
        // 個別ページの入口（MANAGE_APP_OVERLAY_PERMISSION。SDK には出ていない）を先に試し、だめなら一覧へ。
        // この入口は AOSP では INTERNAL_SYSTEM_WINDOW で守られていて普通のアプリは開けない（Android 14 で確認）。
        // 端末によっては開けるかもしれないので残す。開けなければ例外になって次へ進む。
        val tries = listOf(
            Intent("android.settings.MANAGE_APP_OVERLAY_PERMISSION", pkgUri),
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkgUri),
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri),
        )
        for (i in tries) {
            try {
                context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: Exception) {
            }
        }
    }

    fun openAppInfo(context: Context) {
        try {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Exception) {
        }
    }

}
