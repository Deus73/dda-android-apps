package com.digitaldope.support.loaner

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import com.digitaldope.support.ui.components.DdaCard
import kotlinx.coroutines.launch

@Composable
fun LoanerSettingsSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cfg by remember { mutableStateOf(LoanerStore.get(context)) }
    var pin by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var showPinDialog by remember { mutableStateOf(false) }
    val uid = LoanerRepository.currentUid()

    val locationPerms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { /* best effort */ }

    fun save(newCfg: LoanerConfig) {
        val clamped = newCfg.copy(locationIntervalMinutes = LoanerDefaults.clampInterval(newCfg.locationIntervalMinutes))
        LoanerStore.save(context, clamped)
        cfg = clamped
        if (clamped.enabled) LoanerService.start(context) else LoanerService.stop(context)
        val userId = uid
        if (userId != null) {
            scope.launch { runCatching { LoanerRepository.ensureDevice(userId, clamped.deviceName); LoanerRepository.setConfig(userId, clamped) } }
        }
    }

    DdaCard(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Leentoestel-beveiliging", style = MaterialTheme.typography.titleMedium)
            Text("Voor eigen leentoestellen: vergrendelbericht, periodieke locatie en remote commando's.", style = MaterialTheme.typography.bodySmall)

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Leentoestel-modus")
                Switch(checked = cfg.enabled, onCheckedChange = { enabled ->
                    if (enabled) {
                        locationPerms.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                    }
                    save(cfg.copy(enabled = enabled, locked = if (!enabled) false else cfg.locked))
                    status = if (enabled) "Leentoestel-modus ingeschakeld." else "Leentoestel-modus uitgeschakeld."
                })
            }

            OutlinedTextField(cfg.deviceName, { save(cfg.copy(deviceName = it)) }, label = { Text("Toestelnaam (bijv. Leentoestel 1)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(cfg.message, { save(cfg.copy(message = it)) }, label = { Text("Bericht op vergrendelscherm") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
            OutlinedTextField(cfg.ownerContact, { save(cfg.copy(ownerContact = it)) }, label = { Text("Contact eigenaar (tel.)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(cfg.locationIntervalMinutes.toString(), {
                val v = it.filter { c -> c.isDigit() }.toIntOrNull() ?: cfg.locationIntervalMinutes
                save(cfg.copy(locationIntervalMinutes = v))
            }, label = { Text("Locatie-interval (minuten, 5-1440)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    save(cfg.copy(locked = true))
                    LoanerLockActivity.show(context)
                    val userId = uid
                    if (userId != null) scope.launch { runCatching { LoanerRepository.setLocked(userId, true) } }
                    status = "Vergrendelscherm geactiveerd."
                }, enabled = cfg.enabled) { Text("Vergrendel nu") }

                OutlinedButton(onClick = {
                    save(cfg.copy(locked = false))
                    val userId = uid
                    if (userId != null) scope.launch { runCatching { LoanerRepository.setLocked(userId, false) } }
                    status = "Vergrendeling uit."
                }, enabled = cfg.enabled) { Text("Ontgrendel") }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { showPinDialog = true }) { Text(if (LoanerSecurity.hasPin(context)) "Pincode wijzigen" else "Pincode instellen") }
                OutlinedButton(onClick = { LoanerService.locateNow(context); status = "Locatie-update aangevraagd." }, enabled = cfg.enabled) { Text("Stuur locatie nu") }
            }

            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            val admin = LoanerAdminReceiver.componentName(context)
            val adminActive = dpm.isAdminActive(admin)
            val deviceOwner = runCatching { dpm.isDeviceOwnerApp(context.packageName) }.getOrDefault(false)
            Text(
                if (deviceOwner) "Hardening: device owner actief (maximale bescherming / kiosk mogelijk)."
                else if (adminActive) "Hardening: apparaatbeheerder actief. Voor volledige kiosk: device owner via ADB instellen."
                else "Hardening: beheerder nog niet actief. Activeer voor sterkere bescherming.",
                style = MaterialTheme.typography.bodySmall
            )
            if (!deviceOwner) {
                Text(
                    "Volledige kiosk (aanrader leentoestel): verwijder Google-accounts van het toestel en voer via ADB uit: adb shell dpm set-device-owner com.digitaldope.support/com.digitaldope.support.loaner.LoanerAdminReceiver",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    val i = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                        putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin)
                        putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "DDA leentoestel-beveiliging gebruikt apparaatbeheer om het toestel te beschermen.")
                    }
                    context.startActivity(i)
                }) { Text("Activeer beheerder") }
                OutlinedButton(onClick = { context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }) { Text("Beveiligingsinstellingen") }
            }

            status?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
        }
    }

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = { showPinDialog = false; pin = ""; pin2 = "" },
            title = { Text("Beheerder-pincode") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(pin, { pin = it.filter(Char::isDigit).take(8) }, label = { Text("Nieuwe pincode") }, singleLine = true)
                    OutlinedTextField(pin2, { pin2 = it.filter(Char::isDigit).take(8) }, label = { Text("Herhaal pincode") }, singleLine = true)
                    Text("Gebruik deze pincode om het vergrendelscherm lokaal te ontgrendelen.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(onClick = {
                    when {
                        pin.length < 4 -> status = "Pincode moet minimaal 4 cijfers zijn."
                        pin != pin2 -> status = "Pincodes komen niet overeen."
                        else -> { LoanerSecurity.setPin(context, pin); status = "Pincode opgeslagen."; showPinDialog = false; pin = ""; pin2 = "" }
                    }
                }) { Text("Opslaan") }
            },
            dismissButton = { TextButton(onClick = { showPinDialog = false; pin = ""; pin2 = "" }) { Text("Annuleren") } }
        )
    }
}
