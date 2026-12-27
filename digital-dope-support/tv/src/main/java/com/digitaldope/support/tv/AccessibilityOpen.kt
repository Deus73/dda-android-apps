package com.digitaldope.support.tv

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings

object AccessibilityOpen {
    fun tryOpen(context: Context): Pair<Boolean, String> {
        val intents = listOfNotNull(
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
            Intent("android.settings.ACCESSIBILITY_SETTINGS"),
            componentIntent("com.android.tv.settings", "com.android.tv.settings.accessibility.AccessibilityActivity"),
            componentIntent("com.android.tv.settings", "com.android.tv.settings.system.AccessibilityActivity"),
            componentIntent("com.android.tv.settings", "com.android.tv.settings.MainSettings"),
            componentIntent("com.google.android.tv.settings", "com.google.android.tv.settings.accessibility.AccessibilityActivity"),
            componentIntent("com.android.settings", "com.android.settings.Settings\$AccessibilitySettingsActivity"),
            componentIntent("com.android.settings", "com.android.settings.accessibility.AccessibilitySettings"),
            Intent(Settings.ACTION_SETTINGS),
        )
        for (intent in intents) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (intent.component != null || intent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(intent)
                    return true to "opened"
                }
            } catch (_: Exception) {
            }
        }
        return false to "not_found"
    }

    private fun componentIntent(pkg: String, cls: String): Intent? = try {
        Intent().setComponent(ComponentName(pkg, cls))
    } catch (_: Exception) { null }

    fun adbHint(context: Context): String {
        val svc = "${context.packageName}/${TvRemoteAccessibilityService::class.java.name}"
        return "ADB (vanaf computer/telefoon): adb shell settings put secure enabled_accessibility_services $svc && adb shell settings put secure accessibility_enabled 1"
    }
}
