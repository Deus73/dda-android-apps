package com.digitaldope.support.diagnostics

import android.content.Context
import android.os.Build
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.io.PrintWriter
import java.io.StringWriter

object CrashReporter {
    private const val TAG = "DdaCrashReporter"
    private const val PREFS = "dda_crash_reports"
    private const val KEY_LAST = "last_report"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var installed = false
    @Volatile private var appVersionName: String? = null
    @Volatile private var appVersionCode: Int? = null
    @Volatile private var appPackage: String? = null

    fun install(context: Context, versionName: String?, versionCode: Int?, packageName: String?) {
        if (installed) return
        installed = true
        appVersionName = versionName
        appVersionCode = versionCode
        appPackage = packageName
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val report = buildReport("uncaught", throwable, mapOf("thread" to thread.name))
                saveLocal(context.applicationContext, report)
                scope.launch { sendToFirestore(report) }
            } catch (e: Exception) {
                Log.w(TAG, "failed to report crash", e)
            } finally {
                previous?.uncaughtException(thread, throwable)
            }
        }
    }

    fun reportFlow(context: Context, flow: String, throwable: Throwable?, detail: String = "") {
        val report = buildReport(flow, throwable, if (detail.isBlank()) emptyMap() else mapOf("detail" to detail.take(500)))
        saveLocal(context.applicationContext, report)
        scope.launch { sendToFirestore(report) }
    }

    fun lastReport(context: Context): String? = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_LAST, null)

    private fun buildReport(flow: String, throwable: Throwable?, extra: Map<String, String>): Map<String, Any?> {
        val sw = StringWriter()
        throwable?.printStackTrace(PrintWriter(sw))
        val stack = sw.toString().take(4000)
        return hashMapOf(
            "flow" to flow.take(64),
            "errorType" to (throwable?.javaClass?.name ?: "unknown").take(200),
            "message" to (throwable?.message ?: "").take(500),
            "stack" to stack,
            "appPackage" to (appPackage ?: ""),
            "appVersionName" to (appVersionName ?: ""),
            "appVersionCode" to (appVersionCode ?: 0),
            "androidSdk" to Build.VERSION.SDK_INT,
            "device" to (Build.MODEL ?: "").take(120),
            "manufacturer" to (Build.MANUFACTURER ?: "").take(120),
            "uid" to (FirebaseAuth.getInstance().currentUser?.uid ?: ""),
            "createdAt" to FieldValue.serverTimestamp(),
            "extra" to extra.entries.joinToString("; ") { "${it.key}=${it.value}".take(200) }.take(500),
        )
    }

    private fun saveLocal(context: Context, report: Map<String, Any?>) {
        runCatching {
            val text = "flow=${report["flow"]} type=${report["errorType"]} msg=${report["message"]}\n${report["stack"]}"
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_LAST, text.take(6000)).apply()
        }
    }

    private suspend fun sendToFirestore(report: Map<String, Any?>) {
        runCatching {
            FirebaseFirestore.getInstance().collection("crashReports").add(report).await()
        }.onFailure { Log.w(TAG, "firestore crash report failed", it) }
    }
}
