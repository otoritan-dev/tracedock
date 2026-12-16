package io.github.okayokay312.tracedock

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.RectF
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.service.quicksettings.TileService
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.Toast
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 常駐ドック（v2.1）。
 *
 * バーは窓 1 枚（BarView）。最初に触れた窓が指を離すまでの動きを全部受け取るので、帯の外へ出た指も画面座標で追える。
 *
 * v2.1 の変更：
 * - 移動・長さ・曲げの間は窓を画面いっぱいに広げ（ステージ）、窓は動かさずに描く位置だけを変える。
 *   v2 は動くたびに窓の位置を更新していて、窓の作り直しの待ちで指から遅れてカクついていた（A1）
 * - 常駐の「編集」ボタンを無くした。長押しで掴むと右に編集の受け皿が出て、そこで放すと編集モード（A4）
 * - 編集の受け皿（ゴミ箱）に「完了」を置き、そこから編集を終える
 * - 雨・手袋モード（B1）、運転中ロック（B3）、端末のスイッチ（B4）、振動の強弱と大きなプレビュー（B5）、曲げ（D）
 *
 * v2.2 の変更：
 * - 縦置き（画面の左右の辺に沿う）。横⇄縦は編集中の受け皿の「縦にする／横にする」で切り替える
 * - 中心の丸で、両端を止めたまま中心を持ち上げて弧にする
 * - 移動中に左・右・下の端へ近づくと、壁に吸い付いてその辺に置かれる（上は対象外）。辺を保存して次も同じ所に出す
 * - 操作しない時間が続くとボタンを薄くする（触るとすぐ戻る。編集中・運転中ロック中は薄くしない）
 * - 枠内の色。編集の受け皿（丸）はバーの中心から見て空いている側（画面の内側）に出す
 */
class DockService : Service() {

    private enum class Mode { NONE, PENDING, FOLLOW, SCROLL, MOVE_BAR, RESIZE, DRAG_ITEM }

    private lateinit var wm: WindowManager
    private lateinit var prefs: Prefs
    private val handler = Handler(Looper.getMainLooper())

    private var bar: BarView? = null
    private var barParams: WindowManager.LayoutParams? = null
    private var stage = false
    private var panel: TrashPanelView? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var dragView: DragIconView? = null
    private var dragParams: WindowManager.LayoutParams? = null
    private var bubble: PreviewBubbleView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var editMode = false
    private var locked = false
    private var carouselCenter = 0
    /** アプリを選ぶ画面が前にある間は、バーと受け皿を隠す（グリッドを塞がないように）。 */
    private var suppressed = false
    /** 前回組み立てた時に編集中だったか（編集に入った瞬間を知るため）。 */
    private var builtEdit = false
    /** 編集に入った直後の「1 つずつ動かせる」の手がかりを出している（バーに触れるか編集を終えると消す。v2.2.1）。 */
    private var reorderTip = false
    /**
     * 編集の受け皿（丸）と編集中の受け皿（パネル）を出す側（v2.2.2・006）。画面の向きで SIDE_*。
     * 長押しで掴んだ時（または編集に入った時）に決めて固定し、バーを動かしても切り替えない。
     * その側では画面からはみ出す時だけ、反対側へ寄せる。編集を終えると決め直す。
     */
    private var editSide = SIDE_NONE

    // 1 本の指の動き（DOWN〜UP）の状態
    private var mode = Mode.NONE
    private var downRawX = 0f
    private var downRawY = 0f
    private var downTime = 0L
    private var downS = 0f
    private var downIndex = -1
    /** 押した時、その項目がカルーセルの中心だったか（中心でなければ、押すと中心へ寄せるだけ。v2.2.1）。 */
    private var downWasCenter = true
    private var current = -1
    private var launchedInGesture = false
    private var startOffset = 0f
    private var startAx = 0f
    private var startAy = 0f
    private var resizeSide = 0
    /** 取っ手を掴んだ点と、取っ手が動かす端の差。 */
    private var grabDx = 0f
    private var grabDy = 0f
    /** 動かさない側の端（画面の座標）。 */
    private var fixedX = 0f
    private var fixedY = 0f
    private var fixedLift = 0f
    /** 長さ・曲げを始めた時の形と向き。 */
    private var startLen = 0f
    private var startLiftL = 0f
    private var startLiftR = 0f
    private var startOrient = BarView.ORIENT_H
    /** 移動中に吸い付いている辺（Prefs.SNAP_*）。 */
    private var moveSnap = 0
    /**
     * 移動の基準（v2.2.1）。吸着の判定は「保存してある曲げの形（自由な位置での形）」の外枠で行う。
     * 壁に付いている間は真っ直ぐにして描くので、掴んだ時に壁に付いていたら、曲げた形で壁に付けた位置へ直しておく。
     */
    private var freeStartAx = 0f
    private var freeStartAy = 0f
    private var freeLiftL = 0f
    private var freeLiftR = 0f
    private val fadeRunnable = Runnable { bar?.faded = true }
    private val longPress = Runnable { onLongPress() }
    private val proj = FloatArray(2)
    private val pt = FloatArray(2)
    private val box = RectF()

