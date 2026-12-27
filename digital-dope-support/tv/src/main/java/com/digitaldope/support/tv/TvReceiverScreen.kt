package com.digitaldope.support.tv

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import kotlinx.coroutines.launch

@Composable
fun TvReceiverScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var receiver by remember { mutableStateOf<TvReceiverService?>(null) }
    var status by remember { mutableStateOf<TvReceiverStatus?>(null) }
    var accessibilityOn by remember { mutableStateOf(isAccessibilityEnabled(context)) }
    var unknownAppsAllowed by remember { mutableStateOf(canInstallUnknownApps(context)) }
    var batteryUnrestricted by remember { mutableStateOf(isBatteryUnrestricted(context)) }
    var networkOk by remember { mutableStateOf(isNetworkConnected(context)) }
    var updateState by remember { mutableStateOf<TvUpdateState>(TvUpdateState.Idle) }
    var updateDismissed by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val service = TvReceiverService(context.applicationContext)
        receiver = service
        service.start { status = it }
    }
    LaunchedEffect(Unit) {
        while (true) {
            accessibilityOn = isAccessibilityEnabled(context)
            unknownAppsAllowed = canInstallUnknownApps(context)
            batteryUnrestricted = isBatteryUnrestricted(context)
            networkOk = isNetworkConnected(context)
            kotlinx.coroutines.delay(2000)
        }
    }
    LaunchedEffect(Unit) {
        updateState = TvUpdateState.Checking
        updateState = TvAppUpdate.check()
    }
    DisposableEffect(receiver) {
        onDispose { receiver?.stop() }
    }

    fun startDownload(info: TvUpdateInfo) {
        scope.launch {
            updateState = TvUpdateState.Downloading(0)
            val result = TvAppUpdate.download(context, info) { p -> updateState = TvUpdateState.Downloading(p) }
            updateState = result.fold(
                onSuccess = { file -> TvUpdateState.ReadyToInstall(file, info) },
                onFailure = { e -> TvUpdateState.Error(e.message ?: "Download mislukt") }
            )
        }
    }

    val s = status
    val linked = s?.linkedUid != null
    val connected = linked || s?.pairedDevice != null
    val showQr = s?.qrBitmap != null && s?.pairedDevice == null && !linked

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E141B))
    ) {
        if (connected) {
            Image(
                painter = painterResource(R.drawable.dda_logo),
                contentDescription = null,
                modifier = Modifier
                    .fillMaxWidth(0.7f)
                    .align(Alignment.CenterEnd)
                    .alpha(0.12f),
                contentScale = ContentScale.FillWidth
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!updateDismissed) {
                CompactUpdateBanner(
                    state = updateState,
                    onCheck = {
                        scope.launch { updateState = TvUpdateState.Checking; updateState = TvAppUpdate.check() }
                    },
                    onDownload = { startDownload(it) },
                    onInstall = { file, info ->
                        if (!TvAppUpdate.canInstall(context)) {
                            TvAppUpdate.openUnknownSourcesSettings(context)
                            updateState = TvUpdateState.Error("Sta installatie van deze app toe en probeer daarna opnieuw te installeren.")
                        } else {
                            val res = TvAppUpdate.install(context, file)
                            if (res.isFailure) updateState = TvUpdateState.ReadyToInstall(file, info)
                        }
                    },
                    onDismiss = { updateDismissed = true }
                )
            }

            val exitApp: () -> Unit = {
                receiver?.stop()
                (context as? android.app.Activity)?.finishAndRemoveTask()
                Unit
            }
            if (showQr && s != null) {
                QrPairLayout(
                    status = s,
                    accessibilityOn = accessibilityOn,
                    unknownAppsAllowed = unknownAppsAllowed,
                    batteryUnrestricted = batteryUnrestricted,
                    networkOk = networkOk,
                    onOpenAccessibility = { AccessibilityOpen.tryOpen(context) },
                    onUnlink = { receiver?.unlink() },
                    onExit = exitApp
                )
            } else {
                ConnectedLayout(
                    status = s,
                    accessibilityOn = accessibilityOn,
                    unknownAppsAllowed = unknownAppsAllowed,
                    batteryUnrestricted = batteryUnrestricted,
                    networkOk = networkOk,
                    onOpenAccessibility = { AccessibilityOpen.tryOpen(context) },
                    onUnlink = { receiver?.unlink() },
                    onExit = exitApp
                )
            }
        }

        if (!connected) {
            Image(
                painter = painterResource(R.drawable.dda_logo),
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 14.dp, end = 18.dp)
                    .size(72.dp)
                    .alpha(0.9f),
                contentScale = ContentScale.Fit
            )
        }
    }
}

