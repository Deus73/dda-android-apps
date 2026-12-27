package com.digitaldope.support.ui

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.compositionLocalOf

/** True on Android TV: no touch screen, and the remote control moves the focus. */
val LocalIsTelevision = compositionLocalOf { false }

fun isTelevision(context: Context): Boolean {
    val modes = context.getSystemService(UiModeManager::class.java)
    return context.packageManager.hasSystemFeature("android.software.leanback") ||
        modes?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
}
