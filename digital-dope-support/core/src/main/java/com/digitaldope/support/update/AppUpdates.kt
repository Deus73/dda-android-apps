package com.digitaldope.support.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.google.firebase.firestore.FirebaseFirestore
import android.os.Build
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** The version this app was built as. [key] picks the app's entry in the update document. */
data class AppVersion(val key: String, val code: Int, val name: String)

/** The newest published version of one app. [apkUrl] must be https. */
data class UpdateInfo(val versionCode: Int, val versionName: String, val apkUrl: String)

/**
 * Update check and install. The newest version is read from the document appConfig/updates,
 * which only the console can change: keys like customerVersionCode, customerVersionName and customerApkUrl.
 */
object AppUpdates {
    private const val COLLECTION = "appConfig"
    private const val DOCUMENT = "updates"

    fun installedVersion(context: Context): AppVersion {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        return AppVersion(if (context.packageName.endsWith(".staff")) "staff" else "customer",
            PackageInfoCompat.getLongVersionCode(info).toInt(), info.versionName.orEmpty())
    }

    fun selectApkUrl(universal: String, variants: Map<String, String>, abis: List<String>): String =
        abis.firstNotNullOfOrNull { variants[it]?.takeIf { url -> url.startsWith("https://") } } ?: universal

    private fun parse(doc: com.google.firebase.firestore.DocumentSnapshot, version: AppVersion): UpdateInfo? {
        val code = doc.getLong("${version.key}VersionCode") ?: return null
        if (code !in 1..Int.MAX_VALUE.toLong()) return null
        val variants = (doc.get("${version.key}ApkVariants") as? Map<*, *>)?.entries
            ?.mapNotNull { (k, v) -> if (k is String && v is String) k to v else null }?.toMap().orEmpty()
        return UpdateInfo(code.toInt(), doc.getString("${version.key}VersionName").orEmpty(),
            selectApkUrl(doc.getString("${version.key}ApkUrl").orEmpty(), variants, Build.SUPPORTED_ABIS.toList()))
    }

    fun observe(version: AppVersion) = callbackFlow {
        val registration = FirebaseFirestore.getInstance().collection(COLLECTION).document(DOCUMENT)
            .addSnapshotListener { doc, error ->
                if (error != null) {
                    // Firestore kan falen (quota/offline). Val terug op publieke versions.json.
                    kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                        runCatching { trySend(latestFromVersionsJson(version)) }
                    }
                } else if (doc != null) {
                    val parsed = parse(doc, version)
                    if (parsed != null) trySend(parsed)
                    // Als Firestore-doc leeg/stale is, probeer alsnog fallback.
                    if (parsed == null && !doc.metadata.isFromCache) {
                        kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                            runCatching { trySend(latestFromVersionsJson(version)) }
                        }
                    }
                }
            }
        awaitClose { registration.remove() }
    }

    /** The newest published version for [version.key], or null when none is published. */
    suspend fun latest(version: AppVersion): UpdateInfo? {
        // Probeer eerst Firestore, val terug op publieke versions.json (werkt ook zonder Firebase-quota).
        return runCatching {
            val doc = FirebaseFirestore.getInstance().collection(COLLECTION).document(DOCUMENT).get().await()
            parse(doc, version)
        }.getOrNull() ?: runCatching { latestFromVersionsJson(version) }.getOrNull()
    }

    private suspend fun latestFromVersionsJson(version: AppVersion): UpdateInfo? = withContext(Dispatchers.IO) {
        val key = when (version.key) {
            "customer" -> "android_customer"
            "staff" -> "android_staff"
            "askforme_lite" -> "android_askforme_lite"
            "support_lite" -> "android_support_lite"
            "tv" -> "android_tv"
            "loaner_admin" -> "loaner_admin"
            else -> return@withContext null
        }
        val connection = URL("https://deus73.github.io/ask-for-help-dda/versions.json").openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
            val json = connection.inputStream.bufferedReader().readText()
            val obj = org.json.JSONObject(json).optJSONObject(key) ?: return@withContext null
            val code = obj.optInt("code", -1)
            if (code <= 0) return@withContext null
            val universal = obj.optString("universal", obj.optString("download", ""))
            val variants = buildMap {
                obj.optString("arm64", "").takeIf { it.startsWith("https://") }?.let { put("arm64-v8a", it) }
                obj.optString("armv7", "").takeIf { it.startsWith("https://") }?.let { put("armeabi-v7a", it) }
                obj.optString("x86_64", "").takeIf { it.startsWith("https://") }?.let { put("x86_64", it) }
            }
            UpdateInfo(code, obj.optString("version", ""), selectApkUrl(universal, variants, Build.SUPPORTED_ABIS.toList()))
        } finally {
            connection.disconnect()
        }
    }

    fun isNewer(info: UpdateInfo, current: AppVersion): Boolean = info.versionCode > current.code

    /** Downloads the APK into the app cache and reports the progress in percent. */
    suspend fun download(context: Context, info: UpdateInfo, onProgress: (Int) -> Unit): File =
        withContext(Dispatchers.IO) {
            require(info.apkUrl.startsWith("https://")) { "update address is not https" }
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val target = File(dir, "update.apk")
            val connection = URL(info.apkUrl).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 15_000
                connection.readTimeout = 30_000
                if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                    throw IllegalStateException("HTTP ${connection.responseCode}")
                }
                val total = connection.contentLengthLong
                connection.inputStream.use { input ->
                    target.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            done += read
                            if (total > 0) onProgress((done * 100 / total).toInt())
                        }
                    }
                }
            } finally {
                connection.disconnect()
            }
            check(matches(context, target, info)) { "update file does not match" }
            target
        }

    /** True when the file is this app, at the version the update document names. */
    private fun matches(context: Context, apk: File, info: UpdateInfo): Boolean {
        val archive = context.packageManager.getPackageArchiveInfo(apk.absolutePath, 0) ?: return false
        return archive.packageName == context.packageName &&
            PackageInfoCompat.getLongVersionCode(archive) == info.versionCode.toLong()
    }

    fun canInstall(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    /** Opens the screen where the user allows this app to install other apps. */
    fun openInstallPermission(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                .setData(Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    /** Hands the downloaded APK to Android's installer. Android asks the user to confirm. */
    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updateprovider", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