    private val dp get() = resources.displayMetrics.density
    private val touchSlop by lazy { ViewConfiguration.get(this).scaledTouchSlop }

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            "moving", "lock_override", "motion_lock" -> handler.post { applyLock() }
        }
    }
    private val torchListener: () -> Unit = { handler.post { refreshToggleIcons() } }

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Lang.wrap(newBase))

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        prefs = Prefs(this)
        prefs.listen(prefListener)
        Toggles.watchTorch(this, torchListener)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                prefs.running = false
                running = false
                updateTiles()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_EDIT -> editMode = true
            ACTION_UNLOCK -> prefs.lockOverride = true
            ACTION_END_EDIT -> editMode = false
            ACTION_SUPPRESS -> { suppressed = true; applySuppress(); return START_STICKY }
            ACTION_UNSUPPRESS -> { suppressed = false; applySuppress(); return START_STICKY }
        }
        goForeground()
        if (!Overlay.granted(this)) {
            Toast.makeText(this, R.string.toast_no_overlay, Toast.LENGTH_LONG).show()
            stopSelf()
            return START_NOT_STICKY
        }
        prefs.running = true
        running = true
        updateTiles()
        if (prefs.motionLock) MotionLock.enable(this)
        locked = computeLocked()
        rebuild()
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        rebuild()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        prefs.unlisten(prefListener)
        Toggles.unwatchTorch(torchListener)
        removeAll()
        running = false
        updateTiles()
        super.onDestroy()
    }

    private fun updateTiles() {
        for (cls in listOf(DockTileService::class.java, GloveTileService::class.java)) {
            try { TileService.requestListeningState(this, ComponentName(this, cls)) } catch (_: Exception) {}
        }
    }

    // ---- 常駐の通知 ----

    private fun goForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.notif_channel), NotificationManager.IMPORTANCE_LOW)
        )
        val pi = { req: Int, i: Intent, svc: Boolean ->
            val f = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            if (svc) PendingIntent.getService(this, req, i, f) else PendingIntent.getActivity(this, req, i, f)
        }
        val open = pi(0, Intent(this, MainActivity::class.java), false)
        val stop = pi(2, Intent(this, DockService::class.java).setAction(ACTION_STOP), true)
        val text = when {
            locked -> R.string.notif_text_locked
            editMode -> R.string.notif_text_edit
            else -> R.string.notif_text
        }
        val b = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(getString(text))
            .setContentIntent(open)
            .setOngoing(true)
        if (locked) {
            val unlock = pi(3, Intent(this, DockService::class.java).setAction(ACTION_UNLOCK), true)
            b.addAction(Notification.Action.Builder(null, getString(R.string.notif_unlock), unlock).build())
        }
        if (editMode) {
            val end = pi(4, Intent(this, DockService::class.java).setAction(ACTION_END_EDIT), true)
            b.addAction(Notification.Action.Builder(null, getString(R.string.edit_done), end).build())
        }
        b.addAction(Notification.Action.Builder(null, getString(R.string.stop), stop).build())
        val n = b.build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFY_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFY_ID, n)
        }
    }

    private fun applySuppress() {
        if (bar == null) { if (!suppressed) rebuild(); return }
        resetGesture()
        bar?.visibility = if (suppressed) View.INVISIBLE else View.VISIBLE
        panel?.visibility = if (suppressed) View.INVISIBLE else View.VISIBLE
        val b = bar ?: return
        val p = normalParams(b)
        barParams = p
        update(b, p)
    }

    // ---- 運転中ロック ----

    private fun computeLocked() = prefs.motionLock && prefs.moving && !prefs.lockOverride && !editMode

    private fun applyLock() {
        if (prefs.motionLock) MotionLock.enable(this) else MotionLock.disable(this)
        val l = computeLocked()
        if (l == locked) return
        locked = l
        if (l) resetGesture()
        rebuild()
    }

    // ---- 窓の組み立て ----

    private fun screenSize(): Point {
        return if (Build.VERSION.SDK_INT >= 30) {
            val b = wm.currentWindowMetrics.bounds
            Point(b.width(), b.height())
        } else {
            @Suppress("DEPRECATION")
            Point().also { wm.defaultDisplay.getRealSize(it) }
        }
    }

    private fun baseParams(x: Int, y: Int, w: Int, h: Int, touchable: Boolean, passAlpha: Boolean = !touchable) =
        WindowManager.LayoutParams(
            w, h,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                (if (touchable) 0 else WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            this.x = x
            this.y = y
            // Android 12 以降、触れない窓の下のアプリへ指が届くよう、常に出ている触れない窓は不透明度 0.8 以下にする
            if (passAlpha) alpha = MAX_PASSTHROUGH_ALPHA
            if (Build.VERSION.SDK_INT >= 30) {
                fitInsetsTypes = 0
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= 28) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

    private val buttonPx get() = prefs.buttonSizeDp * dp
    private val gapPx get() = prefs.spacingDp * dp

    /** バーの長い方向の画面の長さ（横置きは幅、縦置きは高さ）。 */
    private fun axisLen(screen: Point) = if (prefs.vertical) screen.y.toFloat() else screen.x.toFloat()

    /**
     * 帯の長さ。枠形編集で決めた長さがあればそれ。無ければ登録数に応じて伸び、画面（長い方向）の半分で止まる
     * （それを超える分はボタンが縮み、最小を下回ればカルーセルになる）。
     */
    private fun bandWidth(screen: Point, n: Int): Float {
        val minW = BarView.minWidth(buttonPx, gapPx, dp)
        val axis = axisLen(screen)
        val w = if (prefs.lengthDp > 0) prefs.lengthDp * dp
        else min(BarView.neededWidth(n, buttonPx, gapPx, dp), max(axis / 2f, minW))
        return w.coerceIn(minW, axis)
    }

    /**
     * 壁（吸着の先）の内側の余白。ナビゲーションバーとホームの引き上げ操作の場所は避ける
     * （左右の「戻る」の操作の幅は避けない：避けると壁にくっついて見えないため）。
     */
    private fun wallInsets(): android.graphics.Rect {
        if (Build.VERSION.SDK_INT >= 30) {
            val t = android.view.WindowInsets.Type.navigationBars() or android.view.WindowInsets.Type.mandatorySystemGestures()
            val i = wm.currentWindowMetrics.windowInsets.getInsets(t)
            return android.graphics.Rect(i.left, 0, i.right, i.bottom)
        }
        @SuppressLint("DiscouragedApi", "InternalInsetResource")
        val id = resources.getIdentifier("navigation_bar_height", "dimen", "android")
        val nav = if (id > 0) resources.getDimensionPixelSize(id) else 0
        val portrait = resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
        return android.graphics.Rect(0, 0, 0, if (portrait) nav else 0)
    }

    /** 縦置きの向き：左の辺寄りなら開いた側が右、右の辺寄りなら開いた側が左。 */
    private fun orientFor(ax: Float, screen: Point, snap: Int): Int = when {
        !prefs.vertical -> BarView.ORIENT_H
        snap and Prefs.SNAP_LEFT != 0 -> BarView.ORIENT_VL
        snap and Prefs.SNAP_RIGHT != 0 -> BarView.ORIENT_VR
        ax < screen.x / 2f -> BarView.ORIENT_VL
        else -> BarView.ORIENT_VR
    }

    /** 吸着している辺に合わせて真ん中の点を置き直す（box は今の形の外枠）。 */
    private fun snapAnchor(snap: Int, ax: Float, ay: Float, screen: Point, out: FloatArray) {
        val ins = wallInsets()
        out[0] = when {
            snap and Prefs.SNAP_LEFT != 0 -> ins.left - box.left
            snap and Prefs.SNAP_RIGHT != 0 -> screen.x - ins.right - box.right
            else -> ax
        }
        out[1] = if (snap and Prefs.SNAP_BOTTOM != 0) screen.y - ins.bottom - box.bottom else ay
    }

    private fun scheduleFade() {
        handler.removeCallbacks(fadeRunnable)
        val sec = prefs.fadeSec
        if (sec > 0 && !editMode && !locked) handler.postDelayed(fadeRunnable, sec * 1000L)
    }

    /** 触った：すぐ濃さを戻し、薄くするのを止める（離したら数え直す）。 */
    private fun wake() {
        handler.removeCallbacks(fadeRunnable)
        bar?.faded = false
    }

    private fun loadIcon(pkg: String) = when {
        Toggles.isToggle(pkg) -> Toggles.icon(pkg, pkg == Toggles.TORCH && Toggles.torchOn)
        else -> try { packageManager.getApplicationIcon(pkg) } catch (_: Exception) { getDrawable(android.R.drawable.sym_def_app_icon) }
    }

    private fun refreshToggleIcons() {
        val b = bar ?: return
        for (it in b.items) if (it.pkg == Toggles.TORCH) it.icon = loadIcon(Toggles.TORCH)
        b.invalidate()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun rebuild() {
        resetGesture()
        hidePanel()
        goForeground() // 通知の文言（編集中・ロック中）を合わせる

        val screen = screenSize()
        val slots = prefs.slots
        val filled = slots.count { it != null }
        val items = mutableListOf<BarView.Item>()
        for (i in 0 until filled) {
            val pkg = slots[i]!!
            items += BarView.Item(BarView.Kind.APP, i, pkg, loadIcon(pkg))
        }
        // 空き枠（＋）は編集中、または 1 つも登録していないときに 1 つだけ
        if ((editMode || filled == 0) && filled < Prefs.SLOT_COUNT) {
            items += BarView.Item(BarView.Kind.EMPTY, filled, null, null)
        }

        val v = bar ?: BarView(this).also { nv ->
            nv.setOnTouchListener { _, ev -> onTouch(ev); true }
        }
        v.buttonPx = buttonPx
        v.gapPx = gapPx
        v.editing = editMode
        v.glove = prefs.glove
        v.touchReachPx = prefs.touchReachDp * dp
        v.locked = locked
        v.addLabel = getString(R.string.add)
        v.opacityPct = prefs.bgOpacityPct
        v.bandRgb = BandColors.of(prefs.bandColor)
        v.fadeLevelPct = prefs.fadeLevelPct
        v.items = items
        v.setCenterNow(carouselCenter)
        val enteringEdit = editMode && !builtEdit
        builtEdit = editMode
        if (!editMode) { reorderTip = false; editSide = SIDE_NONE }
        // 真ん中の点。まだ動かしていなければ、横置きは下辺の中央、縦置きは右の辺の真ん中より少し下
        val snap = prefs.snapEdge
        val ax0 = when {
            prefs.posCx >= 0 -> prefs.posCx * screen.x
            prefs.vertical -> screen.x.toFloat()
            else -> screen.x / 2f
        }
        v.orient = orientFor(ax0, screen, snap)
        // v2.2.1：壁に付いている間は真っ直ぐ（壁と平行に密着）。保存してある曲げは残し、壁から離すと戻る
        if (snap != 0) v.configure(bandWidth(screen, items.size), 0f, 0f)
        else v.configure(bandWidth(screen, items.size), prefs.liftLDp * dp, prefs.liftRDp * dp)
        v.bounds(box)
        val ay0 = when {
            prefs.posCy >= 0 -> prefs.posCy * screen.y
            prefs.vertical -> screen.y * 0.55f
            else -> screen.y - DEFAULT_BOTTOM_DP * dp - box.bottom
        }
        snapAnchor(snap, ax0, ay0, screen, pt)
        v.ax = clampX(pt[0], screen)
        v.ay = clampY(pt[1], screen)
        v.faded = false

        val p = normalParams(v)
        if (bar == null) {
            wm.addView(v, p)
            bar = v
        } else {
            update(v, p)
        }
        barParams = p
        stage = false
        v.invalidate()

        if (enteringEdit) startReorderTip(v)
        if (editMode && editSide == SIDE_NONE) editSide = naturalSide(v, screen)
        if (editMode) showPanel(screen)
        if (suppressed) { v.visibility = View.INVISIBLE; panel?.visibility = View.INVISIBLE } else v.visibility = View.VISIBLE
        scheduleFade()
    }

    /**
     * 編集に入った直後の手がかり（v2.2.1）。受け皿の一言を「1 つずつ動かせる」に替える。
     * 並べ替えを一度でもしたら（または REORDER_TIP_MAX 回見せたら）出さない。常に出る物は増やさない（編集中だけ・触れば消える）。
     * v2.2.2（008）：アイコンが持ち上がって入れ替わる見本の動きはやめた（速く見えた）。動かせる状態は、編集中のアイコンの下の青い地で示す
     */
    private fun startReorderTip(v: BarView) {
        if (prefs.reorderLearned || prefs.reorderTipCount >= REORDER_TIP_MAX) return
        if (v.items.count { it.kind == BarView.Kind.APP } < 2) return
        prefs.reorderTipCount = prefs.reorderTipCount + 1
        reorderTip = true
    }

    private fun endReorderTip() {
        if (!reorderTip) return
        reorderTip = false
        panel?.let { it.tip = ""; it.invalidate() }
    }

    private fun clampX(ax: Float, screen: Point): Float {
        val lo = -box.left
        val hi = screen.x - box.right
        return if (hi < lo) screen.x / 2f - box.centerX() else ax.coerceIn(lo, hi)
    }

    private fun clampY(ay: Float, screen: Point): Float {
        val lo = -box.top
        val hi = screen.y - box.bottom
        return if (hi < lo) screen.y / 2f - box.centerY() else ay.coerceIn(lo, hi)
    }

    /** 帯だけを覆う窓。ロック中は触れない窓にして、下のアプリへ指を通す。 */
    private fun normalParams(v: BarView): WindowManager.LayoutParams {
        v.bounds(box)
        val m = 2 * dp
        val x = (v.ax + box.left - m).roundToInt()
        val y = (v.ay + box.top - m).roundToInt()
        val w = (box.width() + m * 2).roundToInt()
        val h = (box.height() + m * 2).roundToInt()
        return baseParams(x, y, w, h, touchable = !locked && !suppressed)
    }

    /** 画面いっぱいの窓にする（移動・長さ・曲げの間）。描く位置は BarView が窓の位置を引いて合わせる。 */
    private fun enterStage() {
        val v = bar ?: return
        val screen = screenSize()
        val p = baseParams(0, 0, screen.x, screen.y, touchable = true)
        barParams = p
        stage = true
        update(v, p)
        v.invalidate()
    }

    private fun exitStage() {
        val v = bar ?: return
        val p = normalParams(v)
        barParams = p
        stage = false
        update(v, p)
        v.invalidate()
    }

    /**
     * 受け皿を出す側の決め方（v2.2 の「空いている側」）。横置きは下半分なら上・上半分なら下、縦置きは開いた側。
     * v2.2.2（006）：この決め方は、長押しで掴んだ時（編集に入った時）に 1 回だけ使い、あとは editSide に固定する。
     */
    private fun naturalSide(b: BarView, screen: Point): Int {
        b.bounds(box)
        return when (b.orient) {
            BarView.ORIENT_VL -> SIDE_RIGHT
            BarView.ORIENT_VR -> SIDE_LEFT
            else -> if (b.ay + box.centerY() > screen.y / 2f) SIDE_ABOVE else SIDE_BELOW
        }
    }

    private fun opposite(side: Int) = when (side) {
        SIDE_ABOVE -> SIDE_BELOW
        SIDE_BELOW -> SIDE_ABOVE
        SIDE_LEFT -> SIDE_RIGHT
        SIDE_RIGHT -> SIDE_LEFT
        else -> SIDE_NONE
    }

    /**
     * 編集中の受け皿（ゴミ箱・縦／横・完了）。v2.2.2（006）：出す側は editSide に固定（バーを動かしても切り替えない）。
     * その側で画面からはみ出す時だけ反対側へ寄せる。縦置きで横に余地が無い（弧が深い）時は、バーの上か下に置く。
     */
    @SuppressLint("ClickableViewAccessibility")
    private fun showPanel(screen: Point) {
        val b = bar ?: return
        b.bounds(box)
        val l = b.ax + box.left
        val r = b.ax + box.right
        val bandTop = b.ay + box.top
        val bandBottom = b.ay + box.bottom
        val cy = (bandTop + bandBottom) / 2f
        val h = (TrashPanelView.HEIGHT_DP * dp).roundToInt()
        val gap = 14 * dp
        val m = 8 * dp
        val topM = 40 * dp
        val minSideW = 260 * dp
        val wideW = (screen.x - 16 * dp).coerceAtMost(380 * dp)
        val hW = max(box.width(), 340 * dp).coerceAtMost(screen.x - 16 * dp)
        // 各側に置いた時の場所（左上の点と幅）。はみ出すなら null
        fun place(side: Int): FloatArray? = when (side) {
            SIDE_ABOVE, SIDE_BELOW -> {
                val w = if (b.vertical) wideW else hW
                val x = (b.ax + box.centerX() - w / 2f).coerceIn(0f, max(0f, screen.x - w))
                val y = if (side == SIDE_ABOVE) bandTop - gap - h else bandBottom + gap
                if (y >= topM && y + h <= screen.y - m) floatArrayOf(x, y, w) else null
            }
            SIDE_RIGHT, SIDE_LEFT -> {
                val room = if (side == SIDE_RIGHT) screen.x - r - gap - m else l - gap - m
                if (room < minSideW) null else {
                    val w = room.coerceIn(minSideW, 380 * dp).coerceAtMost(screen.x - 16 * dp)
                    val x = if (side == SIDE_RIGHT) r + gap else l - gap - w
                    val y = (cy - h / 2f).coerceIn(topM, max(topM, screen.y - h - m))
                    floatArrayOf(x, y, w)
                }
            }
            else -> null
        }
        val side = if (editSide == SIDE_NONE) naturalSide(b, screen) else editSide
        val order = when (side) {
            SIDE_ABOVE, SIDE_BELOW -> listOf(side, opposite(side))
            else -> listOf(side, opposite(side), SIDE_ABOVE, SIDE_BELOW)
        }
        val at = order.firstNotNullOfOrNull { place(it) } ?: run {
            // どこにも収まらない（画面が小さい）：画面の内側に押し込む
            val w = if (b.vertical) wideW else hW
            floatArrayOf((b.ax + box.centerX() - w / 2f).coerceIn(0f, max(0f, screen.x - w)),
                (bandTop - gap - h).coerceIn(topM, max(topM, screen.y - h - m)), w)
        }
        val x = at[0].roundToInt()
        val y = at[1].roundToInt()
        val w = at[2].roundToInt()
        val v = TrashPanelView(this).apply {
            title = getString(R.string.trash_title)
            hint = getString(R.string.trash_hint)
            doneLabel = getString(R.string.edit_done)
            rotateLabel = getString(if (prefs.vertical) R.string.orient_to_h else R.string.orient_to_v)
            tip = if (reorderTip) getString(R.string.edit_reorder_tip) else ""
        }
        v.setOnTouchListener { _, ev ->
            val inDone = v.doneRect.contains(ev.x, ev.y)
            val inRotate = v.rotateRect.contains(ev.x, ev.y)
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> { v.donePressed = inDone; v.rotatePressed = inRotate }
                MotionEvent.ACTION_UP -> {
                    v.donePressed = false
                    v.rotatePressed = false
                    if (inDone) { editMode = false; endReorderTip(); buzzLight(); handler.post { rebuild() } }
                    else if (inRotate) { buzzLight(); handler.post { toggleOrientation() } }
                }
                MotionEvent.ACTION_CANCEL -> { v.donePressed = false; v.rotatePressed = false }
            }
            true
        }
        val p = baseParams(x, y, w, h, touchable = true)
        wm.addView(v, p)
        panel = v
        panelParams = p
    }

    /**
     * 横⇄縦（編集中の受け皿のボタン）。縦にする時は近い方の左右の辺に吸い付け、横にする時は下の辺の中央に置く。
     * 長さと曲げはそのまま引き継ぐ。
     */
    private fun toggleOrientation() {
        val b = bar ?: return
        val screen = screenSize()
        b.bounds(box)
        prefs.switchOrientation(!prefs.vertical, left = b.ax + box.centerX() < screen.x / 2f)
        editSide = SIDE_NONE // 向きが変わると出せる側も変わるので決め直す
        rebuild()
    }

    private fun hidePanel() {
        panel?.let { safeRemove(it) }
        panel = null
        panelParams = null
    }

    private fun overPanel(rawX: Float, rawY: Float): Boolean {
        val p = panelParams ?: return false
        val m = 10 * dp
        return rawX >= p.x - m && rawX <= p.x + p.width + m && rawY >= p.y - m && rawY <= p.y + p.height + m
    }

    private fun removeAll() {
        bar?.let { safeRemove(it) }
        bar = null
        barParams = null
        hidePanel()
        hideDragView()
        hideBubble()
    }

    private fun safeRemove(v: View) {
        try { wm.removeViewImmediate(v) } catch (_: Exception) {}
    }

    private fun update(v: View, p: WindowManager.LayoutParams) {
        try { wm.updateViewLayout(v, p) } catch (_: Exception) {}
    }

    // ---- タッチ ----

    private fun onTouch(ev: MotionEvent) {
        val b = bar ?: return
        if (locked) return
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                resetGesture()
                wake()
                endReorderTip()
                downRawX = ev.rawX
                downRawY = ev.rawY
                downTime = SystemClock.uptimeMillis()
                val side = b.hitHandle(ev.rawX, ev.rawY)
                if (side != 0) {
                    startResize(b, side, ev.rawX, ev.rawY)
                    return
                }
                b.projectRaw(ev.rawX, ev.rawY, proj)
                downS = proj[0]
                mode = Mode.PENDING
                downIndex = b.itemAtS(proj[0])
                downWasCenter = !b.carousel || downIndex == b.centerIndex
                val downApp = downIndex >= 0 && b.items[downIndex].kind == BarView.Kind.APP
                when {
                    // v2.2.1：カルーセルで前後のアイテムを押した → そのアイテムを中心（前面）へ寄せて選ぶ（横・縦とも）
                    b.carousel && downIndex >= 0 && !downWasCenter -> {
                        carouselCenter = downIndex
                        b.scrollTo(downIndex)
                        setCurrent(b, downIndex, buzz = true)
                    }
                    // 指を追う方式は、触れたボタンをすぐ強調する
                    !editMode && !b.carousel && downIndex >= 0 -> setCurrent(b, downIndex, buzz = true)
                    // v2.2.1：編集中は、押したアイコンをすぐ持ち上げて見せる（1 つずつ掴めることの合図）
                    editMode && downApp -> setCurrent(b, downIndex, buzz = true)
                }
                handler.postDelayed(longPress, if (prefs.glove) LONG_PRESS_GLOVE_MS else LONG_PRESS_MS)
            }
            MotionEvent.ACTION_MOVE -> {
                // まとめて届いた途中の点は飛ばし、最新の点だけで描き直す（描くのは次のフレームで 1 回）
                onMove(b, ev)
            }
            MotionEvent.ACTION_UP -> {
                handler.removeCallbacks(longPress)
                onUp(b, ev)
                resetGesture()
                scheduleFade()
            }
            MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longPress)
                val m = mode
                resetGesture()
                scheduleFade()
                if (m == Mode.MOVE_BAR || m == Mode.RESIZE || m == Mode.DRAG_ITEM) handler.post { rebuild() }
                else if (m == Mode.SCROLL) b.snap()
            }
        }
    }

    private fun onMove(b: BarView, ev: MotionEvent) {
        val dx = ev.rawX - downRawX
        val dy = ev.rawY - downRawY
        if (mode == Mode.PENDING && hypot(dx, dy) > touchSlop) {
            handler.removeCallbacks(longPress)
            mode = when {
                editMode && b.carousel && !downWasCenter -> Mode.SCROLL
                editMode && downIndex >= 0 && b.items[downIndex].kind == BarView.Kind.APP -> Mode.DRAG_ITEM
                editMode && b.carousel -> Mode.SCROLL
                editMode -> Mode.NONE
                b.carousel -> Mode.SCROLL
                else -> Mode.FOLLOW
            }
            when (mode) {
                Mode.SCROLL -> startOffset = b.offset
                Mode.DRAG_ITEM -> startDrag(b, downIndex)
                else -> {}
            }
            if (!editMode && (mode == Mode.FOLLOW || mode == Mode.SCROLL)) showBubble(b)
        }
        when (mode) {
            Mode.FOLLOW -> {
                b.projectRaw(ev.rawX, ev.rawY, proj)
                b.outside = !b.inBandN(proj[1])
                val target = if (b.outside) -1 else b.itemAtS(proj[0], current).takeIf { it >= 0 && b.items[it].kind == BarView.Kind.APP } ?: -1
                if (target != current) {
                    setCurrent(b, target, buzz = target >= 0)
                    if (prefs.launchOnPass && target >= 0) {
                        launch(b.items[target])
                        launchedInGesture = true
                    }
                }
                updateBubble(b)
            }
            Mode.SCROLL -> {
                // 帯全体を指と一緒にずらす（芯に沿った距離で）。中心に来た項目が選択中
                b.projectRaw(ev.rawX, ev.rawY, proj)
                b.setOffsetNow(startOffset - (proj[0] - downS))
                b.outside = !editMode && !b.inBandN(proj[1])
                val c = b.centerIndex
                if (c != current) setCurrent(b, c, buzz = !editMode)
                updateBubble(b)
            }
            Mode.MOVE_BAR -> moveBar(b, ev.rawX, ev.rawY)
            Mode.RESIZE -> resize(b, ev.rawX, ev.rawY)
            Mode.DRAG_ITEM -> {
                moveDragView(ev.rawX, ev.rawY)
                // v2.2.2（013）：ゴミ箱の上に入ると受け皿が赤くなり、運んでいるアイコンが 1 回だけ傾いて縮む（振動はしない）
                val over = overPanel(ev.rawX, ev.rawY)
                panel?.hot = over
                dragView?.hot = over
            }
            else -> {}
        }
    }

    private fun onUp(b: BarView, ev: MotionEvent) {
        when (mode) {
            Mode.PENDING -> {
                // 雨・手袋モード：ごく短い接触（雨粒の誤検出）はタップにしない
                if (prefs.glove && SystemClock.uptimeMillis() - downTime < GLOVE_MIN_TAP_MS) return
                onTap(b, downIndex)
            }
            Mode.FOLLOW -> {
                b.projectRaw(ev.rawX, ev.rawY, proj)
                if (!b.inBandN(proj[1])) return // 帯の外で離した → キャンセル
                val target = b.itemAtS(proj[0], current).takeIf { it >= 0 } ?: return
                if (prefs.launchOnPass && launchedInGesture) return
                launch(b.items[target])
            }
            Mode.SCROLL -> {
                val c = b.centerIndex
                carouselCenter = c
                b.snap()
                b.projectRaw(ev.rawX, ev.rawY, proj)
                if (!editMode && b.inBandN(proj[1]) && c >= 0) launch(b.items[c])
            }
            Mode.MOVE_BAR -> {
                val screen = screenSize()
                if (b.receptacleHot) {
                    // 編集の受け皿で放した → 位置は元のまま、編集モードへ
                    editMode = true
                    buzzLight()
                } else {
                    prefs.posCx = b.ax / screen.x
                    prefs.posCy = b.ay / screen.y
                    prefs.snapEdge = moveSnap
                }
                b.receptacle = null
                handler.post { rebuild() }
            }
            Mode.RESIZE -> {
                val screen = screenSize()
                // 中心の丸は長さを変えない（自動の長さのままにしておく）
                if (resizeSide != BarView.HANDLE_MID) prefs.lengthDp = (b.bandLength / dp).roundToInt()
                val ll = (b.liftLeft / dp).roundToInt()
                val lr = (b.liftRight / dp).roundToInt()
                if (prefs.snapEdge == 0 || ll != 0 || lr != 0) {
                    // v2.2.1：壁に付いたまま曲げた → 曲げを優先して壁から離す（曲げたまま壁に沿わせない）。
                    // 壁に付いたまま長さだけ変えた時は、保存してある曲げ（離すと戻る形）を消さない
                    prefs.liftLDp = ll
                    prefs.liftRDp = lr
                    prefs.snapEdge = 0
                }
                prefs.posCx = b.ax / screen.x
                prefs.posCy = b.ay / screen.y
                handler.post { rebuild() }
            }
            Mode.DRAG_ITEM -> {
                val src = b.items.getOrNull(downIndex)
                if (src != null) {
                    b.projectRaw(ev.rawX, ev.rawY, proj)
                    if (overPanel(ev.rawX, ev.rawY)) {
                        prefs.setSlot(src.slot, null) // ゴミ箱へ → 外す
                    } else if (b.inBandN(proj[1])) {
                        val t = b.itemAtS(proj[0])
                        val dst = b.items.getOrNull(t)
                        if (dst != null && dst.kind == BarView.Kind.APP && t != downIndex) {
                            prefs.move(src.slot, dst.slot) // 並べ替え
                            if (b.carousel) carouselCenter = dst.slot
                        }
                    }
                }
                handler.post { rebuild() }
            }
            else -> {}
        }
    }

    private fun onTap(b: BarView, index: Int) {
        val item = b.items.getOrNull(index) ?: return
        // v2.2.1：カルーセルの前後のアイテムは、押した時に中心へ寄せた。ここでは起動も選ぶ画面も開かない（次に中心を押す・なぞって放す）
        if (b.carousel && !downWasCenter) return
        if (editMode) {
            openPicker(item.slot)
            return
        }
        when (item.kind) {
            BarView.Kind.EMPTY -> {
                // まだ 1 つも無い → そのまま編集に入って選ぶ画面へ
                editMode = true
                handler.post { rebuild() }
                openPicker(item.slot)
            }
            BarView.Kind.APP -> {
                if (b.carousel) { carouselCenter = index; b.scrollTo(index) }
                launch(item)
            }
        }
    }

    // ---- 長押しで掴む・移動（A1・A4） ----

    private fun onLongPress() {
        val b = bar ?: return
        if (mode != Mode.PENDING) return
        mode = Mode.MOVE_BAR
        setCurrent(b, -1, buzz = false)
        hideBubble()
        b.grabbed = true
        startAx = b.ax
        startAy = b.ay
        startOrient = b.orient
        startLen = b.bandLength
        startLiftL = b.liftLeft
        startLiftR = b.liftRight
        moveSnap = prefs.snapEdge
        freeLiftL = prefs.liftLDp * dp
        freeLiftR = prefs.liftRDp * dp
        freeStartAx = startAx
        freeStartAy = startAy
        if (moveSnap != 0) {
            // 曲げた形で同じ壁に付けた時の位置を基準にする（引きはがす距離が、形によって変わらないように）
            b.configure(startLen, freeLiftL, freeLiftR)
            b.bounds(box)
            snapAnchor(moveSnap, startAx, startAy, screenSize(), pt)
            freeStartAx = pt[0]
            freeStartAy = pt[1]
            b.configure(startLen, startLiftL, startLiftR)
            b.bounds(box)
        }
        hidePanel()
        // v2.2.2（006）：受け皿を出す側は掴んだこの時に決めて固定する（編集中は、編集に入った時の側のまま）
        if (!editMode || editSide == SIDE_NONE) editSide = naturalSide(b, screenSize())
        // 編集中でなければ、空いている側に編集の受け皿を出す
        if (!editMode) {
            b.receptacleLabel = getString(R.string.edit)
            b.receptacle = receptacleRect(b)
        }
        enterStage()
        grabBuzz()
    }

    /**
     * 編集の受け皿の場所（v2.2）：バーの中心から見て空いている側（画面の内側）。
     * 横置きで下半分にあれば中心の真上、上半分なら真下。縦置きで左の辺寄りなら中心の右、右の辺寄りなら左。
     * そちらで見切れるなら反対側。受け皿の中心は、バーの中心の真上（真横）にそろえ、画面からはみ出す分だけずらす。
     */
    private fun receptacleRect(b: BarView): RectF {
        val screen = screenSize()
        b.bounds(box)
        val size = RECEPTACLE_DP * dp
        val gap = 18 * dp
        val m = 8 * dp
        val topM = 40 * dp
        val l = b.ax + box.left
        val r = b.ax + box.right
        val t = b.ay + box.top
        val bt = b.ay + box.bottom
        val cx = ((l + r) / 2f).coerceIn(m + size / 2, screen.x - m - size / 2)
        val cy = ((t + bt) / 2f).coerceIn(topM + size / 2, screen.y - m - size / 2)
        val above = RectF(cx - size / 2, t - gap - size, cx + size / 2, t - gap)
        val below = RectF(cx - size / 2, bt + gap, cx + size / 2, bt + gap + size)
        val right = RectF(r + gap, cy - size / 2, r + gap + size, cy + size / 2)
        val left = RectF(l - gap - size, cy - size / 2, l - gap, cy + size / 2)
        fun fits(f: RectF) = f.left >= m && f.right <= screen.x - m && f.top >= topM && f.bottom <= screen.y - m
        fun rectOf(side: Int) = when (side) { SIDE_ABOVE -> above; SIDE_BELOW -> below; SIDE_LEFT -> left; else -> right }
        // v2.2.2（006）：編集中の受け皿（パネル）と同じ側（editSide）を先に。はみ出す時だけ反対側、それも駄目なら残りの側
        val first = if (editSide == SIDE_NONE) naturalSide(b, screen) else editSide
        val order = (listOf(first, opposite(first)) + listOf(SIDE_ABOVE, SIDE_BELOW, SIDE_RIGHT, SIDE_LEFT)).distinct().map { rectOf(it) }
        return order.firstOrNull { fits(it) } ?: order.first()
    }

    /**
     * 移動（v2.2：壁への吸着）。左・右・下の辺の吸着先に SNAP_IN_DP まで近づくと、その辺へすっと寄ってくっつく。
     * 離れるには SNAP_OUT_DP 以上引きはがす（境目でがたつかないように）。上の辺は吸着しない。
     */
    private fun moveBar(b: BarView, rawX: Float, rawY: Float) {
        val rec = b.receptacle
        val hot = rec != null && hypot(rawX - rec.centerX(), rawY - rec.centerY()) <= rec.width() / 2f + 14 * dp
        if (hot != b.receptacleHot) {
            b.receptacleHot = hot
            if (hot) buzzLight()
        }
        if (hot) {
            // 受け皿の上では、バーは元の場所・元の向きに戻して見せる（放しても動かない）
            b.orient = startOrient
            b.configure(startLen, startLiftL, startLiftR)
            b.glideTo(startAx, startAy)
            moveSnap = prefs.snapEdge
            b.invalidate()
            return
        }
        val screen = screenSize()
        var x = freeStartAx + rawX - downRawX
        var y = freeStartAy + rawY - downRawY
        // 縦置きは、画面の左半分なら開いた側を右に、右半分なら左に向ける
        if (prefs.vertical) b.orient = if (x < screen.x / 2f) BarView.ORIENT_VL else BarView.ORIENT_VR
        // 吸着の判定は、保存してある曲げの形で（壁から離れた時の形）
        b.configure(startLen, freeLiftL, freeLiftR)
        b.bounds(box)
        x = clampX(x, screen)
        y = clampY(y, screen)
        val ins = wallInsets()
        var tL = ins.left - box.left
        var tR = screen.x - ins.right - box.right
        var tB = screen.y - ins.bottom - box.bottom
        fun reach(edge: Int) = (if (moveSnap and edge != 0) SNAP_OUT_DP else SNAP_IN_DP) * dp
        var snap = 0
        if (x - tL < reach(Prefs.SNAP_LEFT)) snap = snap or Prefs.SNAP_LEFT
        else if (tR - x < reach(Prefs.SNAP_RIGHT)) snap = snap or Prefs.SNAP_RIGHT
        if (tB - y < reach(Prefs.SNAP_BOTTOM)) snap = snap or Prefs.SNAP_BOTTOM
        if (snap != 0) {
            // v2.2.1：壁に付いたら曲げを真っ直ぐに戻し、壁と平行に密着させる（曲げたまま沿わせない）
            b.configure(startLen, 0f, 0f)
            b.bounds(box)
            x = clampX(x, screen)
            y = clampY(y, screen)
            tL = ins.left - box.left
            tR = screen.x - ins.right - box.right
            tB = screen.y - ins.bottom - box.bottom
        }
        if (snap and Prefs.SNAP_LEFT != 0) x = tL
        if (snap and Prefs.SNAP_RIGHT != 0) x = tR
        if (snap and Prefs.SNAP_BOTTOM != 0) y = tB
        if (snap != moveSnap) {
            val gained = snap and moveSnap.inv()
            b.glideTo(x, y)
            if (gained != 0) {
                b.bump(Integer.lowestOneBit(gained))
                buzzLight()
            }
            moveSnap = snap
        } else {
            b.ax = x
            b.ay = y
        }
        b.invalidate()
    }

    // ---- 編集：端を引っ張って長さと曲げ（D） ----

    /**
     * 取っ手を掴んだ。計算はバーの手元の座標（横置きの形。縦置きでも同じ）で行う。
     * 両端の丸：反対の端を止めて、長さ（芯の向き）と端の持ち上げ（開いた側の向き）。
     * 中心の丸（v2.2）：両端を止めて、中心を開いた側へ持ち上げる（長さは変えない）。
     */
    private fun startResize(b: BarView, side: Int, rawX: Float, rawY: Float) {
        mode = Mode.RESIZE
        resizeSide = side
        b.activeHandle = side
        hidePanel()
        startAx = b.ax
        startAy = b.ay
        startLen = b.bandLength
        startLiftL = b.liftLeft
        startLiftR = b.liftRight
        b.toLocal(rawX - startAx, rawY - startAy, pt)
        if (side == BarView.HANDLE_MID) {
            grabDx = pt[0]
            grabDy = pt[1]
        } else {
            val lx = pt[0]
            val ly = pt[1]
            b.endLocal(side, pt)
            grabDx = pt[0] - lx
            grabDy = pt[1] - ly
            b.endLocal(-side, pt)
            fixedX = pt[0]
            fixedY = pt[1]
            fixedLift = if (side < 0) b.liftRight else b.liftLeft
        }
        enterStage()
        buzz(0)
    }

    private fun resize(b: BarView, rawX: Float, rawY: Float) {
        val screen = screenSize()
        val pad = b.pad
        b.toLocal(rawX - startAx, rawY - startAy, pt)
        val lx = pt[0]
        val ly = pt[1]
        if (resizeSide == BarView.HANDLE_MID) {
            // 開いた側へ引いた量だけ真ん中の点を持ち上げ、両端の持ち上げはその分下げる（＝両端は画面の上で動かない）
            val lim = (startLen - pad * 2) * BarView.MAX_LIFT
            var d = grabDy - ly
            d = d.coerceIn(max(startLiftL, startLiftR) - lim, min(startLiftL, startLiftR) + lim)
            val straight = (startLiftL + startLiftR) / 2f
            if (abs(d - straight) < SNAP_STRAIGHT_DP * dp) d = straight // まっすぐに戻しやすく
            b.toScreen(0f, -d, pt)
            b.ax = startAx + pt[0]
            b.ay = startAy + pt[1]
            b.configure(startLen, startLiftL - d, startLiftR - d)
            b.invalidate()
            return
        }
        val minTrack = BarView.minWidth(buttonPx, gapPx, dp) - pad * 2
        // 画面の端（芯の向き、手元の座標）
        val lo: Float
        val hi: Float
        if (b.vertical) { lo = -startAy; hi = screen.y - startAy } else { lo = -startAx; hi = screen.x - startAx }
        // 動かす端の新しい位置。芯の向きは長さ、開いた側の向きは曲げ
        var ex = lx + grabDx
        val ey = ly + grabDy
        ex = if (resizeSide > 0) ex.coerceIn(fixedX + minTrack, max(fixedX + minTrack, hi))
        else ex.coerceIn(min(lo, fixedX - minTrack), fixedX - minTrack)
        val l = abs(ex - fixedX)
        var lift = -ey
        val lim = l * BarView.MAX_LIFT
        lift = lift.coerceIn(-lim, lim)
        if (abs(lift) < SNAP_STRAIGHT_DP * dp) lift = 0f // まっすぐに戻しやすく
        val fl = fixedLift.coerceIn(-lim, lim)
        b.toScreen((ex + fixedX) / 2f, 0f, pt)
        b.ax = startAx + pt[0]
        b.ay = startAy + pt[1]
        if (resizeSide > 0) b.configure(l + pad * 2, fl, lift) else b.configure(l + pad * 2, lift, fl)
        b.invalidate()
    }

    private fun setCurrent(b: BarView, i: Int, buzz: Boolean) {
        if (i == current) return
        current = i
        b.selected = i
        if (buzz) {
            // バーの端（先頭・最後のアプリ）は違う振動にする（指で数えられるように）
            val last = b.items.indexOfLast { it.kind == BarView.Kind.APP }
            buzz(if (i == 0 || i == last) 2 else 1)
        }
    }

    private fun resetGesture() {
        handler.removeCallbacks(longPress)
        bar?.apply {
            selected = -1
            outside = false
            grabbed = false
            activeHandle = 0
            dragIndex = -1
            receptacle = null
            receptacleHot = false
        }
        panel?.hot = false
        mode = Mode.NONE
        current = -1
        downIndex = -1
        downWasCenter = true
        launchedInGesture = false
        hideDragView()
        hideBubble()
    }

    // ---- 大きなプレビュー（B5） ----

    private fun showBubble(b: BarView) {
        if (!prefs.bigPreview || bubble != null) return
        val screen = screenSize()
        b.bounds(box)
        val w = (BUBBLE_W_DP * dp).roundToInt()
        val h = (BUBBLE_H_DP * dp).roundToInt()
        val gap = 22 * dp
        val top = b.ay + box.top
        val bottom = b.ay + box.bottom
        val x: Int
        val y: Float
        if (b.vertical) {
            // 縦置きは開いた側の横、バーの中心の高さ
            val right = b.orient == BarView.ORIENT_VL
            x = (if (right) b.ax + box.right + gap else b.ax + box.left - gap - w).roundToInt().coerceIn(0, max(0, screen.x - w))
            y = ((top + bottom) / 2f - h / 2f).coerceIn(24 * dp, max(24 * dp, screen.y - h - 8 * dp))
        } else {
            y = if (top - gap - h >= 24 * dp) top - gap - h else bottom + gap
            x = (b.ax + box.centerX() - w / 2f).roundToInt().coerceIn(0, max(0, screen.x - w))
        }
        val v = PreviewBubbleView(this)
        val p = baseParams(x, y.roundToInt(), w, h, touchable = false)
        try {
            wm.addView(v, p)
            bubble = v
            bubbleParams = p
            v.visibility = View.INVISIBLE
        } catch (_: Exception) {
        }
    }

    private fun updateBubble(b: BarView) {
        val v = bubble ?: return
        val item = b.items.getOrNull(current)
        if (item == null || item.kind != BarView.Kind.APP) {
            if (b.outside && v.icon != null) {
                v.cancelLabel = getString(R.string.bubble_cancel)
            } else v.visibility = View.INVISIBLE
            return
        }
        v.cancelLabel = null
        v.icon = item.icon?.constantState?.newDrawable()?.mutate() ?: item.icon
        v.label = labelOf(item.pkg)
        v.visibility = View.VISIBLE
    }

    private fun hideBubble() {
        bubble?.let { safeRemove(it) }
        bubble = null
        bubbleParams = null
    }

    private val labelCache = HashMap<String, String>()

    private fun labelOf(pkg: String?): String {
        if (pkg == null) return ""
        if (Toggles.isToggle(pkg)) return Toggles.label(this, pkg)
        return labelCache.getOrPut(pkg) {
            try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() } catch (_: Exception) { pkg }
        }
    }

    // ---- 編集：ドラッグ ----

    private fun startDrag(b: BarView, index: Int) {
        val item = b.items.getOrNull(index) ?: return
        b.dragIndex = index
        prefs.reorderLearned = true // 1 つずつ動かせると分かった → 編集に入った時の見本はもう出さない
        val size = (buttonPx * 1.35f).roundToInt()
        val v = DragIconView(this).apply { icon = item.icon?.constantState?.newDrawable()?.mutate() ?: item.icon }
        val p = baseParams(0, 0, size, size, touchable = false)
        dragView = v
        dragParams = p
        wm.addView(v, p)
        moveDragView(downRawX, downRawY)
        buzz(1)
    }

    private fun moveDragView(rawX: Float, rawY: Float) {
        val v = dragView ?: return
        val p = dragParams ?: return
        p.x = (rawX - p.width / 2f).roundToInt()
        p.y = (rawY - p.height * 1.1f).roundToInt()
        update(v, p)
    }

    private fun hideDragView() {
        dragView?.let { safeRemove(it) }
        dragView = null
        dragParams = null
    }

    // ---- 起動・選択 ----

    private fun launch(item: BarView.Item) {
        val pkg = item.pkg ?: return
        val ok = if (Toggles.isToggle(pkg)) Toggles.run(this, pkg) else Apps.launch(this, pkg)
        if (!ok) Toast.makeText(this, R.string.toast_cannot_launch, Toast.LENGTH_SHORT).show()
    }

    private fun openPicker(slot: Int) {
        startActivity(
            Intent(this, PickerActivity::class.java)
                .putExtra(PickerActivity.EXTRA_SLOT, slot)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    private fun vibrator(): Vibrator = if (Build.VERSION.SDK_INT >= 31) {
        (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }

    /**
     * ボタンが切り替わる合図（B5）。strength 1＝通常、2＝バーの端、0＝取っ手を掴んだ。
     * 設定の強さ（なし・弱・強）で変える。
     */
    private fun buzz(strength: Int) {
        val level = prefs.vibLevel
        if (level == 0) return
        Haptics.play(vibrator(), level, strength)
    }

    private fun buzzLight() = Haptics.play(vibrator(), max(1, prefs.vibLevel), 1)

    /** 掴めた合図。指で隠れて見えないので、振動の設定にかかわらず軽く鳴らす。 */
    private fun grabBuzz() = Haptics.grab(vibrator())

    companion object {
        private const val P = "io.github.okayokay312.tracedock"
        const val ACTION_START = "$P.START"
        const val ACTION_STOP = "$P.STOP"
        const val ACTION_REFRESH = "$P.REFRESH"
        const val ACTION_EDIT = "$P.EDIT"
        const val ACTION_END_EDIT = "$P.END_EDIT"
        const val ACTION_UNLOCK = "$P.UNLOCK"
        const val ACTION_SUPPRESS = "$P.SUPPRESS"
        const val ACTION_UNSUPPRESS = "$P.UNSUPPRESS"
        private const val CHANNEL = "dock"
        private const val NOTIFY_ID = 1
        private const val LONG_PRESS_MS = 500L
        private const val LONG_PRESS_GLOVE_MS = 700L
        private const val GLOVE_MIN_TAP_MS = 90L
        private const val DEFAULT_BOTTOM_DP = 56
        private const val RECEPTACLE_DP = 72
        /** 受け皿を出す側（v2.2.2・006）。画面の向きで。 */
        private const val SIDE_NONE = 0
        private const val SIDE_ABOVE = 1
        private const val SIDE_BELOW = 2
        private const val SIDE_LEFT = 3
        private const val SIDE_RIGHT = 4
        /** 編集に入った時の「1 つずつ動かせる」見本を出す回数の上限。 */
        private const val REORDER_TIP_MAX = 5
        private const val BUBBLE_W_DP = 150
        private const val BUBBLE_H_DP = 140
        private const val SNAP_STRAIGHT_DP = 10
        /** 壁への吸着：この距離まで近づくとくっつき、この距離より引きはがすと離れる（暫定値）。 */
        private const val SNAP_IN_DP = 28
        private const val SNAP_OUT_DP = 44
        private const val MAX_PASSTHROUGH_ALPHA = 0.8f

        /** 動いているか（タイルの表示に使う）。 */
        @Volatile var running = false
            private set

        fun start(context: Context, action: String = ACTION_START) {
            context.startForegroundService(Intent(context, DockService::class.java).setAction(action))
        }
    }
}

/** 振動の型（B5）。 */
object Haptics {
    fun play(vib: Vibrator, level: Int, strength: Int) {
        if (Build.VERSION.SDK_INT >= 29) {
            val effect = when {
                strength == 2 && level >= 2 -> VibrationEffect.EFFECT_HEAVY_CLICK
                strength == 2 -> VibrationEffect.EFFECT_CLICK
                level >= 2 -> VibrationEffect.EFFECT_CLICK
                else -> VibrationEffect.EFFECT_TICK
            }
            vib.vibrate(VibrationEffect.createPredefined(effect))
        } else {
            val ms = (if (level >= 2) 22L else 12L) + (if (strength == 2) 14L else 0L)
            vib.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    fun grab(vib: Vibrator) {
        if (Build.VERSION.SDK_INT >= 29) vib.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
        else vib.vibrate(VibrationEffect.createOneShot(25, VibrationEffect.DEFAULT_AMPLITUDE))
    }
}
