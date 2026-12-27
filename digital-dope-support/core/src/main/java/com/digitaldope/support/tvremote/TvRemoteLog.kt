package com.digitaldope.support.tvremote

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class TvRemoteLogEntry(
    val timeMillis: Long,
    val action: String,
    val ok: Boolean,
    val detail: String = "",
)

object TvRemoteLog {
    private const val PREFS = "dda_tv_remote_log"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_ENTRIES = "entries"
    private const val MAX_ENTRIES = 200

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun log(context: Context, action: String, ok: Boolean, detail: String = "") {
        if (!isEnabled(context)) return
        val safeAction = action.replace(Regex("[^a-zA-Z0-9_:-]"), "").take(64)
        val safeDetail = detail.replace(Regex("[\\r\\n\\t]+"), " ").take(120)
        val entry = TvRemoteLogEntry(System.currentTimeMillis(), safeAction, ok, safeDetail)
        val current = entries(context).toMutableList()
        current.add(0, entry)
        while (current.size > MAX_ENTRIES) current.removeAt(current.lastIndex)
        val arr = JSONArray()
        current.forEach { e ->
            arr.put(JSONObject().apply {
                put("t", e.timeMillis)
                put("a", e.action)
                put("ok", e.ok)
                put("d", e.detail)
            })
        }
        prefs(context).edit().putString(KEY_ENTRIES, arr.toString()).apply()
    }

    fun entries(context: Context): List<TvRemoteLogEntry> {
        val raw = prefs(context).getString(KEY_ENTRIES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                TvRemoteLogEntry(
                    timeMillis = o.optLong("t"),
                    action = o.optString("a"),
                    ok = o.optBoolean("ok"),
                    detail = o.optString("d"),
                )
            }
        }.getOrDefault(emptyList())
    }

    fun clear(context: Context) {
        prefs(context).edit().remove(KEY_ENTRIES).apply()
    }

    fun formatTime(timeMillis: Long): String =
        SimpleDateFormat("dd-MM HH:mm:ss", Locale.getDefault()).format(Date(timeMillis))
}
