package com.digitaldope.support.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.digitaldope.support.i18n.tr
import com.digitaldope.support.i18n.trf
import com.digitaldope.support.notes.NotesRepository
import com.digitaldope.support.profile.AvatarRepository
import com.digitaldope.support.profile.ProfileDetails
import com.digitaldope.support.profile.ProfileRepository
import com.digitaldope.support.ui.components.Avatar
import com.digitaldope.support.ui.components.CopyButton
import com.digitaldope.support.ui.components.CompactSection
import com.digitaldope.support.ui.components.DdaCard
import com.digitaldope.support.ui.components.DdaChip
import com.digitaldope.support.ui.components.SignOutDialog
import com.digitaldope.support.ui.theme.DdaIcons
import com.digitaldope.support.ui.theme.ThemeMode
import com.digitaldope.support.ui.theme.accentColor
import com.digitaldope.support.update.AppVersion
import kotlinx.coroutines.launch

@Composable
fun ProfileScreen(
    email: String,
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
    modifier: Modifier,
    version: AppVersion,
    onOpenSettings: (() -> Unit)? = null,
    onOpenTermuxLibrary: (() -> Unit)? = null,
    onOpenAuditLog: (() -> Unit)? = null,
    onSignOut: () -> Unit,
) {
    var confirmSignOut by remember { mutableStateOf(false) }
    var avatarVersion by remember { mutableIntStateOf(0) }
    var avatarFailed by remember { mutableStateOf(false) }
    var detailsOpen by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tv = LocalIsTelevision.current
    val shareCode by produceState<String?>(initialValue = null) {
        value = runCatching { NotesRepository.myShareCode() }.getOrNull()
    }
    val avatar by produceState<ImageBitmap?>(initialValue = null, key1 = avatarVersion) {
        value = runCatching { AvatarRepository.load()?.let(AvatarRepository::toImage) }.getOrNull()
    }
    val details by produceState<ProfileDetails?>(initialValue = null, key1 = avatarVersion) {
        value = runCatching { ProfileRepository.load() }.getOrDefault(ProfileDetails())
    }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                avatarFailed = false
                runCatching { AvatarRepository.save(context, uri) }
                    .onSuccess { avatarVersion++ }
                    .onFailure { avatarFailed = true }
            }
        }
    }
    val removePhoto: () -> Unit = {
        scope.launch {
            avatarFailed = false
            runCatching { AvatarRepository.remove() }
                .onSuccess { avatarVersion++ }
                .onFailure { avatarFailed = true }
        }
    }

    LazyColumn(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(tr("Profiel"), style = MaterialTheme.typography.headlineMedium)
                Text(tr("Je account, gegevens en voorkeuren op één plek."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            DdaCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PhotoMenu(
                        name = email,
                        image = avatar,
                        onPick = { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        onRemove = if (avatar != null) removePhoto else null,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            displayName(details, email),
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        InfoLine(tr("E-mail"), details?.contactEmail?.ifBlank { email } ?: email)
                    }
                    if (details != null) {
                        TextButton(onClick = { detailsOpen = true }) {
                            Text(tr("Gegevens aanpassen"))
                        }
                    }
                }
                CompactSection(tr("Mijn gegevens")) {
                    details?.whatsapp?.takeIf { it.isNotBlank() }?.let { InfoLine(tr("WhatsApp"), it) }
                    details?.birthDate?.takeIf { it.isNotBlank() }?.let { InfoLine(tr("Geboortedatum"), it) }
                    details?.address?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
                shareCode?.let { code ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(trf("Deelcode: %s", code), style = MaterialTheme.typography.bodyMedium)
                            CopyButton(text = code, label = "Copy")
                        }
                        TextButton(onClick = { confirmSignOut = true }) { Text(tr("Uitloggen")) }
                    }
                }
                if (avatarFailed) {
                    Text(
                        tr("Foto opslaan mislukt. Kies een andere foto."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                if (detailsOpen) {
                    details?.let { current ->
                        AlertDialog(
                            onDismissRequest = { detailsOpen = false },
                            text = {
                                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                                    ProfileDetailsCard(
                                        details = current,
                                        loginEmail = email,
                                        onSaved = {
                                            avatarVersion++
                                            detailsOpen = false
                                        },
                                    )
                                }
                            },
                            confirmButton = { TextButton(onClick = { detailsOpen = false }) { Text(tr("Sluiten")) } },
                        )
                    }
                }
            }
        }
        item {
            CompactSection(tr("Weergave")) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(tr("Weergave"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ThemeMode.entries.forEach { mode ->
                    DdaChip(label = mode.label, selected = themeMode == mode, onClick = { onThemeMode(mode) })
                }
            }
            }
        }
        item {
            CompactSection(tr("Updates")) { UpdateSection(version) }
        }
        if (!tv) {
            item {
                CompactSection("Termux") { DdaCard { TermuxSection(onOpenLibrary = onOpenTermuxLibrary) } }
            }
            item {
                CompactSection("Shizuku") { DdaCard { ShizukuSection() } }
            }
        }
        item {
            CompactSection(tr("Toestemmingen")) {
                if (onOpenSettings != null) {
                    DdaCard {
                        Text(tr("Beheer app-toestemmingen, meldingen en achtergrondtoegang."), style = MaterialTheme.typography.bodySmall)
                        OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
                            Text(tr("Toestemmingen openen"))
                        }
                    }
                } else {
                    BackgroundSection()
                }
            }
        }
        if (onOpenAuditLog != null) {
            item {
                OutlinedButton(onClick = onOpenAuditLog, modifier = Modifier.fillMaxWidth()) { Text(tr("Auditlog staff-acties")) }
            }
        }
        if (shareCode == null) {
            item {
                Button(onClick = { confirmSignOut = true }, modifier = Modifier.fillMaxWidth()) { Text(tr("Uitloggen")) }
            }
        }
        item {
            if (confirmSignOut) {
                SignOutDialog(
                    onConfirm = {
                        confirmSignOut = false
                        onSignOut()
                    },
                    onDismiss = { confirmSignOut = false },
                )
            }
        }
    }
}

/** The profile picture. Tap it to choose a new one, or to remove the current one. */
@Composable
private fun PhotoMenu(name: String, image: ImageBitmap?, onPick: () -> Unit, onRemove: (() -> Unit)?) {
    var open by remember { mutableStateOf(false) }
    Box {
        Avatar(
            name = name,
            color = accentColor,
            modifier = Modifier.size(56.dp).clickable { open = true },
            image = image,
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(20.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                DdaIcons.Plus,
                contentDescription = tr("Foto wijzigen"),
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(14.dp),
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(tr("Foto kiezen")) },
                onClick = {
                    open = false
                    onPick()
                },
            )
            if (onRemove != null) {
                DropdownMenuItem(
                    text = { Text(tr("Foto verwijderen")) },
                    onClick = {
                        open = false
                        onRemove()
                    },
                )
            }
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Text(
        "$label: $value",
        style = MaterialTheme.typography.bodySmall,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

private fun displayName(details: ProfileDetails?, email: String): String =
    listOfNotNull(details?.firstName, details?.lastName).joinToString(" ").trim().ifBlank { email }
