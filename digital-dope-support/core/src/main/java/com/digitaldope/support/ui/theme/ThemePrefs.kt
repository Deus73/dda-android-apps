package com.digitaldope.support.ui.theme

import com.digitaldope.support.i18n.tr

import android.content.Context

enum class ThemeMode(val key: String, private val nlLabel: String) {
    DARK("dark", "Donker"),
    LIGHT("light", "Licht"),
    SYSTEM("system", "Systeem");

    val label: String get() = tr(nlLabel)

    companion object {
        /** Dark is the default, as in the design brief. */
        fun fromKey(key: String?): ThemeMode = entries.firstOrNull { it.key == key } ?: DARK
    }
}

object ThemePrefs {
    private const val PREFS = "ui"
    private const val KEY = "theme_mode"

    fun get(context: Context): ThemeMode =
        ThemeMode.fromKey(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null))

    fun set(context: Context, mode: ThemeMode) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, mode.key).apply()
    }
}
