package com.digitaldope.support.ui

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.digitaldope.support.i18n.tr
import com.digitaldope.support.i18n.trf
import com.digitaldope.support.tvremote.TvPairInfo
import com.digitaldope.support.tvremote.TvReceiverDevice
import com.digitaldope.support.tvremote.TvRemote
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.URL
import java.util.Collections

@Composable
internal fun rememberTvPairDialog(onMessage: (String) -> Unit = {}): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var show by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var discovered by remember { mutableStateOf<List<TvReceiverDevice>>(emptyList()) }
    var analysis by remember { mutableStateOf<String?>(null) }
    var lastSessionName by remember { mutableStateOf(TvRemote.loadLastSession(context)?.name) }

    fun reset() {
        if (busy) return
        show = false
        input = ""
        status = null
        error = null
        discovered = emptyList()
        analysis = null
        lastSessionName = TvRemote.loadLastSession(context)?.name
    }

    fun doPair(info: TvPairInfo) {
        scope.launch {
            busy = true; error = null; status = tr("Koppelen met Android TV…")
            val result = withContext(Dispatchers.IO) { runCatching { TvRemote.pair(context, info) } }
            result.onSuccess { session ->
                val msg = trf("Gekoppeld met %s. Je kunt nu apps naar deze TV sturen.", session.name)
                status = msg
                lastSessionName = session.name
                onMessage(msg)
            }.onFailure { e ->
                val msg = when {
                    e.message?.contains("failed to connect", true) == true || e.message?.contains("Unable to resolve host", true) == true || e.message?.contains("unreachable", true) == true || e.message?.contains("timeout", true) == true || e.message?.contains("Connection refused", true) == true ->
                        tr("TV-ontvanger niet bereikbaar. Controleer of de TV-app open is en of telefoon en TV op hetzelfde netwerk zitten.")
                    e.message?.contains("CLEARTEXT", true) == true ->
                        tr("Verbinding geblokkeerd (onbeveiligd verkeer). Update de DDA-app en probeer opnieuw.")
                    e.message?.contains("user_mismatch", true) == true ->
                        tr("Deze TV-ontvanger is gekoppeld aan een andere DDA-gebruiker.")
                    else -> e.message ?: tr("Koppelen met Android TV mislukt.")
                }
                error = msg
                status = null
                onMessage(msg)
            }
            busy = false
        }
    }

    fun handlePairText(text: String) {
        val t = text.trim()
        if (t.isBlank()) { error = tr("Geen geldige QR-code/koppelgegevens gevonden."); return }
        input = t
        scope.launch {
            busy = true; error = null; status = tr("Koppelgegevens verwerken…")
            try {
                val info = withContext(Dispatchers.IO) {
                    TvRemote.parsePairLink(t) ?: TvRemote.fetchPairInfoFromWebAddress(t)
                }
                status = tr("Koppelen met Android TV…")
                doPair(info)
            } catch (e: Exception) {
                error = e.message ?: tr("Koppelen mislukt.")
                status = null
                onMessage(error!!)
                busy = false
            }
        }
    }

    val qrLauncher = rememberLauncherForActivityResult(ScanContract()) { result ->
        val contents = result.contents
        if (!contents.isNullOrBlank()) {
            handlePairText(contents)
        }
    }

    fun pairFromInput() {
        val text = input.trim()
        if (text.isBlank()) { error = tr("Voer een koppel-link of TV-adres in."); return }
        scope.launch {
            busy = true; error = null; status = tr("TV-ontvanger zoeken…")
            try {
                val info = withContext(Dispatchers.IO) {
                    TvRemote.parsePairLink(text) ?: TvRemote.fetchPairInfoFromWebAddress(text)
                }
                status = tr("Koppelen met Android TV…")
                doPair(info)
            } catch (e: Exception) {
                val msg = when {
                    e.message?.contains("failed to connect", true) == true || e.message?.contains("Unable to resolve host", true) == true || e.message?.contains("timeout", true) == true || e.message?.contains("niet bereikbaar", true) == true || e.message?.contains("unreachable", true) == true ->
                        tr("TV-ontvanger niet bereikbaar. Controleer of de TV-app open is en of telefoon en TV op hetzelfde netwerk zitten.")
                    else -> e.message ?: tr("Koppelen mislukt.")
                }
                error = msg
                status = null
                onMessage(msg)
                busy = false
            }
        }
    }

    fun discover() {
        scope.launch {
            busy = true; error = null; status = tr("Zoeken naar DDA TV Receiver op het netwerk…")
            discovered = withContext(Dispatchers.IO) { runCatching { TvRemote.discover(context, 4000) }.getOrDefault(emptyList()) }
            busy = false
            status = if (discovered.isEmpty()) tr("Geen DDA TV Receiver gevonden op dit netwerk.") else trf("%d ontvanger(s) gevonden.", discovered.size)
        }
    }

    fun pairDiscovered(device: TvReceiverDevice) {
        input = "http://${device.host}:${device.port}/"
        scope.launch {
            busy = true; error = null; status = tr("Koppelgegevens ophalen van TV…")
            try {
                val info = withContext(Dispatchers.IO) { TvRemote.fetchPairInfoFromWebAddress("http://${device.host}:${device.port}/") }
                doPair(info)
            } catch (e: Exception) {
                error = e.message ?: tr("Koppelen mislukt.")
                status = null
                busy = false
            }
        }
    }

    fun openWifiSettings() {
        val intents = listOfNotNull(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY) else null,
            Intent(Settings.ACTION_WIFI_SETTINGS),
            Intent(Settings.ACTION_WIRELESS_SETTINGS),
            Intent(Settings.ACTION_SETTINGS),
        )
        for (i in intents) {
            try { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (_: Exception) {}
        }
    }

    fun runAnalysis() {
        scope.launch {
            busy = true; error = null; status = tr("Netwerkanalyse uitvoeren…"); analysis = null
            val report = withContext(Dispatchers.IO) { buildNetworkAnalysis(context, input.trim(), discovered) }
            analysis = report
            status = tr("Netwerkanalyse voltooid.")
            busy = false
        }
    }

    fun unpair() {
        scope.launch {
            busy = true; error = null; status = tr("TV loskoppelen…")
            val remoteOk = withContext(Dispatchers.IO) { runCatching { TvRemote.unpair(context) }.getOrDefault(false) }
            lastSessionName = TvRemote.loadLastSession(context)?.name
            busy = false
            status = if (remoteOk) tr("TV losgekoppeld op dit apparaat en op de TV.") else tr("Lokale koppeling verwijderd. Als de TV bereikbaar was, is die ook losgekoppeld; anders herstart/open de TV-ontvanger om zeker te zijn.")
            onMessage(status!!)
        }
    }

    LaunchedEffect(show) {
        if (show) {
            lastSessionName = TvRemote.loadLastSession(context)?.name
            if (discovered.isEmpty() && !busy) {
                discovered = withContext(Dispatchers.IO) { runCatching { TvRemote.discover(context, 5000) }.getOrDefault(emptyList()) }
            }
        }
    }

    if (show) {
        AlertDialog(
            onDismissRequest = { reset() },
            title = { Text(tr("Android TV koppelen")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("Koppel de DDA TV Receiver (zelfde netwerk, ingelogd als dezelfde DDA-gebruiker). Scan de QR-code op de TV, zoek op het netwerk, of voer het TV-webadres/koppel-link in."), style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        label = { Text(tr("TV-adres of koppel-link")) },
                        placeholder = { Text("http://192.168.x.x:poort  of  dda-tv://pair?...") },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { pairFromInput() }, enabled = !busy, modifier = Modifier.weight(1f)) { Text(tr("Koppelen")) }
                        OutlinedButton(onClick = { discover() }, enabled = !busy, modifier = Modifier.weight(1f)) { Text(tr("Zoek op netwerk")) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            val opts = ScanOptions().apply {
                                setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                                setPrompt("Scan de QR-code op de DDA TV Receiver")
                                setBeepEnabled(false)
                                setOrientationLocked(true)
                                setCaptureActivity(com.journeyapps.barcodescanner.CaptureActivity::class.java)
                            }
                            qrLauncher.launch(opts)
                        }, enabled = !busy, modifier = Modifier.weight(1f)) { Text(tr("Scan QR-code")) }
                        OutlinedButton(onClick = { runAnalysis() }, enabled = !busy, modifier = Modifier.weight(1f)) { Text(tr("Netwerkanalyse")) }
                    }
                    if (!lastSessionName.isNullOrBlank()) {
                        HorizontalDivider()
                        Text(trf("Huidige koppeling: %s", lastSessionName!!), style = MaterialTheme.typography.bodySmall)
                        OutlinedButton(onClick = { unpair() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(tr("Ontkoppelen")) }
                    }
                    if (discovered.isNotEmpty()) {
                        Text(tr("Gevonden ontvangers:"), style = MaterialTheme.typography.titleSmall)
                        discovered.forEach { d ->
                            OutlinedButton(onClick = { pairDiscovered(d) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                                Text("${d.name} — ${d.host}:${d.port}" + (if (!d.linkedUid.isNullOrBlank()) " (" + tr("gekoppeld") + ")" else ""))
                            }
                        }
                    }
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    status?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall) }
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    if (analysis != null) {
                        HorizontalDivider()
                        Text(tr("Netwerkanalyse"), style = MaterialTheme.typography.titleSmall)
                        Text(analysis!!, style = MaterialTheme.typography.bodySmall)
                        OutlinedButton(onClick = { openWifiSettings() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                            Text(tr("Open wifi-/netwerkinstellingen"))
                        }
                        Text(tr("Let op: de app kan instellingen openen en problemen analyseren, maar kan je netwerk/WiFi niet automatisch wijzigen."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { reset() }) { Text(tr("Sluiten")) } },
        )
    }

    return { if (!show) { input = ""; status = null; error = null; discovered = emptyList(); analysis = null }; show = true }
}

