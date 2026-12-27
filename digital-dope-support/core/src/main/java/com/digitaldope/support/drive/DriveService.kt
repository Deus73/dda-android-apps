package com.digitaldope.support.drive

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom

/**
 * Talks to the Google Drive REST API with an access token from Google Sign-In.
 * Only files that this app creates are visible (scope drive.file).
 */
object DriveService {
    private const val FOLDER_NAME = "Digital Dope Support"
    private const val ANDROID_FOLDER_NAME = "Android"
    private const val PREFS = "drive"
    private const val KEY_FOLDER_ID = "folder_id"
    private const val KEY_ANDROID_FOLDER_ID = "android_folder_id"
    private const val KEY_SUBFOLDER_PREFIX = "subfolder_v2_"
    private const val API = "https://www.googleapis.com/drive/v3"
    private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3"

    /** Files above this size are refused, to keep the app's memory use bounded. */
    const val MAX_UPLOAD_BYTES = 100L * 1024 * 1024 * 1024

    class UploadedFile(val id: String, val webViewLink: String)

    fun folderId(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_FOLDER_ID, null)

    fun ensureFolder(context: Context, token: String): String {
        folderId(context)?.let { return it }
        val body = JSONObject()
            .put("name", FOLDER_NAME)
            .put("mimeType", "application/vnd.google-apps.folder")
        val created = request("POST", "$API/files?fields=id", token, body.toString().toByteArray(), "application/json")
        val id = JSONObject(created).getString("id")
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_FOLDER_ID, id).apply()
        return id
    }

    private fun catalogSubfolderName(kind: String): String = when (kind) {
        "apk" -> "Android App"
        "apk_tv" -> "Android TV"
        "apk_adult" -> "Android Adult"
        "apk_rooting" -> "Android Rooting"
        "apk_musthave" -> "Android Must Haves"
        "ios" -> "iOS"
        "macos" -> "macOS"
        "iso" -> "ISO"
        "other" -> "Overige"
        "exe" -> "Windows"
        "deb" -> "Linux"
        "mobileconfig" -> "iOS Profielen"
        "wgt" -> "Samsung TV (WGT)"
        else -> com.digitaldope.support.catalog.CatalogValidation.driveFolderForKind(kind)
    }

    private fun ensureChildFolder(context: Context, token: String, parentId: String, name: String, cacheKey: String): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.getString(cacheKey, null)?.let { return it }
        val query = "mimeType='application/vnd.google-apps.folder' and name='${name.replace("'", "\\'")}' and '$parentId' in parents and trashed=false"
        val existing = JSONObject(request("GET", "$API/files?q=${java.net.URLEncoder.encode(query, "UTF-8")}&fields=files(id)&pageSize=1", token, null, null))
            .optJSONArray("files")?.optJSONObject(0)?.optString("id").orEmpty()
        val id = if (existing.isNotBlank()) existing else {
            val body = JSONObject()
                .put("name", name)
                .put("mimeType", "application/vnd.google-apps.folder")
                .put("parents", JSONArray().put(parentId))
            JSONObject(request("POST", "$API/files?fields=id", token, body.toString().toByteArray(), "application/json")).getString("id")
        }
        prefs.edit().putString(cacheKey, id).apply()
        return id
    }

    fun ensureCatalogFolder(context: Context, token: String, kind: String? = null, packageName: String? = null, appTitle: String? = null): String {
        val root = ensureFolder(context, token)
        val android = ensureChildFolder(context, token, root, ANDROID_FOLDER_NAME, KEY_ANDROID_FOLDER_ID)
        if (kind.isNullOrBlank()) return android
        val pkg = packageName.orEmpty()
        val ddaName = when {
            pkg == "com.digitaldope.support" || appTitle?.contains("ASK FOR HELP", true) == true -> "ASK FOR HELP"
            pkg == "com.digitaldope.support.staff" || appTitle?.contains("DDA SUPPORT", true) == true -> "DDA SUPPORT"
            pkg == "com.digitaldope.support.tv" || appTitle?.contains("DDA TV Receiver", true) == true -> "DDA TV Receiver"
            else -> null
        }
        if (ddaName != null) {
            val ddaRoot = ensureChildFolder(context, token, android, "DDA Apps", "${KEY_SUBFOLDER_PREFIX}dda_apps")
            return ensureChildFolder(context, token, ddaRoot, ddaName, "${KEY_SUBFOLDER_PREFIX}dda_${pkg.ifBlank { ddaName.lowercase().replace(' ', '_') }}")
        }
        val name = catalogSubfolderName(kind)
        return ensureChildFolder(context, token, android, name, "$KEY_SUBFOLDER_PREFIX$kind")
    }

    /** Move Drive files into Android/<category> folders. Best-effort; returns moved count. */
    fun cleanupCatalogFolders(context: Context, token: String, apps: List<com.digitaldope.support.catalog.CatalogApp>): Int {
        var moved = 0
        val androidFolder = ensureCatalogFolder(context, token, null)
        for (app in apps) {
            val fileId = Regex("[?&]id=([A-Za-z0-9_-]+)").find(app.url)?.groupValues?.getOrNull(1)
                ?: app.url.substringAfter("/d/").substringBefore('/').takeIf { app.url.contains("/d/") }
                ?: continue
            val targetFolder = ensureCatalogFolder(context, token, app.kind, app.packageName, app.title)
            try {
                val file = JSONObject(request("GET", "$API/files/$fileId?fields=id,parents,name", token, null, null))
                val parents = file.optJSONArray("parents") ?: JSONArray()
                val parentList = (0 until parents.length()).mapNotNull { parents.optString(it) }
                if (targetFolder in parentList && parentList.size == 1) continue
                val removeParents = parentList.joinToString(",")
                request("PATCH", "$API/files/$fileId?addParents=$targetFolder&removeParents=$removeParents&fields=id,parents", token, ByteArray(0), "application/json")
                moved++
            } catch (_: Exception) { }
        }
        // Ensure expected structure exists even if no files moved
        listOf("apk","apk_tv","apk_adult","apk_musthave","apk_rooting","ios","mobileconfig","macos","exe","deb","iso","other").forEach {
            runCatching { ensureCatalogFolder(context, token, it) }
        }
        listOf("com.digitaldope.support" to "ASK FOR HELP","com.digitaldope.support.staff" to "DDA SUPPORT","com.digitaldope.support.tv" to "DDA TV Receiver").forEach { (pkg,title) ->
            runCatching { ensureCatalogFolder(context, token, "apk", pkg, title) }
        }
        return moved
    }

    fun upload(context: Context, token: String, name: String, mimeType: String, bytes: ByteArray): UploadedFile {
        val folder = ensureFolder(context, token)
        val metadata = JSONObject()
            .put("name", name)
            .put("parents", JSONArray().put(folder))
            .toString()
        val boundary = "dd-" + randomHex(12)
        val body = ByteArrayOutputStream().apply {
            write("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n".toByteArray())
            write(metadata.toByteArray())
            write("\r\n--$boundary\r\nContent-Type: $mimeType\r\n\r\n".toByteArray())
            write(bytes)
            write("\r\n--$boundary--".toByteArray())
        }.toByteArray()
        val json = JSONObject(
            request(
                "POST",
                "$UPLOAD/files?uploadType=multipart&fields=id,webViewLink",
                token,
                body,
                "multipart/related; boundary=$boundary",
            ),
        )
        return UploadedFile(json.getString("id"), json.optString("webViewLink"))
    }

    // Catalog APKs can exceed the chat upload limit; stream them rather than buffering the whole APK.
    fun uploadCatalog(context: Context, token: String, uri: android.net.Uri, name: String, mimeType: String, size: Long, kind: String? = null, packageName: String? = null, appTitle: String? = null): String {
        require(size in 1..(100L * 1024 * 1024 * 1024))
        val folder = ensureCatalogFolder(context, token, kind, packageName, appTitle)
        val metadata = JSONObject()
            .put("name", name)
            .put("parents", JSONArray().put(folder))
        val start = (URL("$UPLOAD/files?uploadType=resumable&fields=id").openConnection() as HttpURLConnection)
        val location = try {
            start.requestMethod = "POST"
            start.connectTimeout = 15_000
            start.readTimeout = 60_000
            start.setRequestProperty("Authorization", "Bearer $token")
            start.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            start.setRequestProperty("X-Upload-Content-Type", mimeType)
            start.setRequestProperty("X-Upload-Content-Length", size.toString())
            start.doOutput = true
            start.outputStream.use { it.write(metadata.toString().toByteArray()) }
            check(start.responseCode in 200..299) { "Drive upload HTTP ${start.responseCode}" }
            requireNotNull(start.getHeaderField("Location"))
        } finally { start.disconnect() }
        val upload = (URL(location).openConnection() as HttpURLConnection)
        return try {
            upload.requestMethod = "PUT"
            upload.connectTimeout = 15_000
            upload.readTimeout = 120_000
            upload.setRequestProperty("Content-Type", mimeType)
            upload.setFixedLengthStreamingMode(size)
            upload.doOutput = true
            context.contentResolver.openInputStream(uri).use { input ->
                requireNotNull(input)
                upload.outputStream.use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        check(total <= size) { "Bestandsgrootte gewijzigd" }
                        output.write(buffer, 0, count)
                    }
                    check(total == size) { "Bestandsgrootte gewijzigd" }
                }
            }
            check(upload.responseCode in 200..299) { "Drive upload HTTP ${upload.responseCode}" }
            JSONObject(upload.inputStream.bufferedReader().use { it.readText() }).getString("id")
        } finally { upload.disconnect() }
    }

    data class DriveListedFile(val id: String, val name: String, val mimeType: String, val sizeBytes: Long?, val modifiedTime: String?, val parents: List<String>)

    /** List files in the Android appstore structure (best-effort) for support to pick/fix links. */
    fun listCatalogFiles(context: Context, token: String, kind: String? = null): List<DriveListedFile> {
        val folder = ensureCatalogFolder(context, token, kind)
        val q = "'$folder' in parents and trashed=false"
        val fields = java.net.URLEncoder.encode("files(id,name,mimeType,size,modifiedTime,parents)", "UTF-8")
        val query = java.net.URLEncoder.encode(q, "UTF-8")
        val json = JSONObject(request("GET", "$API/files?q=$query&fields=$fields&pageSize=100&orderBy=modifiedTime desc", token, null, null))
        val arr = json.optJSONArray("files") ?: JSONArray()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val parentsArr = o.optJSONArray("parents") ?: JSONArray()
            DriveListedFile(
                id = id,
                name = o.optString("name", "(naamloos)"),
                mimeType = o.optString("mimeType", ""),
                sizeBytes = o.optLong("size", -1L).takeIf { it >= 0 },
                modifiedTime = o.optString("modifiedTime").takeIf { it.isNotBlank() },
                parents = (0 until parentsArr.length()).mapNotNull { parentsArr.optString(it) },
            )
        }.filter { !it.mimeType.equals("application/vnd.google-apps.folder", true) }
    }

    /** Shares with one person by e-mail. Google sends them a notification. */
    fun shareWithEmail(token: String, fileId: String, email: String) {
        val body = JSONObject()
            .put("type", "user")
            .put("role", "reader")
            .put("emailAddress", email.trim())
            .toString()
        request(
            "POST",
            "$API/files/$fileId/permissions?sendNotificationEmail=true",
            token,
            body.toByteArray(),
            "application/json",
        )
    }

    /** Anyone with the link can read the file. The UI makes this a deliberate choice. */
    fun createAnyoneLink(token: String, fileId: String): String {
        val body = JSONObject().put("type", "anyone").put("role", "reader").toString()
        request("POST", "$API/files/$fileId/permissions", token, body.toByteArray(), "application/json")
        val file = JSONObject(request("GET", "$API/files/$fileId?fields=webViewLink", token, null, null))
        return file.getString("webViewLink")
    }

    private fun request(
        method: String,
        url: String,
        token: String,
        body: ByteArray?,
        contentType: String?,
    ): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            setRequestProperty("Authorization", "Bearer $token")
            connectTimeout = 15_000
            readTimeout = 60_000
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", contentType)
                outputStream.use { it.write(body) }
            }
        }
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        connection.disconnect()
        if (code !in 200..299) throw DriveException(code, text)
        return text
    }

    private fun randomHex(bytes: Int): String {
        val random = SecureRandom()
        return (1..bytes).joinToString("") { "%02x".format(random.nextInt(256)) }
    }
}

class DriveException(val code: Int, val body: String) : Exception("Drive HTTP $code")
