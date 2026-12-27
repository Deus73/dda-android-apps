package com.digitaldope.support.tvremote

import android.content.Context
import com.digitaldope.support.diagnostics.CrashReporter
import android.net.Uri
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.DataOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

data class TvReceiverDevice(
    val name: String,
    val host: String,
    val port: Int,
    val linkedUid: String?,
)

data class TvPairInfo(
    val host: String,
    val port: Int,
    val token: String,
    val linkedUid: String?,
    val name: String?,
    val serverPk: String?,
)

data class TvSession(
    val host: String,
    val port: Int,
    val sessionToken: String,
    val name: String,
    val secret: String?, // base64 AES key for v2 secure channel
)

enum class TvConnectionState { CONNECTED, PAIRED_OFFLINE, NOT_PAIRED, CHECKING }

data class TvConnectionStatus(
    val state: TvConnectionState,
    val message: String,
    val host: String? = null,
    val port: Int? = null,
)

object TvRemote {
    private val prefsName = "dda_tv_sender"

    fun parsePairUri(uri: Uri): TvPairInfo? {
        if (uri.scheme != "dda-tv" || uri.host != "pair") return null
        val host = uri.getQueryParameter("host")?.takeIf { it.isNotBlank() } ?: return null
        val port = uri.getQueryParameter("port")?.toIntOrNull() ?: return null
        val token = uri.getQueryParameter("token")?.takeIf { it.isNotBlank() } ?: return null
        return TvPairInfo(
            host = host,
            port = port,
            token = token,
            linkedUid = uri.getQueryParameter("linkedUid")?.takeIf { it.isNotBlank() && it != "null" },
            name = uri.getQueryParameter("name"),
            serverPk = uri.getQueryParameter("pk")?.takeIf { it.isNotBlank() },
        )
    }

    fun parsePairLink(text: String): TvPairInfo? {
        val trimmed = text.trim()
        val idx = trimmed.indexOf("dda-tv://pair")
        val link = if (idx >= 0) trimmed.substring(idx).trim().trimEnd(')', ']', '>', '"', '\'', '.', ',') else trimmed
        return runCatching { parsePairUri(Uri.parse(link)) }.getOrNull()
    }

    /** Fetches the TV receiver's pair page and extracts the dda-tv://pair link (contains current token + server key). */
    suspend fun fetchPairInfoFromWebAddress(address: String): TvPairInfo = withContext(Dispatchers.IO) {
        var urlStr = address.trim()
        if (urlStr.isBlank()) throw IllegalStateException("Voer het TV-adres in (bijv. http://192.168.1.50:8080).")
        if (!urlStr.startsWith("http://") && !urlStr.startsWith("https://")) urlStr = "http://$urlStr"
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 8000
            requestMethod = "GET"
            instanceFollowRedirects = true
        }
        try {
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("TV-ontvanger niet bereikbaar (HTTP $code).")
            val decoded = body.replace("&amp;", "&")
            val match = Regex("""dda-tv://pair\?[^\s<"'`]+""").find(decoded)?.value
                ?: throw IllegalStateException("Geen koppel-link gevonden op dit adres. Controleer of dit de DDA TV Receiver is.")
            parsePairLink(match) ?: throw IllegalStateException("Koppel-link van TV is ongeldig.")
        } finally {
            conn.disconnect()
        }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    fun saveSession(context: Context, receiverKey: String, session: TvSession) {
        val e = prefs(context).edit()
            .putString("host_$receiverKey", session.host)
            .putInt("port_$receiverKey", session.port)
            .putString("token_$receiverKey", session.sessionToken)
            .putString("name_$receiverKey", session.name)
            .putString("last_receiver", receiverKey)
        if (session.secret != null) e.putString("secret_$receiverKey", session.secret) else e.remove("secret_$receiverKey")
        e.apply()
    }

    fun loadLastSession(context: Context): TvSession? {
        val key = prefs(context).getString("last_receiver", null) ?: return null
        return loadSession(context, key)
    }

    fun loadSession(context: Context, receiverKey: String): TvSession? {
        val p = prefs(context)
        val host = p.getString("host_$receiverKey", null) ?: return null
        val port = p.getInt("port_$receiverKey", 0)
        val token = p.getString("token_$receiverKey", null) ?: return null
        if (port <= 0) return null
        return TvSession(host, port, token, p.getString("name_$receiverKey", null) ?: "Android TV", p.getString("secret_$receiverKey", null))
    }

