package io.github.okayokay312.tracedock

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast

/**
 * 「画面の明るさ」スイッチの許可の説明（v2.2.7・029）。明るさのスイッチを許可なしで使おうとした時だけ開く。
 * なぜ要るかを 1 画面で説明してから、Android の「システム設定の変更」の画面へ送る。戻ってきた時に許可されていれば閉じる。
 */
class BrightnessPermActivity : Activity() {

    private lateinit var kit: Kit
    private var sent = false

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Lang.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        kit = Kit(this)
        val scroll = ScrollView(this).apply { setBackgroundColor(Ui.BG) }
        applySystemBarPadding(scroll)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(kit.px(24f), kit.px(40f), kit.px(24f), kit.px(28f))
        }
        scroll.addView(col)
        setContentView(scroll)
        col.addView(android.widget.ImageView(this).apply { setImageDrawable(Brightness.icon(null)) },
            LinearLayout.LayoutParams(kit.px(72f), kit.px(72f)))
        col.addView(kit.text(getString(R.string.bright_perm_title), 22f, Ui.TEXT, bold = true).apply {
            gravity = Gravity.CENTER
            setPadding(0, kit.px(18f), 0, kit.px(12f))
        })
        col.addView(kit.text(getString(R.string.bright_perm_body), 15f, Ui.TEXT).apply { setPadding(0, 0, 0, kit.px(10f)) })
        col.addView(kit.text(getString(R.string.bright_perm_note), 13f, Ui.SUB).apply { setPadding(0, 0, 0, kit.px(22f)) })
        col.addView(kit.button(getString(R.string.bright_perm_open), Glyph.Kind.CHEVRON) {
            sent = true
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")))
            } catch (_: Exception) {
                try { startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS)) } catch (_: Exception) {}
            }
        }, LinearLayout.LayoutParams(-1, -2))
        col.addView(kit.button(getString(R.string.bright_perm_later), null, primary = false) { finish() },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = kit.px(10f) })
        col.setBackgroundColor(Color.TRANSPARENT)
    }

    override fun onResume() {
        super.onResume()
        DockService.screenShown(this)
        // システムの画面から戻ってきた：許可されていれば知らせて閉じる（バーのアイコンも戻る）。されていなければこの画面のまま
        if (sent && Brightness.canWrite(this)) {
            Toast.makeText(this, R.string.bright_perm_granted, Toast.LENGTH_LONG).show()
            if (DockService.running) try { startService(Intent(this, DockService::class.java).setAction(DockService.ACTION_REFRESH)) } catch (_: Exception) {}
            finish()
        }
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
}
