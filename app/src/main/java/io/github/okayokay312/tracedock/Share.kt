package io.github.okayokay312.tracedock

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream

/**
 * 設定の受け渡し（B2）。登録した並び・位置・長さ・曲げ・見た目と操作の設定を、QR に収まる短い JSON にする。
 * 言語と運転中ロック（許可が要る）は入れない。個人の情報は入れないが、登録したアプリの一覧は入る（画面で断る）。
 */
object Share {
    private const val HEAD = "TRACEDOCK1:"

    class Settings(
        val slots: List<String>,
        val cx: Float, val cy: Float, val length: Int, val liftL: Int, val liftR: Int,
        val size: Int, val gap: Int, val opacity: Int, val vib: Int, val onPass: Boolean,
        val preview: Boolean, val glove: Boolean,
        // v2.2（無い QR は v2.1 までの既定）
        val vertical: Boolean = false, val snap: Int = 0, val color: Int = 0, val fadeSec: Int = 3, val fadeLevel: Int = 35,
        // 2.2.33（068）：枠の色のガラス版（無い QR はべた塗り）
        val glass: Boolean = false,
    )

    fun export(p: Prefs): String {
        val o = JSONObject()
        o.put("s", JSONArray(p.slots.filterNotNull()))
        o.put("cx", round3(p.posCx)); o.put("cy", round3(p.posCy))
        o.put("len", p.lengthDp); o.put("ll", p.liftLDp); o.put("lr", p.liftRDp)
        o.put("bs", p.buttonSizeDp); o.put("gp", p.spacingDp); o.put("op", p.bgOpacityPct)
        o.put("vb", p.vibLevel); o.put("lp", if (p.launchOnPass) 1 else 0)
        o.put("pv", if (p.bigPreview) 1 else 0); o.put("gl", if (p.glove) 1 else 0)
        o.put("vt", if (p.vertical) 1 else 0); o.put("sn", p.snapEdge); o.put("bc", p.bandColor)
        o.put("fs", p.fadeSec); o.put("fl", p.fadeLevelPct)
        if (p.bandGlass) o.put("gs", 1)
        return HEAD + o.toString()
    }

    private fun round3(v: Float) = Math.round(v * 1000) / 1000.0

    /** 読み取った文字を設定に。TraceDock の QR でなければ null。 */
    fun parse(text: String?): Settings? {
        if (text == null || !text.startsWith(HEAD)) return null
        return try {
            val o = JSONObject(text.removePrefix(HEAD))
            val arr = o.optJSONArray("s") ?: JSONArray()
            val slots = (0 until arr.length()).map { arr.getString(it) }
                .filter { it.isNotBlank() && it.length < 200 && !it.contains('|') }
                .distinct().take(Prefs.SLOT_COUNT)
            Settings(
                slots,
                o.optDouble("cx", -1.0).toFloat().let { if (it in 0f..1f) it else -1f },
                o.optDouble("cy", -1.0).toFloat().let { if (it in 0f..1f) it else -1f },
                o.optInt("len", 0).coerceIn(0, 4000),
                o.optInt("ll", 0).coerceIn(-2000, 2000), o.optInt("lr", 0).coerceIn(-2000, 2000),
                o.optInt("bs", 52).coerceIn(36, 80), o.optInt("gp", 8).coerceIn(0, 32),
                o.optInt("op", 70).coerceIn(0, 100), o.optInt("vb", 1).coerceIn(0, 2),
                o.optInt("lp", 0) == 1, o.optInt("pv", 1) == 1, o.optInt("gl", 0) == 1,
                o.optInt("vt", 0) == 1, o.optInt("sn", 0) and 7, o.optInt("bc", 0).coerceIn(0, BandColors.ALL.size - 1),
                o.optInt("fs", 3).coerceIn(0, Prefs.FADE_MAX_SEC), o.optInt("fl", 35).coerceIn(Prefs.FADE_LEVEL_MIN, Prefs.FADE_LEVEL_MAX),
                o.optInt("gs", 0) == 1,
            )
        } catch (_: Exception) {
            null
        }
    }

    /** この端末で使える登録（入っていないアプリ・使えないスイッチは落とす）と、落とした物。 */
    fun split(c: Context, s: Settings): Pair<List<String>, List<String>> {
        val toggles = Toggles.all(c).toSet()
        val ok = mutableListOf<String>()
        val missing = mutableListOf<String>()
        for (id in s.slots) {
            val have = if (Toggles.isToggle(id)) id in toggles
            else try { c.packageManager.getApplicationInfo(id, 0); true } catch (_: Exception) { false }
            if (have) ok += id else missing += id
        }
        return ok to missing
    }

    fun apply(c: Context, s: Settings) {
        val p = Prefs(c)
        p.slots = split(c, s).first
        p.posCx = s.cx; p.posCy = s.cy
        p.lengthDp = s.length; p.liftLDp = s.liftL; p.liftRDp = s.liftR
        p.buttonSizeDp = s.size; p.spacingDp = s.gap; p.bgOpacityPct = s.opacity
        p.vibLevel = s.vib; p.launchOnPass = s.onPass; p.bigPreview = s.preview; p.glove = s.glove
        p.clearShapeMemory() // v2.2.10（034）：読み込んだ形を正にする（前の向きごとの控えは捨てる）
        p.vertical = s.vertical; p.snapEdge = s.snap; p.bandColor = s.color; p.fadeSec = s.fadeSec; p.fadeLevelPct = s.fadeLevel
        p.bandGlass = s.glass
    }

    fun qr(text: String, sizePx: Int): Bitmap {
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 2,
        )
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val px = IntArray(m.width * m.height)
        for (y in 0 until m.height) for (x in 0 until m.width) px[y * m.width + x] = if (m.get(x, y)) Color.BLACK else Color.WHITE
        return Bitmap.createBitmap(px, m.width, m.height, Bitmap.Config.ARGB_8888)
    }

    /** 画像から QR を読む（写真でもスクリーンショットでも）。読めなければ null。 */
    fun decode(open: () -> InputStream?): String? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // 大きさだけ読む（このときの戻り値は常に null）
        (open() ?: return null).use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2000) sample *= 2
        val bmp = open()?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
        val px = IntArray(bmp.width * bmp.height)
        bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        val src = RGBLuminanceSource(bmp.width, bmp.height, px)
        val hints = mapOf(
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
            DecodeHintType.TRY_HARDER to true,
        )
        return try {
            MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(src)), hints).text
        } catch (_: Exception) {
            null
        }
    }
}

/**
 * カメラアプリに撮ってもらった写真の置き場（このアプリの中だけ）。
 * TraceDock はカメラの許可を持たず、撮影は端末のカメラアプリが行う。ここにはその写真を書いてもらうだけ。
 */
class CaptureProvider : ContentProvider() {
    override fun onCreate() = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor =
        ParcelFileDescriptor.open(file(context!!), ParcelFileDescriptor.parseMode(mode))

    override fun getType(uri: Uri) = "image/jpeg"

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
        val c = MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE))
        c.addRow(arrayOf<Any>("qr.jpg", file(context!!).length()))
        return c
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0

    companion object {
        private const val AUTHORITY = "io.github.okayokay312.tracedock.capture"
        fun file(c: Context) = File(c.cacheDir, "qr_capture.jpg")
        fun uri(): Uri = Uri.parse("content://$AUTHORITY/qr.jpg")
    }
}
