package io.github.okayokay312.tracedock

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * 更新の確認（v2.2.3）。GitHub の公開リリースの「最新版」を読むだけ。
 *
 * - 接続先は GitHub だけ（api.github.com と、APK の置き場 github.com → *.githubusercontent.com）。それ以外へ転送されたら止める
 * - 送る物は無い。認証トークンは持たない（公開リリースの読み取りだけ）。User-Agent は固定の "TraceDock-update-check"
 *   （既定の User-Agent には端末の機種名と Android の版が入るので使わない）。Cookie も持たない
 * - 自動の確認はホームを開いた時だけ・前回から 12 時間空いた時だけ。設定で OFF にすれば一切つながない。手動はいつでも
 * - 通信できなくても何も出さない（自動）。手動の時だけ「確かめられませんでした」と出す
 * - 入れるのは Android の PackageInstaller。署名が違う APK は Android が上書きを拒む（その仕組みに任せる）。
 *   その前に、落とした APK のパッケージ名・版・署名の証明書が今のアプリと同じかをこちらでも見て、違えば渡さない
 */
object Updater {

    /** 見に行くリポジトリ（公開用）。 */
    const val REPO = "otoritan-dev/tracedock"
    const val USER_AGENT = "TraceDock-update-check"
    private const val AUTO_INTERVAL_MS = 12L * 60 * 60 * 1000
    private const val MAX_JSON = 1L shl 20          // 1 MB
    private const val MAX_APK = 64L shl 20          // 64 MB
    private const val TIMEOUT_MS = 10_000

    private val HTTPS_HOSTS = setOf(
        "api.github.com",
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
    )

    /** 手元の試験用（ビルドの時に -PtracedockUpdateTestHost を渡した時だけ値が入る。配布の版では空）。 */
    private val TEST_HOST: String = BuildConfig.UPDATE_TEST_HOST

    data class Release(val version: String, val apkUrl: String, val size: Long)

    sealed class Result {
        data class Newer(val release: Release) : Result()
        data class UpToDate(val latest: String) : Result()
        object Failed : Result()
    }

    private val main = Handler(Looper.getMainLooper())

    fun latestUrl(): String =
        if (TEST_HOST.isNotEmpty()) "http://$TEST_HOST/repos/$REPO/releases/latest"
        else "https://api.github.com/repos/$REPO/releases/latest"

    fun currentVersion(c: Context): String = try {
        c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: ""
    } catch (_: Exception) {
        ""
    }

    /** "2.2.3" と "2.2.10" のように数で比べる。形が違えば 0（新しいと見なさない）。 */
    fun compare(a: String, b: String): Int {
        val x = parse(a) ?: return 0
        val y = parse(b) ?: return 0
        for (i in 0 until 3) if (x[i] != y[i]) return x[i].compareTo(y[i])
        return 0
    }

    private fun parse(v: String): IntArray? {
        val m = Regex("^v?(\\d{1,4})\\.(\\d{1,4})\\.(\\d{1,4})$").matchEntire(v.trim()) ?: return null
        return IntArray(3) { m.groupValues[it + 1].toInt() }
    }

    /** 前に見つけた新しい版（まだ入れていない物）。無ければ null。 */
    fun pending(c: Context): Release? {
        val p = Prefs(c)
        val v = p.updateLatest
        if (v.isEmpty() || p.updateUrl.isEmpty() || compare(v, currentVersion(c)) <= 0) return null
        return Release(v, p.updateUrl, p.updateSize)
    }

    /** ホームを開いた時：設定が ON で、前回から間が空いていれば確かめる。 */
    fun autoCheck(c: Context, done: (Result) -> Unit) {
        val p = Prefs(c)
        if (!p.updateAuto) return
        val now = System.currentTimeMillis()
        if (now - p.updateLastTry in 0 until AUTO_INTERVAL_MS) return
        p.updateLastTry = now
        check(c, done)
    }

    /** 確かめる（裏で）。結果は画面の糸で返す。 */
    fun check(c: Context, done: (Result) -> Unit) {
        val app = c.applicationContext
        Thread {
            val r = try { fetch(app) } catch (_: Exception) { Result.Failed }
            main.post { done(r) }
        }.start()
    }

