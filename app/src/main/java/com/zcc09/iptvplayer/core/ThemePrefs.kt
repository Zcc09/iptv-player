package com.zcc09.iptvplayer.core

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The viewer's colour choices for the Amber-OLED theme: the canvas and the single
 * accent. Everything else — surface steps, hairlines, ink ramp — is derived by the
 * theme from these two, so a custom palette stays inside the identity and cannot
 * end up with unreadable text or a second competing accent.
 *
 * A null field means "the Amber-OLED default token for that role".
 */
object ThemePrefs {

    private const val PREFS = "iptv_player"
    private const val KEY_BG = "theme_bg"
    private const val KEY_ACCENT = "theme_accent"

    data class Style(val bg: Int? = null, val accent: Int? = null) {
        val isCustom: Boolean get() = bg != null || accent != null
    }

    private var prefs: SharedPreferences? = null
    private val _style = MutableStateFlow(Style())
    val style: StateFlow<Style> = _style.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        val bg = p.getInt(KEY_BG, 0)
        val accent = p.getInt(KEY_ACCENT, 0)
        _style.value = Style(bg = bg.takeIf { it != 0 }, accent = accent.takeIf { it != 0 })
    }

    fun setBackground(argb: Int) {
        _style.value = _style.value.copy(bg = argb)
        save()
    }

    fun setAccent(argb: Int) {
        _style.value = _style.value.copy(accent = argb)
        save()
    }

    fun reset() {
        _style.value = Style()
        save()
    }

    private fun save() {
        val s = _style.value
        prefs?.edit()
            ?.putInt(KEY_BG, s.bg ?: 0)
            ?.putInt(KEY_ACCENT, s.accent ?: 0)
            ?.apply()
    }
}
