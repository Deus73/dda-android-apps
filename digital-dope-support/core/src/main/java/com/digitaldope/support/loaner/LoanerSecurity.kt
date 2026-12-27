package com.digitaldope.support.loaner

import android.content.Context
import java.security.MessageDigest

object LoanerSecurity {
    private const val PREFS = "loaner_mode"
    private const val KEY_PIN_HASH = "pin_hash"

    fun setPin(context: Context, pin: String) {
        val hash = hash(pin)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_PIN_HASH, hash).apply()
    }

    fun hasPin(context: Context): Boolean {
        return !context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_PIN_HASH, null).isNullOrBlank()
    }

    fun verifyPin(context: Context, pin: String): Boolean {
        val stored = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_PIN_HASH, null) ?: return false
        if (pin.isBlank()) return false
        return stored == hash(pin)
    }

    fun clearPin(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_PIN_HASH).apply()
    }

    private fun hash(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
