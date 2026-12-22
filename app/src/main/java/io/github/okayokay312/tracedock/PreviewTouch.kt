package io.github.okayokay312.tracedock

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.Vibrator
import android.os.VibratorManager
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.hypot

/**
 * 2.2.34（056）：プレビューモードの固定のバーを指で試す。本物のバー（DockService.onTouch・onMove・onUp）の、編集の外の動きと
 * 同じ決め方で、なぞる・流れる並び（感度・倍率・寄る動き・タップ寄せ・つなげる）・振動・起動のタイミング・雨／手袋・触れる範囲を
 * その場の設定で動かす。違うのは 3 つだけ：アプリは開かない（開くはずの物を知らせる）・長押しで掴まない・なぞりの記録を残さない。
 * 設定は触れるたびに Prefs から読む（プレビューの下のリストで変えた値が、次に触れた時からそのまま効く）。
 */
class PreviewTouch(private val c: Context, private val prefs: Prefs, private val report: (Status) -> Unit) : View.OnTouchListener {

    /** 画面へ知らせる物。 */
    sealed class Status {
        /** 2.2.36（069 の続き）：有効範囲の中で触れ始めた。 */
        object Began : Status()
        /** なぞって選んでいる間（大きなプレビューの吹き出し・070）。item が null で outside の時は「離すとキャンセル」。 */
        class Selecting(val item: BarView.Item?, val outside: Boolean) : Status()
        /** 指を離した結果（文）。 */
        class Result(val text: String) : Status()
        /** 2.2.36（069 の続き）：帯の外で離した（キャンセル）。 */
        object Canceled : Status()
        /** 2.2.36（070）：指の動きが終わった（離した・取り消された・長押し）。本物と同じく、ここで吹き出しを消す。 */
        object Ended : Status()
    }

    private enum class Mode { NONE, PENDING, FOLLOW, SCROLL }

    private val handler = Handler(Looper.getMainLooper())
    private val dp = c.resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(c).scaledTouchSlop
    private val maxFling = ViewConfiguration.get(c).scaledMaximumFlingVelocity.toFloat()
    private val proj = FloatArray(2)
    private var mode = Mode.NONE
    private var current = -1
    private var downIndex = -1
    private var downWasCenter = false
    private var downS = 0f
    private var downX = 0f
    private var downY = 0f
    private var downTime = 0L
    private var swipeK = 1f
    private var startOffset = 0f
    private var launchedInGesture = false
    private var scrollVt: VelocityTracker? = null
    private var scrollVtDown = 0L
    private var scrollVtLast = 0L
    private var bar: BarView? = null
    private val longPress = Runnable {
        if (mode == Mode.PENDING) {
            bar?.let { resetGesture(it) }
            report(Status.Result(c.getString(R.string.pv_grab)))
            report(Status.Ended)
        }
    }

