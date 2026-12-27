package com.digitaldope.support.ui

import com.digitaldope.support.i18n.trf

import com.digitaldope.support.i18n.tr
import com.digitaldope.support.i18n.AppLanguage

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.digitaldope.support.catalog.AppCatalog
import com.digitaldope.support.drive.DriveFile
import com.digitaldope.support.drive.DriveFilesRepository
import com.digitaldope.support.drive.DriveService
import com.digitaldope.support.drive.rememberDriveAccess
import com.digitaldope.support.ui.components.DdaCard
import com.digitaldope.support.ui.components.EmptyState
import com.digitaldope.support.ui.components.ErrorState
import com.digitaldope.support.ui.components.SkeletonBlock
import com.digitaldope.support.ui.theme.accentColor
import com.digitaldope.support.ui.theme.DdaIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DriveScreen(modifier: Modifier, onBack: (() -> Unit)? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val files by produceState<List<DriveFile>?>(initialValue = null) {
        DriveFilesRepository.myFiles().catch { value = emptyList() }.collect { value = it }
    }

    var message by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var shareEmail by remember { mutableStateOf("") }
    var emptyTrashConfirm by remember { mutableStateOf(false) }
    var emptyTrashConfirm2 by remember { mutableStateOf(false) }
    var trashBusy by remember { mutableStateOf(false) }

    val driveAccess = rememberDriveAccess(
        onError = { error = it; busy = false },
        onCanceled = { error = tr("Toestemming voor Google Drive is niet gegeven."); busy = false },
    )

    fun finish() {
        busy = false
    }

    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        error = null
        message = null
        driveAccess.withToken { token ->
            val resolver = context.contentResolver
            val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "bestand"
            val size = resolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: -1L
            if (size < 0 || size > DriveService.MAX_UPLOAD_BYTES) {
                error = tr("Bestand is te groot (maximaal 100 GB) of onbekend.")
                finish()
                return@withToken
            }
            val mime = resolver.getType(uri) ?: "application/octet-stream"
            val bytes = withContext(Dispatchers.IO) {
                resolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IllegalStateException("geen stream")
            }
            val uploaded = withContext(Dispatchers.IO) { DriveService.upload(context, token, name, mime, bytes) }
            DriveFilesRepository.save(uploaded.id, name, size)
            message = trf("Geüpload naar Google Drive: %s", name)
            finish()
        }
    }

    LazyColumn(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) {
                    IconButton(onClick = onBack) { Icon(DdaIcons.Back, contentDescription = tr("Terug")) }
                }
                Text(tr("Bestanden"), style = MaterialTheme.typography.headlineMedium)
            }
        }
        item {
            DdaCard {
                Text(
                    tr("Bestanden komen in de map \"Digital Dope Support\" in jouw Google Drive. ") +
                        tr("De app ziet alleen bestanden die zij zelf heeft gemaakt."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            Button(
                onClick = { pickFile.launch(arrayOf("*/*")) },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(tr("Bestand kiezen en uploaden")) }
        }
        if (busy) item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = accentColor) }
        message?.let { item { Text(it, style = MaterialTheme.typography.bodyMedium, color = accentColor) } }
        error?.let { item { ErrorState(text = it, onRetry = null) } }

        item { Text(tr("Geüploade bestanden"), style = MaterialTheme.typography.titleMedium) }
        when {
            files == null -> items(2) { SkeletonBlock() }
            files!!.isEmpty() -> item {
                EmptyState(
                    icon = DdaIcons.File,
                    title = tr("Nog geen bestanden"),
                    text = tr("Upload een document, afbeelding of log. Je kunt het daarna delen."),
                )
            }
            else -> items(files!!, key = { it.id }) { file ->
                DdaCard(onClick = { selectedId = if (selectedId == file.id) null else file.id }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(DdaIcons.File, contentDescription = null, tint = accentColor, modifier = Modifier.padding(0.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(file.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                            Text(
                                listOfNotNull(
                                    file.sizeBytes?.let { formatSize(it) },
                                    file.createdAtMillis?.let { SimpleDateFormat("d MMM yyyy HH:mm", AppLanguage.locale).format(Date(it)) },
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (selectedId == file.id) {
                        Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            file.link?.let { link ->
                                OutlinedButton(
                                    onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) },
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text(tr("Openen")) }
                            }
                            OutlinedButton(
                                onClick = {
                                    busy = true
                                    error = null
                                    driveAccess.withToken { token ->
                                        val link = withContext(Dispatchers.IO) {
                                            DriveService.createAnyoneLink(token, file.driveFileId)
                                        }
                                        DriveFilesRepository.saveLink(file.id, link)
                                        message = tr("Link aangemaakt. Iedereen met de link kan dit bestand lezen.")
                                        finish()
                                    }
                                },
                                enabled = !busy,
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text(tr("Maak link (iedereen met link)")) }
                            OutlinedTextField(
                                value = shareEmail,
                                onValueChange = { shareEmail = it },
                                label = { Text(tr("E-mailadres van de ontvanger")) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Button(
                                onClick = {
                                    busy = true
                                    error = null
                                    driveAccess.withToken { token ->
                                        withContext(Dispatchers.IO) {
                                            DriveService.shareWithEmail(token, file.driveFileId, shareEmail)
                                        }
                                        shareEmail = ""
                                        message = tr("Gedeeld. Google stuurt een e-mail naar de ontvanger.")
                                        finish()
                                    }
                                },
                                enabled = !busy && shareEmail.isNotBlank(),
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text(tr("Delen met e-mailadres")) }
                            OutlinedButton(
                                onClick = { scope.launch { runCatching { DriveFilesRepository.forget(file.id) } } ; selectedId = null },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text(tr("Verwijderen uit lijst (bestand blijft op Drive)")) }
                        }
                    }
                }
            }
        }
        item {
            TextButton(onClick = { emptyTrashConfirm = true }, enabled = !busy && !trashBusy, modifier = Modifier.fillMaxWidth()) {
                Text(tr("Prullenbak appstore legen"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f))
            }
        }
    }

    if (emptyTrashConfirm) {
        AlertDialog(onDismissRequest = { if (!trashBusy) emptyTrashConfirm = false },
            title = { Text(tr("Prullenbak appstore legen?")) },
            text = { Text(tr("Alle apps in de appstore-prullenbak worden definitief verwijderd. Dit kan niet ongedaan worden gemaakt.")) },
            confirmButton = { Button(enabled = !trashBusy, onClick = { emptyTrashConfirm = false; emptyTrashConfirm2 = true }) { Text(tr("Doorgaan")) } },
            dismissButton = { TextButton(enabled = !trashBusy, onClick = { emptyTrashConfirm = false }) { Text(tr("Annuleren")) } })
    }
    if (emptyTrashConfirm2) {
        AlertDialog(onDismissRequest = { if (!trashBusy) emptyTrashConfirm2 = false },
            title = { Text(tr("Definitief verwijderen?")) },
            text = { Text(tr("Laatste bevestiging: alle prullenbak-items worden permanent verwijderd.")) },
            confirmButton = {
                Button(enabled = !trashBusy, onClick = {
                    trashBusy = true
                    scope.launch {
                        try {
                            val deleted = AppCatalog.observeAllForManager().first().filter { it.deleted }.map { it.id }
                            AppCatalog.purgeDeleted(deleted)
                            message = tr("Prullenbak geleegd.")
                        } catch (_: Exception) { error = tr("Prullenbak legen mislukt.") }
                        finally { trashBusy = false; emptyTrashConfirm2 = false }
                    }
                }) { Text(tr("Prullenbak legen")) }
            },
            dismissButton = { TextButton(enabled = !trashBusy, onClick = { emptyTrashConfirm2 = false }) { Text(tr("Annuleren")) } })
    }
}

private fun formatSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
    else -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
}
