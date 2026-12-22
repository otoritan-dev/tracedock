package io.github.okayokay312.tracedock

import android.annotation.SuppressLint
import android.app.Activity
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
import android.view.VelocityTracker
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
 *
 * v2.2.4 の変更：
 * - 015：離した時の起動は、離した瞬間に見えていた物で確定する（カルーセルは寄せの動きを止めてから中心のアプリ。
 *   離す瞬間の横ずれは LIFT_SLACK_DP まで許す。帯の外＝キャンセルの表示にしてから離した時は今まで通りキャンセル）
 * - 018：吸着のしきい値を 28dp → 12dp（左右・下）。吸着中も保存した曲げのまま、壁の側を押し付けて沿わせる（BarView.press）
 *
 * v2.2.5 の変更：
 * - 020：編集中はバーの窓を画面いっぱいのまま置く（editStage）。取っ手・移動を掴むたびに窓の大きさを変えていて、
 *   その間の数コマ、バーが消えて別の位置に出てから戻っていた（跳ね）。編集中は窓を変えないので、指にそのまま付いて動く。
 *   編集中は、バーとその周り以外の所を触っても何も起きない（下のアプリへは届かない）
 * - 021：なぞりの記録（TraceLog）。1 回のなぞりごとに、離した時に受け取った結果・離した点・吹き出しの中身・バーの置き方を端末内に残す
 */
class DockService : Service() {

    private enum class Mode { NONE, PENDING, FOLLOW, SCROLL, MOVE_BAR, RESIZE, DRAG_ITEM }

    private lateinit var wm: WindowManager
    private lateinit var prefs: Prefs
    private val handler = Handler(Looper.getMainLooper())

    private var bar: BarView? = null
    private var barParams: WindowManager.LayoutParams? = null
    /** 2.2.33（068）：ガラス版の帯の後ろをぼかす窓（Android 12 以降で、OS がぼかしを許している時だけ）。 */
    private var glassWin: GlassBackdrop? = null
    private val glassRect = RectF()
    /** OS が窓をまたぐぼかしを許しているか（省電力などで変わる）。 */
    private var blurOn = false
    private val blurListener = java.util.function.Consumer<Boolean> { on ->
        if (blurOn == on) return@Consumer
        blurOn = on
        if (bar != null) rebuild()
    }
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
    /** 設定の「タッチの有効範囲」を開いている間（v2.2.7・027）。バーの周りに有効範囲を見せる。 */
    private var reachPreview = false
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
    /** 次に受け皿を出す時、隠しておいてから出す（向きを変えた時。v2.2.5）。 */
    private var panelFadeIn = false

    // 1 本の指の動き（DOWN〜UP）の状態
    private var mode = Mode.NONE
    private var downRawX = 0f
    private var downRawY = 0f
    private var downTime = 0L
    private var downS = 0f
    /** v2.2.9（036）：このなぞりの感度（触れた時に設定から読む。1 で v2.2.8 までと同じ）。 */
    private var swipeK = 1f
    private var downIndex = -1
    /** 押した時、その項目がカルーセルの中心だったか（中心でなければ、押すと中心へ寄せるだけ。v2.2.1）。 */
    private var downWasCenter = true
    /** 2.2.16（045）：編集中に、真ん中の移動の掴み点に触れて始まった操作（遊びを越えて動かすとバー全体の移動）。 */
    private var downOnGrip = false
    /** 2.2.19（048）：掴み点から運んでいる時の背骨側（-1 左、1 右、0 なし）と、掴み点から帯の縁までの距離。 */
    private var gripSide = 0
    private var gripReach = 0f
    private var current = -1
    private var launchedInGesture = false
    private var startOffset = 0f
    /**
     * 2.2.13（実験 B〜D）：離した瞬間の帯の速さを測る。指ではなく帯のずれ（見えている動き）を VelocityTracker に入れるので、
     * 初速は感度（036）を掛けた後の、見えていた速さそのまま（感度から初速を作らない）。A では使わない
     */
    private var scrollVt: VelocityTracker? = null
    private var scrollVtDown = 0L
    private var scrollVtLast = 0L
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
    /** 移動中に押し当てている壁（Prefs.SNAP_*）。吸着ではなく、指が壁の先まで押し込んでいる所（v2.2.6・023）。 */
    private var moveTouch = 0
    /**
     * 2.2.26（057）：動かしている間に、今の向きで沿わない壁（横置きの左右、縦置きの上下）へ寄せ切った → 離せば向きが替わる。
     * その間は替わった後の形と置き場所で見せ、離した時もこの値で決める（ドラッグ中の見た目と離した後を食い違わせない）。
     * turnWall は付ける壁（縦にする時は SNAP_LEFT／SNAP_RIGHT、横にする時は SNAP_BOTTOM、上の辺は 0）。
     * turnAnchorP・turnAtP は離した後の組み直しで使う turnAnchor・turnAt（046：壁に触れた端にそろえる）
     */
    private var turnPending = false
    private var turnToVertical = false
    private var turnWall = 0
    private var turnCx = 0f
    private var turnCy = 0f
    private var turnAnchorP = 0
    private var turnAtP = 0f
    /**
     * 移動の起点（v2.2.8・031）。沿う壁に付いていたバーは、沿う壁の向きだけ「今の折れ（foldAlong）になる押し込みの所」に置く。
     * 掴んだ所から指の動きを足すので、掴んだ瞬間に形が跳ばず、壁から引くと折れがほどけてから離れる。
     */
    private var moveAx0 = 0f
    private var moveAy0 = 0f
    /** 保存してある曲げ（壁から離れた時の形）。壁との距離は、押し当てていないこの形の外枠で測る。 */
    private var freeLiftL = 0f
    private var freeLiftR = 0f
    // なぞりの記録（v2.2.5・021）。1 本の指の動きの間だけ持つ
    private var gMoves = 0
    private var gLastMoveAt = 0L
    private var gLastX = 0f
    private var gLastY = 0f
    private var gOutside = false
    private var gPointers = 1
    private var gBubble = ""
    private val fadeRunnable = Runnable { bar?.faded = true }
    private val longPress = Runnable { onLongPress() }
    private val proj = FloatArray(2)
    private val pt = FloatArray(2)
    private val box = RectF()

