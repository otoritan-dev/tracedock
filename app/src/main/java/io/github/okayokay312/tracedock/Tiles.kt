package io.github.okayokay312.tracedock

import android.annotation.SuppressLint
import android.app.Activity
import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/**
 * クイック設定タイル（A5）：バーの開始／停止。通知パネルを下ろしてタップするだけで、アプリを開かずに出し入れできる。
 * 「バーをサッと消す手段」もこれ。
 */
class DockTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        val t = qsTile ?: return
        val on = DockService.running
        t.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.label = getString(R.string.app_name)
        if (Build.VERSION.SDK_INT >= 29) t.subtitle = getString(if (on) R.string.tile_on else R.string.tile_off)
        t.icon = Icon.createWithResource(this, R.drawable.ic_notify)
        t.updateTile()
    }

    override fun onClick() {
        super.onClick()
        if (DockService.running) {
            startService(Intent(this, DockService::class.java).setAction(DockService.ACTION_STOP))
            setState(false)
            return
        }
        if (!Overlay.granted(this)) {
            // 許可がまだ → アプリを開いて初期設定へ
            openActivity(Intent(this, MainActivity::class.java))
            return
        }
        try {
            DockService.start(this)
            setState(true)
        } catch (_: Exception) {
            // 端末によってはタイルから常駐を始められない → 透明な画面を挟んで始める
            openActivity(Intent(this, TileLaunchActivity::class.java))
        }
    }

    private fun setState(on: Boolean) {
        val t = qsTile ?: return
        t.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= 29) t.subtitle = getString(if (on) R.string.tile_on else R.string.tile_off)
        t.updateTile()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openActivity(i: Intent) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(i)
        }
    }
}

/** 雨・手袋モードの切り替え（B1）。雨の日にパネルから 1 回で。 */
class GloveTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        val t = qsTile ?: return
        val on = Prefs(this).glove
        t.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.label = getString(R.string.tile_glove)
        t.icon = Icon.createWithResource(this, R.drawable.ic_glove)
        if (Build.VERSION.SDK_INT >= 29) t.subtitle = getString(if (on) R.string.tile_on else R.string.tile_off)
        t.updateTile()
    }

    override fun onClick() {
        super.onClick()
        val p = Prefs(this)
        p.glove = !p.glove
        if (DockService.running) {
            try { startService(Intent(this, DockService::class.java).setAction(DockService.ACTION_REFRESH)) } catch (_: Exception) {}
        }
        onStartListening()
    }
}

/** タイルから常駐を始められない端末用の、何も見せない中継の画面。 */
class TileLaunchActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try { DockService.start(this) } catch (_: Exception) {}
        finish()
    }
}

object TileAdder {
    /** Android 13 以降：タイルをパネルに足すよう OS に頼む（確認の画面が出る）。 */
    fun request(a: Activity, glove: Boolean, done: (Boolean) -> Unit) {
        if (Build.VERSION.SDK_INT < 33) { done(false); return }
        val sbm = a.getSystemService(StatusBarManager::class.java) ?: return done(false)
        val cls = if (glove) GloveTileService::class.java else DockTileService::class.java
        val label = a.getString(if (glove) R.string.tile_glove else R.string.app_name)
        try {
            sbm.requestAddTileService(
                ComponentName(a, cls), label,
                Icon.createWithResource(a, if (glove) R.drawable.ic_glove else R.drawable.ic_notify),
                a.mainExecutor
            ) { result -> done(result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED || result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) }
        } catch (_: Exception) {
            done(false)
        }
    }

    fun supported() = Build.VERSION.SDK_INT >= 33
}
