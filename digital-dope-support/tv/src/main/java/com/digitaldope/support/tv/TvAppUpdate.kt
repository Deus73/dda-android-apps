package com.digitaldope.support.tv

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class TvUpdateInfo(
    val version: String,
    val code: Long,
    val downloadUrl: String,
    val title: String,
)

sealed interface TvUpdateState {
    data object Idle : TvUpdateState
    data object Checking : TvUpdateState
    data class Available(val info: TvUpdateInfo) : TvUpdateState
    data object UpToDate : TvUpdateState
    data class Downloading(val progress: Int) : TvUpdateState
    data class ReadyToInstall(val file: File, val info: TvUpdateInfo) : TvUpdateState
    data class Error(val message: String) : TvUpdateState
}

object TvAppUpdate {
    private const val VERSIONS_URL = "https://deus73.github.io/ask-for-help-dda/versions.json"

    suspend fun check(): TvUpdateState = withContext(Dispatchers.IO) {
        try {
            val conn = (URL(VERSIONS_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10000
                readTimeout = 15000
                requestMethod = "GET"
                setRequestProperty("Cache-Control", "no-cache")
            }
            try {
                val code = conn.responseCode
                val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code !in 200..299) return@withContext TvUpdateState.Error("Updatecontrole mislukt (HTTP $code)")
                val root = JSONObject(body)
                val tv = root.optJSONObject("android_tv_receiver")
                    ?: return@withContext TvUpdateState.Error("Geen update-info gevonden")
                val remoteCode = tv.optLong("code", -1L)
                val remoteVersion = tv.optString("version", "")
                val download = tv.optString("download", "")
                val title = tv.optString("title", "DDA TV Receiver $remoteVersion")
                if (remoteCode <= 0L || download.isBlank() || !download.startsWith("https://")) {
                    return@withContext TvUpdateState.Error("Ongeldige update-info")
                }
                val current = BuildConfig.VERSION_CODE.toLong()
                if (remoteCode > current) {
                    TvUpdateState.Available(TvUpdateInfo(remoteVersion, remoteCode, download, title.ifBlank { "DDA TV Receiver $remoteVersion" }))
                } else {
                    TvUpdateState.UpToDate
                }
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            TvUpdateState.Error(e.message ?: "Updatecontrole mislukt")
        }
    }

    suspend fun download(context: Context, info: TvUpdateInfo, onProgress: (Int) -> Unit): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            dir.listFiles()?.forEach { runCatching { it.delete() } }
            val target = File(dir, "DDA-TV-RECEIVER-${info.version}.apk")
            val conn = (URL(info.downloadUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 60000
                instanceFollowRedirects = true
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) throw IllegalStateException("Download mislukt (HTTP $code)")
                val total = conn.contentLengthLong
                conn.inputStream.use { input ->
                    FileOutputStream(target).use { output ->
                        val buf = ByteArray(64 * 1024)
                        var readTotal = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            output.write(buf, 0, n)
                            readTotal += n
                            if (total > 0) {
                                val pct = (readTotal * 100 / total).toInt().coerceIn(0, 100)
                                withContext(Dispatchers.Main) { onProgress(pct) }
                            }
                        }
                    }
                }
                if (target.length() <= 0L) throw IllegalStateException("Leeg updatebestand")
                target
            } finally {
                conn.disconnect()
            }
        }
    }

    fun canInstall(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.packageManager.canRequestPackageInstalls() else true
    }

    fun openUnknownSourcesSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            } catch (_: Exception) {
                try { context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
            }
        }
    }

    fun install(context: Context, file: File): Result<Unit> = runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