@Composable
private fun QrPairLayout(
    status: TvReceiverStatus,
    accessibilityOn: Boolean,
    unknownAppsAllowed: Boolean,
    batteryUnrestricted: Boolean,
    networkOk: Boolean,
    onOpenAccessibility: () -> Unit,
    onUnlink: () -> Unit,
    onExit: () -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val compact = maxHeight < 420.dp
        val qrSize = min(maxHeight * if (compact) 0.58f else 0.52f, maxWidth * 0.34f).coerceIn(180.dp, 340.dp)
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1.1f).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    "DDA TV Receiver",
                    style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Text(
                    "Scan de QR-code met de DDA-app om te koppelen",
                    color = Color(0xFFCFD8DC),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium
                )
                Image(
                    bitmap = status.qrBitmap!!.asImageBitmap(),
                    contentDescription = "QR-code",
                    modifier = Modifier
                        .size(qrSize)
                        .background(Color.White, RoundedCornerShape(12.dp))
                        .padding(12.dp)
                )
                if (status.webUrl != null) {
                    Text("Failsafe webadres (in DDA-app invoeren):", color = Color(0xFF90A4AE), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                    Text(status.webUrl, color = Color(0xFF6EDCFF), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                }
            }
            Column(
                modifier = Modifier.weight(0.9f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusCard(status)
                TvPermissionChecklist(accessibilityOn, unknownAppsAllowed, batteryUnrestricted, networkOk, onOpenAccessibility)
                if (status.linkedUid != null) {
                    OutlinedButton(onClick = onUnlink, modifier = Modifier.fillMaxWidth()) { Text("Koppeling verwijderen") }
                }
                OutlinedButton(onClick = onExit, modifier = Modifier.fillMaxWidth()) { Text("App afsluiten") }
            }
        }
    }
}

