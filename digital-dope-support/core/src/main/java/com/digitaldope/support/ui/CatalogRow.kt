package com.digitaldope.support.ui

import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.digitaldope.support.catalog.CatalogApp
import com.digitaldope.support.catalog.CatalogValidation
import com.digitaldope.support.i18n.tr
import com.digitaldope.support.i18n.trf
import com.digitaldope.support.profile.AvatarRepository
import com.digitaldope.support.ui.components.DdaCard
import com.digitaldope.support.ui.theme.DdaIcons

private const val MOBILECONFIG_INSTALLER_URL = "https://deus73.github.io/mobileconfig-installer/"

@Composable
internal fun CatalogRow(
    app: CatalogApp,
    installedVersion: Long?,
    updateAvailable: Boolean,
    installing: Boolean,
    progress: Int,
    onOpen: () -> Unit,
) {
    val context = LocalContext.current
    val image = remember(app.iconBase64) { AvatarRepository.toImage(app.iconBase64) }
    val size = app.sizeBytes?.let { Formatter.formatShortFileSize(context, it) } ?: tr("Grootte onbekend")
    val status = when {
        installing -> if (progress >= 0) "$progress%" else tr("APK ophalen…")
        app.kind == "mobileconfig" -> tr("Profiel openen")
        !CatalogValidation.isAndroidApk(app.kind) -> tr("Downloaden")
        updateAvailable -> tr("Bijwerken")
        installedVersion != null -> tr("Geïnstalleerd")
        else -> tr("Installeren")
    }
    val statusColor = when {
        installing -> MaterialTheme.colorScheme.primary
        updateAvailable -> MaterialTheme.colorScheme.error
        installedVersion != null -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.primary
    }
    DdaCard(onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (image != null) {
                Image(image, contentDescription = null, modifier = Modifier.size(46.dp))
            } else {
                Icon(
                    DdaIcons.Apps,
                    contentDescription = tr("Geen app-icoon beschikbaar"),
                    modifier = Modifier.size(46.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(app.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (app.downloads == 0L || app.downloads == null) {
                        Text(tr("Nieuw"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text(
                    CatalogValidation.platform(app.kind) + " · " + size,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    trf("%d downloads", app.downloads),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val trust = CatalogValidation.trustStatus(app)
                val (trustText, trustColor) = when (trust) {
                    "trusted_dda" -> tr("Vertrouwde DDA-app") to MaterialTheme.colorScheme.primary
                    "trusted_source" -> tr("Vertrouwde bron") to MaterialTheme.colorScheme.onSurfaceVariant
                    else -> tr("Externe app - controleer bron") to MaterialTheme.colorScheme.error
                }
                Text(trustText, style = MaterialTheme.typography.bodySmall, color = trustColor)
                if (CatalogValidation.isIso(app.kind)) {
                    val boot = when (app.bootable) { true -> tr("Bootable"); false -> tr("Niet bootable"); null -> tr("Bootable onbekend") }
                    val mode = when (app.bootMode.lowercase()) {
                        "uefi" -> "UEFI"
                        "mbr" -> "MBR"
                        "both" -> "UEFI+MBR"
                        else -> tr("UEFI/MBR onbekend")
                    }
                    Text("$boot · $mode", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(status, style = MaterialTheme.typography.labelLarge, color = statusColor)
                Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (installing) {
            if (progress >= 0) {
                LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        }
    }
}

@Composable
internal fun CatalogDetailsDialog(
    app: CatalogApp,
    canManage: Boolean,
    enabled: Boolean,
    installedVersion: Long?,
    updateAvailable: Boolean,
    installing: Boolean,
    progress: Int,
    onDismiss: () -> Unit,
    onInstall: () -> Unit,
    onCancel: () -> Unit,
    onShare: () -> Unit,
    onBrowser: () -> Unit,
    onSendToTv: (() -> Unit)? = null,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onRestore: (() -> Unit)? = null,
    onUninstall: () -> Unit,
) {
    val context = LocalContext.current
    val image = remember(app.iconBase64) { AvatarRepository.toImage(app.iconBase64) }
    val size = app.sizeBytes?.let { Formatter.formatShortFileSize(context, it) } ?: tr("Grootte onbekend")
    val firstAction = remember { FocusRequester() }
    LaunchedEffect(installing) {
        withFrameNanos { }
        runCatching { firstAction.requestFocus() }
    }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.large,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (image != null) {
                        Image(image, contentDescription = null, modifier = Modifier.size(52.dp))
                    } else {
                        Icon(
                            DdaIcons.Apps,
                            contentDescription = tr("Geen app-icoon beschikbaar"),
                            modifier = Modifier.size(52.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(app.title, style = MaterialTheme.typography.headlineSmall)
                        Text(
                            CatalogValidation.typeLabel(app.kind) + " · " + size,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (app.description.isNotBlank()) {
                    Text(app.description, style = MaterialTheme.typography.bodyMedium)
                }
                Text(trf("%d downloads", app.downloads), style = MaterialTheme.typography.bodyMedium)
                val trust = CatalogValidation.trustStatus(app)
                val (trustText, trustColor) = when (trust) {
                    "trusted_dda" -> tr("Vertrouwd: officiële DDA-app") to MaterialTheme.colorScheme.primary
                    "trusted_source" -> tr("Vertrouwde bron (GitHub/DDA-downloads)") to MaterialTheme.colorScheme.onSurfaceVariant
                    else -> tr("Externe app — controleer bron en pakketnaam voor installatie") to MaterialTheme.colorScheme.error
                }
                Text(trustText, style = MaterialTheme.typography.bodySmall, color = trustColor)
                if (app.packageName.isNotBlank()) {
                    Text(tr("Pakket") + ": " + app.packageName, style = MaterialTheme.typography.bodySmall)
                }
                if (app.versionCode != null) {
                    Text(tr("Versiecode") + ": " + app.versionCode, style = MaterialTheme.typography.bodySmall)
                }
                if (app.sha256.isNotBlank()) {
                    Text(tr("SHA-256") + ": " + app.sha256.take(16) + "…" + app.sha256.takeLast(8) + " · " + tr("gecontroleerd bij download"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (installedVersion != null) {
                    Text(tr("Geïnstalleerd") + " · " + tr("Versiecode") + " " + installedVersion, style = MaterialTheme.typography.bodySmall)
                }
                if (updateAvailable) {
                    Text(tr("Nieuwere versie beschikbaar."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                }
                if (app.deleted) {
                    Text(tr("Deze vermelding is verwijderd uit de appstore en kan worden hersteld."),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                }
                if (installing) {
                    if (progress >= 0) {
                        LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Text(tr("APK ophalen…") + if (progress >= 0) " $progress%" else "", style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier.fillMaxWidth().focusRequester(firstAction),
                    ) { Text(tr("Annuleren")) }
                } else if (!app.deleted) {
                    val primaryLabel = when {
                        app.kind == "mobileconfig" -> tr("Profiel openen")
                        !CatalogValidation.isAndroidApk(app.kind) -> tr("Downloaden")
                        updateAvailable -> tr("Bijwerken")
                        installedVersion != null -> tr("Opnieuw installeren")
                        else -> tr("Installeren")
                    }
                    Button(
                        onClick = onInstall,
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth().focusRequester(firstAction),
                    ) { Text(primaryLabel) }
                }
                if (!app.deleted) {
                    OutlinedButton(onClick = onShare, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                        Text(tr("Link delen"))
                    }
                }
                if (!app.deleted && CatalogValidation.isAndroidApk(app.kind) && onSendToTv != null) {
                    OutlinedButton(onClick = onSendToTv, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                        Text(tr("Stuur naar Android TV"))
                    }
                    Text(tr("Stuurt deze app vanuit de DDA-app naar een gekoppelde DDA TV Receiver op hetzelfde netwerk."),
                        style = MaterialTheme.typography.bodySmall)
                }
                if (!app.deleted && CatalogValidation.isAndroidApk(app.kind) && installedVersion != null && app.packageName.isNotBlank()) {
                    val launchIntent = remember(app.packageName, installedVersion) {
                        context.packageManager.getLaunchIntentForPackage(app.packageName)
                    }
                    if (launchIntent != null) {
                        OutlinedButton(
                            onClick = { runCatching { context.startActivity(launchIntent) } },
                            enabled = enabled,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(tr("App openen")) }
                    }
                }
                if (!app.deleted && app.kind == "mobileconfig") {
                    OutlinedButton(
                        onClick = {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(MOBILECONFIG_INSTALLER_URL))) }
                        },
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(tr("Installatiehulp openen")) }
                }
                if (!app.deleted && CatalogValidation.isAndroidApk(app.kind) && installedVersion != null && app.packageName.isNotBlank()) {
                    OutlinedButton(onClick = onUninstall, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                        Text(tr("De-installeren"))
                    }
                    Text(tr("Verwijdert de app van dit toestel, niet uit de catalogus. Android vraagt om bevestiging."),
                        style = MaterialTheme.typography.bodySmall)
                }
                if (!app.deleted) {
                    OutlinedButton(onClick = onBrowser, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                        Text(tr("Openen in browser"))
                    }
                }
                if (canManage) {
                    Text(tr("Appstore beheren"), style = MaterialTheme.typography.titleMedium)
                    if (!app.deleted) {
                        OutlinedButton(onClick = onEdit, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                            Text(tr("App bewerken"))
                        }
                        OutlinedButton(
                            onClick = onDelete,
                            enabled = enabled,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        ) { Text(tr("Verwijderen uit appstore")) }
                        Text(tr("Verwijdert de vermelding uit de appstore, maar je kunt deze herstellen. Geïnstalleerde apps en het downloadbestand blijven bestaan."),
                            style = MaterialTheme.typography.bodySmall)
                    } else if (onRestore != null) {
                        Button(onClick = onRestore, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                            Text(tr("Herstellen in appstore"))
                        }
                    }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                    Text(tr("Sluiten"))
                }
            }
        }
    }
}
