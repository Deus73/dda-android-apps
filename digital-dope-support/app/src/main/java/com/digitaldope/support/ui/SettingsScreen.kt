package com.digitaldope.support.ui

import com.digitaldope.support.ui.components.DdaChip

import com.digitaldope.support.ui.components.SignOutDialog

import androidx.compose.material3.TextButton

import androidx.compose.material3.AlertDialog

import android.net.Uri


import android.content.Context

import android.app.Activity

import com.digitaldope.support.i18n.AppLanguage

import com.digitaldope.support.i18n.trf

import com.digitaldope.support.i18n.tr

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.digitaldope.support.calls.HostService
import com.digitaldope.support.calls.RemoteControlService
import com.digitaldope.support.calls.SessionRepository
import com.digitaldope.support.calls.TrustedViewer
import com.digitaldope.support.capture.CameraCapture
import com.digitaldope.support.notes.NotesRepository
import com.digitaldope.support.safety.SafetyPrefs
import com.digitaldope.support.termux.TERMUX_PACKAGE
import com.digitaldope.support.termux.TERMUX_PERMISSION
import com.digitaldope.support.termux.termuxInstalled
import com.digitaldope.support.update.AppUpdates
import com.digitaldope.support.BuildConfig
import android.content.pm.PackageManager
import android.os.PowerManager
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    email: String,
    modifier: Modifier = Modifier,
    onReadRules: () -> Unit,
    onSignOut: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    // Status checks are repeated each time the user comes back from system settings.
    var resumeCount by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeCount++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val accessibilityOn = remember(resumeCount) { RemoteControlService.isEnabled(context) }
    val notificationsOn = remember(resumeCount) { NotificationManagerCompat.from(context).areNotificationsEnabled() }

    var hostEnabled by remember { mutableStateOf(HostService.isEnabled(context)) }
    var confirmSignOut by remember { mutableStateOf(false) }
    var showAccessibilityHelp by remember { mutableStateOf(false) }
    var warningsShown by remember { mutableStateOf(!SafetyPrefs.repeatWarningsHidden(context)) }
    var trustedVersion by remember { mutableIntStateOf(0) }
    val shareCode by produceState<String?>(initialValue = null) {
        value = runCatching { NotesRepository.myShareCode() }.getOrNull()
    }
    val trusted by produceState<List<TrustedViewer>>(initialValue = emptyList(), key1 = trustedVersion) {
        value = runCatching { SessionRepository.listTrusted() }.getOrDefault(emptyList())
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(tr("Instellingen"), style = MaterialTheme.typography.headlineMedium)

        Text(tr("Taal"), style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DdaChip(
                label = "Nederlands",
                selected = AppLanguage.code == AppLanguage.DUTCH,
                onClick = { switchLanguage(context, AppLanguage.DUTCH) },
            )
            DdaChip(
                label = "English",
                selected = AppLanguage.code == AppLanguage.ENGLISH,
                onClick = { switchLanguage(context, AppLanguage.ENGLISH) },
            )
        }

        Text(trf("Ingelogd als %s", email), style = MaterialTheme.typography.bodyMedium)
        shareCode?.let { code ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(trf("Jouw deelcode: %s", code), style = MaterialTheme.typography.bodyMedium)
                com.digitaldope.support.ui.components.CopyButton(text = code, label = tr("Kopieer"))
            }
        }

        if (!LocalIsTelevision.current) {
        HorizontalDivider()
        Text(tr("Ondersteuning"), style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(tr("Klaar voor ondersteuning"))
            Switch(
                checked = hostEnabled,
                onCheckedChange = {
                    hostEnabled = it
                    HostService.setEnabled(context, it)
                },
            )
        }
        Text(
            tr("Als dit aan staat, komen verzoeken om hulp binnen. Er verschijnt dan een vaste melding."),
            style = MaterialTheme.typography.bodySmall,
        )

        HorizontalDivider()
        Text(tr("Meldingen"), style = MaterialTheme.typography.titleMedium)
        Text(
            if (notificationsOn) tr("Meldingen staan aan.") else tr("Meldingen staan UIT. Verzoeken worden dan niet getoond."),
            style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedButton(
            onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(tr("Meldingen instellen"))
        }

        HorizontalDivider()
        Text(tr("Bediening op afstand"), style = MaterialTheme.typography.titleMedium)
        Text(
            if (accessibilityOn) {
                tr("Toegankelijkheid staat aan. De ondersteuner kan tikken en vegen, na jouw toestemming.")
            } else {
                tr("Toegankelijkheid staat UIT. Zet die aan om bediening op afstand toe te staan.")
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedButton(
            onClick = { showAccessibilityHelp = true },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(tr("Toegankelijkheid instellen"))
        }
        if (showAccessibilityHelp) {
            AccessibilityHelpDialog(
                onAccessibility = {
                    showAccessibilityHelp = false
                    context.startActivity(
                        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                },
                onAppInfo = {
                    showAccessibilityHelp = false
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                            .setData(Uri.parse("package:${context.packageName}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                },
                onDismiss = { showAccessibilityHelp = false },
            )
        }

        HorizontalDivider()
        Text(tr("Vertrouwde personen"), style = MaterialTheme.typography.titleMedium)
        Text(
            tr("Bij deze personen vraagt het toestel de volgende keer niet meer om toestemming. ") +
                tr("Trek het vertrouwen in als je dat niet meer wilt."),
            style = MaterialTheme.typography.bodySmall,
        )
        if (trusted.isEmpty()) {
            Text(tr("Nog niemand."), style = MaterialTheme.typography.bodyMedium)
        }
        trusted.forEach { person ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(person.email ?: tr("Onbekend account"), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        if (person.control) tr("Mag ook bedienen") else tr("Mag alleen meekijken"),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                runCatching { SessionRepository.revokeTrust(person.uid) }
                                trustedVersion++
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(tr("Vertrouwen intrekken"))
                    }
                }
            }
        }
        }

        HorizontalDivider()
        Text(tr("Achtergrondactiviteit"), style = MaterialTheme.typography.titleMedium)
        BackgroundSection()

        if (!LocalIsTelevision.current) {
            HorizontalDivider()
            Text(tr("Toestemmingen"), style = MaterialTheme.typography.titleMedium)
            val installOk = remember(resumeCount) { AppUpdates.canInstall(context) }
            PermissionRow(
                title = tr("Updates installeren"),
                status = if (installOk) {
                    tr("Toegestaan. Een update kun je direct installeren.")
                } else {
                    tr("Nog niet toegestaan. Zonder dit kun je geen update installeren.")
                },
                action = if (installOk) null else tr("Toestaan"),
                onAction = { AppUpdates.openInstallPermission(context) },
            )
            val termuxOn = remember(resumeCount) { termuxInstalled(context) }
            val termuxAllowed = remember(resumeCount) {
                context.checkSelfPermission(TERMUX_PERMISSION) == PackageManager.PERMISSION_GRANTED
            }
            PermissionRow(
                title = tr("Termux-commando's"),
                status = when {
                    !termuxOn -> tr("Termux is niet geïnstalleerd. Met Termux kun je commando's uitvoeren die support vraagt.")
                    !termuxAllowed -> tr("Termux is geïnstalleerd. De app vraagt het recht bij het eerste verzoek van support.")
                    else -> tr("Termux is klaar voor commando's van support.")
                },
                action = if (termuxOn) tr("Termux openen") else tr("Termux ophalen bij F-Droid"),
                onAction = {
                    if (termuxOn) {
                        context.packageManager.getLaunchIntentForPackage(TERMUX_PACKAGE)
                            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            ?.let { context.startActivity(it) }
                    } else {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://f-droid.org/packages/com.termux/"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                },
            )
            val batteryOk = remember(resumeCount) {
                context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true
            }
            PermissionRow(
                title = tr("Batterij"),
                status = if (batteryOk) {
                    tr("Niet beperkt. De app blijft beter bereikbaar.")
                } else {
                    tr("Android kan de app stoppen om batterij te sparen. Zet de beperking uit.")
                },
                action = if (batteryOk) null else tr("Batterij-instellingen"),
                onAction = {
                    val intents = listOf(
                        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${context.packageName}")),
                        Intent(Settings.ACTION_SETTINGS),
                    )
                    val opened = intents.any { i -> runCatching { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess }
                    if (!opened) android.widget.Toast.makeText(context, "Kon batterij-instellingen niet openen", android.widget.Toast.LENGTH_SHORT).show()
                },
            )
            PermissionRow(
                title = tr("Foto's en video's"),
                status = if (CameraCapture.hasCamera(context)) {
                    tr("Een camera-app is gevonden. Je maakt foto's en video's met de bijlageknop in de chat. De app vraagt zelf geen cameratoestemming.")
                } else {
                    tr("Geen camera gevonden. Je kunt wel bestanden kiezen.")
                },
                action = null,
                onAction = {},
            )
            PermissionRow(
                title = tr("Google Drive"),
                status = tr("Bestanden en opnames gaan via Google Drive. Bij het eerste versturen vraagt de app om toegang tot je Google-account."),
                action = null,
                onAction = {},
            )
            PermissionRow(
                title = tr("Schermdeling"),
                status = tr("Als support je scherm wil zien, vraagt Android altijd om jouw toestemming."),
                action = null,
                onAction = {},
            )
        }

        HorizontalDivider()
        Text(tr("Veiligheid"), style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(tr("Herhaalde waarschuwingen tonen"))
            Switch(
                checked = warningsShown,
                onCheckedChange = {
                    warningsShown = it
                    SafetyPrefs.setRepeatWarningsHidden(context, !it)
                },
            )
        }
        OutlinedButton(onClick = onReadRules, modifier = Modifier.fillMaxWidth()) {
            Text(tr("Veiligheidsregels opnieuw lezen"))
        }

        HorizontalDivider()
        Text(tr("Geavanceerd"), style = MaterialTheme.typography.titleMedium)
        DeveloperOptionsRow()

        HorizontalDivider()
        Button(onClick = { confirmSignOut = true }, modifier = Modifier.fillMaxWidth()) {
            Text(tr("Uitloggen"))
        }
        if (confirmSignOut) {
            SignOutDialog(
                onConfirm = {
                    confirmSignOut = false
                    onSignOut()
                },
                onDismiss = { confirmSignOut = false },
            )
        }
        Text(
            trf("Versie %s (%d)", BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
            Text(tr("Terug"))
        }
    }
}

/** One permission or setting: what it does now, and a button when something can be changed. */
@Composable
private fun PermissionRow(title: String, status: String, action: String?, onAction: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (action != null) {
            OutlinedButton(onClick = onAction, modifier = Modifier.fillMaxWidth()) {
                Text(action)
            }
        }
    }
}

/** Opens the developer options when they are on; otherwise explains how to switch them on. */
@Composable
private fun DeveloperOptionsRow() {
    val context = LocalContext.current
    var askToEnable by remember { mutableStateOf(false) }
    com.digitaldope.support.loaner.LoanerSettingsSection()

    OutlinedButton(
        onClick = {
            if (developerOptionsOn(context)) {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } else {
                askToEnable = true
            }
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(tr("Ontwikkelaarsopties openen"))
    }
    if (askToEnable) {
        AlertDialog(
            onDismissRequest = { askToEnable = false },
            title = { Text(tr("Ontwikkelaarsopties staan uit")) },
            text = {
                Text(
                    tr("Zet ze eerst aan. Open Over de telefoon, tik zeven keer op het buildnummer en kom daarna terug. Tik dan opnieuw op deze knop."),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        askToEnable = false
                        context.startActivity(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    },
                ) {
                    Text(tr("Over de telefoon openen"))
                }
            },
            dismissButton = { TextButton(onClick = { askToEnable = false }) { Text(tr("Annuleren")) } },
        )
    }
}

private fun developerOptionsOn(context: Context): Boolean =
    Settings.Global.getInt(context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1

/** Saves the language and rebuilds the screens, so the change shows at once. */
private fun switchLanguage(context: Context, language: String) {
    AppLanguage.save(context, language)
    (context as? Activity)?.recreate()
}

/** Some devices block the accessibility switch for apps installed outside the store. This explains the way round. */
@Composable
private fun AccessibilityHelpDialog(onAccessibility: () -> Unit, onAppInfo: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Toegankelijkheid aanzetten")) },
        text = {
            Text(
                tr("Op sommige toestellen moet je dit eerst toestaan. Open App-info, tik op ⋮ en kies Beperkte instellingen toestaan. Ga daarna terug naar Toegankelijkheid en zet de schakelaar aan."),
            )
        },
        confirmButton = { Button(onClick = onAccessibility) { Text(tr("Toegankelijkheid openen")) } },
        dismissButton = { TextButton(onClick = onAppInfo) { Text(tr("App-info openen")) } },
    )
}
