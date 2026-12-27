package com.digitaldope.support.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.digitaldope.support.i18n.tr
import com.digitaldope.support.termux.TERMUX_PACKAGE
import com.digitaldope.support.termux.TERMUX_SETUP_SCRIPT
import com.digitaldope.support.termux.termuxInstalled
import com.digitaldope.support.termux.typeIntoTermux

private const val TERMUX_FDROID = "https://f-droid.org/packages/com.termux/"

private data class AdbQuickCommand(val label: String, val command: String, val note: String = "")

/** Opens Termux when it is installed; otherwise points to its F-Droid page. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TermuxSection(onOpenLibrary: (() -> Unit)? = null) {
    val context = LocalContext.current
    val installed = termuxInstalled(context)
    val clipboard = LocalClipboardManager.current
    var adbExpanded by remember { mutableStateOf(false) }
    val adbCommands = remember {
        listOf(
            AdbQuickCommand("ADB installeren (Termux)", "pkg update && pkg install -y android-tools", "Installeer ADB in Termux"),
            AdbQuickCommand("Verbinden met TV", "adb connect <TV-IP>:5555", "Vervang <TV-IP> door het IP van de TV"),
            AdbQuickCommand("Verbonden apparaten", "adb devices -l", "Controleer of de TV verbonden is"),
            AdbQuickCommand("TV toegankelijkheid aan", "adb shell settings put secure enabled_accessibility_services com.digitaldope.support.tv/com.digitaldope.support.tv.TvRemoteAccessibilityService", "Fix voor afstandsbediening/back-knop"),
            AdbQuickCommand("Toegankelijkheid inschakelen", "adb shell settings put secure accessibility_enabled 1", "Zet toegankelijkheid aan"),
            AdbQuickCommand("Toegankelijkheidsinstellingen openen", "adb shell am start -a android.settings.ACCESSIBILITY_SETTINGS", "Open instellingen op TV"),
            AdbQuickCommand("Terug-knop testen", "adb shell input keyevent 4", "Test BACK"),
            AdbQuickCommand("Home-knop testen", "adb shell input keyevent 3", "Test HOME"),
            AdbQuickCommand("App-switcher testen", "adb shell input keyevent 187", "Test recente apps"),
            AdbQuickCommand("DDA TV Receiver starten", "adb shell monkey -p com.digitaldope.support.tv -c android.intent.category.LAUNCHER 1", "Start TV-ontvanger"),
            AdbQuickCommand("ADB verbinden verbreken", "adb disconnect", "Verbreek ADB-verbinding"),
        )
    }
    var selectedAdb by remember { mutableStateOf(adbCommands.first()) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            if (installed) {
                tr("Termux is geïnstalleerd.")
            } else {
                tr("Termux is een terminal-app. Haal hem bij F-Droid.")
            },
            style = MaterialTheme.typography.bodySmall,
        )
        if (installed) {
            OutlinedButton(
                onClick = {
                    clipboard.setText(AnnotatedString(TERMUX_SETUP_SCRIPT))
                    Toast.makeText(context, tr("Plak in Termux en druk op Enter."), Toast.LENGTH_LONG).show()
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(tr("Termux-commando's installeren"))
            }
        }
        if (onOpenLibrary != null) {
            OutlinedButton(onClick = onOpenLibrary, modifier = Modifier.fillMaxWidth()) {
                Text(tr("Termux-commando's"))
            }
        }

        Text(tr("ADB-snelcommando's"), style = MaterialTheme.typography.titleSmall)
        Text(
            tr("Kies een ADB-commando en typ het in Termux of kopieer het. Vervang <TV-IP> waar nodig."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ExposedDropdownMenuBox(expanded = adbExpanded, onExpandedChange = { adbExpanded = !adbExpanded }) {
            OutlinedTextField(
                value = selectedAdb.label,
                onValueChange = {},
                readOnly = true,
                label = { Text(tr("Kies ADB-commando")) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = adbExpanded) },
                modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
            )
            ExposedDropdownMenu(expanded = adbExpanded, onDismissRequest = { adbExpanded = false }) {
                adbCommands.forEach { option ->
                    DropdownMenuItem(
                        text = { Column { Text(option.label); if (option.note.isNotBlank()) Text(option.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } },
                        onClick = { selectedAdb = option; adbExpanded = false },
                    )
                }
            }
        }
        OutlinedTextField(
            value = selectedAdb.command,
            onValueChange = {},
            readOnly = true,
            label = { Text(tr("Commando")) },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(
            onClick = {
                if (!installed) {
                    Toast.makeText(context, tr("Termux is niet geïnstalleerd."), Toast.LENGTH_SHORT).show()
                    return@OutlinedButton
                }
                val ok = typeIntoTermux(context, selectedAdb.command)
                if (ok) {
                    Toast.makeText(context, tr("Commando getypt in Termux. Controleer het en druk op Enter."), Toast.LENGTH_LONG).show()
                } else {
                    clipboard.setText(AnnotatedString(selectedAdb.command))
                    Toast.makeText(context, tr("Kon niet direct typen in Termux. Commando gekopieerd; plak in Termux."), Toast.LENGTH_LONG).show()
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(tr("Typ in Termux")) }
        OutlinedButton(
            onClick = {
                clipboard.setText(AnnotatedString(selectedAdb.command))
                Toast.makeText(context, tr("Gekopieerd."), Toast.LENGTH_SHORT).show()
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(tr("Kopieer ADB-commando")) }

        OutlinedButton(
            onClick = {
                if (installed) {
                    context.packageManager.getLaunchIntentForPackage(TERMUX_PACKAGE)
                        ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        ?.let { context.startActivity(it) }
                } else {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(TERMUX_FDROID)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (installed) tr("Termux openen") else tr("Termux ophalen bij F-Droid"))
        }
    }
}
