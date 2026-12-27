package com.digitaldope.support.tv

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Path
import android.media.AudioManager
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.util.Base64
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.content.FileProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import fi.iki.elonen.NanoHTTPD
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.URL
import java.net.URLEncoder
import java.security.KeyPair
import java.util.Collections
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

data class TvReceiverStatus(
    val host: String?,
    val port: Int,
    val webUrl: String?,
    val pairUrl: String?,
    val qrBitmap: Bitmap?,
    val senderVisible: Boolean,
    val pairedDevice: String?,
    val linkedUid: String?,
    val linkedName: String?,
    val installing: Boolean,
    val installingTitle: String?,
    val lastMessage: String?,
    val screenBitmap: Bitmap? = null,
)

class TvReceiverService(private val context: Context) {
    private val prefs = context.getSharedPreferences("dda_tv_receiver", Context.MODE_PRIVATE)
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private var server: ReceiverHttpServer? = null
    private var nsdManager: NsdManager? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var onStatus: ((TvReceiverStatus) -> Unit)? = null

    @Volatile private var port: Int = 0
    @Volatile private var host: String? = null
    @Volatile private var pairingToken: String = newToken()
    @Volatile private var sessionToken: String? = null
    @Volatile private var sessionSecretB64: String? = null
    @Volatile private var pairedDevice: String? = null
    @Volatile private var senderVisible: Boolean = false
    @Volatile private var installing: Boolean = false
    @Volatile private var installingTitle: String? = null
    @Volatile private var screenBitmap: Bitmap? = null
    @Volatile private var screenUpdatedAt: Long = 0L
    @Volatile private var lastMessage: String? = null
    @Volatile private var qrBitmap: Bitmap? = null
    @Volatile private var webUrl: String? = null
    @Volatile private var pairUrl: String? = null