    private val dp get() = resources.displayMetrics.density
    private val touchSlop by lazy { ViewConfiguration.get(this).scaledTouchSlop }
    private val maxFling by lazy { ViewConfiguration.get(this).scaledMaximumFlingVelocity.toFloat() }

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            "moving", "lock_override", "motion_lock" -> handler.post { applyLock() }
            // v2.2.7（027）：タッチの有効範囲の目盛りを動かしたら、その場で帯（見せている時）と判定を変える
            "touch_reach", "glove" -> handler.post { applyReach() }
        }
    }
    private val torchListener: () -> Unit = { handler.post { refreshToggleIcons() } }
    private val brightObserver = object : android.database.ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            if (bar?.items?.any { it.pkg == Toggles.BRIGHTNESS } == true) refreshToggleIcons()
        }
    }

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Lang.wrap(newBase))

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        prefs = Prefs(this)
        prefs.listen(prefListener)
        instance = this
        Toggles.watchTorch(this, torchListener)
        // v2.2.7（029）：明るさが変わったら（バーでも、通知パネルでも）バーの明るさのアイコンを今の段階に
        try {
            contentResolver.registerContentObserver(android.provider.Settings.System.CONTENT_URI, true, brightObserver)
        } catch (_: Exception) {}
        if (Build.VERSION.SDK_INT >= 31) {
            blurOn = wm.isCrossWindowBlurEnabled
            try { wm.addCrossWindowBlurEnabledListener(mainExecutor, blurListener) } catch (_: Exception) {}
        }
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
            // v2.2.11：描き直しの頼みは、動いている時だけ受ける。止めている時に届いても開始の処理へ進めない
            ACTION_REFRESH -> if (!running) { stopSelf(startId); return START_NOT_STICKY }
            ACTION_EDIT -> editMode = true
            ACTION_UNLOCK -> prefs.lockOverride = true
            ACTION_END_EDIT -> editMode = false
            ACTION_SUPPRESS -> { suppress(); return START_STICKY }
            ACTION_SHOW_REACH -> { reachPreview = true; bar?.showReach = true; if (bar != null) { rebuild(); return START_STICKY } }
            ACTION_HIDE_REACH -> { reachPreview = false; bar?.showReach = false; if (bar != null) { rebuild(); return START_STICKY } }
            ACTION_UNSUPPRESS -> { unsuppressSoon(intent?.getBooleanExtra(EXTRA_QUICK, false) == true); return START_STICKY }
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
        // v2.2.9（035）：アプリの画面を開いたまま始めた（ホームの開始のボタン・初期設定の最後）時は、閉じるまで隠しておく
        if (openScreens > 0) { handler.removeCallbacks(unsuppress); suppressed = true }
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
        if (instance === this) instance = null
        handler.removeCallbacksAndMessages(null)
        prefs.unlisten(prefListener)
        Toggles.unwatchTorch(torchListener)
        try { contentResolver.unregisterContentObserver(brightObserver) } catch (_: Exception) {}
        if (Build.VERSION.SDK_INT >= 31) try { wm.removeCrossWindowBlurEnabledListener(blurListener) } catch (_: Exception) {}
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

    private fun suppress() {
        handler.removeCallbacks(unsuppress)
        if (!suppressed) { suppressed = true; applySuppress() }
    }

    /**
     * v2.2.8（025）：隠す画面どうし（設定の画面から設定の画面・なぞりの記録など）を行き来する間に一瞬出ないよう、少し待って戻す。
     * v2.2.12（041）：ホームへ払って閉じた時など、行き来でないと分かっている時（quick）は待たない
     */
    private fun unsuppressSoon(quick: Boolean) {
        handler.removeCallbacks(unsuppress)
        handler.postDelayed(unsuppress, if (quick) 0L else UNSUPPRESS_DELAY_MS)
    }

    private val unsuppress = Runnable { if (suppressed && openScreens == 0) { suppressed = false; applySuppress() } }

    private fun applySuppress() {
        if (bar == null) { if (!suppressed) rebuild(); return }
        resetGesture()
        bar?.visibility = if (suppressed) View.INVISIBLE else View.VISIBLE
        panel?.visibility = if (suppressed) View.INVISIBLE else View.VISIBLE
        val b = bar ?: return
        val p = barWindowParams(b)
        if (!sameWindow(barParams, p)) {
            // v2.2.12（041）：隠すのをやめる時、窓の位置・大きさが同じ（触れるか・不透明度だけが変わる）なら、窓が組み直る間の
            // 消えとずれは起きないので、長く待たずに短い間を置いてすっと出す
            maskWindowSwap(b, if (!suppressed && sameRect(barParams, p)) UNSUPPRESS_SETTLE_MS else SWAP_SETTLE_MS)
            update(b, p)
        }
        barParams = p
        stage = editStage()
        syncGlass()
    }

    // ---- 運転中ロック ----

    private fun computeLocked() = prefs.motionLock && prefs.moving && !prefs.lockOverride && !editMode

    private fun applyLock() {
        if (prefs.motionLock) MotionLock.enable(this) else MotionLock.disable(this)
        val l = computeLocked()
        if (l == locked) return
        locked = l
        if (l) { noteInterrupt("lock"); resetGesture() }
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
    private fun axisLen(screen: Point, vertical: Boolean = prefs.vertical) = if (vertical) screen.y.toFloat() else screen.x.toFloat()

    /**
     * 帯の長さ。枠形編集で決めた長さがあればそれ。無ければ登録数に応じて伸び、画面（長い方向）の半分で止まる
     * （それを超える分はボタンが縮み、最小を下回ればカルーセルになる）。
     */
    private fun bandWidth(screen: Point, n: Int, vertical: Boolean = prefs.vertical, lengthDp: Int = prefs.lengthDp): Float {
        val minW = BarView.minWidth(buttonPx, gapPx, dp)
        val axis = axisLen(screen, vertical)
        val w = if (lengthDp > 0) lengthDp * dp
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

    /** 沿う壁（縦置きは左右、横置きは下）の長さ（v2.2.8）。まっすぐにした帯がこれより長くなる所までは沿わせない。 */
    private fun alongRoom(screen: Point, vertical: Boolean = prefs.vertical): Float {
        val ins = wallInsets()
        return if (vertical) screen.y - ins.bottom.toFloat() else screen.x - ins.left - ins.right.toFloat()
    }

    /** 向き toVertical で沿う壁の長さ（dp）。向きを替える時の長さの上限に使う（v2.2.10・034）。 */
    private fun roomDp(screen: Point, toVertical: Boolean): Int {
        val ins = wallInsets()
        val px = if (toVertical) screen.y - ins.bottom else screen.x - ins.left - ins.right
        return (px / dp).roundToInt()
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
        Toggles.isToggle(pkg) -> Toggles.barIcon(this, pkg)
        else -> try { packageManager.getApplicationIcon(pkg) } catch (_: Exception) { getDrawable(android.R.drawable.sym_def_app_icon) }
    }

    private fun refreshToggleIcons() {
        val b = bar ?: return
        for (it in b.items) if (it.pkg == Toggles.TORCH || it.pkg == Toggles.BRIGHTNESS) it.icon = loadIcon(it.pkg)
        b.invalidate()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun rebuild() {
        noteInterrupt("rebuild")
        resetGesture()
        // v2.2.5（020）：編集中の組み直し（並べ替え・外す・大きさを変えた後）では受け皿を作り直さず、同じ窓を置き直す
        // （作り直すと、離すたびに受け皿が数コマ消えて出直していた）。編集を終える時だけ外す
        if (!editMode) hidePanel()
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
            nv.onGlassLevel = { syncGlass() }
        }
        v.buttonPx = buttonPx
        v.gapPx = gapPx
        v.editing = editMode
        v.glove = prefs.glove
        v.touchReachPx = prefs.touchReachDp * dp
        v.showReach = reachPreview
        v.locked = locked
        v.addLabel = getString(R.string.add)
        v.opacityPct = prefs.bgOpacityPct
        v.bandRgb = BandColors.of(prefs.bandColor)
        v.glass = prefs.bandGlass
        v.fadeLevelPct = prefs.fadeLevelPct
        v.items = items
        v.loop = prefs.loopView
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
        // v2.2.4（018）：壁に付いている間も保存した曲げのまま。壁の側だけを押し付けて、壁に沿う所を平らに吸い付かせる。
        // （v2.2.1〜v2.2.3 は真っ直ぐにして密着。）保存してある曲げは変えないので、壁から離すとそのままの形
        v.press = snap
        v.foldAlong = prefs.foldPct / 100f
        v.alongRoom = alongRoom(screen)
        v.pressDepthX = prefs.pressXDp * dp
        v.pressDepthB = prefs.pressBDp * dp
        v.configure(bandWidth(screen, items.size), prefs.liftLDp * dp, prefs.liftRDp * dp)
        v.bounds(box)
        val ay0 = when {
            prefs.posCy >= 0 -> prefs.posCy * screen.y
            prefs.vertical -> screen.y * 0.55f
            else -> screen.y - DEFAULT_BOTTOM_DP * dp - box.bottom
        }
        snapAnchor(snap, ax0, ay0, screen, pt)
        // 2.2.18（046）：向きを替えた直後は、壁に触れた端の所にそろえる（覚える位置も合わせる）
        when (turnAnchor) {
            TURN_BOTTOM -> pt[1] = turnAt - box.bottom
            TURN_TOP -> pt[1] = turnAt - box.top
            TURN_LEFT -> pt[0] = turnAt - box.left
            TURN_RIGHT -> pt[0] = turnAt - box.right
        }
        v.ax = clampX(pt[0], screen)
        v.ay = clampY(pt[1], screen)
        if (turnAnchor != 0) {
            if (turnAnchor == TURN_BOTTOM || turnAnchor == TURN_TOP) prefs.posCy = v.ay / screen.y else prefs.posCx = v.ax / screen.x
            turnAnchor = 0
        }
        v.faded = false

        val p = barWindowParams(v)
        if (glassWanted() && glassWin?.attached != true) {
            // ガラス版にした時：ぼかしの窓はバーの窓の下に置く（後から置いた窓ほど上に重なる）ので、バーの窓を一度外して置き直す
            if (bar != null) { safeRemove(v); bar = null; barParams = null }
            if (Build.VERSION.SDK_INT >= 31) glassWin = (glassWin ?: GlassBackdrop(this)).also { it.attach() }
        } else if (!glassWanted()) dropGlass()
        if (bar == null) {
            wm.addView(v, p)
            bar = v
        } else if (!sameWindow(barParams, p)) {
            if (swapNeedsMask(v)) maskWindowSwap(v) else v.animate().cancel()
            update(v, p)
        } else if (v.alpha < 1f) {
            // 窓は変わらない（編集を終えたが隠している間など）：消した分だけ戻す
            v.animate().cancel()
            v.animate().alpha(1f).setStartDelay(0).setDuration(SWAP_FADE_IN_MS).start()
        }
        barParams = p
        stage = editStage() || stickHold
        v.invalidate()

        if (enteringEdit) startReorderTip(v)
        if (editMode && editSide == SIDE_NONE) editSide = naturalSide(v, screen)
        if (editMode) showPanel(screen)
        if (suppressed) { v.visibility = View.INVISIBLE; panel?.visibility = View.INVISIBLE } else v.visibility = View.VISIBLE
        syncGlass()
        scheduleFade()
    }

    /**
     * 編集に入った直後の手がかり（v2.2.1）。受け皿の一言を「1 つずつ動かせる」に替える。
     * 並べ替えを一度でもしたら（または REORDER_TIP_MAX 回見せたら）出さない。常に出る物は増やさない（編集中だけ・触れば消える）。
     * v2.2.2（008）：アイコンが持ち上がって入れ替わる見本の動きはやめた（速く見えた）。動かせる状態は、編集中のアイコンの下の青い地で示す
     * v2.2.4（017）：青い地もやめた。編集中であることは受け皿（ゴミ箱のパネル）と取っ手で伝える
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

    /**
     * 帯だけを覆う窓。ロック中は触れない窓にして、下のアプリへ指を通す。
     * v2.2.7（027）：窓はタッチの有効範囲の分だけ広げる（有効範囲の中で触れ始めても反応するように。触れ始めの判定は inReach）。
     * 有効範囲を見せている間は、目盛りを動かしても窓を変えずに済むよう、いちばん広い有効範囲の分まで広げておく。
     */
    private fun normalParams(v: BarView): WindowManager.LayoutParams {
        v.bounds(box)
        val reach = if (reachPreview) Prefs.TOUCH_REACH_MAX * dp * 1.6f else v.reachMargin()
        val m = 2 * dp + reach
        val x = (v.ax + box.left - m).roundToInt()
        val y = (v.ay + box.top - m).roundToInt()
        val w = (box.width() + m * 2).roundToInt()
        val h = (box.height() + m * 2).roundToInt()
        return baseParams(x, y, w, h, touchable = !locked && !suppressed).noMoveAnimation()
    }

    /**
     * 2.2.27（058）：バーの窓は、位置が変わった時に OS の移動のアニメーションをさせない（Android 13 以降）。
     * 掴んだ時（帯だけ→画面いっぱい）と、吸着の貼り付けを終えた時（画面いっぱい→帯だけ）に窓の位置が変わると、OS が窓を
     * 古い位置から新しい位置へ動かす。バーは窓が新しい位置にある前提で描く（getLocationOnScreen を引く）ので、その間
     * バーが壁から離れた所に見え、そこから戻って見えていた（「一度離れて、またくっつく」）。隠し（maskWindowSwap）の
     * 180ms より移動が長いと後半が見えていた。Android 12 以前は公開の手段が無いので今まで通り
     */
    private fun WindowManager.LayoutParams.noMoveAnimation() = apply {
        if (Build.VERSION.SDK_INT >= 33) setCanPlayMoveAnimation(false)
    }

    /**
     * 編集中は、バーの窓を画面いっぱいのまま置く（v2.2.5・020）。
     * 窓の大きさ・位置を変えると、変わる間の数コマ、窓の中身が消えたり、窓の動きと描く位置がずれて別の所に出たりする
     * （v2.2.4 まで、取っ手や移動で掴むたびに「ぴょんと跳ねる」と見えていた物）。編集中は窓を変えないので起きない。
     * 隠している間（アプリを選ぶ画面）とロック中は、今まで通り帯だけの窓。
     */
    private fun editStage() = editMode && !suppressed && !locked

    private fun stageParams(): WindowManager.LayoutParams {
        val screen = screenSize()
        return baseParams(0, 0, screen.x, screen.y, touchable = true).noMoveAnimation()
    }

    private fun barWindowParams(v: BarView) = if (editStage() || stickHold) stageParams() else normalParams(v)

    /** 2.2.18（046）：向きを替えた時にそろえる縁（TURN_*、0 は無し）と、その画面の座標。次の組み直しで 1 回だけ使う。 */
    private var turnAnchor = 0
    private var turnAt = 0f

    /** 2.2.18（046）：離して吸着した後、貼り付けている間だけ画面いっぱいの窓のままにする（編集中でない時）。 */
    private var stickHold = false
    private val endStickHold = Runnable {
        stickHold = false
        if (mode != Mode.MOVE_BAR && mode != Mode.RESIZE) exitStage()
    }

    private fun sameWindow(a: WindowManager.LayoutParams?, b: WindowManager.LayoutParams) =
        a != null && a.x == b.x && a.y == b.y && a.width == b.width && a.height == b.height && a.flags == b.flags && a.alpha == b.alpha

    private fun sameRect(a: WindowManager.LayoutParams?, b: WindowManager.LayoutParams) =
        a != null && a.x == b.x && a.y == b.y && a.width == b.width && a.height == b.height

    /**
     * 2.2.28（059）：窓の大きさ・位置を変える時に隠すか。Android 13 以降はバーの窓に OS の移動のアニメーションをさせない
     * （noMoveAnimation、058）ので、窓は一度で新しい位置・大きさになり、隠さなくても消えもずれも出ない。隠していたことで、
     * 掴んだ時（帯だけ→画面いっぱい）と吸着の貼り付けを終えた時（画面いっぱい→帯だけ）に、約 0.2 秒バーが消えて見えていた
     * （「枠移動の始まりと終わりに一瞬枠が消える」）。Android 12 以前と、「完了」で消した後に組み直す時（すっと出す）は今まで通り隠す
     */
    private fun swapNeedsMask(v: BarView) = Build.VERSION.SDK_INT < 33 || v.alpha < 1f

    /**
     * 窓の大きさ・位置を変える時（編集の外で長押しして掴んだ・離した、編集を終えた）は、変わる間の数コマの消えとずれが
     * 見えないよう、バーを一度隠して、窓が落ち着いてから SWAP_FADE_IN_MS で戻す（v2.2.5・020）。
     * 「消えて、別の所に出て、戻る」が「すっと消えて、すっと出る」になる。
     */
    private fun maskWindowSwap(v: BarView, settleMs: Long = SWAP_SETTLE_MS) {
        v.animate().cancel()
        v.alpha = 1f // 「完了」で消した分は戻し、隠しは BarView の中で行う
        if (v.visibility != View.VISIBLE || v.windowToken == null) return
        v.hideWhileWindowChanges(settleMs, SWAP_FADE_IN_MS)
    }

    /** 編集を終える（「完了」）。バーと受け皿をすっと消してから組み直す（v2.2.5・020）。 */
    private fun endEdit() {
        editMode = false
        endReorderTip()
        panel?.animate()?.alpha(0f)?.setDuration(SWAP_FADE_OUT_MS)?.start()
        val b = bar
        if (b == null) { rebuild(); return }
        b.animate().cancel()
        b.animate().alpha(0f).setStartDelay(0).setDuration(SWAP_FADE_OUT_MS).withEndAction { rebuild() }.start()
    }

    /** 画面いっぱいの窓にする（移動・長さ・曲げの間）。描く位置は BarView が窓の位置を引いて合わせる。 */
    private fun enterStage() {
        val v = bar ?: return
        if (stage) { v.invalidate(); return } // 編集中は初めから画面いっぱい（窓を変えない）
        val p = stageParams()
        barParams = p
        stage = true
        syncGlass()
        if (swapNeedsMask(v)) maskWindowSwap(v)
        update(v, p)
        v.invalidate()
    }

    private fun exitStage() {
        val v = bar ?: return
        if (editStage()) return
        val p = normalParams(v)
        barParams = p
        stage = false
        if (swapNeedsMask(v)) maskWindowSwap(v)
        update(v, p)
        syncGlass()
        v.invalidate()
    }

    private fun glassWanted() = prefs.bandGlass && Build.VERSION.SDK_INT >= 31 && blurOn

    private fun dropGlass() {
        glassWin?.destroy()
        glassWin = null
    }

    /**
     * 2.2.33（068）：ぼかしの窓を帯に合わせる。帯だけの窓（掴んでいない・編集中でない）で、触れる時（ロック中・隠している間は
     * バーの窓が指を通すので、ぼかしの窓が重なると指が届かなくなる）、帯がまっすぐな時だけ出す
     */
    private fun syncGlass() {
        val g = glassWin ?: return
        val b = bar
        if (b == null || stage || locked || suppressed || b.visibility != View.VISIBLE || !b.glass || !b.glassRect(glassRect)) {
            g.hide()
            return
        }
        g.show(glassRect.left.roundToInt(), glassRect.top.roundToInt(), glassRect.width().roundToInt(), glassRect.height().roundToInt(), b.glassShown)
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
        panel?.let { old ->
            // 出ている受け皿を置き直す（窓は作り直さない。同じ場所・同じ大きさなら何もしない）
            old.rotateLabel = getString(if (prefs.vertical) R.string.orient_to_h else R.string.orient_to_v)
            old.tip = if (reorderTip) getString(R.string.edit_reorder_tip) else ""
            old.hot = false
            old.alpha = 1f
            old.visibility = View.VISIBLE
            old.invalidate()
            val np = baseParams(x, y, w, h, touchable = true)
            if (!sameWindow(panelParams, np)) { update(old, np); panelParams = np }
            return
        }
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
                    if (inDone) { buzzLight(); handler.post { endEdit() } }
                    else if (inRotate) { buzzLight(); handler.post { toggleOrientation() } }
                }
                MotionEvent.ACTION_CANCEL -> { v.donePressed = false; v.rotatePressed = false }
            }
            true
        }
        val p = baseParams(x, y, w, h, touchable = true)
        if (panelFadeIn) {
            panelFadeIn = false
            v.alpha = 0f
            v.animate().alpha(1f).setStartDelay(PANEL_IN_DELAY_MS).setDuration(SWAP_FADE_IN_MS).start()
        }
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
        prefs.switchOrientation(!prefs.vertical, left = b.ax + box.centerX() < screen.x / 2f, roomDp = roomDp(screen, !prefs.vertical))
        b.hideWhileWindowChanges(0L, TURN_FADE_IN_MS)
        editSide = SIDE_NONE // 向きが変わると出せる側も変わるので決め直す
        // v2.2.5：受け皿は動かさず、いったん外して新しい場所に出し直す（すっと出す）
        // （受け皿の窓を動かすと、横のままのバーの上をあちこち通るのが見えていた）。
        // バーの窓は編集中は画面いっぱいのままなので、バーはその場で向きが変わる
        hidePanel()
        panelFadeIn = true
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
        dropGlass()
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
                // v2.2.5（020）：編集中は窓が画面いっぱい。バーとその周り（帯だけの窓の大きさ）の外に触れたら何もしない
                // 2.2.19（048）：移動の掴み点は外枠に入れていない（帯の外の背骨側にある）ので、その当たりの中は外にしない
                if (stage && editMode && !nearBar(b, ev.rawX, ev.rawY) && !b.hitGrip(ev.rawX, ev.rawY)) return
                // v2.2.7（027）：編集の外は、タッチの有効範囲（設定で見せる帯と同じ形）の外で触れ始めたら何もしない
                // （v2.2.6 までは帯の外枠の四角の中ならどこでも反応した。曲げた帯の内側の空き・窓の余白など）
                if (!editMode && !b.inReach(ev.rawX, ev.rawY)) return
                wake()
                endReorderTip()
                gMoves = 0
                gLastMoveAt = SystemClock.uptimeMillis()
                gLastX = ev.rawX
                gLastY = ev.rawY
                gOutside = false
                gPointers = 1
                gBubble = ""
                downRawX = ev.rawX
                downRawY = ev.rawY
                downTime = SystemClock.uptimeMillis()
                // 2.2.16（045）：真ん中の移動の掴み点（中心のアイテムの上の小さな丸）。その円の中で触れ始めたら、動かした時は
                // アイテムではなくバー全体を運ぶ（長押しは要らない）。動かさずに離せば、今まで通りそのアイテムを押した扱い
                // （選ぶ画面）。円の外は今まで通り（両端・中心の持ち上げの取っ手、アイテム、帯）
                if (editMode && b.hitGrip(ev.rawX, ev.rawY)) {
                    downOnGrip = true
                    b.projectRaw(ev.rawX, ev.rawY, proj)
                    mode = Mode.PENDING
                    downIndex = b.itemAtS(proj[0])
                    downWasCenter = !b.carousel || downIndex == b.centerIndex
                    b.activeHandle = BarView.HANDLE_MOVE
                    b.invalidate()
                    handler.postDelayed(longPress, if (prefs.glove) LONG_PRESS_GLOVE_MS else LONG_PRESS_MS)
                    return
                }
                val side = b.hitHandle(ev.rawX, ev.rawY)
                if (side != 0) {
                    startResize(b, side, ev.rawX, ev.rawY)
                    return
                }
                b.projectRaw(ev.rawX, ev.rawY, proj)
                downS = proj[0]
                // 2.2.17（043）：倍率を感度に掛け合わせる。帯の追随も、帯の速さから測る離した時の初速も同じ倍率になる
                swipeK = prefs.swipePct / 100f * Prefs.GAINS[prefs.swipeGain]
                b.loop = prefs.loopView
                mode = Mode.PENDING
                downIndex = b.itemAtS(proj[0])
                // 2.2.22（051・038）：タップ寄せを切った時は、中心にないアイテムも中心と同じ扱い（押した物をその場で起動）。
                // 編集中は今まで通り寄せる（選ぶ画面は中心のアイテムから開く）
                downWasCenter = !b.carousel || downIndex == b.centerIndex || (!editMode && !prefs.tapSettle)
                // 2.2.13（実験 B〜D）：寄せの途中で触れたら、その場で掴んで止める。前後のアイテムを押した時は止めずに、
                // 下で寄せ先を替える（いまの速さを引き継ぐ）。A では何もしない（今まで通り寄せを続ける）
                b.settleMode = prefs.settleMode
                if (b.carousel && !(downIndex >= 0 && !downWasCenter)) b.catchScroll()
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
                gMoves++
                gLastMoveAt = SystemClock.uptimeMillis()
                gLastX = ev.rawX
                gLastY = ev.rawY
                gPointers = max(gPointers, ev.pointerCount)
                if (mode == Mode.FOLLOW || mode == Mode.SCROLL) {
                    if (b.outside) gOutside = true
                    gBubble = bubbleText(b)
                }
            }
            MotionEvent.ACTION_POINTER_DOWN -> gPointers = max(gPointers, ev.pointerCount)
            MotionEvent.ACTION_UP -> {
                handler.removeCallbacks(longPress)
                onUp(b, ev)
                b.releaseCatch()
                resetGesture()
                scheduleFade()
            }
            MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longPress)
                val m = mode
                if (!editMode && (m == Mode.FOLLOW || m == Mode.SCROLL || m == Mode.PENDING)) {
                    // 指を離す前に取り消しが届いた（端の「戻る」・通知の引き下ろしなど、OS が指を取った）
                    logTrace(b, TraceLog.CANCEL, m, gLastX, gLastY, "", ev)
                }
                resetGesture()
                scheduleFade()
                if (m == Mode.MOVE_BAR || m == Mode.RESIZE || m == Mode.DRAG_ITEM) handler.post { rebuild() }
                else if (m == Mode.SCROLL) b.snap()
                b.releaseCatch()
            }
        }
    }

    private fun onMove(b: BarView, ev: MotionEvent) {
        val dx = ev.rawX - downRawX
        val dy = ev.rawY - downRawY
        if (mode == Mode.PENDING && downOnGrip && hypot(dx, dy) > touchSlop) {
            // 2.2.16（045）：掴み点から動かした → バー全体の移動（長押しで掴んだ時と同じ運び方。032 の向きの扱いもそのまま）。
            // 起点は触れた所のまま（動き出しの遊びの分はバーが指に追いつき、掴み点は指の下に留まる）
            handler.removeCallbacks(longPress)
            mode = Mode.MOVE_BAR
            grabBar(b)
            b.activeHandle = BarView.HANDLE_MOVE
            gripSide = b.gripSpineSideX()
            gripReach = b.gripReach
        }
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
                Mode.SCROLL -> {
                    // 2.2.13（実験 B〜D）：寄せの途中で掴んでからなぞり始めた時は、動き始めの遊び（touchSlop）の分だけ帯が跳ばないよう、
                    // いまの指の位置を起点にする（止まっている帯をなぞり始める時は今まで通り）
                    if (b.isCaught) { b.projectRaw(ev.rawX, ev.rawY, proj); downS = proj[0] }
                    startOffset = b.offset
                    scrollVt?.recycle()
                    scrollVt = VelocityTracker.obtain()
                    scrollVtDown = ev.eventTime
                    scrollVtLast = 0L
                }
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
                // 2.2.13：速さの計測には、1 コマの間にまとめて届いた途中の点も入れる（描くのは最新の点だけ）
                if (scrollVt != null) for (h in 0 until ev.historySize) {
                    b.projectRaw(ev.getHistoricalX(h) + ev.rawX - ev.x, ev.getHistoricalY(h) + ev.rawY - ev.y, proj)
                    trackScroll(b.clampedOffset(startOffset - (swipeS(proj[0]) - downS)), ev.getHistoricalEventTime(h))
                }
                b.projectRaw(ev.rawX, ev.rawY, proj)
                b.setOffsetNow(startOffset - (swipeS(proj[0]) - downS))
                trackScroll(b.offset, ev.eventTime)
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
                if (prefs.glove && SystemClock.uptimeMillis() - downTime < GLOVE_MIN_TAP_MS) {
                    if (!editMode) logTrace(b, TraceLog.TAP_SHORT, Mode.PENDING, ev.rawX, ev.rawY, "", ev)
                    return
                }
                onTap(b, downIndex, ev)
            }
            Mode.FOLLOW -> {
                b.projectRaw(ev.rawX, ev.rawY, proj)
                // 帯の外で離した → キャンセル
                if (!releasedInBand(b)) { logTrace(b, TraceLog.OUTSIDE, mode, ev.rawX, ev.rawY, "", ev); return }
                // v2.2.4（015）：離した点が端の先へ少しはみ出しても、直前まで光っていたアプリで確定する
                val target = b.itemAtS(proj[0], current).takeIf { it >= 0 } ?: current.takeIf { it >= 0 }
                if (target == null) { logTrace(b, TraceLog.NO_TARGET, mode, ev.rawX, ev.rawY, "", ev); return }
                if (prefs.launchOnPass && launchedInGesture) {
                    logTrace(b, TraceLog.PASSED, mode, ev.rawX, ev.rawY, labelOf(b.items[target].pkg), ev)
                    return
                }
                val ok = launch(b.items[target])
                logTrace(b, if (ok) TraceLog.LAUNCH else TraceLog.LAUNCH_FAIL, mode, ev.rawX, ev.rawY, labelOf(b.items[target].pkg), ev)
            }
            Mode.SCROLL -> {
                // v2.2.4（015）：離した瞬間の位置で止め（寄せの動きは残さない）、その時に中心にいるアプリを確定する
                // 2.2.13（実験 B〜D）：確定は同じ。見た目だけ、離した瞬間の帯の実測の速さを初速にしてバネで寄せる
                val v = releaseVelocity(ev.eventTime)
                b.setOffsetNow(b.offset)
                val c = b.centerIndex
                carouselCenter = c
                if (prefs.settleMode == Prefs.SETTLE_A) b.snap() else b.settleTo(c, v)
                b.projectRaw(ev.rawX, ev.rawY, proj)
                if (!editMode) {
                    when {
                        !releasedInBand(b) -> logTrace(b, TraceLog.OUTSIDE, mode, ev.rawX, ev.rawY, "", ev)
                        c < 0 -> logTrace(b, TraceLog.NO_TARGET, mode, ev.rawX, ev.rawY, "", ev)
                        else -> {
                            val ok = launch(b.items[c])
                            logTrace(b, if (ok) TraceLog.LAUNCH else TraceLog.LAUNCH_FAIL, mode, ev.rawX, ev.rawY, labelOf(b.items[c].pkg), ev)
                        }
                    }
                }
            }
            Mode.MOVE_BAR -> {
                val screen = screenSize()
                if (b.receptacleHot) {
                    // 編集の受け皿で放した → 編集モードへ。2.2.26（057）：バーは離した所に置く（2.2.25 までは掴む前の場所へ戻していた）
                    editMode = true
                    buzzLight()
                }
                run {
                    val before = prefs.snapEdge
                    // 2.2.18（046）：離した時の見た目（折れの割合・位置）。組み直した後、そこから貼り付けていく
                    val fromFold = if (b.press and BarView.alongWalls(b.orient) != 0) b.foldAlong else 0f
                    val fromAx = b.ax
                    val fromAy = b.ay
                    val fromOrient = b.orient
                    val fromSpan = FloatArray(2).also { b.alongSpan(it) }
                    val rotated = settleMove(b, screen)
                    if (rotated) {
                        // 向きを替えた：出せる側も変わるので受け皿を決め直し、新しい所にすっと出す（縦／横のボタンと同じ）
                        editSide = SIDE_NONE
                        // 2.2.26（057）：替わった後の形は、動かしている間にもう見せている（showTurn）ので、離した時は消さずにそのまま
                        // （2.2.10〜2.2.25 は、離した時に初めて形が替わるので、一瞬消してから TURN_FADE_IN_MS で出していた）。
                        // 振動も、替わった形を見せ始めた時に済ませている
                        if (editMode) { hidePanel(); panelFadeIn = true }
                    }
                    if (!rotated && prefs.snapEdge and before.inv() != 0) buzzLight()
                    if (!rotated && prefs.snapEdge != 0) {
                        // 2.2.18（046）：吸着した → 一度に揃えず、触れた所から STICK_HOLD_MS で壁に貼り付けていく。
                        // 編集中でない時は、貼り付けている間だけ画面いっぱいの窓のままにする（帯だけの窓だと途中の形が切れる）
                        if (!editMode) {
                            stickHold = true
                            handler.removeCallbacks(endStickHold)
                            handler.postDelayed(endStickHold, STICK_HOLD_MS)
                        }
                        b.receptacle = null
                        handler.post {
                            rebuild()
                            if (b.orient != fromOrient && b.vertical && b.press and BarView.alongWalls(b.orient) != 0) {
                                // 開く側が替わった（032：開いた側を壁に向けたまま反対の壁へ運んで離した）。保存した曲げは開いた側へ
                                // 曲がるので形は左右の鏡写しになり、同じ折れの割合では帯の上下の長さが変わって端が動く。離した時の
                                // 帯の上下の長さに届く所まで壁に沿わせ、上の端を離した時の所にそろえる（下の端も同じ所に来る）
                                val sp = FloatArray(2)
                                prefs.foldPct = (b.foldForSpan(fromSpan[1] - fromSpan[0]) * 100f).roundToInt()
                                b.alongSpan(sp)
                                prefs.posCy = (b.ay + (fromAy + fromSpan[0]) - (b.ay + sp[0])) / screen.y
                                rebuild()
                                b.glideFrom(fromAx, b.ay) // 上下は端をそろえた所のまま（すっと寄せるのは壁への横の寄りだけ）
                            } else {
                                b.startStick(fromFold)
                                b.glideFrom(fromAx, fromAy)
                            }
                        }
                        return
                    }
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
                if (prefs.snapEdge == 0 || ll != prefs.liftLDp || lr != prefs.liftRDp) {
                    // v2.2.1：壁に付いたまま曲げた → 曲げを優先して壁から離す。
                    // 壁に付いたまま長さだけ変えた時は、保存してある曲げ（離すと戻る形）を消さない
                    // （v2.2.4：壁に付いている間も保存した曲げのまま描くので、変わったかは保存した値と比べる）
                    prefs.liftLDp = ll
                    prefs.liftRDp = lr
                    prefs.snapEdge = 0
                }
                prefs.posCx = b.ax / screen.x
                prefs.posCy = b.ay / screen.y
                // v2.2.7（C）：離した時に並べ方を決め直す。替わる時は、止めていた並びから 0.15 秒で移す
                releaseLayoutLock(b)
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

    /**
     * 離した点（proj[1]）が帯の中か（v2.2.4・015）。速くなぞって止めると、指を上げる瞬間に横へ少しずれやすい
     * （縦置きの壁の側は余裕が半分しかない）。直前まで帯の中と見せていた時は、離した点だけ LIFT_SLACK_DP の余裕を足す。
     * 帯の外（キャンセルの表示）にしてから離した時は、今まで通りキャンセル。
     */
    /**
     * v2.2.9（036）：芯に沿った指の位置 s を、なぞりの感度に合わせてカルーセルのずれに使う位置へ直す。触れた所を起点に、
     * 動いた量を swipeK 倍する（帯はこの分だけずれる。1 個進むのに要る指の移動量は step / swipeK）。感度 100% はそのまま。
     * 指を追う並び（カルーセルでない時）には使わない：選ぶのは指の下のアプリで、倍率を掛けると光る所が指から離れ、
     * 大きくすると端の手前で選びが外れ（帯の外の扱い）、小さくすると遠い端まで届かなくなるため。
     * 帯の上下の判定（inBandN）・なぞりの記録（021）は、本当の指の位置のまま。
     */
    private fun swipeS(s: Float) = if (swipeK == 1f) s else downS + (s - downS) * swipeK

    private fun releasedInBand(b: BarView): Boolean =
        b.inBandN(proj[1]) || (!b.outside && b.inBandN(proj[1], LIFT_SLACK_DP * dp))

    private fun onTap(b: BarView, index: Int, ev: MotionEvent) {
        val item = b.items.getOrNull(index)
        if (item == null) {
            if (!editMode) logTrace(b, TraceLog.NO_TARGET, Mode.PENDING, ev.rawX, ev.rawY, "", ev)
            return
        }
        // v2.2.1：カルーセルの前後のアイテムは、押した時に中心へ寄せた。ここでは起動も選ぶ画面も開かない（次に中心を押す・なぞって放す）
        if (b.carousel && !downWasCenter) {
            if (!editMode) logTrace(b, TraceLog.TAP_CENTER, Mode.PENDING, ev.rawX, ev.rawY, labelOf(item.pkg), ev)
            return
        }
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
                // 2.2.22（038）：タップ寄せを切っていて中心でない物を押した時は、帯を動かさずにその場で起動する
                if (b.carousel && index == b.centerIndex) { carouselCenter = index; b.scrollTo(index) }
                val ok = launch(item)
                logTrace(b, if (ok) TraceLog.TAP else TraceLog.LAUNCH_FAIL, Mode.PENDING, ev.rawX, ev.rawY, labelOf(item.pkg), ev)
            }
        }
    }

    // ---- 長押しで掴む・移動（A1・A4） ----

    private fun onLongPress() {
        val b = bar ?: return
        if (mode != Mode.PENDING) return
        if (!editMode) logTrace(b, TraceLog.GRAB, Mode.PENDING, gLastX, gLastY, "", null)
        mode = Mode.MOVE_BAR
        grabBar(b)
    }

    /** バー全体を掴んで運び始める（長押し・2.2.16 の移動の掴み点から）。 */
    private fun grabBar(b: BarView) {
        // 2.2.18（046）：貼り付けている途中で掴んだ → 貼り付け終えた形から運ぶ
        b.endStick()
        handler.removeCallbacks(endStickHold)
        stickHold = false
        setCurrent(b, -1, buzz = false)
        hideBubble()
        b.grabbed = true
        startAx = b.ax
        startAy = b.ay
        startOrient = b.orient
        startLen = b.bandLength
        startLiftL = b.liftLeft
        startLiftR = b.liftRight
        moveTouch = prefs.snapEdge
        turnPending = false
        freeLiftL = prefs.liftLDp * dp
        freeLiftR = prefs.liftRDp * dp
        moveAx0 = b.ax
        moveAy0 = b.ay
        val alongNow = prefs.snapEdge and BarView.alongWalls(b.orient)
        if (alongNow != 0) {
            val shown = b.press
            b.press = 0
            b.bounds(box)
            b.press = shown
            val screen = screenSize()
            val ins = wallInsets()
            val want = b.foldAlong * FOLD_FULL_DP * dp
            when (alongNow) {
                Prefs.SNAP_LEFT -> moveAx0 = ins.left - box.left - want
                Prefs.SNAP_RIGHT -> moveAx0 = screen.x - ins.right - box.right + want
                else -> moveAy0 = screen.y - ins.bottom - box.bottom + want
            }
        }
        // v2.2.6（023）：壁に付いていたバーは、真ん中の点がそのまま「壁の先へ押し込んだ深さ」の所にある。
        // 掴んだ所から指の動きをそのまま足すので、壁から引けば折れがほどけ、そのまま離れる（引きはがす重さは無い）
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
     * 移動。v2.2.6（023）：動かしている間は壁に吸着させない（v2.2〜v2.2.5 は近づくと 12dp で吸い付き、
     * 44dp 引くまで離れなかった）。バーは指にそのまま付いて動く。
     * 壁の先まで押し込んだ時だけ、押し込んだ分、壁に触れた点から先が壁に沿って折れる。吸着と向き揃えは、離した時に
     * settleMove で 1 回だけ決める。
     * v2.2.8（030・031）：沿う壁（縦置きは左右、横置きは下）は、押し込むほど「壁に沿う範囲」が広がり、FOLD_FULL_DP
     * 押し込むと帯全体が壁に沿ってまっすぐになる（そこでバーが止まる）。角で一緒に付く壁は今まで通り深さで、FOLD_MAX_DP まで。
     * 2.2.26（057）：角の折れは沿う壁に付けている時だけ。沿う壁に付けずに沿わない壁へ寄せ切った時は、離せば向きが替わるので、
     * 替わった後の形で見せる（showTurn）。
     */
    private fun moveBar(b: BarView, rawX: Float, rawY: Float) {
        // 2.2.26（057）：編集の受け皿（丸）の上でも、バーは指に付いたまま動かす（v2.2〜2.2.25 は、丸の当たりに入った瞬間に
        // 掴む前の場所・向きへ戻して見せていて、バーが元の場所へ跳んで見えた）。丸は光らせて、バーの上に描く（BarView）
        val rec = b.receptacle
        val hot = rec != null && hypot(rawX - rec.centerX(), rawY - rec.centerY()) <= rec.width() / 2f + 14 * dp
        if (hot != b.receptacleHot) {
            b.receptacleHot = hot
            if (hot) buzzLight()
        }
        val screen = screenSize()
        var x = moveAx0 + rawX - downRawX
        var y = moveAy0 + rawY - downRawY
        // 2.2.19（048）：掴み点は帯の外の背骨側にあるので、そのまま運ぶと、背骨側の左右の壁へは指が画面の端に着いても
        // 帯が掴み点の分（gripReach）手前で止まり、押し当てられない。背骨側の画面の端に指が近づいた時だけ、端までの残りに
        // 応じて帯を先へ送る（端に着いた時に、掴み点の分と押し切る分 FOLD_FULL_DP まで届く）
        if (gripSide != 0) {
            val zone = gripReach + GRIP_EDGE_ZONE_DP * dp
            val push = gripReach + FOLD_FULL_DP * dp
            val d = if (gripSide < 0) rawX else screen.x - rawX
            if (d < zone) x += gripSide * push * (1f - max(0f, d) / zone)
        }
        // 2.2.14（032）：動かしている間は、画面の左右の真ん中を越えても開いた側を替えない（掴んだ時の向きのまま）。
        // 開く側は離した後の組み直し（orientFor：付けた壁、無ければ真ん中の点が左右どちらの半分か）で決まる。
        // （v2.2.8〜2.2.13 は、動かしている途中で真ん中を越えた時に開いた側を替えていた）
        // 壁との距離は、保存してある曲げの形（押し当てない形）の外枠で測る
        // 2.2.26（057）：向きが替わった後の形で見せていた時は、掴んだ時の向きの形に戻してから測る
        b.orient = startOrient
        b.alongRoom = alongRoom(screen)
        b.press = 0
        b.configure(startLen, freeLiftL, freeLiftR)
        b.bounds(box)
        val ins = wallInsets()
        val along = BarView.alongWalls(b.orient)
        var touch = 0
        fun alignTo(t: Int) {
            b.bounds(box)
            if (t and Prefs.SNAP_LEFT != 0) x = ins.left - box.left
            if (t and Prefs.SNAP_RIGHT != 0) x = screen.x - ins.right - box.right
            if (t and Prefs.SNAP_BOTTOM != 0) y = screen.y - ins.bottom - box.bottom
        }
        // v2.2.8（030・031）沿う壁：押し込んだ分だけ、壁に沿う範囲を広げる。FOLD_FULL_DP 押し込むと帯全体が壁に沿ってまっすぐ
        // （それより押し込むとバーが止まる）。折った形の外枠の端を壁にそろえる
        val overL = ins.left - box.left - x
        val overR = x - (screen.x - ins.right - box.right)
        val overB = y - (screen.y - ins.bottom - box.bottom)
        var over = 0f
        if (along == Prefs.SNAP_BOTTOM) { if (overB > 0f) { touch = Prefs.SNAP_BOTTOM; over = overB } }
        else if (overL > 0f) { touch = Prefs.SNAP_LEFT; over = overL }
        else if (overR > 0f) { touch = Prefs.SNAP_RIGHT; over = overR }
        if (touch != 0) {
            b.press = touch
            b.foldAlong = min(1f, over / (FOLD_FULL_DP * dp))
            alignTo(touch)
            // 角で一緒に付く壁（縦置きの下、横置きの左右）：沿う壁で折った後の形から測り、押し込んだ深さの分だけ折る（FOLD_MAX_DP まで）
            val maxD = FOLD_MAX_DP * dp
            if (along == Prefs.SNAP_BOTTOM) {
                val cL = ins.left - box.left - x
                val cR = x - (screen.x - ins.right - box.right)
                val c = if (cL > 0f) Prefs.SNAP_LEFT else if (cR > 0f) Prefs.SNAP_RIGHT else 0
                if (c != 0) {
                    touch = touch or c
                    b.press = touch
                    b.pressDepthX = min(if (c == Prefs.SNAP_LEFT) cL else cR, maxD)
                    alignTo(touch)
                }
            } else {
                val cB = y - (screen.y - ins.bottom - box.bottom)
                if (cB > 0f) {
                    touch = touch or Prefs.SNAP_BOTTOM
                    b.press = touch
                    b.pressDepthB = min(cB, maxD)
                    alignTo(touch)
                }
            }
            turnPending = false
        } else if (showTurn(b, screen, ins, x, y)) {
            // 2.2.26（057）：沿う壁に付けずに、沿わない壁へ寄せ切った → 離せば向きが替わるので、替わった後の形で見せる。
            // （2.2.25 までは、角の壁として深さで折って見せ（FOLD_MAX_DP で止まる）、離すと別の向きの形に替わっていた）
            moveTouch = 0
            b.invalidate()
            return
        }
        x = clampX(x, screen)
        y = clampY(y, screen)
        // 壁に触れ始めた時だけ軽く振動（引き寄せはしない）
        if (touch and moveTouch.inv() != 0) buzzLight()
        moveTouch = touch
        b.ax = x
        b.ay = y
        b.invalidate()
    }

    /**
     * 2.2.26（057）：沿う壁に付けていない時、沿わない壁（横置きは左右、縦置きは上下）までの距離を測り、ALIGN_DP 以下なら
     * 離した時に向きが替わる。その時は、替わった後の形（034：向きごとに覚えた形）を、離した後の組み直し（rebuild）と同じ
     * 決め方で、その壁に付けて見せる（046：横置きなら帯の外側の縁、縦置きなら帯の下・上の縁から伸ばす）。
     * 一度見せたら、壁から TURN_KEEP_DP 離れるまで続ける（境目で形が行ったり来たりしないように）。
     * (x, y) は掴んだ時の向きの形（押し当てない形、box はその外枠）で、指に付いて動く真ん中の点。見せたら true。
     */
    private fun showTurn(b: BarView, screen: Point, ins: android.graphics.Rect, x: Float, y: Float): Boolean {
        val reach = (ALIGN_DP + if (turnPending) TURN_KEEP_DP else 0) * dp
        val vertical = prefs.vertical
        val toVertical = !vertical
        val wall: Int
        if (!vertical) {
            val gL = x + box.left - ins.left
            val gR = screen.x - ins.right - (x + box.right)
            wall = when {
                gL <= reach && gL <= gR -> Prefs.SNAP_LEFT
                gR <= reach -> Prefs.SNAP_RIGHT
                else -> -1
            }
        } else {
            val gB = screen.y - ins.bottom - (y + box.bottom)
            val gT = y + box.top
            wall = when {
                gB <= reach && gB <= gT -> Prefs.SNAP_BOTTOM
                gT <= reach -> 0
                else -> -1
            }
        }
        if (wall < 0) { turnPending = false; return false }
        // 2.2.30（063）：寄せ切った先へさらに押し込んだ分（掴んだ時の向きの形の外枠が壁を越えた分）。替わった後の形の沿う割合を、
        // 見せ始めた FOLD_SNAP から押し込んだ分だけ広げ、FOLD_FULL_DP で 1（まっすぐ）にする（2.2.26〜2.2.29 は FOLD_SNAP の
        // ままで、押し込んでも折れが進まず、離して掴み直すまで止まって見えた）。上の壁は沿う壁ではないので押し込まない
        val pushed = when (wall) {
            Prefs.SNAP_LEFT -> ins.left - (x + box.left)
            Prefs.SNAP_RIGHT -> x + box.right - (screen.x - ins.right)
            Prefs.SNAP_BOTTOM -> y + box.bottom - (screen.y - ins.bottom)
            else -> 0f
        }
        val turnFold = BarView.FOLD_SNAP + (1f - BarView.FOLD_SNAP) * (pushed / (FOLD_FULL_DP * dp)).coerceIn(0f, 1f)
        // 替わる前の形の、画面に収めた所（離した時の settleMove が測っていた所と同じ）
        val bx = clampX(x, screen)
        val by = clampY(y, screen)
        turnCx = bx + box.centerX()
        turnCy = by + box.centerY()
        // どちらの縁から伸ばすか（046）は、見せ始めた時に決めて、見せている間は替えない（画面の真ん中を越えるたびに
        // 伸ばす縁が替わると、見せている形が上下・左右に跳ぶ）
        if (!turnPending || wall != turnWall) {
            turnAnchorP = if (toVertical) {
                if (turnCy >= screen.y / 2f) TURN_BOTTOM else TURN_TOP
            } else {
                if (turnCx < screen.x / 2f) TURN_LEFT else TURN_RIGHT
            }
        }
        turnAtP = when (turnAnchorP) {
            TURN_BOTTOM -> by + box.bottom
            TURN_TOP -> by + box.top
            TURN_LEFT -> bx + box.left
            else -> bx + box.right
        }
        if (!turnPending) buzzLight()
        turnPending = true
        turnToVertical = toVertical
        turnWall = wall
        // 替わった後の形と置き場所（rebuild と同じ決め方）
        val shape = prefs.shapeFor(toVertical, roomDp(screen, toVertical))
        b.orient = when {
            !toVertical -> BarView.ORIENT_H
            wall == Prefs.SNAP_LEFT -> BarView.ORIENT_VL
            else -> BarView.ORIENT_VR
        }
        b.press = wall
        b.foldAlong = turnFold
        b.alongRoom = alongRoom(screen, toVertical)
        b.configure(bandWidth(screen, b.items.size, toVertical, shape[0]), shape[1] * dp, shape[2] * dp)
        b.bounds(box)
        val ax0 = if (toVertical) (if (wall == Prefs.SNAP_LEFT) 0f else screen.x.toFloat()) else turnCx
        val ay0 = if (toVertical) turnCy else if (wall == Prefs.SNAP_BOTTOM) screen.y.toFloat() else 0f
        snapAnchor(wall, ax0, ay0, screen, pt)
        when (turnAnchorP) {
            TURN_BOTTOM -> pt[1] = turnAtP - box.bottom
            TURN_TOP -> pt[1] = turnAtP - box.top
            TURN_LEFT -> pt[0] = turnAtP - box.left
            TURN_RIGHT -> pt[0] = turnAtP - box.right
        }
        b.ax = clampX(pt[0], screen)
        b.ay = clampY(pt[1], screen)
        return true
    }

    /**
     * 離した時の吸着と向き揃え（v2.2.6・023）。離した瞬間に 1 回だけ決める。
     * - 壁までの距離（押し当てない形の外枠から）が RELEASE_SNAP_DP 以下（押し込んでいる時を含む）の壁を「付けた壁」とする
     * - 横置きで左右の壁だけ、縦置きで上下の壁だけに付けた → その壁に合わせた向き（左右は縦、上下は横）に替えて吸着させる。
     *   ただし向きを替えるのは、壁までの距離が ALIGN_DP 以下の時だけ（018 の早すぎる吸着を繰り返さないよう、ぎりぎりまで寄せた時だけ）。
     *   2.2.26（057）：この判定は動かしている間に showTurn が行い、替わった後の形で見せる。離した時は、見せていた時だけ替える
     * - それ以外は、付けた壁に今の向きのまま吸着させる（上の壁は吸着しない）。どの壁にも付けていなければ、離した所に置く
     * 押し込んで離した時は、その深さ（RELEASE の時の折れ）を覚える。少し手前で離して吸着した時は既定の深さ（PRESS_DP）
     * v2.2.8（030・031）：沿う壁は深さではなく沿う割合を覚える（Prefs.foldPct）。吸着しただけなら FOLD_SNAP（帯の半分が
     * 壁に沿う）、押し込んで離せば離した時の割合、押し切れば 1（全体がまっすぐ）。離した時の形がそのまま残る
     */
    private fun settleMove(b: BarView, screen: Point): Boolean {
        if (turnPending) {
            // 2.2.26（057）：動かしている間に向きが替わった後の形で見せていた（showTurn）→ 見せていた形・置き場所のまま決める。
            // 横置きを左右の壁へ寄せ切った → 縦にしてその壁に付ける。縦置きを上下の壁へ寄せ切った → 横にして、下の壁なら
            // 下に付け、上の壁なら上の端に置く（上は吸着しない）。
            // v2.2.10（034）：長さと曲げは向きごとに覚える。2.2.18（046）：壁に触れた端の所から伸ばす（turnAnchor・turnAt）。
            // （2.2.25 までは、ここで壁までの距離を測り直して決めていて、動かしている間の見た目（角の折れ）と食い違っていた）
            turnPending = false
            prefs.turnShape(turnToVertical, roomDp(screen, turnToVertical))
            turnAnchor = turnAnchorP
            turnAt = turnAtP
            prefs.snapEdge = turnWall
            if (turnToVertical) {
                prefs.posCx = if (turnWall == Prefs.SNAP_LEFT) 0f else 1f
                prefs.posCy = turnCy / screen.y
            } else {
                prefs.posCx = turnCx / screen.x
                prefs.posCy = if (turnWall == Prefs.SNAP_BOTTOM) 1f else 0f
            }
            // 2.2.30（063）：押し込んで見せていた沿う割合のまま覚える（押し込まずに離せば FOLD_SNAP）
            if (turnWall != 0) prefs.foldPct = (max(BarView.FOLD_SNAP, b.foldAlong) * 100f).roundToInt()
            return true
        }
        val alongW = BarView.alongWalls(b.orient)
        val dragFold = if (moveTouch and alongW != 0) b.foldAlong else 0f
        val pushedX = if (moveTouch and (Prefs.SNAP_LEFT or Prefs.SNAP_RIGHT) and alongW.inv() != 0) b.pressDepthX else 0f
        val pushedB = if (moveTouch and Prefs.SNAP_BOTTOM and alongW.inv() != 0) b.pressDepthB else 0f
        // 沿う壁は折ったまま、角の壁は押し当てない形の外枠を測る（沿う壁で折ると壁に沿って長くなるので、角の壁までの距離は
        // その形で測る）。見た目（押し当てた形）は組み直すまでそのまま
        val shown = b.press
        b.press = shown and alongW
        b.bounds(box)
        b.press = shown
        val ins = wallInsets()
        // 壁までの距離（負は押し込んでいる）
        val gL = b.ax + box.left - ins.left
        val gR = screen.x - ins.right - (b.ax + box.right)
        val gB = screen.y - ins.bottom - (b.ay + box.bottom)
        val snapReach = RELEASE_SNAP_DP * dp
        var near = 0
        if (gL <= snapReach && gL <= gR) near = Prefs.SNAP_LEFT
        else if (gR <= snapReach) near = Prefs.SNAP_RIGHT
        if (gB <= snapReach) near = near or Prefs.SNAP_BOTTOM
        val vertical = prefs.vertical
        val sides = Prefs.SNAP_LEFT or Prefs.SNAP_RIGHT
        // 今の向きで沿う壁（縦置きは左右、横置きは下）に付けているか
        val along = if (vertical) near and sides else near and Prefs.SNAP_BOTTOM
        // 今の向きのまま。横置きの左右・縦置きの下は、沿う壁と一緒に付けた時（角）だけ
        var snap = along
        if (along != 0) snap = snap or (near and if (vertical) Prefs.SNAP_BOTTOM else sides)
        prefs.snapEdge = snap
        prefs.posCx = b.ax / screen.x
        prefs.posCy = b.ay / screen.y
        // v2.2.8：沿う壁は、離した時の沿う割合を覚える（押し込まずに吸着した時は FOLD_SNAP）。角の壁は深さ（PRESS_DP 以上）
        if (snap and alongW != 0) prefs.foldPct = (max(BarView.FOLD_SNAP, dragFold) * 100f).roundToInt()
        val minD = BarView.PRESS_DP
        val cross = snap and alongW.inv()
        if (cross and sides != 0) prefs.pressXDp = max(minD, pushedX / dp).roundToInt()
        if (cross and Prefs.SNAP_BOTTOM != 0) prefs.pressBDp = max(minD, pushedB / dp).roundToInt()
        return false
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
        // v2.2.7（C）：取っ手を持っている間は、並べ方（カルーセルか等分か）を掴んだ時のまま止める
        b.layoutLock = b.carousel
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

    /** 取っ手で止めていた並べ方を戻す（v2.2.7・C）。替わる時は今の並びから移す。 */
    private fun releaseLayoutLock(b: BarView) {
        val was = b.layoutLock ?: return
        b.layoutLock = null
        if (b.carousel != was) {
            b.layoutLock = was
            b.beginLayoutTransition()
            b.layoutLock = null
        }
    }

    /** タッチの有効範囲・雨手袋の設定をバーへ移す（v2.2.7・027）。見せている間は窓を変えずに描き直すだけ。 */
    private fun applyReach() {
        val b = bar ?: return
        b.touchReachPx = prefs.touchReachDp * dp
        b.glove = prefs.glove
        b.invalidate()
        if (!reachPreview && !editMode) rebuild()
    }

    /** 2.2.13：帯のずれを 1 点入れる（x にずれを入れた形だけの MotionEvent。VelocityTracker の計算をそのまま使う）。 */
    private fun trackScroll(offset: Float, t: Long) {
        val vt = scrollVt ?: return
        val e = MotionEvent.obtain(scrollVtDown, t, if (scrollVtLast == 0L) MotionEvent.ACTION_DOWN else MotionEvent.ACTION_MOVE, offset, 0f, 0)
        vt.addMovement(e)
        e.recycle()
        scrollVtLast = t
    }

    /** 2.2.13：離した瞬間の帯の速さ（px/s）。最後に動いてから 40ms 以上止めていたら 0（止めてから離した）。 */
    private fun releaseVelocity(upTime: Long): Float {
        val vt = scrollVt ?: return 0f
        if (scrollVtLast == 0L || upTime - scrollVtLast > RELEASE_STILL_MS) return 0f
        vt.computeCurrentVelocity(1000, maxFling)
        return vt.xVelocity.takeIf { it.isFinite() } ?: 0f
    }

    private fun resetGesture() {
        scrollVt?.recycle()
        scrollVt = null
        scrollVtLast = 0L
        handler.removeCallbacks(longPress)
        bar?.let { releaseLayoutLock(it) }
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
        downOnGrip = false
        gripSide = 0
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
        v.icon = if (item.pkg == Toggles.BRIGHTNESS) Brightness.icon(Brightness.next(this).takeIf { Brightness.canWrite(this) }, !Brightness.canWrite(this))
        else item.icon?.constantState?.newDrawable()?.mutate() ?: item.icon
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
        // v2.2.7（029）：明るさは、なぞって選んでいる間「次に切り替わる明るさ」を出す（離すとその明るさ）
        if (pkg == Toggles.BRIGHTNESS) return Brightness.preview(this)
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
        val v = DragIconView(this).apply {
            icon = item.icon?.constantState?.newDrawable()?.mutate() ?: item.icon
            spreadFrom = b.spreadOf(index) // v2.2.4（014）：バーの上で広がり始めた白い光の続きから
        }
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

    private fun launch(item: BarView.Item): Boolean {
        val pkg = item.pkg ?: return false
        val ok = if (Toggles.isToggle(pkg)) Toggles.run(this, pkg) else Apps.launch(this, pkg)
        if (!ok) Toast.makeText(this, R.string.toast_cannot_launch, Toast.LENGTH_SHORT).show()
        return ok
    }

    // ---- なぞりの記録（v2.2.5・021） ----

    /** 吹き出しに出している（出すはずの）物。設定で吹き出しを消していても同じ決め方で残す。 */
    private fun bubbleText(b: BarView): String {
        val item = b.items.getOrNull(current)
        return when {
            item != null && item.kind == BarView.Kind.APP -> labelOf(item.pkg)
            b.outside -> getString(R.string.bubble_cancel)
            else -> ""
        }
    }

    /** なぞりの途中でバーが組み直された（設定の変更・ロック等）。指の動きはそこで消えるので、記録に残す。 */
    private fun noteInterrupt(why: String) {
        val b = bar ?: return
        if (editMode || (mode != Mode.FOLLOW && mode != Mode.SCROLL && mode != Mode.PENDING)) return
        logTrace(b, TraceLog.INTERRUPT, mode, gLastX, gLastY, "", null, why)
    }

    private fun logTrace(b: BarView, result: String, m: Mode, x: Float, y: Float, target: String, ev: MotionEvent?, note: String = "") {
        try {
            val now = SystemClock.uptimeMillis()
            val screen = screenSize()
            b.projectRaw(x, y, pt)
            // 帯の真ん中の線からの距離（芯へ落とした値。開いた側が正、壁の側が負。inBandN と同じ物差し）
            val n = pt[1] / dp
            val edge = min(x, screen.x - x) / dp
            var back = false
            if (Build.VERSION.SDK_INT >= 30) {
                val g = wm.currentWindowMetrics.windowInsets.getInsets(android.view.WindowInsets.Type.systemGestures())
                back = x < g.left || x > screen.x - g.right
            }
            val flags = ev?.flags ?: 0
            val extra = listOfNotNull(note.ifEmpty { null }, if (flags and FLAG_CANCELED != 0) "FLAG_CANCELED" else null).joinToString(" ")
            TraceLog.add(this, TraceLog.Entry(
                time = System.currentTimeMillis(),
                result = result,
                mode = when (m) { Mode.FOLLOW -> "follow"; Mode.SCROLL -> "scroll"; else -> "tap" },
                bubble = gBubble,
                target = target,
                x = x.roundToInt(), y = y.roundToInt(),
                liftShiftDp = (hypot(x - gLastX, y - gLastY) / dp).roundToInt(),
                bandOffsetDp = n.roundToInt(),
                edgeDp = edge.roundToInt(), inBackZone = back,
                orient = when (b.orient) { BarView.ORIENT_VL -> "vl"; BarView.ORIENT_VR -> "vr"; else -> "h" },
                snap = prefs.snapEdge, carousel = b.carousel,
                durMs = (now - downTime).toInt(), moves = gMoves, idleMs = (now - gLastMoveAt).toInt(),
                wentOutside = gOutside, pointers = gPointers, note = extra,
            ))
        } catch (_: Exception) {
        }
    }

    /** 帯だけの窓だった時に、その窓の中に入る点か（編集中の画面いっぱいの窓で、外の点を無視するため）。 */
    private fun nearBar(b: BarView, rawX: Float, rawY: Float): Boolean {
        b.bounds(box)
        val m = 2 * dp + b.handleR * 0.5f
        return rawX >= b.ax + box.left - m && rawX <= b.ax + box.right + m && rawY >= b.ay + box.top - m && rawY <= b.ay + box.bottom + m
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
        const val ACTION_SHOW_REACH = "$P.SHOW_REACH"
        const val ACTION_HIDE_REACH = "$P.HIDE_REACH"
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
        /** 離した瞬間の横ずれの余裕（v2.2.4・015）。 */
        private const val LIFT_SLACK_DP = 16
        /**
         * 吸着と向き揃え（v2.2.6・023）。動かしている間は吸着しない。離した時、壁までの距離（押し当てない形の外枠から）が
         * RELEASE_SNAP_DP 以下なら、その壁に吸着させる。向きを壁に合わせて替える（横置きを左右の壁で縦に、縦置きを上下の壁で横に）
         * のは ALIGN_DP 以下の時だけ。どちらも実機で調整する値（v2.2.5 までの吸着は、近づくと 12dp で吸い付き、44dp 引くまで離れなかった）
         */
        private const val RELEASE_SNAP_DP = 4
        private const val ALIGN_DP = 4
        /**
         * 2.2.26（057）：動かしている間に向きが替わった後の形を見せ始めたら、沿わない壁から ALIGN_DP＋これだけ離れるまで
         * 見せ続ける（境目で指が細かく揺れても、形が行ったり来たりしないように）。離した時は、見せていれば向きを替える
         */
        private const val TURN_KEEP_DP = 16
        /** 角で一緒に付く壁（縦置きの下、横置きの左右）へ押し込んだ時に折る深さの上限（dp）。これより押し込むとバーが止まる。 */
        private const val FOLD_MAX_DP = 48
        /**
         * 沿う壁（縦置きは左右、横置きは下）へ、帯全体がまっすぐになるまでに押し込む指の距離（dp。v2.2.8・031）。
         * 帯の長さ・曲げの大きさに依らず、この距離で沿う割合が 0 → 1 になる。実機で調整する値
         */
        private const val FOLD_FULL_DP = 40
        /** 2.2.19（048）：掴み点から運ぶ時、背骨側の画面の端から（掴み点の分に足して）この幅の所から帯を先へ送り始める。 */
        private const val GRIP_EDGE_ZONE_DP = 32
        private const val MAX_PASSTHROUGH_ALPHA = 0.8f
        /** 窓を変えた後、隠したまま待つ時間と、戻す時間・消す時間（ms。v2.2.5・020）。 */
        private const val SWAP_SETTLE_MS = 180L
        /** 2.2.18（046）：貼り付け（BarView.STICK_MS）を見せる間、窓を画面いっぱいのままにする時間。 */
        private const val STICK_HOLD_MS = 280L
        private const val TURN_BOTTOM = 1
        private const val TURN_TOP = 2
        private const val TURN_LEFT = 3
        private const val TURN_RIGHT = 4
        /** 2.2.13（実験）：最後に動いてからこれ以上止めて離したら、離した時の初速を 0 にする（ms）。 */
        private const val RELEASE_STILL_MS = 40L
        /** 隠していたバーを戻すまで待つ時間（ms。v2.2.8・025）。隠す画面どうしを行き来する間に出ないように。 */
        private const val UNSUPPRESS_DELAY_MS = 250L
        /** onPause の前にこれだけ（ms）最前面とフォーカスの両方が外れていたら、画面どうしの行き来ではないと見なす（v2.2.12・041）。 */
        private const val AWAY_SURE_MS = 150L
        /** 隠すのをやめる時、窓の位置・大きさが同じなら、窓が落ち着くまで待つのはこれだけ（ms。v2.2.12・041）。 */
        private const val UNSUPPRESS_SETTLE_MS = 32L
        private const val EXTRA_QUICK = "quick"
        private const val SWAP_FADE_IN_MS = 140L
        private const val SWAP_FADE_OUT_MS = 90L
        /** 向きが替わった時（v2.2.10・034）、新しい向きの形をすっと出す時間（B・C の並びの移りと同じ 0.15 秒）。 */
        private const val TURN_FADE_IN_MS = 150L
        /** 向きを変えた後、受け皿を出し始めるまで（新しい窓が描けるまでの間。ms）。 */
        private const val PANEL_IN_DELAY_MS = 60L
        /** MotionEvent.FLAG_CANCELED（Android 13 で公開。離した時に付いていれば、その指は OS に取り消された）。 */
        private const val FLAG_CANCELED = 0x20

        /** 動いているか（タイルの表示に使う）。 */
        @Volatile var running = false
            private set

        /**
         * v2.2.9（035）：このアプリの画面が前に出ている数。1 つ以上ある間は本物のバーを隠す（v2.2.8 までは設定・アプリを選ぶ・
         * なぞりの記録・不具合報告の画面だけで、ホームでは出たままだった）。画面どうしを行き来すると、前の画面の onPause（−1）と
         * 次の画面の onResume（＋1）が続けて来るので、戻すのは UNSUPPRESS_DELAY_MS 待ってから、その時 0 の時だけ。
         * 同じプロセスの主スレッドだけで読み書きする。
         */
        private var openScreens = 0

        /** 動いているサービス（同じプロセスの主スレッドだけで読み書きする。v2.2.12・041）。 */
        @SuppressLint("StaticFieldLeak")
        private var instance: DockService? = null

        /**
         * v2.2.12（041）：画面ごとの「最前面か」「窓のフォーカスがあるか」。ジェスチャでホームへ戻ると、OS は戻りの動きが
         * 終わってから onPause を呼ぶ（エミュレーターで指を離してから約 1.1 秒）。その前に最前面とフォーカスの両方が外れて
         * いれば、アプリの画面どうしの行き来ではない（行き来では前の画面の onPause がすぐ来る）ので、onPause で戻す時に
         * UNSUPPRESS_DELAY_MS を待たない。両方が外れた時点ではまだ出さない：ホームへの払いを途中でやめた時も同じ順で外れて、
         * 指を離してから 1 秒ほどして戻ってくることがあり、そこで出すと出たり消えたりする（onPause は来ない）。
         * 画面を分けて並べている時と、最前面の知らせが無い Android 9 以前は、今まで通り待つ。
         */
        private class Screen { var top = true; var focus = true; var awaySince = 0L }
        private val screens = java.util.WeakHashMap<Context, Screen>()

        /** アプリの画面の onResume から呼ぶ。 */
        fun screenShown(context: Context) {
            screens[context] = Screen()
            openScreens++
            if (!running) return
            // v2.2.12（041）：同じプロセスで動いていれば、OS を通さずに直接知らせる（Intent の受け渡しで 0.1 秒ほど遅れていた）
            val svc = instance
            if (svc != null) { svc.suppress(); return }
            try { context.startService(Intent(context, DockService::class.java).setAction(ACTION_SUPPRESS)) } catch (_: Exception) {}
        }

        /** アプリの画面の onPause から呼ぶ。 */
        fun screenHidden(context: Context) {
            val s = screens.remove(context)
            val left = s != null && s.awaySince != 0L && SystemClock.uptimeMillis() - s.awaySince >= AWAY_SURE_MS &&
                (context as? Activity)?.isInMultiWindowMode != true
            openScreens = max(0, openScreens - 1)
            if (!running) return
            val svc = instance
            if (svc != null) { svc.unsuppressSoon(left); return }
            val i = Intent(context, DockService::class.java).setAction(ACTION_UNSUPPRESS)
            if (left) i.putExtra(EXTRA_QUICK, true)
            try { context.startService(i) } catch (_: Exception) {}
        }

        /** アプリの画面の onWindowFocusChanged から呼ぶ。 */
        fun screenFocus(context: Context, hasFocus: Boolean) {
            val s = screens[context] ?: return
            s.focus = hasFocus
            markAway(s)
        }

        /** アプリの画面の onTopResumedActivityChanged から呼ぶ（Android 10 以降）。 */
        fun screenTop(context: Context, isTop: Boolean) {
            val s = screens[context] ?: return
            s.top = isTop
            markAway(s)
        }

        private fun markAway(s: Screen) {
            if (s.top || s.focus) s.awaySince = 0L
            else if (s.awaySince == 0L) s.awaySince = SystemClock.uptimeMillis()
        }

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
