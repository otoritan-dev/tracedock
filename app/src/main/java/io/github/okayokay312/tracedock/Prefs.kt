package io.github.okayokay312.tracedock

import android.content.Context
import android.content.SharedPreferences
import kotlin.math.max

/** 枠の並びと設定。値は dp・% など画面に出す単位のまま持つ。 */
class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("dock", Context.MODE_PRIVATE)

    init {
        // 2.2.36（073）：タッチの有効範囲の最大を 60 → TOUCH_REACH_MAX（24）dp に下げた。それより広く保存している人は新しい最大へ丸めて書き戻す
        if (sp.getInt("touch_reach", TOUCH_REACH_DEFAULT) > TOUCH_REACH_MAX) sp.edit().putInt("touch_reach", TOUCH_REACH_MAX).apply()
    }

    /** 10 枠ぶんのパッケージ名。登録済みを前に詰めて持ち、後ろの空き枠は null。 */
    var slots: List<String?>
        get() {
            val raw = sp.getString(KEY_SLOTS, "") ?: ""
            val parts = raw.split('|')
            return List(SLOT_COUNT) { i -> parts.getOrNull(i)?.takeIf { it.isNotBlank() } }
        }
        set(value) {
            val packed = value.filterNotNull().take(SLOT_COUNT)
            val fixed = List(SLOT_COUNT) { i -> packed.getOrNull(i) ?: "" }
            sp.edit().putString(KEY_SLOTS, fixed.joinToString("|")).apply()
        }

    var vibrate: Boolean
        get() = vibLevel > 0
        set(v) { vibLevel = if (v) 1 else 0 }

    /** 振動の強さ。0 なし／1 弱／2 強。v2 の「振動 ON/OFF」から引き継ぐ。 */
    var vibLevel: Int
        get() = sp.getInt("vib_level", if (sp.getBoolean("vibrate", true)) 1 else 0)
        set(v) = sp.edit().putInt("vib_level", v.coerceIn(0, 2)).apply()

    /** なぞっている間、選んでいるアプリを大きく見せる。 */
    var bigPreview: Boolean
        get() = sp.getBoolean("big_preview", true)
        set(v) = sp.edit().putBoolean("big_preview", v).apply()

    /** 雨・手袋モード（なぞりの判定を寛容にする）。 */
    var glove: Boolean
        get() = sp.getBoolean("glove", false)
        set(v) = sp.edit().putBoolean("glove", v).apply()

    /** 運転中ロックを使う（利用者が選んだときだけ）。 */
    var motionLock: Boolean
        get() = sp.getBoolean("motion_lock", false)
        set(v) = sp.edit().putBoolean("motion_lock", v).apply()

    /** 車・自転車で移動中と判定されている（Activity Recognition の遷移で更新）。 */
    var moving: Boolean
        get() = sp.getBoolean("moving", false)
        set(v) = sp.edit().putBoolean("moving", v).apply()

    /** 移動中だが、利用者が「今だけ解除」した（次の遷移まで）。 */
    var lockOverride: Boolean
        get() = sp.getBoolean("lock_override", false)
        set(v) = sp.edit().putBoolean("lock_override", v).apply()

    /** 言語（"" は端末の言語）。Android 13 未満はアプリの中で切り替える。 */
    var lang: String
        get() = sp.getString("lang", "") ?: ""
        set(v) = sp.edit().putString("lang", v).apply()

    /** ウィザードで言語を選んだ（または端末の言語のままでよいと決めた）。 */
    var langChosen: Boolean
        get() = sp.getBoolean("lang_chosen", false)
        set(v) = sp.edit().putBoolean("lang_chosen", v).apply()

    /** ウィザードで操作（なぞる・掴む・放す）の案内を見た。 */
    var gestureTipSeen: Boolean
        get() = sp.getBoolean("gesture_tip", false)
        set(v) = sp.edit().putBoolean("gesture_tip", v).apply()

    /** 曲げ：帯の左端・右端の持ち上げ（dp、上が正）。0,0 でまっすぐ。 */
    /**
     * v2.2.6（023）：壁に押し当てる深さ（dp）。左右の壁と下の壁で別に持つ。深いほど長く壁に沿って折れる。
     * 壁へさらに押し込んで離すと、その深さを覚える。
     */
    var pressXDp: Int
        get() = sp.getInt("press_x", BarView.PRESS_DP.toInt())
        set(v) = sp.edit().putInt("press_x", v).apply()
    var pressBDp: Int
        get() = sp.getInt("press_b", BarView.PRESS_DP.toInt())
        set(v) = sp.edit().putInt("press_b", v).apply()
    /**
     * v2.2.8（030・031）：沿う壁（縦置きは左右、横置きは下）に付いた時、帯の長さのうち壁に沿わせる割合（%）。
     * 押し込まずに吸着すると BarView.FOLD_SNAP、押し込んで離すと離した時の割合、押し切ると 100（全体がまっすぐ）。
     * 深さ（press_x・press_b）は v2.2.8 から、角で一緒に付いた壁（縦置きの下、横置きの左右）だけに使う。
     */
    var foldPct: Int
        get() = sp.getInt("fold_pct", (BarView.FOLD_SNAP * 100).toInt())
        set(v) = sp.edit().putInt("fold_pct", v).apply()

    var liftLDp: Int
        get() = sp.getInt("lift_l", 0)
        set(v) = sp.edit().putInt("lift_l", v).apply()
    var liftRDp: Int
        get() = sp.getInt("lift_r", 0)
        set(v) = sp.edit().putInt("lift_r", v).apply()

    /** 試験用：メーカー別の案内を確かめるため、端末のメーカーを上書きする（デバッグ版だけ効く）。 */
    val debugMaker: String
        get() = sp.getString("debug_maker", "") ?: ""

    /** true = なぞって別のボタンに入った時に起動。false = 離した時に起動。 */
    var launchOnPass: Boolean
        get() = sp.getBoolean("launch_on_pass", false)
        set(v) = sp.edit().putBoolean("launch_on_pass", v).apply()

    var buttonSizeDp: Int
        get() = sp.getInt("button_size", 52)
        set(v) = sp.edit().putInt("button_size", v).apply()

    var spacingDp: Int
        get() = sp.getInt("spacing", 8)
        set(v) = sp.edit().putInt("spacing", v).apply()

    /** 背景の不透明度（%）。 */
    var bgOpacityPct: Int
        get() = sp.getInt("bg_opacity", 70)
        set(v) = sp.edit().putInt("bg_opacity", v).apply()

    /**
     * バーの位置。帯の中心を画面の幅・高さに対する割合で持つ（回転しても同じ辺り）。
     * 負の値は「まだ動かしていない」＝下辺の中央。
     */
    var posCx: Float
        get() = sp.getFloat("pos_cx", -1f)
        set(v) = sp.edit().putFloat("pos_cx", v).apply()
    var posCy: Float
        get() = sp.getFloat("pos_cy", -1f)
        set(v) = sp.edit().putFloat("pos_cy", v).apply()

    /** 枠形編集で決めたバーの長さ（dp）。0 は自動（登録数に応じて画面幅の半分まで）。 */
    var lengthDp: Int
        get() = sp.getInt("length", 0)
        set(v) = sp.edit().putInt("length", v).apply()

    /** v2.2：縦置き（画面の左右の辺に沿う）。false は横置き。 */
    var vertical: Boolean
        get() = sp.getBoolean("vertical", false)
        set(v) = sp.edit().putBoolean("vertical", v).apply()

    /** v2.2：吸着している辺（SNAP_LEFT・SNAP_RIGHT・SNAP_BOTTOM の組み合わせ。0 は吸着なし）。 */
    var snapEdge: Int
        get() = sp.getInt("snap_edge", 0)
        set(v) = sp.edit().putInt("snap_edge", v).apply()

    /** v2.2：操作しない時間がこの秒数続いたらボタンを薄くする。0 は薄くしない。 */
    var fadeSec: Int
        get() = sp.getInt("fade_sec", 3)
        set(v) = sp.edit().putInt("fade_sec", v.coerceIn(0, FADE_MAX_SEC)).apply()

    /** v2.2：薄くした時の濃さ（%。100 で薄くならない）。 */
    var fadeLevelPct: Int
        get() = sp.getInt("fade_level", 35)
        set(v) = sp.edit().putInt("fade_level", v.coerceIn(FADE_LEVEL_MIN, FADE_LEVEL_MAX)).apply()

    /** v2.2：枠内の色（BandColors の番号。0 は既定の紺）。 */
    var bandColor: Int
        get() = sp.getInt("band_color", 0).coerceIn(0, BandColors.ALL.size - 1)
        set(v) = sp.edit().putInt("band_color", v.coerceIn(0, BandColors.ALL.size - 1)).apply()
    /** 2.2.33（068）：枠の色のガラス版（選んだ色の薄い塗り＋後ろのぼかし＋光の縁）。false は従来のべた塗り。 */
    var bandGlass: Boolean
        get() = sp.getBoolean("band_glass", false)
        set(v) = sp.edit().putBoolean("band_glass", v).apply()

    /**
     * v2.2.2（010）：タッチの有効範囲。帯の縁から外へこの距離（dp）まで、指をボタンの上と見なす（開いた側。壁の側はこの半分）。
     * v2.2.1 まではボタンの大きさ×0.7（52dp で 36dp、72dp で 50dp）で固定だった。既定は狭めの 16dp
     */
    var touchReachDp: Int
        get() = sp.getInt("touch_reach", TOUCH_REACH_DEFAULT).coerceIn(TOUCH_REACH_MIN, TOUCH_REACH_MAX)
        set(v) = sp.edit().putInt("touch_reach", v.coerceIn(TOUCH_REACH_MIN, TOUCH_REACH_MAX)).apply()

    /**
     * v2.2.9（036）：なぞりの感度（%）。カルーセル（帯が横に流れる表示）で、芯に沿った指の移動量に対して帯がどれだけずれるか。
     * 100 で v2.2.8 までと同じ（指と同じだけずれる）。小さいほど、同じアプリまで指を長く動かす。指を追う並びには効かない
     * （いつも指の下のアプリ。DockService.swipeS）。
     * 目盛りは SWIPE_PCT_STEP 刻み
     */
    var swipePct: Int
        get() = sp.getInt("swipe_pct", SWIPE_PCT_DEFAULT).coerceIn(SWIPE_PCT_MIN, SWIPE_PCT_MAX)
        set(v) = sp.edit().putInt("swipe_pct", v.coerceIn(SWIPE_PCT_MIN, SWIPE_PCT_MAX)).apply()

    /**
     * 2.2.13：カルーセルの寄せの動き（離した後の寄せ M-14・タップの寄せ M-15）。SETTLE_A〜D。
     * 2.2.15：実験の切り替えを正式な設定にした。既定は D（いきおい）。値は設定画面で押した時にしか書かないので、
     * 2.2.13／2.2.14 で一度も押していない人は値が無く D になり、押した人（A を含む）はその値を引き継ぐ。
     * QR の設定の受け渡しには入れない（同じ「操作の感覚」のなぞりの感度・有効範囲と同じく、手触りは端末ごとに選ぶ物のため）
     */
    var settleMode: Int
        get() = sp.getInt("settle_mode", SETTLE_D).coerceIn(SETTLE_A, SETTLE_D)
        set(v) = sp.edit().putInt("settle_mode", v.coerceIn(SETTLE_A, SETTLE_D)).apply()

    /**
     * 2.2.17（043）：カルーセルのなぞりの倍率（GAINS の番号。既定 0＝×1.0 で 2.2.16 と同じ）。
     * 感度（036）とは別に持ち、掛け合わせて使う（DockService の swipeK＝感度 ÷ 100 × 倍率）。感度 100% の時は倍率が素の倍率。
     * 離した時の初速は帯の見えている速さを測るので、同じ倍率が掛かる。
     * 2.2.22（051）：実験用の欄から正式な設定へ。実験版で選んだ値を引き継ぐため、設定のキーは実験版の "exp_gain" のまま。
     * QR の設定の受け渡しには入れない（寄せの動き・感度と同じく、手触りは端末ごとに選ぶ物のため）
     */
    var swipeGain: Int
        get() = sp.getInt("exp_gain", 0).coerceIn(0, GAINS.size - 1)
        set(v) = sp.edit().putInt("exp_gain", v.coerceIn(0, GAINS.size - 1)).apply()

    /**
     * 2.2.22（051・038）：カルーセルで中心にないアイテムを押した時、まず中心へ寄せる（既定 ON＝2.1 からの動き。起動は次に中心を
     * 押す・なぞって放す）。OFF は押したアイテムをその場で起動する（帯は動かさない）。編集中は ON/OFF に関わらず寄せる。
     */
    var tapSettle: Boolean
        get() = sp.getBoolean("tap_settle", true)
        set(v) = sp.edit().putBoolean("tap_settle", v).apply()

    /**
     * 2.2.22（051・040）：カルーセルの端の先に反対側の端を続けて見せ、そのままなぞって回れるようにする（既定 OFF＝端で止まる）。
     * 編集中は使わない（並べ替えで同じアイテムが 2 か所に見えないように）。
     */
    var loopView: Boolean
        get() = sp.getBoolean("loop_view", false)
        set(v) = sp.edit().putBoolean("loop_view", v).apply()

    /** v2.2.1：編集中にアイコンを 1 つ掴んで動かしたことがある（並べ替えの見本はもう出さない）。 */
    var reorderLearned: Boolean
        get() = sp.getBoolean("reorder_learned", false)
        set(v) = sp.edit().putBoolean("reorder_learned", v).apply()

    /** v2.2.1：編集に入った時の並べ替えの見本を出した回数。 */
    var reorderTipCount: Int
        get() = sp.getInt("reorder_tip_count", 0)
        set(v) = sp.edit().putInt("reorder_tip_count", v).apply()

    /** 利用者がドックを動かしている状態か（再起動後に戻すかどうか）。 */
    var running: Boolean
        get() = sp.getBoolean("running", false)
        set(v) = sp.edit().putBoolean("running", v).apply()

    /** 初期設定ウィザードを一度出したか（初回だけ自動で開く）。 */
    var setupShown: Boolean
        get() = sp.getBoolean("setup_shown", false)
        set(v) = sp.edit().putBoolean("setup_shown", v).apply()

    /** 自動起動は端末から状態を読めないので、利用者の「ON にした」を覚えておく。 */
    var autoStartConfirmed: Boolean
        get() = sp.getBoolean("autostart_ok", false)
        set(v) = sp.edit().putBoolean("autostart_ok", v).apply()

    fun isSkipped(step: String) = sp.getBoolean("skip_$step", false)
    fun setSkipped(step: String, v: Boolean) = sp.edit().putBoolean("skip_$step", v).apply()

    fun listen(l: SharedPreferences.OnSharedPreferenceChangeListener) = sp.registerOnSharedPreferenceChangeListener(l)
    fun unlisten(l: SharedPreferences.OnSharedPreferenceChangeListener) = sp.unregisterOnSharedPreferenceChangeListener(l)

    fun setSlot(index: Int, pkg: String?) {
        slots = slots.toMutableList().also { it[index] = pkg }
    }

    /**
     * v2.2.10（034）：向き（縦置き／横置き）を替える。長さと曲げ（length・lift_l・lift_r）は向きごとに覚える。
     * 曲げと長さは付く壁の長さに合わせて作った物で（縦置きの壁は画面の高さ、横置きの下の壁は画面の幅）、そのまま
     * 反対の向きへ写すと、短い下の壁では帯が入りきらず、壁に沿う折れ（foldPct）が効かないまま弧が画面の端で切れていた。
     * - 今の形を、今の向きの控え（shape_v・shape_h）にしまう
     * - 新しい向きの控えがあれば、その形に戻す（前にその向きで作った形）
     * - 無ければまっすぐ（曲げ 0）。長さは、新しい向きの壁（roomDp）から SHAPE_ROOM_MARGIN_DP を引いた長さに入らない時だけ縮める
     * 縦置きの左右の入れ替え（開いた側が反対になるだけ）は向きが替わらないので、ここを通らない（形は鏡写しのまま）。
     * 2.2.28（060）：控えを戻す時は、曲げを新しい向きの壁に見合う所までにとどめる（shapeFor）。
     */
    fun turnShape(toVertical: Boolean, roomDp: Int) {
        if (toVertical == vertical) return
        val s = shapeFor(toVertical, roomDp)
        sp.edit()
            .putString(shapeKey(vertical), "$lengthDp,$liftLDp,$liftRDp")
            .putInt("length", s[0]).putInt("lift_l", s[1]).putInt("lift_r", s[2])
            .putBoolean("vertical", toVertical).apply()
    }

    /**
     * 向き toVertical に替えた時の形（長さ・左の曲げ・右の曲げ、dp）。turnShape と同じ決め方で、保存はしない。
     * 2.2.26（057）：動かしている間に、離せば向きが替わる所まで寄せた時の見せ方（DockService.moveBar）にも使う。
     * 2.2.28（060）：控えを戻す時は、曲げ（dp）を新しい向きの壁の長さ（roomDp）の TURN_LIFT_ROOM_PCT までにとどめる。
     * 2.2.9 までは向きを替えると曲げを dp のまま反対の向きへ写していて、縦の長い壁で作った弧が横に写り、2.2.10 で始めた
     * 控えがそれを横の形としてしまっていた（横の帯は自動の長さが画面の幅の半分までで縦より短く、同じ dp の曲げでも強く
     * 曲がる。下の壁に付けると両端が沿って、真ん中だけが大きく盛り上がっていた）。長さと、この範囲の曲げはそのまま戻す。
     */
    fun shapeFor(toVertical: Boolean, roomDp: Int): IntArray {
        if (toVertical == vertical) return intArrayOf(lengthDp, liftLDp, liftRDp)
        val saved = sp.getString(shapeKey(toVertical), null)?.split(',')?.mapNotNull { it.toIntOrNull() }
        if (saved != null && saved.size == 3) {
            val cap = max(0, roomDp * TURN_LIFT_ROOM_PCT / 100)
            return intArrayOf(saved[0], saved[1].coerceIn(-cap, cap), saved[2].coerceIn(-cap, cap))
        }
        val fit = roomDp - SHAPE_ROOM_MARGIN_DP
        return intArrayOf(if (lengthDp > fit && fit > 0) fit else lengthDp, 0, 0)
    }

    /** 向きごとの形の控えを消す（設定の読み込みで、形をまるごと入れ替えた時）。 */
    fun clearShapeMemory() {
        sp.edit().remove(shapeKey(true)).remove(shapeKey(false)).apply()
    }

    private fun shapeKey(v: Boolean) = if (v) "shape_v" else "shape_h"

    // ---- 配置プリセット（2.2.31・064） ----
    //
    // 1 枠＝配置（付ける壁・向き・位置・長さ）＋形（曲げ・壁に沿う割合・角の深さ）。設定画面の「位置と形」で 3 枠を持つ。
    // 呼び出すと、その時の値をそのまま書き戻す（バーの上で離した時と同じ値の組）。向きが替わる時は、今の形を今の向きの
    // 控え（shape_v・shape_h）にしまってから替える（turnShape と同じ。向きごとに覚えた形を崩さない）。
    // QR の設定の受け渡しには入れない。065 の「設定をはじめに戻す」でも消さない（利用者が登録した物のため）。

    /** 枠 i（0 始まり）が登録済みか。 */
    fun hasPreset(i: Int) = sp.getString(presetKey(i), null)?.let { parsePreset(it) } != null

    /** 枠 i の向き（登録済みの時だけ。true は縦置き）と付いている壁。表示の添え書きに使う。 */
    fun presetInfo(i: Int): Pair<Boolean, Int>? =
        sp.getString(presetKey(i), null)?.let { parsePreset(it) }?.let { (it[0] as Boolean) to (it[1] as Int) }

    /** 今の配置と形を枠 i に登録する（登録済みなら上書き）。 */
    fun savePreset(i: Int) {
        val s = listOf(if (vertical) 1 else 0, snapEdge, posCx, posCy, lengthDp, liftLDp, liftRDp, foldPct, pressXDp, pressBDp)
        sp.edit().putString(presetKey(i), s.joinToString(",")).apply()
    }

    fun clearPreset(i: Int) = sp.edit().remove(presetKey(i)).apply()

    /** 枠 i の配置と形に切り替える。登録が無ければ false。 */
    fun applyPreset(i: Int): Boolean {
        val p = sp.getString(presetKey(i), null)?.let { parsePreset(it) } ?: return false
        val v = p[0] as Boolean
        val e = sp.edit()
        if (v != vertical) e.putString(shapeKey(vertical), "$lengthDp,$liftLDp,$liftRDp")
        e.putBoolean("vertical", v).putInt("snap_edge", p[1] as Int)
            .putFloat("pos_cx", p[2] as Float).putFloat("pos_cy", p[3] as Float)
            .putInt("length", p[4] as Int).putInt("lift_l", p[5] as Int).putInt("lift_r", p[6] as Int)
            .putInt("fold_pct", p[7] as Int).putInt("press_x", p[8] as Int).putInt("press_b", p[9] as Int)
            .apply()
        return true
    }

    private fun presetKey(i: Int) = "preset_${i + 1}"

    private fun parsePreset(s: String): List<Any>? {
        val a = s.split(',')
        if (a.size != 10) return null
        val ints = listOf(0, 1, 4, 5, 6, 7, 8, 9).associateWith { a[it].toIntOrNull() ?: return null }
        val cx = a[2].toFloatOrNull() ?: return null
        val cy = a[3].toFloatOrNull() ?: return null
        return listOf(ints[0] == 1, ints[1]!!, cx, cy, ints[4]!!, ints[5]!!, ints[6]!!, ints[7]!!, ints[8]!!, ints[9]!!)
    }

    /**
     * 2.2.31（065）：設定画面で決める値を、入れた時の状態に戻す（キーを消すと各 get の既定値になる）。
     * 残す物：登録したアプリと並び（slots）・配置プリセット・言語・初期設定の進み具合と案内を見た印・動作中かどうか・
     * 更新の確認で見つけた版の控え。運転中ロックを切る時の後始末（MotionLock.disable）は呼ぶ側で行う。
     */
    fun resetSettings() {
        val e = sp.edit()
        for (k in RESET_KEYS) e.remove(k)
        e.apply()
    }

    /**
     * 横⇄縦（v2.2）。縦にする時は左右どちらかの辺に吸い付け、横にする時は下の辺の中央に置く。
     * v2.2.10（034）：長さと曲げは引き継がず、向きごとに覚えた形にする（turnShape。roomDp は新しい向きの壁の長さ）。
     */
    fun switchOrientation(toVertical: Boolean, left: Boolean, roomDp: Int) {
        turnShape(toVertical, roomDp)
        if (toVertical) {
            snapEdge = if (left) SNAP_LEFT else SNAP_RIGHT
            posCx = if (left) 0f else 1f
            posCy = 0.55f
        } else {
            snapEdge = SNAP_BOTTOM
            posCx = 0.5f
            posCy = 1f
        }
    }

    /** from 番目を to 番目へ動かす（間は詰める）。 */
    fun move(from: Int, to: Int) {
        val list = slots.filterNotNull().toMutableList()
        if (from !in list.indices) return
        val item = list.removeAt(from)
        list.add(to.coerceIn(0, list.size), item)
        slots = list
    }

    // ---- 更新の確認（v2.2.3） ----

    /** ホームを開いた時に新しい版を確かめる（既定 ON。OFF なら一切つながない）。 */
    var updateAuto: Boolean
        get() = sp.getBoolean("update_auto", true)
        set(v) = sp.edit().putBoolean("update_auto", v).apply()

    /** 最後に確かめられた時刻（ミリ秒）。 */
    var updateLastCheck: Long
        get() = sp.getLong("update_last_check", 0L)
        set(v) = sp.edit().putLong("update_last_check", v).apply()

    /** 自動で最後に確かめに行った時刻（つながらなかった時も。間隔を空けるため）。 */
    var updateLastTry: Long
        get() = sp.getLong("update_last_try", 0L)
        set(v) = sp.edit().putLong("update_last_try", v).apply()

    /** 見つけた新しい版の番号と APK の場所（まだ入れていない物）。無ければ空。 */
    var updateLatest: String
        get() = sp.getString("update_latest", "") ?: ""
        set(v) = sp.edit().putString("update_latest", v).apply()
    var updateUrl: String
        get() = sp.getString("update_url", "") ?: ""
        set(v) = sp.edit().putString("update_url", v).apply()
    var updateSize: Long
        get() = sp.getLong("update_size", 0L)
        set(v) = sp.edit().putLong("update_size", v).apply()

    /** ホームの知らせで「後で」を押した版（その版の知らせは出さない。もっと新しい版が出たらまた出す）。 */
    var updateDismissed: String
        get() = sp.getString("update_dismissed", "") ?: ""
        set(v) = sp.edit().putString("update_dismissed", v).apply()

    companion object {
        const val SLOT_COUNT = 10
        private const val KEY_SLOTS = "slots"
        const val PRESET_COUNT = 3
        /** 065 で戻すキー（設定画面に出ている値と、バーの上で決める位置・形・向き）。 */
        private val RESET_KEYS = listOf(
            "vibrate", "vib_level", "big_preview", "glove", "motion_lock", "launch_on_pass",
            "button_size", "spacing", "bg_opacity", "band_color", "band_glass", "fade_sec", "fade_level",
            "touch_reach", "swipe_pct", "settle_mode", "exp_gain", "tap_settle", "loop_view", "update_auto",
            "pos_cx", "pos_cy", "length", "vertical", "snap_edge", "lift_l", "lift_r", "fold_pct", "press_x", "press_b",
            "shape_v", "shape_h",
        )
        /** 向きを替えて初めてその向きにした時、長さを新しい壁の長さからこれだけ短くした所までに収める（dp、v2.2.10・034）。 */
        const val SHAPE_ROOM_MARGIN_DP = 32
        /** 向きを替えて控えの形を戻す時、曲げ（dp）を新しい向きの壁の長さのこの割合（%）までにする（2.2.28・060）。 */
        const val TURN_LIFT_ROOM_PCT = 8
        const val SNAP_LEFT = 1
        const val SNAP_RIGHT = 2
        const val SNAP_BOTTOM = 4
        const val FADE_MAX_SEC = 10
        const val FADE_LEVEL_MIN = 10
        const val FADE_LEVEL_MAX = 80
        const val TOUCH_REACH_MIN = 0
        /**
         * 2.2.36（073）：60 → 24。雨・手袋（1.6 倍）でも、バーの窓が帯の外へ張り出す量が 1 辺 2＋24×1.6＝約 40dp（指で押す的の推奨 48dp より狭い）に
         * 収まり、帯のすぐ外の画面の操作が塞がれない。小さい画面（Small_480）のプレビューの欄にも、ボタンの最大の大きさで帯ごと収まる
         */
        const val TOUCH_REACH_MAX = 24
        const val TOUCH_REACH_DEFAULT = 16
        const val SWIPE_PCT_MIN = 40
        const val SWIPE_PCT_MAX = 160
        const val SWIPE_PCT_STEP = 10
        const val SWIPE_PCT_DEFAULT = 100
        /** 2.2.17（043）：なぞりの倍率の段階（2.2.22 で正式な設定に）。 */
        val GAINS = floatArrayOf(1.0f, 1.4f, 1.8f, 2.2f)

        /** 2.2.13：寄せの動き。A＝従来の寄せ、B〜D＝バネ（質量 1。k＝(2π÷知覚時間)²、ζ＝減衰比）。 */
        const val SETTLE_A = 0
        const val SETTLE_B = 1
        const val SETTLE_C = 2
        const val SETTLE_D = 3
        /** 画面の名前は A 従来の動き／B 落ち着いた（ζ 1.0・k 1500）／C なめらか（ζ 0.9・k 700）／D いきおい（ζ 0.8・k 380）。 */
        fun settleStiffness(m: Int): Float = when (m) { SETTLE_B -> 1500f; SETTLE_C -> 700f; else -> 380f }
        fun settleDamping(m: Int): Float = when (m) { SETTLE_B -> 1.0f; SETTLE_C -> 0.9f; else -> 0.8f }
    }
}

/** 枠内の色の見本（v2.2）。どれも白いアイコン・字が読める濃さにしてある。0 が v2.1 までの紺。 */
object BandColors {
    val ALL = intArrayOf(
        android.graphics.Color.rgb(20, 24, 32),    // 紺（既定）
        android.graphics.Color.rgb(0, 0, 0),       // 黒
        android.graphics.Color.rgb(70, 76, 88),    // 灰
        android.graphics.Color.rgb(16, 70, 150),   // 青
        android.graphics.Color.rgb(0, 105, 100),   // 青緑
        android.graphics.Color.rgb(30, 110, 50),   // 緑
        android.graphics.Color.rgb(170, 80, 10),   // 橙
        android.graphics.Color.rgb(160, 30, 60),   // 赤
        android.graphics.Color.rgb(90, 40, 150),   // 紫
    )

    fun of(i: Int) = ALL[i.coerceIn(0, ALL.size - 1)]
}
