package io.github.okayokay312.tracedock

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.google.android.gms.location.ActivityRecognition
import com.google.android.gms.location.ActivityTransition
import com.google.android.gms.location.ActivityTransitionRequest
import com.google.android.gms.location.ActivityTransitionResult
import com.google.android.gms.location.DetectedActivity

/**
 * 運転中ロック（B3）。Activity Recognition Transition API で「車・自転車での移動が始まった／終わった」を受け取り、
 * 移動中はバーの操作を受け付けない（バーは薄くなり、指は下のアプリへ通る）。
 *
 * 信号待ちと駐車の区別は API の判定（遷移のフィルタ）に任せる。検知には数十秒〜数分の遅れがあり、確実ではない。
 * 「掛からなかったら危険」ではなく「掛かれば助かる」補助として案内する。利用者が ON にしたときだけ使う。
 */
object MotionLock {

    private val WATCHED = listOf(DetectedActivity.IN_VEHICLE, DetectedActivity.ON_BICYCLE)

    fun permission(): String =
        if (Build.VERSION.SDK_INT >= 29) Manifest.permission.ACTIVITY_RECOGNITION
        else "com.google.android.gms.permission.ACTIVITY_RECOGNITION"

    fun granted(c: Context): Boolean =
        Build.VERSION.SDK_INT < 29 || c.checkSelfPermission(permission()) == PackageManager.PERMISSION_GRANTED

    /** Google Play 開発者サービスがあるか（無い端末ではこの機能は使えない）。 */
    fun available(c: Context): Boolean = try {
        c.packageManager.getPackageInfo("com.google.android.gms", 0)
        true
    } catch (_: Exception) {
        false
    }

    private fun pending(c: Context): PendingIntent {
        // 結果は Play 開発者サービスが Intent に書き足すので、書き換えられる PendingIntent にする
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
        return PendingIntent.getBroadcast(c, 7, Intent(c, MotionReceiver::class.java).setPackage(c.packageName), flags)
    }

    @SuppressLint("MissingPermission")
    fun enable(c: Context) {
        if (!granted(c) || !available(c)) return
        val transitions = WATCHED.flatMap { type ->
            listOf(
                ActivityTransition.Builder().setActivityType(type)
                    .setActivityTransition(ActivityTransition.ACTIVITY_TRANSITION_ENTER).build(),
                ActivityTransition.Builder().setActivityType(type)
                    .setActivityTransition(ActivityTransition.ACTIVITY_TRANSITION_EXIT).build(),
            )
        }
        try {
            ActivityRecognition.getClient(c.applicationContext)
                .requestActivityTransitionUpdates(ActivityTransitionRequest(transitions), pending(c))
        } catch (_: Exception) {
        }
    }

    @SuppressLint("MissingPermission")
    fun disable(c: Context) {
        Prefs(c).moving = false
        if (!granted(c) || !available(c)) return
        try {
            ActivityRecognition.getClient(c.applicationContext).removeActivityTransitionUpdates(pending(c))
        } catch (_: Exception) {
        }
    }

    /** 遷移を設定に書く。DockService が設定の変化を見てロックを掛け外しする。 */
    fun apply(c: Context, enter: Boolean) {
        val p = Prefs(c)
        p.lockOverride = false
        p.moving = enter
    }

    fun isWatched(type: Int) = type in WATCHED
}

class MotionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!ActivityTransitionResult.hasResult(intent)) return
        val result = ActivityTransitionResult.extractResult(intent) ?: return
        // 最後の遷移で決める（車 → 自転車のような乗り換えも、最後が ENTER なら移動中）
        val last = result.transitionEvents.lastOrNull { MotionLock.isWatched(it.activityType) } ?: return
        MotionLock.apply(context, last.transitionType == ActivityTransition.ACTIVITY_TRANSITION_ENTER)
    }
}
