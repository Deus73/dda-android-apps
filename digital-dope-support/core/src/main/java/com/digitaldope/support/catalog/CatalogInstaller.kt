package com.digitaldope.support.catalog

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.core.graphics.drawable.toBitmap
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class ApkDetails(val packageName: String, val iconBase64: String, val versionCode: Long)
data class MobileConfigDetails(val title: String, val description: String)

object CatalogInstaller {
    const val MAX_BYTES = 512L * 1024 * 1024

    fun inspect(context: Context, file: File): ApkDetails {
        val info = context.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
            ?: throw IllegalArgumentException("Geen geldig APK-bestand")
        val application = requireNotNull(info.applicationInfo)
        application.sourceDir = file.absolutePath
        application.publicSourceDir = file.absolutePath
        val bitmap = application.loadIcon(context.packageManager).toBitmap(96, 96)
        return ApkDetails(info.packageName, encode(bitmap), PackageInfoCompat.getLongVersionCode(info))
    }

    fun encode(bitmap: Bitmap): String {
        val out = ByteArrayOutputStream()
        Bitmap.createScaledBitmap(bitmap, 96, 96, true).compress(Bitmap.CompressFormat.PNG, 100, out)
        val encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        require(encoded.length <= 60000)
        return encoded
    }

    suspend fun pickedIcon(context: Context, uri: Uri): String = withContext(Dispatchers.IO) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
        require(bounds.outWidth > 0 && bounds.outHeight > 0)
        val options = BitmapFactory.Options().apply {
            inSampleSize = maxOf(1, maxOf(bounds.outWidth, bounds.outHeight) / 128)
        }
        val bitmap = context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, options) }
        encode(requireNotNull(bitmap))
    }

    suspend fun sha256(context: Context, uri: Uri, maxBytes: Long = 100L * 1024 * 1024 * 1024): String = withContext(Dispatchers.IO) {
        val digest = MessageDigest.getInstance("SHA-256")
        context.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input)
            val buffer = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                ensureActive()
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                require(total <= maxBytes)
                digest.update(buffer, 0, count)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    suspend fun inspectPicked(context: Context, uri: Uri): ApkDetails = withContext(Dispatchers.IO) {
        val file = File.createTempFile("catalog-preview-", ".apk", context.cacheDir)
        try {
            context.contentResolver.openInputStream(uri).use { input ->
                requireNotNull(input)
                file.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= MAX_BYTES)
                        output.write(buffer, 0, count)
                    }
                }
            }
            inspect(context, file)
        } finally { file.delete() }
    }

    suspend fun download(context: Context, app: CatalogApp, onProgress: suspend (Int) -> Unit): File = withContext(Dispatchers.IO) {
        require(CatalogValidation.validUrl(app.url))
        val directory = File(context.cacheDir, "updates/catalog").apply { mkdirs() }
        directory.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 86_400_000L }?.forEach { it.delete() }
        val key = MessageDigest.getInstance("SHA-256").digest(app.url.toByteArray()).joinToString("") { "%02x".format(it) }
        val target = File(directory, "$key.apk")
        val partial = File(directory, "$key.part")
        var url = app.url
        val uri = Uri.parse(url)
        if (uri.host == "drive.google.com" && uri.getQueryParameter("id") != null) {
            url = "https://drive.usercontent.google.com/download?export=download&confirm=t&id=" + Uri.encode(uri.getQueryParameter("id"))
        }
        var connection: HttpURLConnection? = null
        try {
            var redirects = 0
            while (true) {
                require(CatalogValidation.validUrl(url))
                val current = (URL(url).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 15_000
                    readTimeout = 30_000
                }
                connection = current
                val status = current.responseCode
                if (status in listOf(301, 302, 303, 307, 308)) {
                    check(redirects++ < 8)
                    url = URL(URL(url), requireNotNull(current.getHeaderField("Location"))).toString()
                    current.disconnect()
                    continue
                }
                check(status == 200) { "HTTP $status" }
                check(!current.contentType.orEmpty().contains("text/html", ignoreCase = true)) { "Downloadbron geeft een webpagina terug" }
                val length = current.contentLengthLong
                require(length <= MAX_BYTES)
                var previous = -2
                current.inputStream.use { input ->
                    partial.outputStream().use { output ->
                        var total = 0L
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            require(total <= MAX_BYTES)
                            output.write(buffer, 0, count)
                            val progress = if (length > 0) (total * 100 / length).toInt().coerceIn(0, 100) else -1
                            if (previous != progress) { onProgress(progress); previous = progress }
                        }
                        check(total > 0 && (length < 0 || total == length))
                    }
                }
                break
            }
            val details = inspect(context, partial)
            check(app.packageName.isBlank() || details.packageName == app.packageName) { "APK hoort bij een andere app" }
            check(app.versionCode == null || details.versionCode == app.versionCode) { "APK-versie komt niet overeen" }
            val expectedSha = app.sha256.trim().lowercase()
            if (expectedSha.length == 64) {
                val actualSha = sha256(partial)
                check(actualSha == expectedSha) { "SHA-256 komt niet overeen: bestand mogelijk beschadigd of gewijzigd" }
            }
            target.delete()
            check(partial.renameTo(target))
            target
        } finally { connection?.disconnect(); partial.delete() }
    }

    fun installedVersion(context: Context, packageName: String): Long? {
        if (packageName.isBlank()) return null
        return try { PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(packageName, 0)) }
        catch (_: android.content.pm.PackageManager.NameNotFoundException) { null }
    }

    suspend fun inspectMobileConfig(context: Context, uri: Uri): MobileConfigDetails = withContext(Dispatchers.IO) {
        val values = linkedMapOf<String, String>()
        val payloadNames = mutableListOf<String>()
        val payloadTypes = mutableListOf<String>()
        context.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input)
            val parser = android.util.Xml.newPullParser()
            parser.setInput(input, "UTF-8")
            var event = parser.eventType
            var dictDepth = 0
            var currentKey: String? = null
            var captureText: String? = null
            val text = StringBuilder()
            while (event != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                when (event) {
                    org.xmlpull.v1.XmlPullParser.START_TAG -> {
                        when (parser.name) {
                            "dict" -> dictDepth++
                            "key", "string" -> { text.setLength(0); captureText = parser.name }
                            else -> captureText = null
                        }
                    }
                    org.xmlpull.v1.XmlPullParser.TEXT -> if (captureText != null) text.append(parser.text)
                    org.xmlpull.v1.XmlPullParser.END_TAG -> {
                        when (parser.name) {
                            "key" -> if (captureText == "key") currentKey = text.toString().trim()
                            "string" -> {
                                if (captureText == "string") {
                                    val value = text.toString().trim()
                                    val key = currentKey
                                    if (key != null && value.isNotBlank()) {
                                        // Prefer top-level dict values; also remember nested payload info.
                                        if (dictDepth == 1 && key !in values) values[key] = value
                                        if (key == "PayloadDisplayName" && dictDepth > 1) payloadNames += value
                                        if (key == "PayloadType" && dictDepth > 1) payloadTypes += value
                                        if (key !in values) values[key] = value
                                    }
                                }
                                currentKey = null
                            }
                            "dict" -> {
                                dictDepth--
                                if (dictDepth < 1) currentKey = null
                            }
                            else -> if (parser.name != "key") currentKey = null
                        }
                        if (parser.name != "key" && parser.name != "string") captureText = null
                    }
                }
                event = parser.next()
            }
        }
        val title = sequenceOf(
            values["PayloadDisplayName"],
            payloadNames.firstOrNull(),
            values["PayloadIdentifier"]?.substringAfterLast('.'),
        ).map { it.orEmpty().trim() }.firstOrNull { it.isNotBlank() }.orEmpty().take(120)
        val descriptionParts = linkedSetOf<String>()
        values["PayloadDescription"]?.takeIf { it.isNotBlank() }?.let { descriptionParts += it.trim() }
        values["PayloadOrganization"]?.takeIf { it.isNotBlank() }?.let { descriptionParts += ("Organisatie: " + it.trim()) }
        values["PayloadIdentifier"]?.takeIf { it.isNotBlank() }?.let { descriptionParts += ("Identifier: " + it.trim()) }
        if (payloadNames.isNotEmpty()) descriptionParts += ("Inhoud: " + payloadNames.distinct().joinToString(", "))
        if (payloadTypes.isNotEmpty() && descriptionParts.none { it.startsWith("Inhoud:") }) {
            descriptionParts += ("Payloads: " + payloadTypes.distinct().take(6).joinToString(", "))
        }
        MobileConfigDetails(title, descriptionParts.joinToString("\n").take(2000))
    }
}
