package com.digitaldope.support.termux

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.digitaldope.support.i18n.tr
import com.digitaldope.support.i18n.trf
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/** A request older than this is no longer offered, so an old request cannot be approved by accident. */
private const val MAX_AGE_MILLIS = 5 * 60_000L

/**
 * Shows support's requests and asks the customer first. Nothing runs without a tap on "Toestaan".
 * Put this once in the app, so it works on every screen.
 */
@Composable
fun TermuxRequestHost() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pending by remember { TermuxRequests.pendingForMe().catch { emit(emptyList()) } }.collectAsState(initial = emptyList())
    val now = System.currentTimeMillis()
    val request = pending.firstOrNull { it.createdAtMillis?.let { created -> now - created < MAX_AGE_MILLIS } ?: true }

    var waitingForPermission by remember { mutableStateOf<TermuxRequest?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val waiting = waitingForPermission
        waitingForPermission = null
        if (waiting != null) {
            scope.launch {
                if (granted) {
                    runCommand(context, waiting)
                } else {
                    TermuxRequests.setStatus(waiting.id, "failed", tr("Toestemming voor Termux is niet gegeven."))
                }
            }
        }
    }

    request?.let { current ->
        val command = TermuxCommand.byId(current.commandId)
        AlertDialog(
            onDismissRequest = {},
            title = { Text(tr("Opdracht van support")) },
            text = {
                Text(
                    trf("Support vraagt: %s. %s", tr(command?.label ?: current.commandId), tr(command?.description.orEmpty())) +
                        "\n" + tr("Dit draait in Termux op je toestel. Stel alleen toe als je hier zelf mee instemt."),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            TermuxRequests.setStatus(current.id, "approved")
                            if (!termuxInstalled(context)) {
                                TermuxRequests.setStatus(current.id, "failed", tr("Termux is niet geïnstalleerd."))
                                return@launch
                            }
                            val granted = ContextCompat.checkSelfPermission(context, TERMUX_PERMISSION) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                runCommand(context, current)
                            } else {
                                waitingForPermission = current
                                permissionLauncher.launch(TERMUX_PERMISSION)
                            }
                        }
                    },
                ) {
                    Text(tr("Toestaan"))
                }
            },
            dismissButton = {
                TextButton(onClick = { scope.launch { TermuxRequests.setStatus(current.id, "denied") } }) {
                    Text(tr("Weigeren"))
                }
            },
        )
    }
}

/** Starts the command in Termux. The output comes back to [TermuxResultReceiver]. */
private suspend fun runCommand(context: Context, request: TermuxRequest) {
    val command = TermuxCommand.byId(request.commandId)
    if (command == null) {
        TermuxRequests.setStatus(request.id, "failed", tr("Onbekende opdracht."))
        return
    }
    val result = PendingIntent.getBroadcast(
        context,
        request.id.hashCode(),
        Intent(context, TermuxResultReceiver::class.java).putExtra(EXTRA_TERMUX_REQUEST_ID, request.id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
    )
    runCatching { ContextCompat.startForegroundService(context, termuxRunIntent(command, result)) }
        .onFailure { TermuxRequests.setStatus(request.id, "failed", tr("Termux kon de opdracht niet starten.")) }
}
