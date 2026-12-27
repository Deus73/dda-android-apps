package com.digitaldope.support.ui

import android.app.Activity
import android.media.projection.MediaProjectionManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.digitaldope.support.i18n.tr
import com.digitaldope.support.tvremote.TvConnectionState
import com.digitaldope.support.tvremote.TvConnectionStatus
import com.digitaldope.support.tvremote.TvRemote
import com.digitaldope.support.tvremote.TvRemoteLog
import com.digitaldope.support.tvremote.TvScreenMirrorService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Teal = Color(0xFF14CFCF)
private val TealDark = Color(0xFF0E6A5F)
private val TealDeep = Color(0xFF0B3D39)
private val Panel = Color(0xFF161616)
private val Panel2 = Color(0xFF1E1E1E)
private val Outline = Color(0xFF7A7A7A)
private val OrangeAir = Color(0xFFFF9800)

@Composable
fun RemoteControlScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var textToSend by remember { mutableStateOf("") }
    var connection by remember { mutableStateOf<TvConnectionStatus?>(null) }
    var logEnabled by remember { mutableStateOf(TvRemoteLog.isEnabled(context)) }
    var showLog by remember { mutableStateOf(false) }
    var logRefresh by remember { mutableIntStateOf(0) }
    val openTvPair = rememberTvPairDialog(onMessage = { status = it; error = null; scope.launch { connection = withContext(Dispatchers.IO) { TvRemote.checkConnection(context) } } })
    val screenMirrorLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            TvScreenMirrorService.start(context, result.resultCode, result.data!!)
            status = tr("Scherm delen naar TV gestart. Je kunt de app verkleinen; gebruik de melding om te stoppen.")
        } else {
            error = tr("Scherm delen geannuleerd.")
        }
    }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        while (true) {
            connection = withContext(Dispatchers.IO) { TvRemote.checkConnection(context) }
            delay(15_000)
        }
    }

    fun send(action: String, data: Map<String, Any?> = emptyMap()) {
        scope.launch {
            error = null
            val result = withContext(Dispatchers.IO) { TvRemote.sendRemoteCommand(context, action, data) }
            result.onFailure { e ->
                error = e.message ?: tr("Commando verzenden mislukt.")
                if (error?.contains("Geen gekoppelde", true) == true || error?.contains("sessie", true) == true) {
                    status = tr("Koppel eerst een Android TV via ‘Android TV koppelen’ in Apps.")
                }
                connection = withContext(Dispatchers.IO) { TvRemote.checkConnection(context) }
            }.onSuccess {
                status = tr("Verzonden: %s").replace("%s", action)
                if (connection?.state != TvConnectionState.CONNECTED) {
                    connection = TvConnectionStatus(TvConnectionState.CONNECTED, tr("Verbonden met gekoppelde TV."))
                }
            }
        }
    }

    val tabs = listOf("Keys", "Swipe", "Mouse", "Air")
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF000000))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(tr("Remote"), style = MaterialTheme.typography.headlineMedium, color = Color.White)
                Text(
                    tr("Bestuur je gekoppelde DDA TV Receiver veilig op hetzelfde netwerk."),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFB0BEC5)
                )
            }
        }
        item {
            OutlinedButton(onClick = openTvPair, modifier = Modifier.fillMaxWidth()) { Text(tr("TV koppelen/zoeken")) }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = {
                    val session = TvRemote.loadLastSession(context)
                    if (session == null) {
                        error = tr("Koppel eerst een TV voordat je het scherm deelt.")
                    } else {
                        val mgr = context.getSystemService(android.content.Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                        screenMirrorLauncher.launch(mgr.createScreenCaptureIntent())
                    }
                }, modifier = Modifier.weight(1f)) { Text(tr("Scherm delen naar TV")) }
                OutlinedButton(onClick = { TvScreenMirrorService.stop(context); status = tr("Scherm delen gestopt.") }, modifier = Modifier.weight(1f)) { Text(tr("Stop delen")) }
            }
        }
        item {
            val c = connection
            val (label, color) = when (c?.state) {
                TvConnectionState.CONNECTED -> tr("Verbonden") to Color(0xFF4CAF50)
                TvConnectionState.PAIRED_OFFLINE -> tr("Verbinding verloren / offline") to Color(0xFFFF9800)
                TvConnectionState.NOT_PAIRED -> tr("Niet gekoppeld") to Color(0xFFEF5350)
                TvConnectionState.CHECKING, null -> tr("Status controleren…") to Color(0xFFB0BEC5)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(color))
                Column(Modifier.weight(1f)) {
                    Text(label, color = color, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    c?.message?.let { Text(it, color = Color(0xFFB0BEC5), style = MaterialTheme.typography.bodySmall) }
                }
                OutlinedButton(onClick = { scope.launch { connection = withContext(Dispatchers.IO) { TvRemote.checkConnection(context) } } }) { Text(tr("Vernieuwen")) }
            }
        }
        item { RemoteTabs(selected = tab, labels = tabs, onSelect = { tab = it }) }
        when (tab) {
            0 -> item { KeysLayout(onCommand = { a, d -> send(a, d) }, textToSend = textToSend, onTextChange = { textToSend = it }, onSend = {
                val t = textToSend
                if (t.isNotBlank()) { send("text", mapOf("text" to t)); textToSend = "" }
            }, onOpenMouse = { tab = 2 }) }
            1 -> item { SwipeLayout(onCommand = { a, d -> send(a, d) }, showCursor = false) }
            2 -> item { SwipeLayout(onCommand = { a, d -> send(a, d) }, showCursor = true, withHelperToggle = true) }
            else -> item { AirLayout(onCommand = { a, d -> send(a, d) }) }
        }
        status?.let { item { Text(it, color = Teal, style = MaterialTheme.typography.bodySmall) } }
        error?.let { item { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) } }
        item {
            val clipboard = LocalClipboardManager.current
            OutlinedButton(onClick = { send("open_accessibility") }, modifier = Modifier.fillMaxWidth()) {
                Text(tr("Toegankelijkheidsservice op TV openen"))
            }
            Text(
                tr("Als de toegankelijkheidsservice op de TV is uitgeschakeld, gebruik deze knop om de toegankelijkheidsinstellingen op de gekoppelde TV te openen en DDA TV Receiver in te schakelen."),
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF90A4AE)
            )
            Spacer(Modifier.height(8.dp))
            Surface(color = Color(0xFF161616), shape = RoundedCornerShape(12.dp)) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("ADB-opdrachten (besturing/toegankelijkheid fixen)"), color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text(tr("Voer deze uit op een pc/Termux met ADB op hetzelfde netwerk als de TV. Vervang <TV-IP> door het IP-adres van de TV."), color = Color(0xFF90A4AE), style = MaterialTheme.typography.bodySmall)
                    val adbCommands = listOf(
                        tr("Verbinden") to "adb connect <TV-IP>:5555",
                        tr("Toegankelijkheid inschakelen") to "adb shell settings put secure enabled_accessibility_services com.digitaldope.support.tv/com.digitaldope.support.tv.TvRemoteAccessibilityService",
                        tr("Toegankelijkheid aan") to "adb shell settings put secure accessibility_enabled 1",
                        tr("Terug-knop testen") to "adb shell input keyevent 4",
                        tr("Home-knop testen") to "adb shell input keyevent 3",
                    )
                    adbCommands.forEach { (label, cmd) ->
                        OutlinedButton(onClick = { clipboard.setText(AnnotatedString(cmd)) }, modifier = Modifier.fillMaxWidth()) {
                            Text(label + ": " + cmd.take(48) + if (cmd.length > 48) "…" else "", maxLines = 1)
                        }
                    }
                }
            }
        }
        item {
            Surface(color = Color(0xFF161616), shape = RoundedCornerShape(12.dp)) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(tr("Actielog (lokaal)"), color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text(tr("Opt-in. Alleen actienaam, tijd en status; geen gevoelige payloads."), color = Color(0xFF90A4AE), style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(checked = logEnabled, onCheckedChange = { enabled -> logEnabled = enabled; TvRemoteLog.setEnabled(context, enabled) }, colors = SwitchDefaults.colors(checkedThumbColor = Teal, checkedTrackColor = TealDark))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { showLog = !showLog }, modifier = Modifier.weight(1f)) { Text(if (showLog) tr("Log verbergen") else tr("Log tonen")) }
                        OutlinedButton(onClick = { TvRemoteLog.clear(context); logRefresh++ }, modifier = Modifier.weight(1f)) { Text(tr("Log wissen")) }
                    }
                    if (showLog) {
                        logRefresh
                        val entries = TvRemoteLog.entries(context)
                        if (entries.isEmpty()) {
                            Text(tr("Geen logregels."), color = Color(0xFF90A4AE), style = MaterialTheme.typography.bodySmall)
                        } else {
                            entries.take(50).forEach { e ->
                                Text(
                                    "${TvRemoteLog.formatTime(e.timeMillis)} · ${e.action} · ${if (e.ok) "OK" else "FOUT"}${if (e.detail.isNotBlank()) " (${e.detail})" else ""}",
                                    color = if (e.ok) Color(0xFFB0BEC5) else Color(0xFFFFCC80),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun RemoteTabs(selected: Int, labels: List<String>, onSelect: (Int) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        labels.forEachIndexed { i, label ->
            val active = i == selected
            Surface(
                onClick = { onSelect(i) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                color = if (active) Teal else Color(0xFF121212),
                border = androidx.compose.foundation.BorderStroke(if (active) 2.dp else 1.dp, if (active) Teal else Outline)
            ) {
                Box(Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                    Text(label, color = if (active) Color(0xFF0A2A28) else Color(0xFFBDBDBD), fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
    }
}

@Composable
private fun KeysLayout(
    onCommand: (String, Map<String, Any?>) -> Unit,
    textToSend: String,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    onOpenMouse: (() -> Unit)? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RemoteKey("Power", Modifier.weight(1f)) { onCommand("key", mapOf("key" to "POWER")) }
            RemoteKey("Mic", Modifier.weight(1.4f), icon = "🎤") { onCommand("key", mapOf("key" to "MIC")) }
            RemoteKey("Apps", Modifier.weight(1f)) { onCommand("key", mapOf("key" to "ALL_APPS")) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            RemoteKey("Recents", Modifier.weight(1f)) { onCommand("key", mapOf("key" to "RECENT")) }
            NavKey("▲", Modifier.weight(1f), filled = true) { onCommand("key", mapOf("key" to "DPAD_UP")) }
            RemoteKey("Home", Modifier.weight(1f), icon = "⌂") { onCommand("key", mapOf("key" to "HOME")) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            NavKey("◀", Modifier.weight(1f), filled = true) { onCommand("key", mapOf("key" to "DPAD_LEFT")) }
            NavKey("OK", Modifier.weight(1f), filled = true, circle = true) { onCommand("key", mapOf("key" to "DPAD_CENTER")) }
            NavKey("▶", Modifier.weight(1f), filled = true) { onCommand("key", mapOf("key" to "DPAD_RIGHT")) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            RemoteKey("Menu", Modifier.weight(1f)) { onCommand("key", mapOf("key" to "MENU")) }
            NavKey("▼", Modifier.weight(1f), filled = true) { onCommand("key", mapOf("key" to "DPAD_DOWN")) }
            RemoteKey("Back", Modifier.weight(1f)) { onCommand("key", mapOf("key" to "BACK")) }
        }
        if (onOpenMouse != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RemoteKey(tr("Muis aanzetten"), Modifier.fillMaxWidth(), icon = "🖱") { onOpenMouse() }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RemoteKey("Vol −", Modifier.weight(1f)) { onCommand("key", mapOf("key" to "VOLUME_DOWN")) }
            RemoteKey("Vol +", Modifier.weight(1f)) { onCommand("key", mapOf("key" to "VOLUME_UP")) }
            RemoteKey("Sound on/off", Modifier.weight(1.4f)) { onCommand("key", mapOf("key" to "MUTE")) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RemoteKey("⏮", Modifier.weight(1f)) { onCommand("key", mapOf("key" to "MEDIA_PREVIOUS")) }
            RemoteKey("▶", Modifier.weight(1f)) { onCommand("key", mapOf("key" to "MEDIA_PLAY_PAUSE")) }
            RemoteKey("⏭", Modifier.weight(1f)) { onCommand("key", mapOf("key" to "MEDIA_NEXT")) }
        }
        OutlinedTextField(
            value = textToSend,
            onValueChange = onTextChange,
            placeholder = { Text("Text to type", color = Color(0xFF8A8A8A)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Outline, unfocusedBorderColor = Outline,
                focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                cursorColor = Teal, focusedContainerColor = Color(0xFF101010), unfocusedContainerColor = Color(0xFF101010)
            )
        )
        Button(
            onClick = onSend,
            enabled = textToSend.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2A2A2A), contentColor = Color(0xFF9E9E9E), disabledContainerColor = Color(0xFF2A2A2A), disabledContentColor = Color(0xFF7A7A7A))
        ) { Text("Send") }
        Text(tr("App-snelkoppelingen"), color = Color(0xFFBDBDBD), style = MaterialTheme.typography.bodySmall)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppShortcutKey("Netflix", Color(0xFFE50914), logoRes = com.digitaldope.support.core.R.drawable.remote_netflix, modifier = Modifier.weight(1f)) { onCommand("launch_app", mapOf("app" to "netflix")) }
            AppShortcutKey("YouTube", Color(0xFFFF0000), logoRes = com.digitaldope.support.core.R.drawable.remote_youtube, modifier = Modifier.weight(1f)) { onCommand("launch_app", mapOf("app" to "youtube")) }
            AppShortcutKey("Google Play", Color(0xFF34A853), logoRes = com.digitaldope.support.core.R.drawable.remote_google_play, modifier = Modifier.weight(1f)) { onCommand("launch_app", mapOf("app" to "google_play")) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppShortcutKey("KPN TV", Color(0xFF00C300), logoRes = com.digitaldope.support.core.R.drawable.remote_kpn_tv, modifier = Modifier.weight(1f)) { onCommand("launch_app", mapOf("app" to "kpn_tv")) }
            AppShortcutKey("M3U IPTV", Color(0xFF7C4DFF), logoRes = com.digitaldope.support.core.R.drawable.remote_m3u_iptv, modifier = Modifier.weight(1f)) { onCommand("launch_app", mapOf("app" to "m3u_iptv")) }
            AppShortcutKey("Live TV", Color(0xFF2196F3), logoRes = com.digitaldope.support.core.R.drawable.remote_live_tv, modifier = Modifier.weight(1f)) { onCommand("launch_app", mapOf("app" to "live_tv")) }
        }
        Text("Selection does not move? Restart the launcher", color = Teal, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun SwipeLayout(onCommand: (String, Map<String, Any?>) -> Unit, showCursor: Boolean, withHelperToggle: Boolean = false) {
    var realCursor by remember { mutableStateOf(showCursor) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
            // Pad to the left
            Surface(
                onClick = { onCommand("key", mapOf("key" to "DPAD_LEFT")) },
                modifier = Modifier.weight(0.42f).aspectRatio(1f),
                shape = RoundedCornerShape(18.dp),
                color = Teal
            ) {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text("Pad to the left", color = Color.White, textAlign = TextAlign.Center, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(8.dp))
                    Text("←", color = Color.White, fontSize = 34.sp)
                }
            }
            // Touchpad
            Surface(
                modifier = Modifier.weight(0.58f).aspectRatio(1f),
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF2A2A2A),
                border = androidx.compose.foundation.BorderStroke(4.dp, Teal)
            ) {
                var accX by remember { mutableStateOf(0f) }
                var accY by remember { mutableStateOf(0f) }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragEnd = { accX = 0f; accY = 0f },
                                onDragCancel = { accX = 0f; accY = 0f },
                                onDrag = { change, drag ->
                                    change.consume()
                                    accX += drag.x; accY += drag.y
                                    val threshold = 70f
                                    when {
                                        accX <= -threshold -> { onCommand("key", mapOf("key" to "DPAD_LEFT")); accX = 0f; accY = 0f }
                                        accX >= threshold -> { onCommand("key", mapOf("key" to "DPAD_RIGHT")); accX = 0f; accY = 0f }
                                        accY <= -threshold -> { onCommand("key", mapOf("key" to "DPAD_UP")); accX = 0f; accY = 0f }
                                        accY >= threshold -> { onCommand("key", mapOf("key" to "DPAD_DOWN")); accX = 0f; accY = 0f }
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (showCursor) {
                        Canvas(Modifier.fillMaxSize()) {
                            drawCircle(Color.Red, radius = 10.dp.toPx(), center = Offset(size.width / 2f, size.height / 2f))
                            drawCircle(Color.White, radius = 10.dp.toPx(), center = Offset(size.width / 2f, size.height / 2f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()))
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CapsuleAction("↓  Scroll down  ↓", Modifier.weight(1f)) { onCommand("scroll", mapOf("dy" to 1)) }
            CapsuleAction("↑  Scroll up  ↑", Modifier.weight(1f)) { onCommand("scroll", mapOf("dy" to -1)) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallKey("Back", Modifier.weight(1f)) { onCommand("key", mapOf("key" to "BACK")) }
            SmallKey("Home", Modifier.weight(1f)) { onCommand("key", mapOf("key" to "HOME")) }
            SmallKey("Recents", Modifier.weight(1f)) { onCommand("key", mapOf("key" to "RECENT")) }
            SmallKey("Menu", Modifier.weight(1f)) { onCommand("key", mapOf("key" to "MENU")) }
        }
        if (withHelperToggle) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Switch(
                    checked = realCursor,
                    onCheckedChange = { realCursor = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF083A36), checkedTrackColor = Teal, uncheckedTrackColor = Color(0xFF444444))
                )
                Text("Real cursor on the device (helper)", color = Teal, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun AirLayout(onCommand: (String, Map<String, Any?>) -> Unit) {
    var airOn by remember { mutableStateOf(false) }
    var sensitivity by remember { mutableFloatStateOf(1f) }
    var realCursor by remember { mutableStateOf(true) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(
                onClick = { onCommand("mouse_click", emptyMap()) },
                modifier = Modifier.weight(1f).height(44.dp),
                shape = RoundedCornerShape(22.dp),
                color = TealDark
            ) { Box(contentAlignment = Alignment.Center) { Text("Click", color = Teal, fontWeight = FontWeight.Medium) } }
            Box(Modifier.size(36.dp).clip(CircleShape).background(Teal))
            Surface(
                onClick = { airOn = !airOn; onCommand("air", mapOf("mode" to if (airOn) "on" else "off")) },
                modifier = Modifier.weight(1f).height(44.dp),
                shape = RoundedCornerShape(22.dp),
                color = OrangeAir
            ) { Box(contentAlignment = Alignment.Center) { Text(if (airOn) "Air ON" else "Air OFF", color = Color(0xFF1A1A1A), fontWeight = FontWeight.Bold) } }
        }
        KeysLayout(
            onCommand = onCommand,
            textToSend = "",
            onTextChange = {},
            onSend = {}
        )
        // Replace text/send block visually not needed in air per screenshot; but KeysLayout includes them. To better match, add sensitivity/helper below.
        Text("Sensitivity", color = Color.White, style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Slider(
                value = sensitivity,
                onValueChange = { sensitivity = it },
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(thumbColor = Teal, activeTrackColor = Teal, inactiveTrackColor = Color(0xFF444444))
            )
            Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFF101010), border = androidx.compose.foundation.BorderStroke(1.dp, Outline)) {
                Text("${(sensitivity * 100).toInt()}%", modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), color = Color.White)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Switch(
                checked = realCursor,
                onCheckedChange = { realCursor = it },
                colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF083A36), checkedTrackColor = Teal, uncheckedTrackColor = Color(0xFF444444))
            )
            Text("Real cursor on the device (helper)", color = Teal, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.weight(1f))
            Text("⌄", color = Color(0xFFBDBDBD))
        }
    }
}

@Composable
private fun AppShortcutKey(label: String, brandColor: Color, logoRes: Int? = null, fallbackText: String = label, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(52.dp),
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF111111),
        border = androidx.compose.foundation.BorderStroke(1.dp, brandColor.copy(alpha = 0.7f))
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (logoRes != null) {
                androidx.compose.foundation.Image(
                    painter = androidx.compose.ui.res.painterResource(logoRes),
                    contentDescription = label,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp).fillMaxSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit
                )
            } else {
                Text(fallbackText, color = brandColor, fontWeight = FontWeight.Bold, fontSize = 16.sp, textAlign = TextAlign.Center, maxLines = 1)
            }
        }
    }
}

@Composable
private fun RemoteKey(label: String, modifier: Modifier = Modifier, icon: String? = null, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF111111),
        border = androidx.compose.foundation.BorderStroke(1.dp, Outline)
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (icon != null) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    Text(icon, color = Teal, fontSize = 16.sp)
                    Text(label, color = Teal, textAlign = TextAlign.Center, fontSize = 10.sp)
                }
            } else {
                Text(label, color = Teal, textAlign = TextAlign.Center, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun NavKey(label: String, modifier: Modifier = Modifier, filled: Boolean = false, circle: Boolean = false, onClick: () -> Unit) {
    val shape = if (circle) CircleShape else RoundedCornerShape(12.dp)
    Surface(
        onClick = onClick,
        modifier = modifier.height(if (circle) 56.dp else 44.dp).then(if (circle) Modifier.width(56.dp) else Modifier),
        shape = shape,
        color = if (filled) Teal else Color(0xFF111111),
        border = if (filled) null else androidx.compose.foundation.BorderStroke(1.dp, Outline)
    ) { Box(contentAlignment = Alignment.Center) { Text(label, color = if (filled) Color(0xFF0A2A28) else Teal, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) } }
}

@Composable
private fun SmallKey(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(40.dp),
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF111111),
        border = androidx.compose.foundation.BorderStroke(1.dp, Outline)
    ) { Box(contentAlignment = Alignment.Center) { Text(label, color = Teal, fontSize = 13.sp) } }
}

@Composable
private fun CapsuleAction(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(46.dp),
        shape = RoundedCornerShape(23.dp),
        color = Color(0xFF111111),
        border = androidx.compose.foundation.BorderStroke(1.dp, Outline)
    ) { Box(contentAlignment = Alignment.Center) { Text(label, color = Teal, textAlign = TextAlign.Center) } }
}
