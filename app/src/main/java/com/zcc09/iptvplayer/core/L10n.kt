package com.zcc09.iptvplayer.core

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.content.res.Configuration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar
import java.util.Locale

/**
 * App language (English / Arabic) and the formatting rules that go with it.
 *
 * The app has no appcompat dependency, so the locale is not switched through
 * AppCompatDelegate. Instead [wrap] builds a locale-adjusted Context that
 * MainActivity installs in `attachBaseContext`. Changing the language persists
 * the tag, updates [tag], and recreates the activity so the new base context
 * (and with it string resources, Compose's LocalConfiguration and the RTL
 * layout direction) is picked up.
 *
 * Everything behind [num], [time], [dateTime] and [count] is a pure function so
 * it can be unit tested on the JVM with an explicit `tag`.
 */
object L10n {

    const val TAG_EN = "en"
    const val TAG_AR = "ar"

    /** SharedPreferences file already used by [Repo]; the language lives beside its keys. */
    private const val PREFS = "iptv_player"
    private const val KEY_LANGUAGE = "app_language"

    /** A selectable language: the tag persisted in prefs and its endonym. */
    data class Language(val tag: String, val label: String)

    val languages: List<Language> = listOf(
        Language(TAG_EN, "English"),
        Language(TAG_AR, "العربية")
    )

    private val _tag = MutableStateFlow(TAG_EN)
    val tag: StateFlow<String> = _tag.asStateFlow()

    private var prefs: SharedPreferences? = null

    /** Loads the saved language. Safe to call more than once. */
    fun init(context: Context) {
        if (prefs == null) {
            prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        }
        _tag.value = normalize(prefs?.getString(KEY_LANGUAGE, null))
    }

    /** Only English and Arabic are supported; anything else falls back to English. */
    fun normalize(tag: String?): String = when {
        tag == null -> TAG_EN
        tag.startsWith(TAG_AR, ignoreCase = true) -> TAG_AR
        else -> TAG_EN
    }

    fun isArabic(tag: String = _tag.value): Boolean = normalize(tag) == TAG_AR

    fun current(): String = _tag.value

    private fun localeFor(tag: String): Locale =
        if (isArabic(tag)) Locale.forLanguageTag(TAG_AR) else Locale.forLanguageTag(TAG_EN)

    /**
     * Returns [base] with its configuration pinned to the saved language, so the
     * activity's resources resolve res/values-ar when Arabic is selected.
     */
    fun wrap(base: Context): Context {
        val locale = localeFor(normalize(savedTag(base)))
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        // Layout direction follows the locale; set it explicitly so RTL is not
        // left to a device that forgets to derive it.
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }

    /**
     * Switches the app language to [tag], persists it, and recreates the current
     * activity (MainActivity.attachBaseContext re-wraps with the new locale).
     */
    fun apply(context: Context, tag: String) {
        val chosen = normalize(tag)
        val app = context.applicationContext
        val p = prefs ?: app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).also { prefs = it }
        p.edit().putString(KEY_LANGUAGE, chosen).apply()
        _tag.value = chosen
        context.findActivity()?.recreate()
    }

    private fun savedTag(context: Context): String? = runCatching {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_LANGUAGE, null)
    }.getOrNull()

    private fun Context.findActivity(): Activity? {
        var ctx: Context? = this
        while (ctx is ContextWrapper) {
            if (ctx is Activity) return ctx
            ctx = ctx.baseContext
        }
        return null
    }

    // ------------------------------------------------------------------ numbers

    /**
     * Western digits (0-9) only. Gulf TV UIs read channel numbers, counts and
     * times this way; Arabic-Indic digits (٠١٢٣) on a channel number look like a
     * bug, and String.format/%d with an Arabic locale can emit them. Int.toString()
     * is always ASCII, which is the whole point of routing numbers through here.
     */
    fun num(n: Long): String = n.toString()

    fun num(n: Int): String = n.toString()

    // -------------------------------------------------------------------- time

    /**
     * 12-hour clock with the Arabic meridiem (ص/م) when Arabic is active and
     * AM/PM in English, in the device's time zone, always with Western digits.
     * Deliberately not SimpleDateFormat(Locale("ar")): ICU's Arabic locale would
     * shape the digits as ٠١٢٣.
     */
    fun time(epochSec: Long, tag: String = _tag.value): String {
        val cal = Calendar.getInstance()
        cal.timeInMillis = epochSec * 1000L
        val hour24 = cal.get(Calendar.HOUR_OF_DAY)
        val hour12 = if (hour24 % 12 == 0) 12 else hour24 % 12
        val minute = cal.get(Calendar.MINUTE)
        val clock = "${num(hour12)}:${minute.toString().padStart(2, '0')}"
        val meridiem = if (isArabic(tag)) {
            if (hour24 < 12) "ص" else "م"
        } else {
            if (hour24 < 12) "AM" else "PM"
        }
        return "$clock $meridiem"
    }

    private val monthsEn = arrayOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    )
    private val monthsAr = arrayOf(
        "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
    )

    /** Date + clock, e.g. "14 Dec 8:46 AM" / "14 ديسمبر 8:46 ص", Western digits. */
    fun dateTime(millis: Long, tag: String = _tag.value): String {
        val cal = Calendar.getInstance()
        cal.timeInMillis = millis
        val months = if (isArabic(tag)) monthsAr else monthsEn
        val month = months[cal.get(Calendar.MONTH)]
        return "${num(cal.get(Calendar.DAY_OF_MONTH))} $month ${time(millis / 1000L, tag)}"
    }

    // ------------------------------------------------------------------ plurals

    /**
     * Picks the right grammatical form for a count.
     *
     * Both [en] and [ar] are phrases whose forms are separated by `|`:
     *  - English: `"singular|plural"` -> singular for 1, plural otherwise.
     *  - Arabic:  `"singular|dual|plural"` -> singular for 1, the real dual for 2,
     *    and the plural form otherwise. (Arabic also has separate few/many forms
     *    for 3-10 and 11-99; for UI phrases the plain plural covers both, and
     *    resource-based call sites use `<plurals>` with the full quantity set.)
     * A form containing `%d` gets the number substituted (Western digits). The
     * Arabic dual ("قناتان") is returned on its own, since saying "2 قناتان" is
     * redundant; everything else becomes "24 channels".
     */
    fun count(n: Int, en: String, ar: String, tag: String = _tag.value): String {
        val arabic = isArabic(tag)
        val forms = (if (arabic) ar else en).split('|').map { it.trim() }
        val dual = arabic && n == 2 && forms.size >= 2
        val form = when {
            arabic -> when {
                n == 1 -> forms.getOrElse(0) { forms.last() }
                dual -> forms[1]
                else -> forms.last()
            }
            n == 1 -> forms.first()
            else -> forms.last()
        }
        return when {
            form.contains("%d") -> form.replace("%d", num(n))
            dual -> form
            else -> "${num(n)} $form"
        }
    }

    fun count(n: Long, en: String, ar: String, tag: String = _tag.value): String =
        count(n.toInt(), en, ar, tag)
}
