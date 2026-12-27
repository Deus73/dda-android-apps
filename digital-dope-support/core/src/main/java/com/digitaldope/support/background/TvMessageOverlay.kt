package com.digitaldope.support.background

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.digitaldope.support.i18n.tr

object TvPopupPrefs {
    fun enabled(context: Context) = context.getSharedPreferences("background_support", Context.MODE_PRIVATE)
        .getBoolean("tv_message_popup", false)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences("background_support", Context.MODE_PRIVATE).edit()
            .putBoolean("tv_message_popup", enabled).apply()
    }
}

class TvMessageOverlay(private val context: Context) {
    private val manager = context.getSystemService(WindowManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var window: View? = null
    private val timeout = Runnable { dismiss() }

    fun show(title: String, preview: String): Boolean {
        if (!TvPopupPrefs.enabled(context) || !Settings.canDrawOverlays(context)) {
            dismiss()
            return false
        }
        dismiss()
        val root = object : LinearLayout(context) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK || event.keyCode == KeyEvent.KEYCODE_ESCAPE) {
                    if (event.action == KeyEvent.ACTION_UP) dismiss()
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }.apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(20), dp(24), dp(16))
            background = GradientDrawable().apply {
                setColor(Color.rgb(25, 34, 51))
                cornerRadius = dp(16).toFloat()
                setStroke(dp(2), Color.rgb(45, 226, 230))
            }
            elevation = dp(12).toFloat()
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        }
        fun label(value: String, size: Float, color: Int) = TextView(context).apply {
            text = value
            textSize = size
            setTextColor(color)
            setPadding(0, 0, 0, dp(8))
        }
        root.addView(label(tr("Nieuw bericht"), 20f, Color.rgb(45, 226, 230)).apply {
            setTypeface(null, Typeface.BOLD)
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        })
        root.addView(label(title.take(200), 16f, Color.rgb(247, 248, 252)))
        root.addView(object : ScrollView(context) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(
                    minOf(dp(200), (context.resources.displayMetrics.heightPixels * 0.35f).toInt()),
                    MeasureSpec.AT_MOST,
                ))
            }
        }.apply {
            addView(label(preview.take(2000), 18f, Color.rgb(189, 246, 247)))
        }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        val actions = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        fun action(title: String, onClick: () -> Unit) = Button(context).apply {
            id = View.generateViewId()
            isFocusable = true
            isFocusableInTouchMode = true
            text = title
            isAllCaps = false
            minimumHeight = dp(48)
            setTextColor(Color.rgb(247, 248, 252))
            fun paint(focused: Boolean) {
                setTextColor(if (focused) Color.rgb(12, 17, 28) else Color.rgb(247, 248, 252))
                background = GradientDrawable().apply {
                    setColor(if (focused) Color.rgb(45, 226, 230) else Color.rgb(31, 42, 63))
                    cornerRadius = dp(8).toFloat()
                    setStroke(dp(2), if (focused) Color.WHITE else Color.rgb(168, 184, 206))
                }
            }
            paint(false)
            setOnFocusChangeListener { _, focused -> paint(focused) }
            setOnClickListener { onClick() }
        }
        val open = action(tr("App openen")) {
            val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            if (intent != null) runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            dismiss()
        }
        val close = action(tr("Sluiten")) { dismiss() }
        open.nextFocusRightId = close.id
        close.nextFocusLeftId = open.id
        actions.addView(open, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(12) })
        actions.addView(close, LinearLayout.LayoutParams(0, dp(48), 1f))
        root.addView(actions)
        val screenWidth = context.resources.displayMetrics.widthPixels
        val params = WindowManager.LayoutParams(
            minOf(dp(560), (screenWidth * 0.85f).toInt()), -2,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.CENTER
            setTitle("ASK FOR HELP message")
        }
        return runCatching {
            manager.addView(root, params)
            window = root
            close.requestFocus()
            handler.postDelayed(timeout, 60_000)
            true
        }.getOrElse { dismiss(); false }
    }

    fun dismiss() {
        handler.removeCallbacks(timeout)
        window?.let { runCatching { manager.removeViewImmediate(it) } }
        window = null
    }

    private fun dp(value: Int) = (value * context.resources.displayMetrics.density).toInt()
}
