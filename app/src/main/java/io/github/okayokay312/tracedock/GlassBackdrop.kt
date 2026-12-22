package io.github.okayokay312.tracedock

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowManager

/**
 * 2.2.33（068）：ガラス版の帯の後ろだけをぼかす窓（Android 12 以降の「窓の背景ぼかし」＝Window.setBackgroundBlurRadius）。
 *
 * - バーの窓は WindowManager に直接置いた View なので、背景ぼかしを掛ける公開の手段が無い。そこで、ぼかしだけを受け持つ
 *   何も描かない窓（Dialog の窓。触れない・選ばれない）を帯の大きさ・位置に合わせて、バーの窓の下に置く
 * - 窓の背景ぼかしは窓の範囲（角の丸い長方形）でしか切り抜けないので、帯がまっすぐな時だけ使う。曲げた帯・壁で折った帯・
 *   掴んで動かす間（画面いっぱいの窓）・隠している間・ロック中は隠し、帯は塗りと光の縁だけで見せる
 * - OS がぼかしを止めている時（省電力・端末が対応していない・開発者の設定）は、OS が何も描かないので塗りと光の縁だけになる
 * - 隠す時は窓を残したまま中身を GONE にする（作り直すとバーの窓より上に重なるため）
 */
@android.annotation.TargetApi(31)
class GlassBackdrop(context: Context) {
    private val dp = context.resources.displayMetrics.density
    private val bg = GradientDrawable().apply { setColor(Color.TRANSPARENT) }
    private var radius = -1f
    private var shown = false
    /** 窓を置いたか（Dialog.isShowing は中身を GONE にすると false になるので使わない）。 */
    private var placed = false
    private val params = WindowManager.LayoutParams()
    private val dialog = Dialog(context, android.R.style.Theme_Translucent_NoTitleBar).apply {
        setCancelable(false)
        setContentView(View(context))
        window?.apply {
            setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            addFlags(
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
            )
            setWindowAnimations(0)
            setBackgroundDrawable(bg)
            params.copyFrom(attributes)
            params.gravity = Gravity.TOP or Gravity.START
            params.width = 1
            params.height = 1
            params.alpha = 0f
            params.fitInsetsTypes = 0
            params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            if (Build.VERSION.SDK_INT >= 33) params.setCanPlayMoveAnimation(false)
            attributes = params
        }
    }

    /** 窓を置く（中身は隠したまま）。バーの窓より先に呼ぶ（後から置いた窓ほど上に重なる）。 */
    fun attach() {
        if (placed) return
        try { dialog.show() } catch (_: Exception) { return }
        placed = true
        dialog.window?.decorView?.visibility = View.GONE
        dialog.window?.setBackgroundBlurRadius((BLUR_DP * dp).toInt())
    }

    val attached get() = placed

    /** 帯の外枠（画面の座標、px）に合わせてぼかす。level は帯の見え方の濃さ（0〜1）。 */
    fun show(l: Int, t: Int, w: Int, h: Int, level: Float) {
        val win = dialog.window ?: return
        if (!placed) return
        val r = minOf(w, h) / 2f
        if (r != radius) {
            radius = r
            bg.cornerRadius = r
            win.setBackgroundDrawable(bg) // 角の丸みはここで読み直される
        }
        val a = MAX_ALPHA * level.coerceIn(0f, 1f)
        if (shown && params.x == l && params.y == t && params.width == w && params.height == h && params.alpha == a) return
        params.x = l; params.y = t; params.width = w; params.height = h; params.alpha = a
        try { win.attributes = params } catch (_: Exception) {}
        if (!shown) {
            win.decorView.visibility = View.VISIBLE
            shown = true
        }
    }

    fun hide() {
        if (!shown) return
        shown = false
        dialog.window?.decorView?.visibility = View.GONE
    }

    fun destroy() {
        shown = false
        placed = false
        try { dialog.dismiss() } catch (_: Exception) {}
    }

    companion object {
        /** ぼかしの強さ（dp）。 */
        private const val BLUR_DP = 22f
        /**
         * ぼかしの窓の不透明度の上限。触れない窓は 0.8 以下でないと、その下のアプリへ指が届かない（Android 12 以降）。
         * ぼかしの窓は帯の下にあり、ふだんは上のバーの窓が指を受けるが、念のため上限を守る
         */
        private const val MAX_ALPHA = 0.8f
    }
}
