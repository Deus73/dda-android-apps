package com.digitaldope.support.ui

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.digitaldope.support.catalog.CatalogApp
import com.digitaldope.support.i18n.tr
import com.digitaldope.support.i18n.trf
import com.digitaldope.support.tvremote.TvRemote
import com.digitaldope.support.tvremote.TvSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface TvSendState {
    data object Idle : TvSendState
    data object Working : TvSendState
    data class Progress(val percent: Int) : TvSendState
    data class Done(val message: String) : TvSendState
    data class Error(val message: String) : TvSendState
}

@Composable
internal fun rememberTvSender(
    onMessage: (String) -> Unit = {},
): TvSenderController {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<TvSendState>(TvSendState.Idle) }
    var showDialog by remember { mutableStateOf(false) }
    var pendingCatalogApp by remember { mutableStateOf<CatalogApp?>(null) }
    var pendingApkUri by remember { mutableStateOf<Uri?>(null) }
    var pendingApkTitle by remember { mutableStateOf<String?>(null) }
    var sessionInfo by remember { mutableStateOf<TvSession?>(null) }

    fun close() {
        if (state is TvSendState.Working || state is TvSendState.Progress) return
        showDialog = false
        pendingCatalogApp = null
        pendingApkUri = null
        pendingApkTitle = null
        state = TvSendState.Idle
    }

    suspend fun resolveSession(): TvSession {
        val existing = TvRemote.loadLastSession(context)
        if (existing != null) return existing
        val found = withContext(Dispatchers.IO) { TvRemote.discover(context, 3500) }
        throw IllegalStateException(
            if (found.isEmpty()) tr("Geen DDA TV Receiver gevonden op hetzelfde netwerk. Open de ontvanger op je Android TV en scan de QR-code met de DDA-app om te koppelen. Failsafe: open het webadres dat op de TV wordt getoond.")
            else tr("DDA TV Receiver gevonden, maar nog niet gekoppeld met deze sessie. Scan de QR-code op de TV met de DDA-app om te koppelen.")
        )
    }

    fun sendCatalog(app: CatalogApp) {
        pendingCatalogApp = app
        pendingApkUri = null
        pendingApkTitle = null
        sessionInfo = TvRemote.loadLastSession(context)
        state = TvSendState.Idle
        showDialog = true
    }

    fun sendApk(uri: Uri, title: String) {
        pendingCatalogApp = null
        pendingApkUri = uri
        pendingApkTitle = title
        sessionInfo = TvRemote.loadLastSession(context)
        state = TvSendState.Idle
        showDialog = true
    }

    fun startSend() {
        val catalog = pendingCatalogApp
        val apkUri = pendingApkUri
        val apkTitle = pendingApkTitle
        scope.launch {
            state = TvSendState.Working
            try {
                val session = resolveSession()
                sessionInfo = session
                val result = withContext(Dispatchers.IO) {
                    when {
                        catalog != null -> TvRemote.sendCatalogApp(
                            context,
                            session,
                            catalog.title,
                            catalog.url,
                            catalog.packageName.takeIf { it.isNotBlank() },
                            catalog.versionCode,
                        )
                        apkUri != null -> TvRemote.sendApkFile(
                            context,
                            session,
                            apkUri,
                            apkTitle ?: "APK",
                            null,
                            null,
                        ) { pct -> state = TvSendState.Progress(pct) }
                        else -> error("Niets te verzenden")
                    }
                }
                val okMsg = trf("Verzonden naar %s. Bevestig de installatie op de TV.", session.name)
                state = TvSendState.Done(okMsg)
                onMessage(okMsg)
            } catch (e: Exception) {
                val msg = when {
                    e.message?.contains("unauthorized", true) == true || e.message?.contains("invalid_token", true) == true ->
                        tr("Sessie met Android TV is verlopen of ongeldig. Scan de QR-code op de TV opnieuw met de DDA-app.")
                    e.message?.contains("user_mismatch", true) == true ->
                        tr("Deze TV-ontvanger is gekoppeld aan een andere DDA-gebruiker.")
                    else -> e.message ?: tr("Verzenden naar Android TV mislukt.")
                }
                if (msg.contains("Sessie met Android TV is verlopen", true)) {
                    TvRemote.loadLastSession(context)?.let { TvRemote.clearSession(context, "${it.host}:${it.port}") }
                }
                state = TvSendState.Error(msg)
                onMessage(msg)
            }
        }
    }

    if (showDialog) {
        val title = when {
            pendingCatalogApp != null -> tr("Stuur naar Android TV")
            else -> tr("APK naar Android TV sturen")
        }
        val targetName = when {
            pendingCatalogApp != null -> pendingCatalogApp?.title ?: "App"
            else -> pendingApkTitle ?: "APK"
        }
        AlertDialog(
            onDismissRequest = { close() },
            title = { Text(title) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(trf("App/bestand: %s", targetName))
                    val s = sessionInfo
                    if (s != null) {
                        Text(trf("Laatste gekoppelde TV: %s (%s:%d)", s.name, s.host, s.port), style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text(tr("Nog geen gekoppelde TV-sessie bekend. Koppel eerst via ‘Android TV koppelen’ (voer het webadres van de TV in of plak de koppel-link) of scan de QR-code op de DDA TV Receiver."), style = MaterialTheme.typography.bodySmall)
                    }
                    when (val st = state) {
                        TvSendState.Idle -> {}
                        TvSendState.Working -> {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                            Text(tr("Bezig met verzenden…"))
                        }
                        is TvSendState.Progress -> {
                            LinearProgressIndicator(progress = { st.percent / 100f }, modifier = Modifier.fillMaxWidth())
                            Text(trf("Uploaden: %d%%", st.percent))
                        }
                        is TvSendState.Done -> Text(st.message, color = MaterialTheme.colorScheme.primary)
                        is TvSendState.Error -> Text(st.message, color = MaterialTheme.colorScheme.error)
                    }
                    Text(tr("Werkt alleen als de DDA TV Receiver op hetzelfde netwerk zit en is gekoppeld aan dezelfde DDA-gebruiker."), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                when (state) {
                    is TvSendState.Done, is TvSendState.Error -> TextButton(onClick = { close() }) { Text(tr("Sluiten")) }
                    TvSendState.Idle -> TextButton(onClick = { startSend() }) { Text(tr("Verzenden")) }
                    TvSendState.Working, is TvSendState.Progress -> {}
                }
            },
            dismissButton = {
                if (state is TvSendState.Idle) TextButton(onClick = { close() }) { Text(tr("Annuleren")) }
            },
        )
    }

    return TvSenderController(
        sendCatalog = { sendCatalog(it) },
        sendApk = { uri, title -> sendApk(uri, title) },
    )
}

internal class TvSenderController(
    val sendCatalog: (CatalogApp) -> Unit,
    val sendApk: (Uri, String) -> Unit,
)

@Composable
internal fun rememberSendArbitraryApkLauncher(controller: TvSenderController): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val name = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: "APK"
        controller.sendApk(uri, name)
    }
    return { launcher.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream", "*/*")) }
}