    private val serverKeyPair: KeyPair = TvCrypto.generateKeyPair()
    private val serverPkB64: String = TvCrypto.publicKeyToBase64(serverKeyPair)
    private val seenNonces = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())

    private var linkedUid: String?
        get() = prefs.getString("linkedUid", null)
        set(value) { prefs.edit().putString("linkedUid", value).apply() }
    private var linkedName: String?
        get() = prefs.getString("linkedName", null)
        set(value) { prefs.edit().putString("linkedName", value).apply() }

    private fun persistSession() {
        prefs.edit()
            .putString("sessionToken", sessionToken)
            .putString("sessionSecret", sessionSecretB64)
            .putString("pairedDevice", pairedDevice)
            .apply()
    }

    private fun restoreSession() {
        sessionToken = prefs.getString("sessionToken", null)
        sessionSecretB64 = prefs.getString("sessionSecret", null)
        pairedDevice = prefs.getString("pairedDevice", null)
    }

    fun start(onStatus: (TvReceiverStatus) -> Unit) {
        this.onStatus = onStatus
        executor.execute {
            try {
                restoreSession()
                host = findLocalIp() ?: "127.0.0.1"
                val http = ReceiverHttpServer(0)
                http.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false)
                server = http
                port = http.listeningPort
                webUrl = "http://$host:$port/"
                pairUrl = buildPairUrl()
                qrBitmap = generateQr(pairUrl!!)
                if (sessionToken != null) {
                    lastMessage = "Bestaande koppeling hersteld. Je kunt apps en afstandsbediening gebruiken."
                }
                registerNsd()
                tryDiscoverSenders()
                publish()
            } catch (e: Exception) {
                lastMessage = "Ontvanger starten mislukt: ${e.message}"
                publish()
            }
        }
    }

    fun stop() {
        try { discoveryListener?.let { nsdManager?.stopServiceDiscovery(it) } } catch (_: Exception) {}
        try { registrationListener?.let { nsdManager?.unregisterService(it) } } catch (_: Exception) {}
        try { server?.stop() } catch (_: Exception) {}
        discoveryListener = null
        registrationListener = null
        server = null
        executor.shutdownNow()
    }

    fun unlink() {
        executor.execute {
            linkedUid = null
            linkedName = null
            sessionToken = null
            sessionSecretB64 = null
            pairedDevice = null
            senderVisible = false
            prefs.edit().remove("sessionToken").remove("sessionSecret").remove("pairedDevice").apply()
            pairingToken = newToken()
            pairUrl = buildPairUrl()
            qrBitmap = pairUrl?.let { generateQr(it) }
            lastMessage = "Koppeling verwijderd. Scan QR-code om opnieuw te koppelen."
            publish()
        }
    }

    private fun publish() {
        val freshHost = findLocalIp()
        if (!freshHost.isNullOrBlank() && freshHost != host) {
            host = freshHost
            webUrl = "http://$host:$port/"
            pairUrl = buildPairUrl()
            qrBitmap = pairUrl?.let { generateQr(it) }
        }
        val status = TvReceiverStatus(
            host = host, port = port, webUrl = webUrl, pairUrl = pairUrl, qrBitmap = qrBitmap,
            senderVisible = senderVisible || pairedDevice != null,
            pairedDevice = pairedDevice, linkedUid = linkedUid, linkedName = linkedName,
            installing = installing, installingTitle = installingTitle, lastMessage = lastMessage,
            screenBitmap = screenBitmap,
        )
        mainHandler.post { onStatus?.invoke(status) }
    }

    private fun buildPairUrl(): String {
        val name = URLEncoder.encode(Build.MODEL ?: "Android TV", "UTF-8")
        val luid = linkedUid?.let { URLEncoder.encode(it, "UTF-8") } ?: ""
        val pk = URLEncoder.encode(serverPkB64, "UTF-8")
        return "dda-tv://pair?host=${URLEncoder.encode(host ?: "", "UTF-8")}&port=$port&token=${URLEncoder.encode(pairingToken, "UTF-8")}&linkedUid=$luid&name=$name&v=2&pk=$pk"
    }

    private fun registerNsd() {
        try {
            val nsd = context.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return
            nsdManager = nsd
            val info = NsdServiceInfo().apply {
                serviceName = "DDA-TV-${(Build.MODEL ?: "Receiver").replace(Regex("[^A-Za-z0-9_-]"), "_")}-$port"
                serviceType = "_dda-tv-receiver._tcp."
                setPort(port)
                linkedUid?.let { setAttribute("linkedUid", it) }
                setAttribute("name", Build.MODEL ?: "Android TV")
            }
            val listener = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {}
                override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
                override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {}
                override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
            }
            registrationListener = listener
            nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (_: Exception) {}
    }

    private fun tryDiscoverSenders() {
        try {
            val nsd = nsdManager ?: return
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String) {}
                override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                    if (serviceInfo.serviceType.contains("_dda-sender")) {
                        senderVisible = true
                        publish()
                    }
                }
                override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
                override fun onDiscoveryStopped(serviceType: String) {}
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            }
            discoveryListener = listener
            nsd.discoverServices("_dda-sender._tcp.", NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (_: Exception) {}
    }

    private fun findLocalIp(): String? {
        try {
            val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
            for (intf in interfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                for (addr in Collections.list(intf.inetAddresses)) {
                    if (!addr.isLoopbackAddress && addr is Inet4Address) {
                        val h = addr.hostAddress ?: continue
                        if (h.startsWith("10.") || h.startsWith("192.168.") || h.startsWith("172.")) return h
                    }
                }
            }
            for (intf in interfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                for (addr in Collections.list(intf.inetAddresses)) {
                    if (!addr.isLoopbackAddress && addr is Inet4Address) return addr.hostAddress
                }
            }
        } catch (_: Exception) {}
        try {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            @Suppress("DEPRECATION")
            val ip = wm?.connectionInfo?.ipAddress ?: 0
            if (ip != 0) return String.format("%d.%d.%d.%d", ip and 0xff, ip shr 8 and 0xff, ip shr 16 and 0xff, ip shr 24 and 0xff)
        } catch (_: Exception) {}
        return null
    }

    private fun generateQr(content: String): Bitmap? = try {
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 4,
        )
        val size = 1024
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, hints)
        val bmp = Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(matrix.width * matrix.height)
        var i = 0
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                pixels[i++] = if (matrix[x, y]) Color.BLACK else Color.WHITE
            }
        }
        bmp.setPixels(pixels, 0, matrix.width, 0, 0, matrix.width, matrix.height)
        bmp
    } catch (_: Exception) { null }

    private fun newToken(): String = UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "").take(8)

    private fun authorized(session: String?): Boolean = session != null && sessionToken != null && session == sessionToken

    private inner class ReceiverHttpServer(port: Int) : NanoHTTPD(port) {
        override fun serve(session: IHTTPSession): Response {
            return try {
                when {
                    session.method == Method.OPTIONS -> newFixedLengthResponse(Response.Status.OK, "text/plain", "").apply {
                        addHeader("Access-Control-Allow-Origin", "*")
                        addHeader("Access-Control-Allow-Methods", "GET,POST,OPTIONS")
                        addHeader("Access-Control-Allow-Headers", "Content-Type,X-Session-Token")
                    }
                    session.method == Method.GET && (session.uri == "/" || session.uri == "/pair" || session.uri == "/index.html") -> servePairPage()
                    session.method == Method.GET && session.uri == "/status" -> json(200, JSONObject(mapOf(
                        "ok" to true,
                        "linked" to (linkedUid != null),
                        "linkedUid" to linkedUid,
                        "name" to (Build.MODEL ?: "Android TV"),
                        "paired" to (sessionToken != null),
                        "pairedDevice" to pairedDevice,
                        "installing" to installing,
                        "secure" to true,
                        "pk" to serverPkB64,
                    )))
                    session.method == Method.POST && session.uri == "/pair" -> handlePair(session)
                    session.method == Method.POST && session.uri == "/install/catalog" -> handleInstallCatalog(session)
                    session.method == Method.POST && session.uri == "/install/upload" -> handleInstallUpload(session)
                    session.method == Method.POST && session.uri == "/remote" -> handleRemote(session)
                    session.method == Method.POST && session.uri == "/unlink" -> handleUnlink(session)
                    session.method == Method.POST && session.uri == "/screen" -> handleScreen(session)
                    else -> json(404, JSONObject(mapOf("ok" to false, "error" to "not_found")))
                }
            } catch (e: Exception) {
                json(500, JSONObject(mapOf("ok" to false, "error" to (e.message ?: "error"))))
            }
        }

        private fun servePairPage(): Response {
            val safeWeb = webUrl ?: ""
            val safePair = pairUrl ?: ""
            val linked = linkedUid
            val statusText = when {
                installing -> "Installatie bezig"
                pairedDevice != null -> "Verbonden met ${escape(pairedDevice!!)}"
                linked != null -> "Gekoppeld aan DDA-gebruiker. Wachten op DDA-app."
                else -> "Niet gekoppeld. Open de DDA-app en scan de QR-code op de TV."
            }
            val html = """
                <html><head><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'>
                <title>DDA TV Receiver</title>
                <style>body{font-family:sans-serif;background:#101418;color:#fff;padding:24px} .card{max-width:760px;margin:0 auto;background:#182028;padding:20px;border-radius:12px} a,code{color:#80d8ff} code{word-break:break-all}</style></head>
                <body><div class='card'>
                <h1>DDA TV Receiver</h1>
                <p>Deze ontvanger accepteert alleen installaties en afstandsbediening via de DDA-app, gekoppeld aan dezelfde DDA-gebruiker, op hetzelfde netwerk. Communicatie is beveiligd (versleuteld) wanneer gekoppeld met een actuele DDA-app.</p>
                <p><strong>Status:</strong> $statusText</p>
                <p><strong>Failsafe webadres:</strong> <code>${escape(safeWeb)}</code></p>
                <p><strong>Koppel-link (open/scan in DDA-app):</strong><br><code>${escape(safePair)}</code></p>
                <p>Als de DDA-app de ontvanger niet automatisch vindt: scan de QR-code op de TV met de DDA-app (ingelogd met het juiste account).</p>
                </div></body></html>
            """.trimIndent()
            return newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", html)
        }

        private fun readBody(session: IHTTPSession): String {
            val files = HashMap<String, String>()
            try { session.parseBody(files) } catch (_: Exception) {}
            return files["postData"] ?: ""
        }

        private fun readJson(session: IHTTPSession): JSONObject {
            val body = readBody(session)
            return if (body.isBlank()) JSONObject() else JSONObject(body)
        }

        private fun handlePair(session: IHTTPSession): Response {
            val body = readJson(session)
            val token = body.optString("token")
            val senderUid = body.optString("senderUid")
            val senderName = body.optString("senderName", "DDA-app")
            val senderAccount = body.optString("senderAccount", "")
            val clientPk = body.optString("clientPk").takeIf { it.isNotBlank() }
            if (token != pairingToken) return json(403, JSONObject(mapOf("ok" to false, "error" to "invalid_token")))
            if (senderUid.isBlank()) return json(400, JSONObject(mapOf("ok" to false, "error" to "missing_sender")))
            val currentLinked = linkedUid
            if (currentLinked != null && currentLinked != senderUid) {
                return json(403, JSONObject(mapOf("ok" to false, "error" to "user_mismatch")))
            }
            if (currentLinked == null) {
                linkedUid = senderUid
                linkedName = senderAccount.ifBlank { senderUid }
            } else if (senderAccount.isNotBlank()) {
                linkedName = senderAccount
            }
            sessionToken = newToken()
            sessionSecretB64 = if (clientPk != null) {
                try { TvCrypto.secretToBase64(TvCrypto.deriveSecret(serverKeyPair, clientPk)) } catch (_: Exception) { null }
            } else null
            pairedDevice = senderName
            senderVisible = true
            persistSession()
            lastMessage = "Verbonden met $senderName"
            pairingToken = newToken()
            pairUrl = buildPairUrl()
            qrBitmap = pairUrl?.let { generateQr(it) }
            publish()
            return json(200, JSONObject(mapOf("ok" to true, "sessionToken" to sessionToken, "name" to (Build.MODEL ?: "Android TV"), "linkedUid" to linkedUid, "secure" to (sessionSecretB64 != null))))
        }


        private fun handleScreen(session: IHTTPSession): Response {
            val body = readJson(session)
            if (!authorized(body.optString("sessionToken"))) return json(403, JSONObject(mapOf("ok" to false, "error" to "unauthorized")))
            val senderUid = body.optString("senderUid")
            if (linkedUid != null && senderUid.isNotBlank() && senderUid != linkedUid) return json(403, JSONObject(mapOf("ok" to false, "error" to "user_mismatch")))
            val b64 = body.optString("imageBase64")
            if (b64.isBlank()) return json(400, JSONObject(mapOf("ok" to false, "error" to "missing_image")))
            if (b64.length > 2_000_000) return json(413, JSONObject(mapOf("ok" to false, "error" to "image_too_large")))
            return try {
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return json(400, JSONObject(mapOf("ok" to false, "error" to "bad_image")))
                screenBitmap?.takeIf { !it.isRecycled }?.recycle()
                screenBitmap = bmp
                screenUpdatedAt = System.currentTimeMillis()
                publish()
                json(200, JSONObject(mapOf("ok" to true)))
            } catch (_: Exception) {
                json(400, JSONObject(mapOf("ok" to false, "error" to "bad_image")))
            }
        }
        private fun handleUnlink(session: IHTTPSession): Response {
            val body = readJson(session)
            if (!authorized(body.optString("sessionToken"))) return json(403, JSONObject(mapOf("ok" to false, "error" to "unauthorized")))
            val senderUid = body.optString("senderUid")
            if (linkedUid != null && senderUid.isNotBlank() && senderUid != linkedUid) return json(403, JSONObject(mapOf("ok" to false, "error" to "user_mismatch")))
            this@TvReceiverService.unlink()
            return json(200, JSONObject(mapOf("ok" to true)))
        }

        private fun handleInstallCatalog(session: IHTTPSession): Response {
            val body = readJson(session)
            if (!authorized(body.optString("sessionToken"))) return json(403, JSONObject(mapOf("ok" to false, "error" to "unauthorized")))
            val senderUid = body.optString("senderUid")
            if (linkedUid != null && senderUid.isNotBlank() && senderUid != linkedUid) return json(403, JSONObject(mapOf("ok" to false, "error" to "user_mismatch")))
            val url = body.optString("url")
            val title = body.optString("title", "APK")
            val packageName = body.optString("packageName", "")
            val versionCode = if (body.has("versionCode") && !body.isNull("versionCode")) body.optLong("versionCode") else null
            if (!url.startsWith("https://")) return json(400, JSONObject(mapOf("ok" to false, "error" to "invalid_url")))
            executor.execute {
                installing = true; installingTitle = title; lastMessage = "Downloaden: $title"; publish()
                try {
                    val file = downloadToCache(url, packageName, versionCode)
                    lastMessage = "Bevestig installatie op TV: $title"; publish()
                    launchInstaller(file)
                } catch (e: Exception) {
                    lastMessage = "Installatie mislukt: ${e.message}"
                } finally {
                    installing = false; installingTitle = null; publish()
                }
            }
            return json(202, JSONObject(mapOf("ok" to true, "accepted" to true)))
        }

        private fun handleInstallUpload(session: IHTTPSession): Response {
            val params = session.parms
            val hdr = session.headers
            val sessToken = params["sessionToken"] ?: hdr["x-session-token"] ?: hdr["x-sessiontoken"]
            if (!authorized(sessToken)) return json(403, JSONObject(mapOf("ok" to false, "error" to "unauthorized")))
            val senderUid = params["senderUid"] ?: ""
            if (linkedUid != null && senderUid.isNotBlank() && senderUid != linkedUid) return json(403, JSONObject(mapOf("ok" to false, "error" to "user_mismatch")))
            val title = params["title"] ?: "APK"
            val packageName = params["packageName"] ?: ""
            val versionCode = params["versionCode"]?.toLongOrNull()
            val files = HashMap<String, String>()
            try { session.parseBody(files) } catch (e: Exception) { return json(400, JSONObject(mapOf("ok" to false, "error" to ("upload_parse_failed: " + (e.message ?: ""))))) }
            val tmpPath = files["apk"] ?: files["file"] ?: files.values.firstOrNull()
            if (tmpPath.isNullOrBlank()) return json(400, JSONObject(mapOf("ok" to false, "error" to "missing_file")))
            executor.execute {
                installing = true; installingTitle = title; lastMessage = "APK ontvangen: $title"; publish()
                try {
                    val dir = File(context.cacheDir, "received_apks").apply { mkdirs() }
                    val target = File(dir, "received-${System.currentTimeMillis()}.apk")
                    File(tmpPath).copyTo(target, overwrite = true)
                    val info = context.packageManager.getPackageArchiveInfo(target.absolutePath, 0) ?: throw IllegalArgumentException("Geen geldig APK-bestand")
                    if (packageName.isNotBlank() && info.packageName != packageName) throw IllegalArgumentException("APK hoort bij een andere app")
                    if (versionCode != null && androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(info) != versionCode) {
                        throw IllegalArgumentException("APK-versie komt niet overeen")
                    }
                    lastMessage = "Bevestig installatie op TV: $title"; publish()
                    launchInstaller(target)
                } catch (e: Exception) {
                    lastMessage = "Installatie mislukt: ${e.message}"
                } finally {
                    installing = false; installingTitle = null; publish()
                }
            }
            return json(202, JSONObject(mapOf("ok" to true, "accepted" to true)))
        }

        private fun handleRemote(session: IHTTPSession): Response {
            val body = readJson(session)
            val sid = body.optString("sid")
            if (sid.isBlank() || sid != sessionToken) return json(403, JSONObject(mapOf("ok" to false, "error" to "unauthorized")))
            val secretB64 = sessionSecretB64 ?: return json(403, JSONObject(mapOf("ok" to false, "error" to "secure_session_required")))
            val enc = body.optString("enc")
            if (enc.isBlank()) return json(400, JSONObject(mapOf("ok" to false, "error" to "missing_payload")))
            val inner = try {
                val bytes = TvCrypto.decrypt(TvCrypto.secretFromBase64(secretB64), enc)
                JSONObject(String(bytes, Charsets.UTF_8))
            } catch (_: Exception) {
                return json(403, JSONObject(mapOf("ok" to false, "error" to "decrypt_failed")))
            }
            val senderUid = inner.optString("senderUid")
            if (linkedUid != null && senderUid.isNotBlank() && senderUid != linkedUid) {
                return json(403, JSONObject(mapOf("ok" to false, "error" to "user_mismatch")))
            }
            val ts = inner.optLong("ts", 0L)
            if (ts <= 0L || kotlin.math.abs(System.currentTimeMillis() - ts) > 2 * 60_000L) {
                return json(403, JSONObject(mapOf("ok" to false, "error" to "stale")))
            }
            val nonce = inner.optString("nonce")
            if (nonce.isBlank() || !seenNonces.add(nonce)) {
                return json(403, JSONObject(mapOf("ok" to false, "error" to "replay")))
            }
            if (seenNonces.size > 500) seenNonces.clear()
            val action = inner.optString("action")
            val result = executeRemote(action, inner)
            val resp = JSONObject(mapOf("ok" to result.ok, "message" to result.message))
            return json(if (result.ok) 200 else 400, resp)
        }

        private fun json(code: Int, obj: JSONObject): Response {
            val resp = newFixedLengthResponse(Response.Status.lookup(code) ?: Response.Status.OK, "application/json", obj.toString())
            resp.addHeader("Access-Control-Allow-Origin", "*")
            return resp
        }

        private fun escape(s: String): String = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
    }

    data class CmdResult(val ok: Boolean, val message: String)

    private fun executeRemote(action: String, data: JSONObject): CmdResult {
        return try {
            when (action) {
                "key" -> handleKey(data.optString("key"))
                "text" -> handleText(data.optString("text"))
                "scroll" -> handleScroll(data.optInt("dy", 0), data.optInt("dx", 0))
                "mouse" -> handleMouse(data.optInt("dx", 0), data.optInt("dy", 0))
                "mouse_click" -> handleClick()
                "open_accessibility" -> {
                    val (ok, msg) = AccessibilityOpen.tryOpen(context)
                    if (ok) CmdResult(true, "opened_accessibility")
                    else CmdResult(false, "Kon toegankelijkheidsinstellingen niet openen. ${AccessibilityOpen.adbHint(context)}")
                }
                "air" -> CmdResult(true, "air_ok")
                "launch_app" -> handleLaunchApp(data.optString("app"))
                else -> CmdResult(false, "unknown_action")
            }
        } catch (e: Exception) {
            CmdResult(false, e.message ?: "error")
        }
    }

    private fun handleKey(key: String): CmdResult {
        val acc = TvRemoteAccessibilityService.instance
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        when (key) {
            "VOLUME_UP" -> { am?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI); return CmdResult(true, "volume_up") }
            "VOLUME_DOWN" -> { am?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI); return CmdResult(true, "volume_down") }
            "MUTE" -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI)
                } else {
                    @Suppress("DEPRECATION") am?.setStreamMute(AudioManager.STREAM_MUSIC, !(am.isStreamMute(AudioManager.STREAM_MUSIC)))
                }
                return CmdResult(true, "mute")
            }
            "BACK" -> {
                if (acc?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK) == true) return CmdResult(true, "back")
                if (shellKeyEvent(KeyEvent.KEYCODE_BACK)) return CmdResult(true, "back_shell")
                return CmdResult(false, "Terug-knop vereist toegankelijkheidsservice. Open instellingen op de TV en schakel DDA TV Receiver in, of gebruik ADB.")
            }
            "HOME" -> {
                if (acc?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME) == true) return CmdResult(true, "home")
                return try {
                    context.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    CmdResult(true, "home_intent")
                } catch (_: Exception) {
                    CmdResult(false, "Schakel de toegankelijkheidsservice van DDA TV Receiver in op de TV voor deze actie.")
                }
            }
            "RECENT" -> return if (acc?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS) == true) CmdResult(true, "recent") else CmdResult(false, "Recente apps vereist toegankelijkheidsservice. Schakel DDA TV Receiver in via toegankelijkheidsinstellingen/ADB.")
        }
        val keyCode = when (key) {
            "DPAD_UP" -> KeyEvent.KEYCODE_DPAD_UP
            "DPAD_DOWN" -> KeyEvent.KEYCODE_DPAD_DOWN
            "DPAD_LEFT" -> KeyEvent.KEYCODE_DPAD_LEFT
            "DPAD_RIGHT" -> KeyEvent.KEYCODE_DPAD_RIGHT
            "DPAD_CENTER" -> KeyEvent.KEYCODE_DPAD_CENTER
            "ENTER" -> KeyEvent.KEYCODE_ENTER
            "DEL" -> KeyEvent.KEYCODE_DEL
            "MENU" -> KeyEvent.KEYCODE_MENU
            "ALL_APPS" -> KeyEvent.KEYCODE_ALL_APPS
            "APP_SWITCH" -> KeyEvent.KEYCODE_APP_SWITCH
            "MEDIA_PLAY_PAUSE" -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
            "MEDIA_NEXT" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "MEDIA_PREVIOUS" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "POWER" -> KeyEvent.KEYCODE_POWER
            "MIC" -> KeyEvent.KEYCODE_VOICE_ASSIST
            else -> null
        }
        if (keyCode != null) {
            if (key in setOf("MEDIA_PLAY_PAUSE","MEDIA_NEXT","MEDIA_PREVIOUS")) {
                try {
                    val evDown = KeyEvent(KeyEvent.ACTION_DOWN, keyCode)
                    val evUp = KeyEvent(KeyEvent.ACTION_UP, keyCode)
                    am?.dispatchMediaKeyEvent(evDown)
                    am?.dispatchMediaKeyEvent(evUp)
                    return CmdResult(true, "media_key")
                } catch (_: Exception) {}
            }
            if (key == "POWER") return CmdResult(false, "Power-bediening is apparaat-afhankelijk en vaak niet beschikbaar voor apps.")
            if (key == "MIC") return CmdResult(false, "Microfoon/spraakactie is apparaat-afhankelijk.")
            val ok = acc?.sendKey(keyCode) == true
            if (ok) return CmdResult(true, "key_sent")
            if (shellKeyEvent(keyCode)) return CmdResult(true, "key_shell")
            return if (acc == null) CmdResult(false, "Navigatie/typen in andere apps vereist toegankelijkheidsservice op de TV (of ADB-activatie). Volume/media werken zonder.") else CmdResult(true, "key_best_effort")
        }
        return CmdResult(false, "unsupported_key")
    }

    private fun handleText(text: String): CmdResult {
        if (text.isBlank()) return CmdResult(false, "empty_text")
        val acc = TvRemoteAccessibilityService.instance
        if (acc != null) {
            val ok = acc.inputText(text)
            if (ok) return CmdResult(true, "text_sent")
        }
        // Fallback: copy to clipboard on TV and notify (user can paste if accessible)
        try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("DDA Remote", text))
            mainHandler.post { lastMessage = "Tekst ontvangen (gekopieerd naar klembord op TV): ${text.take(40)}"; publish() }
            return CmdResult(true, "copied_to_clipboard")
        } catch (_: Exception) {}
        return CmdResult(false, "text_failed")
    }

    private fun handleScroll(dy: Int, dx: Int): CmdResult {
        val acc = TvRemoteAccessibilityService.instance ?: return CmdResult(false, "Scrollen/aanraken vereist toegankelijkheidsservice op de TV.")
        val ok = acc.scroll(dy, dx)
        return if (ok) CmdResult(true, "scroll") else CmdResult(true, "scroll_best_effort")
    }

    private fun handleMouse(dx: Int, dy: Int): CmdResult {
        val acc = TvRemoteAccessibilityService.instance ?: return CmdResult(false, "Muis/cursor vereist toegankelijkheidsservice op de TV.")
        val ok = acc.movePointer(dx, dy)
        return if (ok) CmdResult(true, "mouse") else CmdResult(true, "mouse_best_effort")
    }

    private fun shellKeyEvent(code: Int): Boolean = try {
        val p = Runtime.getRuntime().exec(arrayOf("sh", "-c", "input keyevent $code"))
        if (Build.VERSION.SDK_INT >= 26) p.waitFor(1500, TimeUnit.MILLISECONDS) else { Thread.sleep(1500); true }
        p.exitValue() == 0
    } catch (_: Exception) { false }

    private fun handleLaunchApp(app: String): CmdResult {
        val pm = context.packageManager
        val candidates: List<String> = when (app) {
            "netflix" -> listOf("com.netflix.ninja", "com.netflix.mediaclient")
            "youtube" -> listOf("com.google.android.youtube.tv", "com.google.android.youtube")
            "google_play" -> listOf("com.android.vending", "com.google.android.finsky")
            "kpn_tv" -> listOf("nl.kpn.itv.tv", "com.kpn.tv", "nl.kpn.android.tv", "nl.kpn.itv.app", "nl.kpn.app.tv")
            "m3u_iptv" -> listOf("com.m3u.androidApp", "com.gsoftsw.m3uiptv", "ru.iptvremote.android.iptv.pro", "ru.iptvremote.android.iptv", "de.m3u.player", "com.iptv.player", "com.iptv.iptvplayer")
            "live_tv" -> listOf("com.google.android.tv", "com.android.tv", "com.mediatek.wwtv.tvcenter", "com.google.android.tvlauncher")
            else -> emptyList()
        }
        for (pkg in candidates) {
            try {
                val intent = pm.getLeanbackLaunchIntentForPackage(pkg) ?: pm.getLaunchIntentForPackage(pkg)
                if (intent != null) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    return CmdResult(true, "launched:$pkg")
                }
            } catch (_: Exception) {}
        }
        // Generic fallback for M3U/IPTV: find any installed package containing "m3u" or "iptv"
        if (app == "m3u_iptv" || app == "live_tv") {
            try {
                val needles = if (app == "m3u_iptv") listOf("m3u", "iptv") else listOf("livetv", "live.tv", "tv")
                val installed = pm.getInstalledPackages(0)
                val match = installed.firstOrNull { p ->
                    val n = p.packageName.lowercase()
                    needles.any { n.contains(it) } && (pm.getLeanbackLaunchIntentForPackage(p.packageName) ?: pm.getLaunchIntentForPackage(p.packageName)) != null
                }
                if (match != null) {
                    val intent = pm.getLeanbackLaunchIntentForPackage(match.packageName) ?: pm.getLaunchIntentForPackage(match.packageName)
                    if (intent != null) {
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(intent)
                        return CmdResult(true, "launched:${match.packageName}")
                    }
                }
            } catch (_: Exception) {}
        }
        return CmdResult(false, "App niet gevonden op TV: $app")
    }

    private fun handleClick(): CmdResult {
        val acc = TvRemoteAccessibilityService.instance ?: return CmdResult(false, "Klikken vereist toegankelijkheidsservice op de TV.")
        val ok = acc.clickPointer()
        return if (ok) CmdResult(true, "click") else CmdResult(true, "click_best_effort")
    }

    private fun downloadToCache(url: String, expectedPackage: String, expectedVersion: Long?): File {
        val dir = File(context.cacheDir, "received_apks").apply { mkdirs() }
        val target = File(dir, "catalog-${System.currentTimeMillis()}.apk")
        var currentUrl = url
        val uri = android.net.Uri.parse(currentUrl)
        if (uri.host == "drive.google.com" && uri.getQueryParameter("id") != null) {
            currentUrl = "https://drive.usercontent.google.com/download?export=download&confirm=t&id=" + URLEncoder.encode(uri.getQueryParameter("id"), "UTF-8")
        }
        var redirects = 0
        var connection: HttpURLConnection? = null
        try {
            while (true) {
                val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 15000
                    readTimeout = 30000
                }
                connection = conn
                val code = conn.responseCode
                if (code in listOf(301,302,303,307,308)) {
                    if (redirects++ > 8) throw IllegalStateException("Te veel redirects")
                    val loc = conn.getHeaderField("Location") ?: throw IllegalStateException("Redirect zonder locatie")
                    currentUrl = URL(URL(currentUrl), loc).toString()
                    conn.disconnect()
                    continue
                }
                if (code != 200) throw IllegalStateException("HTTP $code")
                val ct = conn.contentType.orEmpty()
                if (ct.contains("text/html", true)) throw IllegalStateException("Downloadbron geeft een webpagina terug")
                conn.inputStream.use { input -> FileOutputStream(target).use { output -> input.copyTo(output) } }
                break
            }
        } finally { connection?.disconnect() }
        val info = context.packageManager.getPackageArchiveInfo(target.absolutePath, 0) ?: throw IllegalArgumentException("Geen geldig APK-bestand")
        if (expectedPackage.isNotBlank() && info.packageName != expectedPackage) throw IllegalArgumentException("APK hoort bij een andere app")
        if (expectedVersion != null && androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(info) != expectedVersion) throw IllegalArgumentException("APK-versie komt niet overeen")
        return target
    }

    private fun launchInstaller(file: File) {
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            lastMessage = "Installatie openen mislukt: ${e.message}"
            publish()
        }
    }
}

