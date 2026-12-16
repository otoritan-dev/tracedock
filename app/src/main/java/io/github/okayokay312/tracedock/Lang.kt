package io.github.okayokay312.tracedock

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/**
 * アプリの言語。端末の言語とは別に選べる（同僚が端末と違う言語で使う場合のため）。
 *
 * - Android 13 以降：OS のアプリごとの言語（LocaleManager）に任せる。OS が覚えていて、サービスにも効く
 * - Android 12 以前：設定に覚えて、画面とサービスの Context を差し替える
 */
object Lang {

    /** 選べる言語（タグ, その言語での名前）。"" は端末の言語。 */
    val OPTIONS = listOf(
        "ja" to "日本語",
        "en" to "English",
        "zh-CN" to "中文（简体）",
        "ko" to "한국어",
        "es" to "Español",
    )

    fun current(c: Context): String {
        if (Build.VERSION.SDK_INT >= 33) {
            val l = c.getSystemService(LocaleManager::class.java)?.applicationLocales
            return if (l == null || l.isEmpty) "" else match(l[0])
        }
        return Prefs(c).lang
    }

    /** 選ぶ。Android 13 以降は OS が画面を作り直す。12 以前は呼んだ側で recreate する。 */
    fun set(c: Context, tag: String) {
        Prefs(c).lang = tag
        if (Build.VERSION.SDK_INT >= 33) {
            c.getSystemService(LocaleManager::class.java)?.applicationLocales =
                if (tag.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
        } else if (c is Activity) {
            c.recreate()
        }
    }

    /** Android 12 以前：画面・サービスの Context を選んだ言語に差し替える。 */
    fun wrap(base: Context): Context {
        if (Build.VERSION.SDK_INT >= 33) return base
        val tag = Prefs(base).lang
        if (tag.isEmpty()) return base
        val conf = Configuration(base.resources.configuration)
        conf.setLocale(Locale.forLanguageTag(tag))
        return base.createConfigurationContext(conf)
    }

    /** 今の表示に使われている言語の名前（設定画面の行に出す）。 */
    fun label(c: Context): String {
        val tag = current(c)
        return OPTIONS.firstOrNull { it.first == tag }?.second ?: c.getString(R.string.lang_system)
    }

    private fun match(l: Locale): String = when (l.language) {
        "zh" -> "zh-CN"
        else -> OPTIONS.firstOrNull { it.first == l.language }?.first ?: l.toLanguageTag()
    }
}
