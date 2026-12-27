package com.digitaldope.support.install

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

object PlayProtect {
    fun open(context: Context): Boolean {
        val intents = listOf(
            Intent().setClassName("com.google.android.gms", "com.google.android.gms.security.settings.VerifyAppsSettingsActivity"),
            Intent("com.google.android.gms.security.settings.VerifyAppsSettingsActivity"),
            Intent().setClassName("com.android.vending", "com.google.android.finsky.protect.impl.PlayProtectHomeActivity"),
            Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${context.packageName}")),
        )
        for (intent in intents) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(intent)
                return true
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            } catch (_: Exception) {
            }
        }
        return false
    }
}