private suspend fun buildNetworkAnalysis(context: Context, input: String, knownDiscovered: List<TvReceiverDevice>): String = withContext(Dispatchers.IO) {
    val lines = mutableListOf<String>()
    fun add(s: String) { lines += s }

    // Connectivity
    try {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val active = cm?.activeNetwork
        val caps = active?.let { cm.getNetworkCapabilities(it) }
        val hasInternet = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val validated = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true else null
        val wifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val cellular = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
        val ethernet = caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
        add("Netwerk actief: ${active != null}")
        add("Type: " + when { wifi -> "WiFi"; ethernet -> "Ethernet"; cellular -> "Mobiel"; active != null -> "Anders"; else -> "Geen" })
        add("Internet-capability: $hasInternet" + (if (validated != null) ", gevalideerd: $validated" else ""))
        if (cellular && !wifi) add("⚠ Telefoon gebruikt mobiel netwerk. TV-ontvanger werkt alleen op hetzelfde (WiFi/LAN) netwerk als de TV.")
    } catch (e: Exception) { add("Netwerkstatus: onbekend (${e.message})") }

    // Local IPs
    val localIps = mutableListOf<String>()
    try {
        val ifaces = Collections.list(NetworkInterface.getNetworkInterfaces())
        for (intf in ifaces) {
            if (!intf.isUp || intf.isLoopback) continue
            for (addr in Collections.list(intf.inetAddresses)) {
                if (!addr.isLoopbackAddress && addr is Inet4Address) localIps += "${intf.name}:${addr.hostAddress}"
            }
        }
        add("Lokale IP-adressen: " + if (localIps.isEmpty()) "geen (controleer WiFi/LAN-verbinding)" else localIps.joinToString(", "))
    } catch (e: Exception) { add("Lokale IP: onbekend (${e.message})") }

    // WiFi info (best effort)
    try {
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        @Suppress("DEPRECATION")
        val info = wm?.connectionInfo
        if (info != null) {
            val ssid = info.ssid?.trim('"').orEmpty()
            if (ssid.isNotBlank() && ssid != "<unknown ssid>") add("WiFi SSID: $ssid") else add("WiFi SSID: onbekend (locatie-toestemming kan nodig zijn; controleer verbonden WiFi-netwerk)")
            @Suppress("DEPRECATION")
            val ip = info.ipAddress
            if (ip != 0) add("WiFi IP: ${String.format("%d.%d.%d.%d", ip and 0xff, ip shr 8 and 0xff, ip shr 16 and 0xff, ip shr 24 and 0xff)}")
        }
    } catch (_: Exception) {}

    // Saved session
    val session = runCatching { TvRemote.loadLastSession(context) }.getOrNull()
    if (session != null) {
        add("Laatste TV-sessie: ${session.name} (${session.host}:${session.port})")
        val probe = probeHttp("http://${session.host}:${session.port}/status", 2500)
        add("Bereikbaarheid laatste TV /status: $probe")
    } else {
        add("Laatste TV-sessie: geen")
    }

    // NSD discovery
    val found = try { TvRemote.discover(context, 4500) } catch (_: Exception) { emptyList() }
    val merged = (found + knownDiscovered).distinctBy { "${it.host}:${it.port}" }
    add("NSD-ontdekking (DDA TV Receiver): " + if (merged.isEmpty()) "geen ontvangers gevonden" else merged.joinToString("; ") { "${it.name} ${it.host}:${it.port}" })
    for (d in merged.take(3)) {
        add("Probe ${d.host}:${d.port}/status: " + probeHttp("http://${d.host}:${d.port}/status", 2500))
    }

    // Input address probe
    val addr = input.trim()
    if (addr.isNotBlank()) {
        val info = runCatching {
            TvRemote.parsePairLink(addr) ?: null
        }.getOrNull()
        val target = when {
            info != null -> "http://${info.host}:${info.port}/status"
            addr.startsWith("http://") || addr.startsWith("https://") -> addr.removeSuffix("/") + "/status"
            addr.contains(':') -> "http://$addr/status"
            else -> null
        }
        if (target != null) add("Probe ingevoerd adres: $target -> " + probeHttp(target, 3000))
        else add("Ingevoerd adres: geen direct testbaar host:poort gevonden")
    }

    // Suggestions
    add("")
    add("Mogelijke oorzaken/oplossingen:")
    if (merged.isEmpty()) add("- Geen ontvanger gevonden: open DDA TV Receiver op de TV, controleer dat TV en telefoon op hetzelfde WiFi/LAN-netwerk zitten (niet gastnetwerk/AP-isolatie/VPN).")
    add("- Als TV en telefoon op hetzelfde netwerk zitten maar niet verbinden: schakel VPN uit, controleer router-instelling ‘AP-isolatie/client isolation’, en probeer beide met hetzelfde WiFi-netwerk te verbinden.")
    add("- Voer in het koppelveld het webadres in dat op de TV wordt getoond (bijv. http://192.168.x.x:poort) en probeer opnieuw.")
    add("- Herstart DDA TV Receiver op de TV als een eerdere sessie verlopen is; koppel daarna opnieuw.")
    add("- De app kan geen WiFi/netwerk automatisch wijzigen; open de netwerkinstellingen om verbinding/wifi aan te passen.")

    lines.joinToString("\n")
}

private fun probeHttp(urlStr: String, timeoutMs: Int): String {
    return try {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            requestMethod = "GET"
        }
        try {
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText().take(120) }.orEmpty()
            val ok = body.contains("\"ok\"") || code in 200..299
            "HTTP $code" + if (ok) " (bereikbaar)" else ""
        } finally { conn.disconnect() }
    } catch (e: Exception) {
        "mislukt (${e.javaClass.simpleName}: ${e.message ?: "onbekend"})"
    }
}