    override fun onTouch(v: View, ev: MotionEvent): Boolean {
        val b = v as? BarView ?: return false
        bar = b
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                resetGesture(b)
                b.glove = prefs.glove
                b.touchReachPx = prefs.touchReachDp * dp
                // 本物と同じく、タッチの有効範囲の外で触れ始めたら何もしない
                if (!b.inReach(ev.x, ev.y)) return false
                v.parent?.requestDisallowInterceptTouchEvent(true)
                downX = ev.x
                downY = ev.y
                downTime = SystemClock.uptimeMillis()
                b.projectRaw(ev.x, ev.y, proj)
                downS = proj[0]
                swipeK = prefs.swipePct / 100f * Prefs.GAINS[prefs.swipeGain]
                b.loop = prefs.loopView
                mode = Mode.PENDING
                downIndex = b.itemAtS(proj[0])
                downWasCenter = !b.carousel || downIndex == b.centerIndex || !prefs.tapSettle
                b.settleMode = prefs.settleMode
                if (b.carousel && !(downIndex >= 0 && !downWasCenter)) b.catchScroll()
                when {
                    b.carousel && downIndex >= 0 && !downWasCenter -> {
                        b.scrollTo(downIndex)
                        setCurrent(b, downIndex, buzz = true)
                    }
                    !b.carousel && downIndex >= 0 -> setCurrent(b, downIndex, buzz = true)
                }
                handler.postDelayed(longPress, if (prefs.glove) LONG_PRESS_GLOVE_MS else LONG_PRESS_MS)
                report(Status.Began)
            }
            MotionEvent.ACTION_MOVE -> onMove(b, ev)
            MotionEvent.ACTION_UP -> {
                handler.removeCallbacks(longPress)
                val m = mode
                onUp(b, ev)
                b.releaseCatch()
                resetGesture(b)
                if (m != Mode.NONE) report(Status.Ended)
            }
            MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longPress)
                val m = mode
                resetGesture(b)
                if (m == Mode.SCROLL) b.snap()
                b.releaseCatch()
                if (m != Mode.NONE) report(Status.Ended)
            }
        }
        return true
    }

    private fun onMove(b: BarView, ev: MotionEvent) {
        if (mode == Mode.PENDING && hypot(ev.x - downX, ev.y - downY) > touchSlop) {
            handler.removeCallbacks(longPress)
            mode = if (b.carousel) Mode.SCROLL else Mode.FOLLOW
            if (mode == Mode.SCROLL) {
                if (b.isCaught) { b.projectRaw(ev.x, ev.y, proj); downS = proj[0] }
                startOffset = b.offset
                scrollVt?.recycle()
                scrollVt = VelocityTracker.obtain()
                scrollVtDown = ev.eventTime
                scrollVtLast = 0L
            }
        }
        when (mode) {
            Mode.FOLLOW -> {
                b.projectRaw(ev.x, ev.y, proj)
                b.outside = !b.inBandN(proj[1])
                val target = if (b.outside) -1 else b.itemAtS(proj[0], current).takeIf { it >= 0 && b.items[it].kind == BarView.Kind.APP } ?: -1
                if (target != current) {
                    setCurrent(b, target, buzz = target >= 0)
                    if (prefs.launchOnPass && target >= 0) launchedInGesture = true
                }
                selecting(b)
            }
            Mode.SCROLL -> {
                if (scrollVt != null) for (h in 0 until ev.historySize) {
                    b.projectRaw(ev.getHistoricalX(h), ev.getHistoricalY(h), proj)
                    trackScroll(b.clampedOffset(startOffset - (swipeS(proj[0]) - downS)), ev.getHistoricalEventTime(h))
                }
                b.projectRaw(ev.x, ev.y, proj)
                b.setOffsetNow(startOffset - (swipeS(proj[0]) - downS))
                trackScroll(b.offset, ev.eventTime)
                b.outside = !b.inBandN(proj[1])
                val ci = b.centerIndex
                if (ci != current) setCurrent(b, ci, buzz = true)
                selecting(b)
            }
            else -> {}
        }
    }

    private fun onUp(b: BarView, ev: MotionEvent) {
        when (mode) {
            Mode.PENDING -> {
                if (prefs.glove && SystemClock.uptimeMillis() - downTime < GLOVE_MIN_TAP_MS) {
                    result(R.string.pv_short)
                    return
                }
                val item = b.items.getOrNull(downIndex)
                when {
                    item == null -> result(R.string.pv_nothing)
                    b.carousel && !downWasCenter -> result(c.getString(R.string.pv_centered, labelOf(item)))
                    item.kind != BarView.Kind.APP -> result(R.string.pv_nothing)
                    else -> {
                        if (b.carousel && downIndex == b.centerIndex) b.scrollTo(downIndex)
                        result(c.getString(R.string.pv_open, labelOf(item)))
                    }
                }
            }
            Mode.FOLLOW -> {
                b.projectRaw(ev.x, ev.y, proj)
                if (!releasedInBand(b)) { report(Status.Canceled); return }
                val target = b.itemAtS(proj[0], current).takeIf { it >= 0 } ?: current.takeIf { it >= 0 }
                val item = target?.let { b.items.getOrNull(it) }
                when {
                    item == null || item.kind != BarView.Kind.APP -> result(R.string.pv_nothing)
                    prefs.launchOnPass && launchedInGesture -> result(c.getString(R.string.pv_passed, labelOf(item)))
                    else -> result(c.getString(R.string.pv_open, labelOf(item)))
                }
            }
            Mode.SCROLL -> {
                val v = releaseVelocity(ev.eventTime)
                b.setOffsetNow(b.offset)
                val ci = b.centerIndex
                if (prefs.settleMode == Prefs.SETTLE_A) b.snap() else b.settleTo(ci, v)
                b.projectRaw(ev.x, ev.y, proj)
                val item = b.items.getOrNull(ci)
                when {
                    !releasedInBand(b) -> report(Status.Canceled)
                    item == null || item.kind != BarView.Kind.APP -> result(R.string.pv_nothing)
                    else -> result(c.getString(R.string.pv_open, labelOf(item)))
                }
            }
            else -> {}
        }
    }

    private fun result(id: Int) = result(c.getString(id))
    private fun result(s: String) = report(Status.Result(s))

    private fun selecting(b: BarView) {
        // 帯の外へ出ている間は、流れる並びでも「離すとキャンセル」を出す（本物は帯を薄くして見せる）
        val item = if (b.outside) null else b.items.getOrNull(current)?.takeIf { it.kind == BarView.Kind.APP }
        report(Status.Selecting(item, b.outside))
    }

    private fun swipeS(s: Float) = if (swipeK == 1f) s else downS + (s - downS) * swipeK

    private fun releasedInBand(b: BarView): Boolean =
        b.inBandN(proj[1]) || (!b.outside && b.inBandN(proj[1], LIFT_SLACK_DP * dp))

    private fun setCurrent(b: BarView, i: Int, buzz: Boolean) {
        if (i == current) return
        current = i
        b.selected = i
        if (buzz && prefs.vibLevel > 0) {
            // 本物と同じく、バーの端（先頭・最後のアプリ）は違う振動
            val last = b.items.indexOfLast { it.kind == BarView.Kind.APP }
            try { Haptics.play(vibrator(), prefs.vibLevel, if (i == 0 || i == last) 2 else 1) } catch (_: Exception) {}
        }
    }

    private fun trackScroll(offset: Float, t: Long) {
        val vt = scrollVt ?: return
        val e = MotionEvent.obtain(scrollVtDown, t, if (scrollVtLast == 0L) MotionEvent.ACTION_DOWN else MotionEvent.ACTION_MOVE, offset, 0f, 0)
        vt.addMovement(e)
        e.recycle()
        scrollVtLast = t
    }

    private fun releaseVelocity(upTime: Long): Float {
        val vt = scrollVt ?: return 0f
        if (scrollVtLast == 0L || upTime - scrollVtLast > RELEASE_STILL_MS) return 0f
        vt.computeCurrentVelocity(1000, maxFling)
        return vt.xVelocity.takeIf { it.isFinite() } ?: 0f
    }

    private fun resetGesture(b: BarView) {
        scrollVt?.recycle()
        scrollVt = null
        scrollVtLast = 0L
        handler.removeCallbacks(longPress)
        b.selected = -1
        b.outside = false
        mode = Mode.NONE
        current = -1
        downIndex = -1
        launchedInGesture = false
    }

    /** 画面を閉じる時に、待っている長押しを止める。 */
    fun release() = handler.removeCallbacksAndMessages(null)

    private val labels = HashMap<String, String>()

    fun labelOf(item: BarView.Item): String {
        val pkg = item.pkg ?: return ""
        if (pkg == Toggles.BRIGHTNESS) return Brightness.preview(c)
        if (Toggles.isToggle(pkg)) return Toggles.label(c, pkg)
        return labels.getOrPut(pkg) {
            try { c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(pkg, 0)).toString() } catch (_: Exception) { pkg }
        }
    }

    private fun vibrator(): Vibrator = if (Build.VERSION.SDK_INT >= 31) {
        (c.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        c.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }

    companion object {
        // DockService と同じ数
        private const val LONG_PRESS_MS = 500L
        private const val LONG_PRESS_GLOVE_MS = 700L
        private const val GLOVE_MIN_TAP_MS = 90L
        private const val LIFT_SLACK_DP = 16
        private const val RELEASE_STILL_MS = 40L
    }
}
