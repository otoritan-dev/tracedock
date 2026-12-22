package io.github.okayokay312.tracedock

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import kotlin.concurrent.thread

/**
 * 設定を QR で渡す・受け取る（B2）。
 * - 渡す：今の設定の QR を大きく出す。相手は TraceDock の「受け取る」で撮る
 * - 受け取る：カメラアプリで撮るか、QR の画像（スクリーンショット等）を選ぶ。TraceDock はカメラの許可を持たない
 *   読めたら、入る内容をバーの見本で見せてから「この設定にする」
 */
class QrActivity : Activity() {

    private lateinit var kit: Kit
    private lateinit var col: LinearLayout
    private var received: Share.Settings? = null

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Lang.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        kit = Kit(this)
        val scroll = ScrollView(this).apply { setBackgroundColor(Ui.BG); isFillViewport = true }
        applySystemBarPadding(scroll)
        col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(kit.px(18f), kit.px(14f), kit.px(18f), kit.px(24f))
        }
        scroll.addView(col)
        setContentView(scroll)
        if (intent.getStringExtra(EXTRA_MODE) == MODE_RECEIVE) showReceive() else showShare()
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

    private fun header(title: String, sub: String) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        row.addView(kit.icon(Glyph.Kind.QR, Ui.ACCENT, Ui.ACCENT_SOFT, 44f))
        row.addView(kit.text(title, 22f, Ui.TEXT, bold = true).apply { setPadding(kit.px(12f), 0, 0, 0) }, LinearLayout.LayoutParams(0, -2, 1f))
        col.addView(row)
        col.addView(kit.text(sub, 14.5f, Ui.SUB).apply { setPadding(0, kit.px(10f), 0, kit.px(14f)) })
    }

    // ---- 渡す ----

    private fun showShare() {
        col.removeAllViews()
        val prefs = Prefs(this)
        header(getString(R.string.qr_share_title), getString(R.string.qr_share_body))
        val card = kit.card(16f).apply { gravity = Gravity.CENTER_HORIZONTAL }
        val size = (resources.displayMetrics.widthPixels * 0.72f).toInt()
        card.addView(ImageView(this).apply {
            setImageBitmap(Share.qr(Share.export(prefs), size))
            setBackgroundColor(Color.WHITE)
        }, LinearLayout.LayoutParams(size, size))
        card.addView(kit.text(getString(R.string.qr_contains), 13.5f, Ui.SUB, bold = true).apply { setPadding(0, kit.px(14f), 0, kit.px(4f)) })
        card.addView(Previews.bar(this, prefs.slots.filterNotNull(), prefs), LinearLayout.LayoutParams(-1, -2))
        col.addView(card, kit.cardLp())
        col.addView(kit.row(Glyph.Kind.SHIELD, Ui.WARN, getString(R.string.qr_privacy_title), getString(R.string.qr_privacy_body)))
        col.addView(kit.button(getString(R.string.qr_receive), Glyph.Kind.CAMERA, primary = false) { showReceive() },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = kit.px(14f) })
    }

    // ---- 受け取る ----

    private fun showReceive() {
        col.removeAllViews()
        received = null
        header(getString(R.string.qr_receive_title), getString(R.string.qr_receive_body))
        col.addView(kit.button(getString(R.string.qr_take_photo), Glyph.Kind.CAMERA) { takePhoto() }, LinearLayout.LayoutParams(-1, -2))
        col.addView(kit.button(getString(R.string.qr_pick_image), Glyph.Kind.IMAGE, primary = false) { pickImage() },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = kit.px(10f) })
        col.addView(kit.text(getString(R.string.qr_no_camera_permission), 13f, Ui.SUB).apply { setPadding(kit.px(4f), kit.px(12f), 0, 0) })
    }

    private fun takePhoto() {
        val uri = CaptureProvider.uri()
        CaptureProvider.file(this).delete()
        val i = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
            .putExtra(MediaStore.EXTRA_OUTPUT, uri)
            .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        i.clipData = ClipData.newRawUri("", uri)
        try { startActivityForResult(i, REQ_CAMERA) } catch (_: Exception) {
            Toast.makeText(this, R.string.qr_no_camera_app, Toast.LENGTH_LONG).show()
        }
    }

    private fun pickImage() {
        val i = if (Build.VERSION.SDK_INT >= 33) Intent(MediaStore.ACTION_PICK_IMAGES)
        else Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE)
        try { startActivityForResult(i, REQ_IMAGE) } catch (_: Exception) {}
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val open: () -> java.io.InputStream? = when (requestCode) {
            REQ_CAMERA -> { { CaptureProvider.file(this).takeIf { it.length() > 0 }?.inputStream() } }
            REQ_IMAGE -> { val u = data?.data ?: return; { contentResolver.openInputStream(u) } }
            else -> return
        }
        Toast.makeText(this, R.string.qr_reading, Toast.LENGTH_SHORT).show()
        thread {
            val text = try { Share.decode(open) } catch (_: Exception) { null }
            val s = Share.parse(text)
            runOnUiThread {
                when {
                    s != null -> showConfirm(s)
                    text != null -> Toast.makeText(this, R.string.qr_not_tracedock, Toast.LENGTH_LONG).show()
                    else -> Toast.makeText(this, R.string.qr_unreadable, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun showConfirm(s: Share.Settings) {
        received = s
        col.removeAllViews()
        header(getString(R.string.qr_confirm_title), getString(R.string.qr_confirm_body))
        val (ok, missing) = Share.split(this, s)
        val card = kit.card(14f)
        card.addView(Previews.bar(this, ok, null, s), LinearLayout.LayoutParams(-1, -2))
        card.addView(kit.text(getString(R.string.qr_confirm_count, ok.size), 15f, Ui.TEXT, bold = true).apply { setPadding(kit.px(4f), kit.px(10f), 0, 0) })
        if (missing.isNotEmpty()) {
            card.addView(kit.chip(getString(R.string.qr_missing, missing.size), Ui.WARN, Ui.WARN_SOFT, Glyph.Kind.INFO),
                LinearLayout.LayoutParams(-2, -2).apply { topMargin = kit.px(8f) })
            card.addView(kit.text(missing.joinToString("\n"), 12f, Ui.SUB).apply { setPadding(kit.px(4f), kit.px(6f), 0, 0) })
        }
        col.addView(card, kit.cardLp())
        col.addView(kit.text(getString(R.string.qr_confirm_note), 13f, Ui.SUB).apply { setPadding(kit.px(4f), 0, 0, kit.px(14f)) })
        col.addView(kit.button(getString(R.string.qr_apply), Glyph.Kind.CHECK) {
            Share.apply(this, s)
            if (DockService.running) startService(Intent(this, DockService::class.java).setAction(DockService.ACTION_REFRESH))
            Toast.makeText(this, R.string.qr_applied, Toast.LENGTH_LONG).show()
            finish()
        }, LinearLayout.LayoutParams(-1, -2))
        col.addView(kit.button(getString(R.string.qr_cancel), null, primary = false) { showReceive() },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = kit.px(10f) })
    }

    companion object {
        const val EXTRA_MODE = "mode"
        const val MODE_SHARE = "share"
        const val MODE_RECEIVE = "receive"
        private const val REQ_CAMERA = 11
        private const val REQ_IMAGE = 12
    }
}

/** 画面の中のバーの見本（設定・QR・ホームで使う）。本物と同じ描き方で、大きさ・間隔・濃さ・色・曲げを映す。 */
object Previews {
    /**
     * natural = true（設定画面）：本物と同じ長さ・同じ倍率で描く（縮めない）。枠に収まらなければ横にずらして見る。
     * 縮めると、間隔を広げた分まで縮んで見た目が変わらなくなるため（v2.2 の直し）。濃さもそのまま映す（下に柄を敷いて見せる）。
     * natural = false（ホーム・QR）：枠に収まるように縮める。白い画面でも帯が見えるよう濃さに下限を置く。
     * straight = true（設定画面、v2.2.9・037）：保存した曲げに関係なく横一直線で描く。設定画面の見本の仕事は大きさ・間隔・色・
     * 濃さの判断で、曲げが強いと肝心のボタンが見えにくくなるため。形はバーの上で直接変える物なので、見本には映さない。
     * count > 0（設定画面、v2.2.9・037 の追記）：アイコンをこの数に固定して並べる（登録したアプリを前から使い、足りない分は
     * 標準のアイコン）。長さも保存した長さを使わず、この数にちょうどの長さにする（長いと間がスカスカ、短いと縮むため）。
     */
    fun bar(c: Context, ids: List<String>, prefs: Prefs?, s: Share.Settings? = null, natural: Boolean = false, straight: Boolean = false,
            count: Int = 0): BarView {
        val d = c.resources.displayMetrics.density
        val size = s?.size ?: prefs!!.buttonSizeDp
        val gap = s?.gap ?: prefs!!.spacingDp
        val op = s?.opacity ?: prefs!!.bgOpacityPct
        val ll = if (straight) 0 else s?.liftL ?: prefs!!.liftLDp
        val lr = if (straight) 0 else s?.liftR ?: prefs!!.liftRDp
        val len = s?.length ?: prefs!!.lengthDp
        val color = s?.color ?: prefs!!.bandColor
        val v = BarView(c)
        v.preview = true
        v.previewNatural = natural
        v.buttonPx = size * d
        v.gapPx = gap * d
        v.opacityPct = if (natural) op else maxOf(op, 55)
        v.bandRgb = BandColors.of(color)
        v.glass = s?.glass ?: prefs!!.bandGlass
        v.addLabel = c.getString(R.string.add)
        val pm = c.packageManager
        val shown: List<String?> = if (count > 0) List(count) { ids.getOrNull(it) } else ids
        val items = shown.mapIndexed { i, id ->
            val icon = if (id == null) c.getDrawable(android.R.drawable.sym_def_app_icon)
            else if (Toggles.isToggle(id)) Toggles.icon(id)
            else try { pm.getApplicationIcon(id) } catch (_: Exception) { c.getDrawable(android.R.drawable.sym_def_app_icon) }
            BarView.Item(BarView.Kind.APP, i, id, icon)
        }.ifEmpty { listOf(BarView.Item(BarView.Kind.EMPTY, 0, null, null)) }
        v.items = items
        val screenW = c.resources.displayMetrics.widthPixels
        val minW = BarView.minWidth(size * d, gap * d, d)
        if (count > 0) {
            v.configure(BarView.neededWidth(count, size * d, gap * d, d), ll * d, lr * d)
            return v
        }
        // 本物（DockService.bandWidth の横置き）と同じ決め方
        val real = maxOf(if (len > 0) len * d else minOf(BarView.neededWidth(items.size, size * d, gap * d, d), maxOf(screenW / 2f, minW)), minW)
        if (natural) {
            v.configure(minOf(real, screenW.toFloat()), ll * d, lr * d)
            return v
        }
        val maxW = screenW - 80 * d
        val w = minOf(real, maxW)
        val k = w / real
        v.configure(w, ll * d * k, lr * d * k)
        return v
    }
}