class TvRemoteAccessibilityService : AccessibilityService() {
    companion object {
        @Volatile var instance: TvRemoteAccessibilityService? = null
    }

    private var pointerX = 540f
    private var pointerY = 960f

    override fun onServiceConnected() {
        instance = this
    }

    override fun onAccessibilityEvent(event: android.view.accessibility.AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun sendKey(keyCode: Int): Boolean {
        // AccessibilityService cannot inject key events directly; try to map common keys to actions/focus moves
        val root = rootInActiveWindow ?: return false
        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> moveFocus(android.view.View.FOCUS_UP) || scrollNode(root, -1)
            KeyEvent.KEYCODE_DPAD_DOWN -> moveFocus(android.view.View.FOCUS_DOWN) || scrollNode(root, 1)
            KeyEvent.KEYCODE_DPAD_LEFT -> moveFocus(android.view.View.FOCUS_LEFT)
            KeyEvent.KEYCODE_DPAD_RIGHT -> moveFocus(android.view.View.FOCUS_RIGHT)
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> clickFocused(root)
            KeyEvent.KEYCODE_DEL -> deleteInFocused(root)
            KeyEvent.KEYCODE_MENU -> performGlobalAction(GLOBAL_ACTION_KEYCODE_HEADSETHOOK) || false
            else -> false
        }
    }

