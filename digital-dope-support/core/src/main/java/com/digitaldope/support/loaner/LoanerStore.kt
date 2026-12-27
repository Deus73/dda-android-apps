package com.digitaldope.support.loaner

import android.content.Context

object LoanerStore {
    private const val PREFS = "loaner_mode"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun get(context: Context): LoanerConfig {
        val p = prefs(context)
        return LoanerConfig(
            enabled = p.getBoolean("enabled", false),
            locked = p.getBoolean("locked", false),
            message = p.getString("message", null) ?: LoanerConfig().message,
            ownerContact = p.getString("ownerContact", "") ?: "",
            locationIntervalMinutes = LoanerDefaults.clampInterval(p.getInt("locationIntervalMinutes", 15)),
            deviceName = p.getString("deviceName", "") ?: "",
        )
    }

    fun save(context: Context, config: LoanerConfig) {
        prefs(context).edit()
            .putBoolean("enabled", config.enabled)
            .putBoolean("locked", config.locked)
            .putString("message", config.message)
            .putString("ownerContact", config.ownerContact)
            .putInt("locationIntervalMinutes", LoanerDefaults.clampInterval(config.locationIntervalMinutes))
            .putString("deviceName", config.deviceName)
            .apply()
    }

    fun setLocked(context: Context, locked: Boolean) {
        prefs(context).edit().putBoolean("locked", locked).apply()
    }

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean("enabled", false)
    fun isLocked(context: Context): Boolean = prefs(context).getBoolean("locked", false)
}
