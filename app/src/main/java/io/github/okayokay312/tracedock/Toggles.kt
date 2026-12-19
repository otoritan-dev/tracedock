package io.github.okayokay312.tracedock

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings

/**
 * 枠に登録できる端末のスイッチ（B4）。権限なしで扱える物だけ。
 * - ライト：その場で点ける・消す（CameraManager のトーチ。カメラの許可は要らない）
 * - Wi-Fi・インターネット・音量：Android の「設定パネル」を開く（Android 10 以降。それより前は設定の画面）
 * - 画面の明るさ（v2.2.7・029）：なぞって離すと 自動 → 30% → 60% → 100% → 自動 と切り替わる（Brightness）。
 *   これだけは「システム設定の変更」の特別な許可が要る（初めて使おうとした時に説明してから求める）
 * - ホーム（v2.2.21・050）：ホーム画面へ戻る（ACTION_MAIN＋CATEGORY_HOME を開くだけ。権限は要らない）
 * 回転・マナーなどは入れていない。
 *
 * 枠には "@torch" のように @ で始まる名前で入れる（パッケージ名は @ で始まらないので混ざらない）。
 */
object Toggles {
    const val TORCH = "@torch"
    const val WIFI = "@wifi"
    const val INTERNET = "@internet"
    const val VOLUME = "@volume"
    const val BRIGHTNESS = "@brightness"
    const val HOME = "@home"

    fun isToggle(id: String?) = id != null && id.startsWith("@")

    fun all(c: Context): List<String> = buildList {
        if (torchId(c) != null) add(TORCH)
        add(WIFI)
        if (Build.VERSION.SDK_INT >= 29) add(INTERNET)
        add(VOLUME)
        add(BRIGHTNESS)
        add(HOME)
    }

    fun label(c: Context, id: String): String = c.getString(
        when (id) {
            TORCH -> R.string.toggle_torch
            WIFI -> R.string.toggle_wifi
            INTERNET -> R.string.toggle_internet
            BRIGHTNESS -> R.string.toggle_brightness
            HOME -> R.string.toggle_home
            else -> R.string.toggle_volume
        }
    )

    fun icon(id: String, on: Boolean = false): Drawable = when (id) {
        TORCH -> Glyph(Glyph.Kind.TORCH, if (on) Color.rgb(60, 40, 0) else Color.WHITE,
            if (on) Color.rgb(255, 214, 90) else Color.rgb(230, 150, 30), on)
        WIFI -> Glyph(Glyph.Kind.WIFI, Color.WHITE, Color.rgb(40, 120, 230))
        INTERNET -> Glyph(Glyph.Kind.INTERNET, Color.WHITE, Color.rgb(20, 150, 140))
        BRIGHTNESS -> Brightness.icon(null)
        HOME -> Glyph(Glyph.Kind.HOME, Color.WHITE, Color.rgb(70, 90, 110))
        else -> Glyph(Glyph.Kind.VOLUME, Color.WHITE, Color.rgb(120, 80, 210))
    }

    /** バーに出すアイコン（明るさは今の段階と、許可が要るかを映す）。 */
    fun barIcon(c: Context, id: String): Drawable = when (id) {
        TORCH -> icon(id, torchOn)
        BRIGHTNESS -> Brightness.icon(Brightness.current(c), noPermission = !Brightness.canWrite(c))
        else -> icon(id)
    }

    /** 実行する。できなければ false。 */
    fun run(c: Context, id: String): Boolean = try {
        when (id) {
            BRIGHTNESS -> Brightness.cycle(c)
            HOME -> {
                c.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            }
            TORCH -> {
                val cm = c.getSystemService(CameraManager::class.java)
                val cam = torchId(c) ?: return false
                cm.setTorchMode(cam, !torchOn)
                true
            }
            else -> {
                val action = when {
                    Build.VERSION.SDK_INT >= 29 && id == WIFI -> Settings.Panel.ACTION_WIFI
                    Build.VERSION.SDK_INT >= 29 && id == INTERNET -> Settings.Panel.ACTION_INTERNET_CONNECTIVITY
                    Build.VERSION.SDK_INT >= 29 && id == VOLUME -> Settings.Panel.ACTION_VOLUME
                    id == VOLUME -> Settings.ACTION_SOUND_SETTINGS
                    else -> Settings.ACTION_WIFI_SETTINGS
                }
                c.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            }
        }
    } catch (_: Exception) {
        false
    }

    // ---- ライトの状態 ----

    @Volatile var torchOn = false
        private set
    private val torchListeners = mutableListOf<() -> Unit>()
    private var torchWatching = false

    /** ライトの点灯の変化を受け取る（バーのアイコンを光らせる）。 */
    fun watchTorch(c: Context, onChange: () -> Unit) {
        torchListeners += onChange
        if (torchWatching) return
        torchWatching = true
        try {
            val cm = c.applicationContext.getSystemService(CameraManager::class.java)
            cm.registerTorchCallback(object : CameraManager.TorchCallback() {
                override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                    if (cameraId != torchId(c)) return
                    torchOn = enabled
                    torchListeners.toList().forEach { it() }
                }
            }, Handler(Looper.getMainLooper()))
        } catch (_: Exception) {
        }
    }

    fun unwatchTorch(onChange: () -> Unit) { torchListeners -= onChange }

    private var cachedTorch: String? = null
    private var torchChecked = false

    private fun torchId(c: Context): String? {
        if (torchChecked) return cachedTorch
        torchChecked = true
        cachedTorch = try {
            val cm = c.applicationContext.getSystemService(CameraManager::class.java)
            cm.cameraIdList.firstOrNull { id ->
                val ch = cm.getCameraCharacteristics(id)
                ch.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    ch.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
        } catch (_: Exception) {
            null
        }
        return cachedTorch
    }
}