    private fun moveFocus(direction: Int): Boolean {
        val root = rootInActiveWindow ?: return false
        val focused = findFocused(root) ?: root
        return focused.performAction(when (direction) {
            android.view.View.FOCUS_UP -> AccessibilityNodeInfo.ACTION_FOCUS
            else -> AccessibilityNodeInfo.ACTION_FOCUS
        }).let { false } // focus move not directly supported; fall through
            .let { _ ->
                // try directional focus via accessibility traversal not exposed; return false to indicate best-effort
                false
            }
    }

    private fun findFocused(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isFocused) return node
        for (i in 0 until node.childCount) {
            val c = node.getChild(i) ?: continue
            val f = findFocused(c)
            if (f != null) return f
        }
        return null
    }

    private fun clickFocused(root: AccessibilityNodeInfo): Boolean {
        val focused = findFocused(root) ?: findClickable(root) ?: return false
        return focused.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    private fun findClickable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isClickable) return node
        for (i in 0 until node.childCount) {
            val c = node.getChild(i) ?: continue
            val f = findClickable(c)
            if (f != null) return f
        }
        return null
    }

    private fun scrollNode(node: AccessibilityNodeInfo, direction: Int): Boolean {
        if (node.isScrollable) {
            val action = if (direction < 0) AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD else AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            if (node.performAction(action)) return true
        }
        for (i in 0 until node.childCount) {
            val c = node.getChild(i) ?: continue
            if (scrollNode(c, direction)) return true
        }
        return false
    }

    private fun deleteInFocused(root: AccessibilityNodeInfo): Boolean {
        val focused = findFocused(root) ?: return false
        val text = focused.text?.toString() ?: return false
        if (text.isEmpty()) return true
        // Prefer deleting selection/last char via set text (best-effort across apps).
        val newText = text.dropLast(1)
        val set = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, newText) }
        return focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, set)
    }

    fun inputText(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = findFocused(root) ?: findEditable(root) ?: return false
        val existing = target.text?.toString().orEmpty()
        val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, existing + text) }
        if (target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) return true
        // Fallback: paste
        try {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("DDA Remote", text))
            return target.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        } catch (_: Exception) {}
        return false
    }

    private fun findEditable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isEditable) return node
        for (i in 0 until node.childCount) {
            val c = node.getChild(i) ?: continue
            val f = findEditable(c)
            if (f != null) return f
        }
        return null
    }

    fun scroll(dy: Int, dx: Int): Boolean {
        val root = rootInActiveWindow ?: return false
        val dir = if (dy < 0 || dx < 0) -1 else 1
        if (scrollNode(root, dir)) return true
        // gesture fallback
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val dm = resources.displayMetrics
            val cx = dm.widthPixels / 2f
            val cy = dm.heightPixels / 2f
            val dist = 300f * (if (dir < 0) -1 else 1)
            val path = Path().apply { moveTo(cx, cy); lineTo(cx, cy - dist) }
            val stroke = GestureDescription.StrokeDescription(path, 0, 200)
            val gesture = GestureDescription.Builder().addStroke(stroke).build()
            return dispatchGesture(gesture, null, null)
        }
        return false
    }

    fun movePointer(dx: Int, dy: Int): Boolean {
        val dm = resources.displayMetrics
        pointerX = (pointerX + dx).coerceIn(0f, dm.widthPixels.toFloat() - 1f)
        pointerY = (pointerY + dy).coerceIn(0f, dm.heightPixels.toFloat() - 1f)
        // no visible cursor without overlay; return true as state updated for click
        return true
    }

    fun clickPointer(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        val path = Path().apply { moveTo(pointerX, pointerY) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 50)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }
}
