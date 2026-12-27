package com.digitaldope.support.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.digitaldope.support.update.AppUpdates
import com.digitaldope.support.update.AppVersion
import com.digitaldope.support.update.UpdateInfo
import com.digitaldope.support.diagnostics.CrashReporter
import com.digitaldope.support.install.InstallDiagnostics
import com.digitaldope.support.install.PlayProtect
import kotlinx.coroutines.launch
import java.io.File

private sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val percent: Int) : UpdateState
    data class NeedsPermission(val apk: File) : UpdateState
    data class Failed(val message: String) : UpdateState
}

/** Checks for a newer version, downloads it and starts the installer. */
@Composable
fun UpdateSection(version: AppVersion, autoCheck: Boolean = false) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<UpdateState>(UpdateState.Idle) }
    val busy = state is UpdateState.Checking || state is UpdateState.Downloading
    LaunchedEffect(autoCheck, version) {
        if (autoCheck) {
            state = UpdateState.Checking
            state = try {
                val info = AppUpdates.latest(version)
                if (info != null && AppUpdates.isNewer(info, version)) UpdateState.Available(info) else UpdateState.UpToDate
            } catch (_: Exception) {
                UpdateState.Failed(tr("Controleren mislukt. Controleer je verbinding."))
            }
        }
    }

    fun startUpdateDownload(info: UpdateInfo) {
        state = UpdateState.Downloading(0)
        scope.launch {
            state = try {
                val apk = AppUpdates.download(context, info) { percent ->
                    state = UpdateState.Downloading(percent)
                }
                if (AppUpdates.canInstall(context)) {
                    try {
                        AppUpdates.install(context, apk)
                        UpdateState.Idle
                    } catch (e: Exception) {
                        CrashReporter.reportFlow(context, "self_update_install", e)
                        UpdateState.Failed(e.message ?: tr("Installatie kon niet worden gestart."))
                    }
                } else {
                    UpdateState.NeedsPermission(apk)
                }
            } catch (e: Exception) {
                CrashReporter.reportFlow(context, "self_update_download", e)
                UpdateState.Failed(tr("Downloaden mislukt. Controleer je verbinding en probeer opnieuw."))
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val available = state as? UpdateState.Available
        if (available != null) {
            Text(
                tr("Update beschikbaar"),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                trf("Versie %s is klaar. Je gebruikt nu versie %s.", available.info.versionName, version.name),
                style = MaterialTheme.typography.bodySmall,
            )
            Button(
                onClick = { startUpdateDownload(available.info) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(tr("Update nu"))
            }
        }

        OutlinedButton(
            onClick = {
                state = UpdateState.Checking
                scope.launch {
                    state = try {
                        val info = AppUpdates.latest(version)
                        if (info != null && AppUpdates.isNewer(info, version)) {
                            UpdateState.Available(info)
                        } else {
                            UpdateState.UpToDate
                        }
                    } catch (e: Exception) {
                        UpdateState.Failed(tr("Controleren mislukt. Controleer je verbinding."))
                    }
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (available != null) tr("Opnieuw controleren") else tr("Controleer op updates"))
        }

        when (val s = state) {
            UpdateState.Idle -> {}
            UpdateState.Checking -> {
                Text(tr("Controleren op updates…"), style = MaterialTheme.typography.bodySmall)
            }
            is UpdateState.Available -> {
                // Prominent CTA is shown above.
            }
            UpdateState.UpToDate -> Text(
                trf("Je gebruikt de nieuwste versie (%s).", version.name),
                style = MaterialTheme.typography.bodySmall,
            )
            is UpdateState.Downloading -> {
                Text(trf("Update downloaden… %d%%", s.percent), style = MaterialTheme.typography.bodySmall)
                LinearProgressIndicator(progress = { s.percent / 100f }, modifier = Modifier.fillMaxWidth())
            }
            is UpdateState.NeedsPermission -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    tr("Sta installatie toe om de update te voltooien. Tik daarna op Installeren."),
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedButton(
                    onClick = { AppUpdates.openInstallPermission(context) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(tr("Instellingen openen"))
                }
                Button(
                    onClick = {
                        if (AppUpdates.canInstall(context)) {
                            try {
                                AppUpdates.install(context, s.apk)
                                state = UpdateState.Idle
                            } catch (e: Exception) {
                                state = UpdateState.Failed(e.message ?: tr("Installatie kon niet worden gestart."))
                            }
                        } else {
                            AppUpdates.openInstallPermission(context)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(tr("Installeren"))
                }
            }
            is UpdateState.Failed -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    s.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                InstallDiagnosticsCard(InstallDiagnostics.diagnose(context, errorMessage = s.message))
            }
        }
    }

    (state as? UpdateState.Available)?.let { available ->
        AlertDialog(
            onDismissRequest = { state = UpdateState.Idle },
            title = { Text(tr("Update beschikbaar")) },
            text = { Text(trf("Update beschikbaar. Versie %s staat klaar. Je gebruikt nu versie %s. Tik op ‘Update nu’ om te installeren.", available.info.versionName, version.name)) },
            confirmButton = {
                Button(onClick = { startUpdateDownload(available.info) }) {
                    Text(tr("Update nu"))
                }
            },
            dismissButton = { TextButton(onClick = { state = UpdateState.Idle }) { Text(tr("Later")) } },
        )
    }
}
