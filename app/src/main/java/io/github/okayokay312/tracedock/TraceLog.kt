package io.github.okayokay312.tracedock

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * なぞりの記録（v2.2.5・021）。1 回のなぞり（指を置いてから離す・取り消されるまで）ごとに、
 * アプリが最後に何を受け取ったかを 1 件残す。「止めた所で離したのに開かない」の原因を実データで切り分けるため。
 *
 * - 端末の中（このアプリの設定ファイル）にだけ置く。どこにも送らない。新しい方から MAX 件だけ持ち、古い物は消える
 * - 設定の「操作」の画面の「なぞりの記録」から見る（失敗の直後に画面写しで共有できる形）
 */
object TraceLog {
    const val MAX = 50
    private const val FILE = "trace_log"
    private const val KEY = "entries"

    /** 受け取った結果。 */
    const val LAUNCH = "launch"          // 起動を呼んだ（OS が受け付けた）
    const val LAUNCH_FAIL = "launch_fail" // 起動を呼んだが OS が断った（例外）
    const val OUTSIDE = "outside"        // 帯の外で離した（キャンセル）
    const val CANCEL = "cancel"          // 指を離す前に取り消しが届いた（端のジェスチャー・通知の引き下ろし等）
    const val NO_TARGET = "no_target"    // 帯の中で離したが、その場所にアプリが無かった
    const val PASSED = "passed"          // 「通過で起動」で、なぞっている途中に起動済み
    const val TAP = "tap"                // 触れて離した（タップ）
    const val TAP_SHORT = "tap_short"    // 雨・手袋モードで、ごく短い接触として無視
    const val TAP_CENTER = "tap_center"  // カルーセルの前後を押して、中心へ寄せただけ
    const val GRAB = "grab"              // 長押しで掴んだ（なぞりではなくバーの移動へ）
    const val INTERRUPT = "interrupt"    // 指を置いている間にバーが組み直された（なぞりが途中で消えた）

    class Entry(
        val time: Long,
        val result: String,
        /** なぞりの方式：follow（指を追う）／scroll（カルーセル）／tap。 */
        val mode: String,
        /** 離した時（取り消しの時は最後に動いた時）に吹き出しに出ていた物。アプリ名、「キャンセル」、無ければ空。 */
        val bubble: String,
        /** 起動の対象にしたアプリ（無ければ空）。 */
        val target: String,
        /** 離した点（画面の px）と、最後に動いた点からのずれ（dp）。 */
        val x: Int, val y: Int, val liftShiftDp: Int,
        /** 帯の真ん中の線から離した点までの距離（dp。開いた側が正）。帯の外の判定に使う値。 */
        val bandOffsetDp: Int,
        /** 離した点から画面の左右の近い方の端まで（dp）。端のジェスチャーの帯の中だったか。 */
        val edgeDp: Int, val inBackZone: Boolean,
        /** バーの置き方：h（横）／vl（縦・左の辺寄り）／vr（縦・右の辺寄り）、吸着している辺、カルーセルか。 */
        val orient: String, val snap: Int, val carousel: Boolean,
        /** 置いてから離すまでの時間、動きの回数、最後に動いてから離すまでの時間（ms）。 */
        val durMs: Int, val moves: Int, val idleMs: Int,
        /** 途中で 1 回でも帯の外（キャンセルの表示）になったか。指の本数の最大。 */
        val wentOutside: Boolean, val pointers: Int,
        val note: String = "",
    ) {
        fun toJson() = JSONObject().apply {
            put("t", time); put("r", result); put("m", mode); put("b", bubble); put("g", target)
            put("x", x); put("y", y); put("ls", liftShiftDp); put("n", bandOffsetDp); put("e", edgeDp); put("bz", inBackZone)
            put("o", orient); put("sn", snap); put("c", carousel); put("d", durMs); put("mv", moves); put("i", idleMs)
            put("wo", wentOutside); put("p", pointers); put("nt", note)
        }

        companion object {
            fun of(j: JSONObject) = Entry(
                j.optLong("t"), j.optString("r"), j.optString("m"), j.optString("b"), j.optString("g"),
                j.optInt("x"), j.optInt("y"), j.optInt("ls"), j.optInt("n"), j.optInt("e"), j.optBoolean("bz"),
                j.optString("o"), j.optInt("sn"), j.optBoolean("c"), j.optInt("d"), j.optInt("mv"), j.optInt("i"),
                j.optBoolean("wo"), j.optInt("p"), j.optString("nt"),
            )
        }
    }

    private fun sp(c: Context) = c.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun add(c: Context, e: Entry) {
        val all = JSONArray().put(e.toJson())
        val old = load(sp(c).getString(KEY, null))
        for (i in 0 until minOf(old.length(), MAX - 1)) all.put(old.get(i))
        sp(c).edit().putString(KEY, all.toString()).apply()
    }

    /** 新しい順。 */
    fun read(c: Context): List<Entry> {
        val a = load(sp(c).getString(KEY, null))
        return (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let { j -> Entry.of(j) } }
    }

    fun clear(c: Context) = sp(c).edit().remove(KEY).apply()

    private fun load(s: String?): JSONArray = try { if (s.isNullOrEmpty()) JSONArray() else JSONArray(s) } catch (_: Exception) { JSONArray() }
}