@Composable
private fun ConnectedLayout(
    status: TvReceiverStatus?,
    accessibilityOn: Boolean,
    unknownAppsAllowed: Boolean,
    batteryUnrestricted: Boolean,
    networkOk: Boolean,
    onOpenAccessibility: () -> Unit,
    onUnlink: () -> Unit,
    onExit: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "DDA TV Receiver",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
                Text(
                    "Beveiligde ontvanger + afstandsbediening",
                    color = Color(0xFF90A4AE),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (status?.linkedUid != null) {
                    OutlinedButton(onClick = onUnlink) { Text("Ontkoppelen") }
                }
                OutlinedButton(onClick = onExit) { Text("App afsluiten") }
            }
        }

        if (status == null) {
            Text("Ontvanger starten…", color = Color(0xFFCFD8DC))
        } else {
            if (status.screenBitmap != null) {
                Text("Gedeeld scherm van gsm", color = Color(0xFF90A4AE), style = MaterialTheme.typography.labelSmall)
                Image(
                    bitmap = status.screenBitmap.asImageBitmap(),
                    contentDescription = "Gedeeld scherm",
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false).background(Color.Black, RoundedCornerShape(12.dp)),
                    contentScale = ContentScale.Fit
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Surface(
                    color = Color(0xFF16202A),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (status.linkedUid != null) {
                            InfoLine("Gebruiker", status.linkedName ?: status.linkedUid)
                        }
                        val connectionText = when {
                            status.installing -> "Installatie bezig: ${status.installingTitle ?: "APK"}"
                            status.pairedDevice != null -> "Verbonden met: ${status.pairedDevice}"
                            status.senderVisible -> "DDA-app gevonden op hetzelfde netwerk"
                            else -> "Geen zender gevonden — open de DDA-app om te verbinden"
                        }
                        InfoLine("Status", connectionText)
                        status.webUrl?.let { InfoLine("Webadres", it) }
                        val statusMsg = status.lastMessage?.takeIf { msg ->
                            msg.isNotBlank() && msg != connectionText && !(status.pairedDevice != null && msg.startsWith("Verbonden met"))
                        }
                        if (statusMsg != null) {
                            Text(statusMsg, color = Color(0xFFB0BEC5), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                TvPermissionChecklist(
                    accessibilityOn = accessibilityOn,
                    unknownAppsAllowed = unknownAppsAllowed,
                    batteryUnrestricted = batteryUnrestricted,
                    networkOk = networkOk,
                    onOpenAccessibility = onOpenAccessibility,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                "Versleutelde sessie-gebonden commando’s op LAN. Houd TV en telefoon op een vertrouwd netwerk.",
                color = Color(0xFF78909C),
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

@Composable
private fun StatusCard(status: TvReceiverStatus) {
    Surface(color = Color(0xFF16202A), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val connectionText = when {
                status.installing -> "Installatie bezig: ${status.installingTitle ?: "APK"}"
                status.pairedDevice != null -> "Verbonden met: ${status.pairedDevice}"
                status.senderVisible -> "DDA-app gevonden op hetzelfde netwerk"
                else -> "Geen zender gevonden. Scan QR of gebruik webadres."
            }
            Text(connectionText, color = Color.White, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            val statusMsg = status.lastMessage?.takeIf { msg ->
                msg.isNotBlank() && msg != connectionText && !(status.pairedDevice != null && msg.startsWith("Verbonden met"))
            }
            if (statusMsg != null) Text(statusMsg, color = Color(0xFFB0BEC5), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Column {
        Text(label, color = Color(0xFF78909C), style = MaterialTheme.typography.labelSmall)
        Text(value, color = Color(0xFFECEFF1), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CompactUpdateBanner(
    state: TvUpdateState,
    onCheck: () -> Unit,
    onDownload: (TvUpdateInfo) -> Unit,
    onInstall: (java.io.File, TvUpdateInfo) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    when (state) {
        TvUpdateState.Idle, TvUpdateState.UpToDate -> return
        else -> {}
    }
    Surface(
        color = when (state) {
            is TvUpdateState.Available, is TvUpdateState.ReadyToInstall -> Color(0xFF17343A)
            is TvUpdateState.Error -> Color(0xFF3A2A1A)
            else -> Color(0xFF1A2430)
        },
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                when (state) {
                    TvUpdateState.Checking -> Text("Controleren op updates…", color = Color(0xFFCFD8DC), style = MaterialTheme.typography.bodyMedium)
                    is TvUpdateState.Available -> {
                        Text("Update beschikbaar: ${state.info.version}", color = Color.White, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyMedium)
                        Text("Download en installeer de nieuwe versie vanuit deze app.", color = Color(0xFFB0BEC5), style = MaterialTheme.typography.bodySmall)
                    }
                    is TvUpdateState.Downloading -> {
                        Text("Update downloaden… ${state.progress.coerceIn(0,100)}%", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                        if (state.progress >= 0) {
                            LinearProgressIndicator(progress = { state.progress / 100f }, modifier = Modifier.fillMaxWidth(), color = Color(0xFF2DE2E6))
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = Color(0xFF2DE2E6))
                        }
                    }
                    is TvUpdateState.ReadyToInstall -> {
                        Text("Update klaar: ${state.info.version}", color = Color.White, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyMedium)
                        val hint = if (!TvAppUpdate.canInstall(context)) "Sta ‘Installeren van onbekende apps’ toe voor DDA TV Receiver." else "Bevestig de installatie op de TV."
                        Text(hint, color = Color(0xFFFFCC80), style = MaterialTheme.typography.bodySmall)
                    }
                    is TvUpdateState.Error -> {
                        Text("Update: ${state.message}", color = Color(0xFFFFCC80), style = MaterialTheme.typography.bodySmall)
                    }
                    else -> {}
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                when (state) {
                    is TvUpdateState.Available -> {
                        Button(onClick = { onDownload(state.info) }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2DE2E6), contentColor = Color(0xFF062022))) { Text("Downloaden") }
                        TextButton(onClick = onDismiss) { Text("Later", color = Color(0xFFB0BEC5)) }
                    }
                    is TvUpdateState.ReadyToInstall -> {
                        val needsPerm = !TvAppUpdate.canInstall(context)
                        Button(onClick = { onInstall(state.file, state.info) }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2DE2E6), contentColor = Color(0xFF062022))) {
                            Text(if (needsPerm) "Toestemming" else "Installeren")
                        }
                        TextButton(onClick = { onDownload(state.info) }) { Text("Opnieuw", color = Color(0xFFB0BEC5)) }
                    }
                    is TvUpdateState.Error -> {
                        TextButton(onClick = onCheck) { Text("Opnieuw", color = Color(0xFF80D8FF)) }
                        TextButton(onClick = onDismiss) { Text("Sluiten", color = Color(0xFFB0BEC5)) }
                    }
                    else -> {}
                }
            }
        }
    }
}

@Composable
private fun AccessibilityControls(accessibilityOn: Boolean, onOpen: () -> Unit, compact: Boolean = false) {
    var showHelp by remember { mutableStateOf(false) }
    val context = LocalContext.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val dot = if (accessibilityOn) Color(0xFF66BB6A) else Color(0xFFFFB74D)
            Box(modifier = Modifier.size(8.dp).background(dot, RoundedCornerShape(4.dp)))
            Text(
                if (accessibilityOn) "Toegankelijkheidsservice: aan" else "Toegankelijkheidsservice: uit",
                color = if (accessibilityOn) Color(0xFFA5D6A7) else Color(0xFFFFCC80),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium
            )
        }
        if (!accessibilityOn) {
            Text(
                "Nodig voor navigatie/tekst/muis in andere apps. Zonder: volume, media, app-ontvangst/installatie en tekst naar klembord werken wel.",
                color = Color(0xFF90A4AE),
                style = MaterialTheme.typography.labelSmall
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = onOpen,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (accessibilityOn) Color(0xFF263238) else Color(0xFF2DE2E6),
                    contentColor = if (accessibilityOn) Color(0xFFCFD8DC) else Color(0xFF062022)
                )
            ) {
                Text(if (accessibilityOn) "Instellingen openen" else "Service inschakelen")
            }
            if (!accessibilityOn) {
                TextButton(onClick = { showHelp = !showHelp }) { Text(if (showHelp) "Minder" else "Lukt niet?", color = Color(0xFF80D8FF)) }
            }
        }
        if (!accessibilityOn && showHelp) {
            Surface(color = Color(0xFF0F1922), shape = RoundedCornerShape(8.dp)) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "• Op veel Android TV/TV-boxen: Instellingen > Systeem/Voorkeuren > Toegankelijkheid > DDA TV Receiver.\n" +
                        "• Als het menu ontbreekt of niet opent, activeer via ADB vanaf een computer/telefoon op hetzelfde netwerk:\n" +
                        "  ${AccessibilityOpen.adbHint(context)}",
                        color = Color(0xFFB0BEC5),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}

private fun isAccessibilityEnabled(context: Context): Boolean {
    val expected = "${context.packageName}/${TvRemoteAccessibilityService::class.java.canonicalName}"
    val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
    return enabled.split(':').any {
        it.equals(expected, ignoreCase = true) || (it.contains(context.packageName) && it.contains("TvRemoteAccessibilityService"))
    }
}


private fun canInstallUnknownApps(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.packageManager.canRequestPackageInstalls() else true

private fun isBatteryUnrestricted(context: Context): Boolean {
    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) pm.isIgnoringBatteryOptimizations(context.packageName) else true
}

private fun isNetworkConnected(context: Context): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

@Composable
private fun TvPermissionChecklist(
    accessibilityOn: Boolean,
    unknownAppsAllowed: Boolean,
    batteryUnrestricted: Boolean,
    networkOk: Boolean,
    onOpenAccessibility: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Surface(color = Color(0xFF16202A), shape = RoundedCornerShape(12.dp), modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("TV permissie-checklist", style = MaterialTheme.typography.titleSmall, color = Color.White)
            ChecklistRow("Toegankelijkheidsservice", accessibilityOn, if (accessibilityOn) "Aan" else "Uit - nodig voor volledige afstandsbediening") {
                onOpenAccessibility()
            }
            ChecklistRow("Onbekende apps installeren", unknownAppsAllowed, if (unknownAppsAllowed) "Toegestaan" else "Niet toegestaan") {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    runCatching {
                        context.startActivity(android.content.Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, android.net.Uri.parse("package:${context.packageName}")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
            }
            ChecklistRow("Batterij/achtergrond onbeperkt", batteryUnrestricted, if (batteryUnrestricted) "Onbeperkt" else "Beperkt - kan verbinding onderbreken") {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    val intents = listOf(
                        android.content.Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                        android.content.Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${context.packageName}")),
                        android.content.Intent(Settings.ACTION_SETTINGS)
                    )
                    val opened = intents.any { i -> runCatching { context.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess }
                    if (!opened) android.widget.Toast.makeText(context, "Kon batterij-instellingen niet openen", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            ChecklistRow("Netwerkverbinding", networkOk, if (networkOk) "Verbonden" else "Geen netwerk") {
                runCatching { context.startActivity(android.content.Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        }
    }
}

@Composable
private fun ChecklistRow(label: String, ok: Boolean, detail: String, onFix: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Text(if (ok) "✓" else "!", color = if (ok) Color(0xFF66BB6A) else Color(0xFFFFB74D), fontWeight = FontWeight.Bold)
        Column(Modifier.weight(1f)) {
            Text(label, color = Color.White, style = MaterialTheme.typography.bodySmall)
            Text(detail, color = if (ok) Color(0xFFA5D6A7) else Color(0xFFFFCC80), style = MaterialTheme.typography.labelSmall)
        }
        if (!ok) {
            TextButton(onClick = onFix) { Text("Fix", color = Color(0xFF2DE2E6)) }
        }
    }
}
