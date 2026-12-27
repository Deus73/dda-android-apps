package com.digitaldope.support.safety

import android.content.Context

/**
 * Per-device safety settings. The rules screen is always shown once before the first
 * session. Repeated warnings on the home screen can be switched off afterwards.
 */
object SafetyPrefs {
    private const val PREFS = "safety"
    private const val KEY_RULES_ACCEPTED = "rules_accepted_v1"
    private const val KEY_HIDE_REPEAT_WARNINGS = "hide_repeat_warnings"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun rulesAccepted(context: Context): Boolean = prefs(context).getBoolean(KEY_RULES_ACCEPTED, false)

    fun acceptRules(context: Context) {
        prefs(context).edit().putBoolean(KEY_RULES_ACCEPTED, true).apply()
    }

    fun repeatWarningsHidden(context: Context): Boolean =
        prefs(context).getBoolean(KEY_HIDE_REPEAT_WARNINGS, false)

    fun setRepeatWarningsHidden(context: Context, hidden: Boolean) {
        prefs(context).edit().putBoolean(KEY_HIDE_REPEAT_WARNINGS, hidden).apply()
    }
}