    private fun fetch(c: Context): Result {
        val conn = open(latestUrl(), json = true) ?: return Result.Failed
        val body = try {
            if (conn.responseCode != 200) return Result.Failed
            readLimited(conn.inputStream, MAX_JSON).toString(Charsets.UTF_8)
        } finally {
            conn.disconnect()
        }
        val o = JSONObject(body)
        val p = Prefs(c)
        p.updateLastCheck = System.currentTimeMillis()
        if (o.optBoolean("draft") || o.optBoolean("prerelease")) return Result.UpToDate(currentVersion(c))
        val tag = o.optString("tag_name")
        val ver = tag.removePrefix("v")
        if (parse(tag) == null || !tag.startsWith("v")) return Result.Failed
        val want = "tracedock-v$ver.apk"
        val assets = o.optJSONArray("assets")
        var url = ""
        var size = 0L
        if (assets != null) for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            if (a.optString("name") == want) {
                url = a.optString("browser_download_url")
                size = a.optLong("size")
            }
        }
        val cur = currentVersion(c)
        if (compare(ver, cur) > 0 && url.isNotEmpty() && allowed(URL(url))) {
            p.updateLatest = ver
            p.updateUrl = url
            p.updateSize = size
            return Result.Newer(Release(ver, url, size))
        }
        p.updateLatest = ""
        p.updateUrl = ""
        p.updateSize = 0
        return Result.UpToDate(ver)
    }

    private fun allowed(u: URL): Boolean =
        (u.protocol == "https" && u.host in HTTPS_HOSTS) ||
            (TEST_HOST.isNotEmpty() && u.protocol == "http" && "${u.host}:${u.port}" == TEST_HOST)

    /** 転送（302 など）は自分でたどり、行き先が GitHub かを毎回見る。 */
    private fun open(start: String, json: Boolean): HttpURLConnection? {
        var url = URL(start)
        repeat(6) {
            if (!allowed(url)) return null
            val conn = url.openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.useCaches = false
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = TIMEOUT_MS
            conn.setRequestProperty("User-Agent", USER_AGENT)
            conn.setRequestProperty("Accept", if (json) "application/vnd.github+json" else "application/octet-stream")
            val code = conn.responseCode
            if (code in 300..399) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrEmpty()) return null
                url = URL(url, loc)
            } else {
                return conn
            }
        }
        return null
    }

    private fun readLimited(input: InputStream, max: Long): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0L
        input.use {
            while (true) {
                val n = it.read(buf)
                if (n < 0) break
                total += n
                if (total > max) throw IllegalStateException("too large")
                out.write(buf, 0, n)
            }
        }
        return out.toByteArray()
    }

    // ---- 入手と入れる ----

    class Cancel { @Volatile var cancelled = false }

    enum class Fail { DOWNLOAD, MISMATCH }

    /** APK を落とし（アプリの中の一時置き場）、今のアプリと同じ物かを見る。 */
    fun download(c: Context, r: Release, cancel: Cancel, progress: (Int) -> Unit, done: (File?, Fail?) -> Unit) {
        val app = c.applicationContext
        Thread {
            var file: File? = null
            var fail: Fail? = null
            try {
                val dir = File(app.cacheDir, "update").apply { deleteRecursively(); mkdirs() }
                val f = File(dir, "tracedock-v${r.version}.apk")
                val conn = open(r.apkUrl, json = false)
                if (conn == null || conn.responseCode != 200) {
                    conn?.disconnect()
                    fail = Fail.DOWNLOAD
                } else {
                    val total = conn.contentLengthLong.takeIf { it > 0 } ?: r.size
                    var got = 0L
                    var last = -1
                    conn.inputStream.use { input ->
                        f.outputStream().use { out ->
                            val buf = ByteArray(64 * 1024)
                            while (!cancel.cancelled) {
                                val n = input.read(buf)
                                if (n < 0) break
                                got += n
                                if (got > MAX_APK) throw IllegalStateException("too large")
                                out.write(buf, 0, n)
                                val pct = if (total > 0) (got * 100 / total).toInt().coerceIn(0, 100) else 0
                                if (pct != last) { last = pct; main.post { progress(pct) } }
                            }
                        }
                    }
                    conn.disconnect()
                    when {
                        cancel.cancelled -> f.delete()
                        (r.size > 0 && got != r.size) -> { f.delete(); fail = Fail.DOWNLOAD }
                        !sameApp(app, f, r.version) -> { f.delete(); fail = Fail.MISMATCH }
                        else -> file = f
                    }
                }
            } catch (_: Exception) {
                fail = Fail.DOWNLOAD
            }
            main.post { if (!cancel.cancelled) done(file, fail) }
        }.start()
    }

    /** パッケージ名・版・署名の証明書が、今入っているアプリと同じか。 */
    @Suppress("DEPRECATION")
    private fun sameApp(c: Context, f: File, version: String): Boolean {
        val pm = c.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val arc = pm.getPackageArchiveInfo(f.path, flags) ?: return false
        if (arc.packageName != c.packageName || arc.versionName != version) return false
        val mine = pm.getPackageInfo(c.packageName, flags)
        return certs(arc).isNotEmpty() && certs(arc) == certs(mine)
    }

    @Suppress("DEPRECATION")
    private fun certs(p: PackageInfo): Set<String> {
        val sigs = if (Build.VERSION.SDK_INT >= 28) p.signingInfo?.apkContentsSigners else p.signatures
        val md = MessageDigest.getInstance("SHA-256")
        return sigs.orEmpty().map { s -> md.digest(s.toByteArray()).joinToString("") { "%02x".format(it) } }.toSet()
    }

    /** このアプリから入れてよいか（「この提供元のアプリを許可」）。 */
    fun canInstall(c: Context): Boolean = c.packageManager.canRequestPackageInstalls()

    fun unknownSourcesSettings(c: Context): Intent =
        Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, android.net.Uri.parse("package:${c.packageName}"))

    /** PackageInstaller に渡す。確かめの画面は Android が出す（UpdateReceiver が受けて開く）。 */
    fun install(c: Context, f: File) {
        val pi = c.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(c.packageName)
            setSize(f.length())
        }
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            s.openWrite("tracedock.apk", 0, f.length()).use { out ->
                f.inputStream().use { it.copyTo(out) }
                s.fsync(out)
            }
            // 宛先は自分のアプリの受け口（外へは開けない）。結果を Android が書き込むので MUTABLE が要る
            val intent = Intent(c, UpdateReceiver::class.java).setPackage(c.packageName)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            s.commit(PendingIntent.getBroadcast(c, id, intent, flags).intentSender)
        }
    }
}

/** PackageInstaller の結果を受ける（exported=false）。利用者の確かめが要る時は、その画面を開く。 */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                else intent.getParcelableExtra(Intent.EXTRA_INTENT)
                if (confirm != null) context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PackageInstaller.STATUS_SUCCESS -> {}
            PackageInstaller.STATUS_FAILURE_ABORTED -> {}
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: ""
                val c = Lang.wrap(context)
                Toast.makeText(context, c.getString(R.string.upd_install_failed, msg), Toast.LENGTH_LONG).show()
            }
        }
    }
}
