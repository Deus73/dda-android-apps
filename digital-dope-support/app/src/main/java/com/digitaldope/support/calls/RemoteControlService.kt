package com.digitaldope.support.calls

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.graphics.Path
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent

/**
 * Carries out taps and swipes that the viewer sends during a session. Android only
 * allows this when the person at this device switches the service on in Settings.
 * It reads no screen content.
 */
class RemoteControlService : AccessibilityService() {

    override fun onServiceConnected() {
        instance = this
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    /** x and y are fractions (0..1) of the shared screen. */
    fun tap(x: Float, y: Float) {
        val (px, py) = toPixels(x, y)
        val path = Path().apply { moveTo(px, py) }
        dispatch(GestureDescription.StrokeDescription(path, 0, 60))
    }

    fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long) {
        val (sx, sy) = toPixels(x1, y1)
        val (ex, ey) = toPixels(x2, y2)
        val path = Path().apply {
            moveTo(sx, sy)
            lineTo(ex, ey)
        }
        dispatch(GestureDescription.StrokeDescription(path, 0, durationMs.coerceIn(50L, 2000L)))
    }

    private fun toPixels(x: Float, y: Float): Pair<Float, Float> {
        val metrics = resources.displayMetrics
        val px = x.coerceIn(0f, 1f) * metrics.widthPixels
        val py = y.coerceIn(0f, 1f) * metrics.heightPixels
        return px to py
    }

    private fun dispatch(stroke: GestureDescription.StrokeDescription) {
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun back() {
        performGlobalAction(GLOBAL_ACTION_BACK)
    }

    fun home() {
        performGlobalAction(GLOBAL_ACTION_HOME)
    }

    companion object {
        @Volatile
        var instance: RemoteControlService? = null
            private set

        fun isEnabled(context: Context): Boolean {
            val expected = ComponentName(context, RemoteControlService::class.java).flattenToString()
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ) ?: return false
            return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
        }
    }
}