    fun clearSession(context: Context, receiverKey: String) {
        prefs(context).edit()
            .remove("host_$receiverKey").remove("port_$receiverKey")
            .remove("token_$receiverKey").remove("name_$receiverKey")
            .remove("secret_$receiverKey")
            .apply()
    }

    private fun receiverKey(host: String, port: Int) = "$host:$port"

    suspend fun discover(context: Context, timeoutMs: Long = 4000): List<TvReceiverDevice> = withContext(Dispatchers.IO) {
        val nsd = context.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return@withContext emptyList()
        val found = CopyOnWriteArrayList<TvReceiverDevice>()
        val seen = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {}
            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                try {
                    nsd.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
                        override fun onServiceResolved(info: NsdServiceInfo) {
                            val h = info.host?.hostAddress ?: return
                            val p = info.port
                            val key = "$h:$p"
                            if (!seen.add(key)) return
                            val attrs = try { info.attributes } catch (_: Throwable) { emptyMap<String, ByteArray>() }
                            val linked = attrs["linkedUid"]?.toString(Charsets.UTF_8)
                            val name = attrs["name"]?.toString(Charsets.UTF_8) ?: info.serviceName ?: "Android TV"
                            found += TvReceiverDevice(name, h, p, linked?.takeIf { it.isNotBlank() })
                        }
                    })
                } catch (_: Exception) {}
            }
            override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
        }
        try {
            nsd.discoverServices("_dda-tv-receiver._tcp.", NsdManager.PROTOCOL_DNS_SD, listener)
            Thread.sleep(timeoutMs)
        } catch (_: Exception) {
        } finally {
            try { nsd.stopServiceDiscovery(listener) } catch (_: Exception) {}
        }
        found.toList()
    }

    internal fun currentUserInfo(): Pair<String, String> {
        val u = FirebaseAuth.getInstance().currentUser ?: throw IllegalStateException("Niet ingelogd")
        val uid = u.uid
        val name = u.email ?: uid
        return uid to name
    }

    suspend fun pair(context: Context, info: TvPairInfo): TvSession = withContext(Dispatchers.IO) {
        val (uid, account) = currentUserInfo()
        if (!info.linkedUid.isNullOrBlank() && info.linkedUid != uid) {
            throw IllegalStateException("Deze TV-ontvanger is gekoppeld aan een andere DDA-gebruiker.")
        }
        val body = JSONObject().apply {
            put("token", info.token)
            put("senderUid", uid)
            put("senderName", android.os.Build.MODEL ?: "DDA-app")
            put("senderAccount", account)
            put("v", 2)
        }
        var secretB64: String? = null
        if (!info.serverPk.isNullOrBlank()) {
            try {
                val kp = TvCrypto.generateKeyPair()
                body.put("clientPk", TvCrypto.publicKeyToBase64(kp))
                secretB64 = TvCrypto.secretToBase64(TvCrypto.deriveSecret(kp, info.serverPk))
            } catch (_: Exception) { /* fall back to token-only */ }
        }
        val resp = postJson("http://${info.host}:${info.port}/pair", body, null)
        if (!resp.optBoolean("ok")) throw IllegalStateException(resp.optString("error", "Koppelen mislukt"))
        val sessionToken = resp.optString("sessionToken")
        if (sessionToken.isBlank()) throw IllegalStateException("Geen sessie ontvangen")
        val session = TvSession(info.host, info.port, sessionToken, resp.optString("name", info.name ?: "Android TV"), secretB64)
        saveSession(context, receiverKey(info.host, info.port), session)
        session
    }

    suspend fun unpair(context: Context): Boolean = withContext(Dispatchers.IO) {
        val session = loadLastSession(context) ?: return@withContext false
        val key = receiverKey(session.host, session.port)
        val (uid, _) = currentUserInfo()
        val remoteOk = runCatching {
            val body = JSONObject().apply {
                put("sessionToken", session.sessionToken)
                put("senderUid", uid)
            }
            val resp = postJson("http://${session.host}:${session.port}/unlink", body, session.sessionToken)
            resp.optBoolean("ok")
        }.getOrDefault(false)
        clearSession(context, key)
        // Also clear last_receiver if it pointed to this session
        val p = prefs(context)
        if (p.getString("last_receiver", null) == key) p.edit().remove("last_receiver").apply()
        remoteOk
    }

    suspend fun sendCatalogApp(context: Context, session: TvSession, title: String, url: String, packageName: String?, versionCode: Long?): JSONObject = withContext(Dispatchers.IO) {
        val (uid, _) = currentUserInfo()
        val body = JSONObject().apply {
            put("sessionToken", session.sessionToken)
            put("senderUid", uid)
            put("title", title)
            put("url", url)
            if (!packageName.isNullOrBlank()) put("packageName", packageName)
            if (versionCode != null) put("versionCode", versionCode)
        }
        val resp = postJson("http://${session.host}:${session.port}/install/catalog", body, session.sessionToken)
        if (!resp.optBoolean("ok")) throw IllegalStateException(resp.optString("error", "Verzenden mislukt"))
        resp
    }

    suspend fun sendApkFile(context: Context, session: TvSession, uri: Uri, title: String, packageName: String?, versionCode: Long?, onProgress: (Int) -> Unit = {}): JSONObject = withContext(Dispatchers.IO) {
        val (uid, _) = currentUserInfo()
        val boundary = "----DDA" + UUID.randomUUID().toString().replace("-", "")
        val url = URL("http://${session.host}:${session.port}/install/upload?sessionToken=${URLEncoder.encode(session.sessionToken, "UTF-8")}&senderUid=${URLEncoder.encode(uid, "UTF-8")}&title=${URLEncoder.encode(title, "UTF-8")}&packageName=${URLEncoder.encode(packageName ?: "", "UTF-8")}&versionCode=${URLEncoder.encode(versionCode?.toString() ?: "", "UTF-8")}")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15000
            readTimeout = 120000
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            setRequestProperty("X-Session-Token", session.sessionToken)
        }
        try {
            val resolver = context.contentResolver
            val total = resolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
            DataOutputStream(conn.outputStream).use { out ->
                fun field(name: String, value: String) {
                    out.writeBytes("--$boundary\r\n")
                    out.writeBytes("Content-Disposition: form-data; name=\"$name\"\r\n\r\n")
                    out.writeBytes(value)
                    out.writeBytes("\r\n")
                }
                field("sessionToken", session.sessionToken)
                field("senderUid", uid)
                field("title", title)
                field("packageName", packageName ?: "")
                field("versionCode", versionCode?.toString() ?: "")
                out.writeBytes("--$boundary\r\n")
                out.writeBytes("Content-Disposition: form-data; name=\"apk\"; filename=\"app.apk\"\r\n")
                out.writeBytes("Content-Type: application/vnd.android.package-archive\r\n\r\n")
                resolver.openInputStream(uri)?.use { input ->
                    val buf = ByteArray(64 * 1024)
                    var sent = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        sent += n
                        if (total > 0) onProgress((sent * 100 / total).toInt().coerceIn(0, 100))
                    }
                } ?: throw IllegalStateException("Bestand lezen mislukt")
                out.writeBytes("\r\n--$boundary--\r\n")
                out.flush()
            }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            val resp = if (text.isNotBlank()) JSONObject(text) else JSONObject()
            if (code !in 200..299 || !resp.optBoolean("ok")) throw IllegalStateException(resp.optString("error", "HTTP $code"))
            resp
        } finally {
            conn.disconnect()
        }
    }

    private fun getJson(urlStr: String, sessionToken: String? = null): JSONObject {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 4000
            readTimeout = 6000
            if (!sessionToken.isNullOrBlank()) setRequestProperty("X-Session-Token", sessionToken)
        }
        try {
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            return if (text.isNotBlank()) JSONObject(text) else JSONObject(mapOf("ok" to (code in 200..299)))
        } finally {
            conn.disconnect()
        }
    }

    suspend fun checkConnection(context: Context): TvConnectionStatus = withContext(Dispatchers.IO) {
        val session = loadLastSession(context) ?: return@withContext TvConnectionStatus(TvConnectionState.NOT_PAIRED, "Geen gekoppelde Android TV.")
        try {
            val resp = getJson("http://${session.host}:${session.port}/status", session.sessionToken)
            if (resp.optBoolean("ok")) {
                TvConnectionStatus(TvConnectionState.CONNECTED, "Verbonden met ${session.name}.", session.host, session.port)
            } else {
                TvConnectionStatus(TvConnectionState.PAIRED_OFFLINE, "TV bereikbaar, maar status onbekend.", session.host, session.port)
            }
        } catch (_: Exception) {
            // Best-effort rediscover: if TV IP changed, find receiver on LAN.
            val discovered = runCatching { discover(context, 2500) }.getOrDefault(emptyList())
            val match = discovered.firstOrNull { it.host == session.host && it.port == session.port }
                ?: discovered.firstOrNull()
            if (match != null) {
                TvConnectionStatus(TvConnectionState.PAIRED_OFFLINE, "TV niet bereikbaar op opgeslagen adres. Ontvanger gevonden op ${match.host}:${match.port}.", match.host, match.port)
            } else {
                TvConnectionStatus(TvConnectionState.PAIRED_OFFLINE, "Geen verbinding met ${session.name} (${session.host}:${session.port}).", session.host, session.port)
            }
        }
    }

    private suspend fun tryReconnect(context: Context, session: TvSession): TvSession? = withContext(Dispatchers.IO) {
        // Try saved address first.
        runCatching { getJson("http://${session.host}:${session.port}/status", session.sessionToken) }.onSuccess { if (it.optBoolean("ok")) return@withContext session }
        // Try rediscovery on LAN; if found at different address, update host/port but keep session token.
        val found = runCatching { discover(context, 2500) }.getOrDefault(emptyList())
        val candidate = found.firstOrNull { it.host == session.host && it.port == session.port } ?: found.firstOrNull() ?: return@withContext null
        val ok = runCatching { getJson("http://${candidate.host}:${candidate.port}/status", session.sessionToken).optBoolean("ok") }.getOrDefault(false)
        if (!ok) return@withContext null
        val updated = session.copy(host = candidate.host, port = candidate.port, name = candidate.name.ifBlank { session.name })
        saveSession(context, receiverKey(updated.host, updated.port), updated)
        updated
    }

    suspend fun sendRemoteCommand(context: Context, action: String, data: Map<String, Any?> = emptyMap()): Result<JSONObject> = withContext(Dispatchers.IO) {
        runCatching {
            var session = loadLastSession(context) ?: throw IllegalStateException("Geen gekoppelde Android TV. Koppel eerst via ‘Android TV koppelen’ in Apps.")
            val secret = session.secret ?: throw IllegalStateException("Deze TV-koppeling ondersteunt geen beveiligde afstandsbediening. Koppel de TV opnieuw (update DDA TV Receiver op de TV indien nodig).")
            val (uid, _) = currentUserInfo()
            suspend fun doSend(s: TvSession): JSONObject {
                val inner = JSONObject().apply {
                    put("action", action)
                    put("senderUid", uid)
                    put("ts", System.currentTimeMillis())
                    put("nonce", UUID.randomUUID().toString())
                    for ((k, v) in data) put(k, v)
                }
                val enc = TvCrypto.encrypt(TvCrypto.secretFromBase64(secret), inner.toString().toByteArray(Charsets.UTF_8))
                val body = JSONObject().apply {
                    put("v", 2)
                    put("sid", s.sessionToken)
                    put("enc", enc)
                }
                val resp = postJson("http://${s.host}:${s.port}/remote", body, s.sessionToken)
                if (!resp.optBoolean("ok")) {
                    val err = resp.optString("error", "Commando mislukt")
                    if (err == "unauthorized" || err == "session_expired" || err == "decrypt_failed") {
                        clearSession(context, receiverKey(s.host, s.port))
                        throw IllegalStateException("Sessie ongeldig of verlopen. Koppel de TV opnieuw.")
                    }
                    throw IllegalStateException(err)
                }
                return resp
            }
            try {
                val resp = doSend(session)
                TvRemoteLog.log(context, action, true)
                resp
            } catch (e: Exception) {
                val msg = e.message.orEmpty()
                val authError = msg.contains("Sessie ongeldig") || msg.contains("opnieuw")
                if (authError) {
                    TvRemoteLog.log(context, action, false, "auth")
                    throw e
                }
                val reconnected = tryReconnect(context, session)
                if (reconnected != null) {
                    session = reconnected
                    val resp = doSend(session)
                    TvRemoteLog.log(context, action, true, "reconnected")
                    resp
                } else {
                    TvRemoteLog.log(context, action, false, "failed")
                    CrashReporter.reportFlow(context, "tv_remote", e, "action=$action")
                    throw e
                }
            }
        }
    }

    private fun postJson(urlStr: String, body: JSONObject, sessionToken: String?): JSONObject {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 10000
            readTimeout = 30000
            setRequestProperty("Content-Type", "application/json")
            if (!sessionToken.isNullOrBlank()) setRequestProperty("X-Session-Token", sessionToken)
        }
        try {
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            return if (text.isNotBlank()) JSONObject(text) else JSONObject(mapOf("ok" to (code in 200..299)))
        } finally {
            conn.disconnect()
        }
    }
}
