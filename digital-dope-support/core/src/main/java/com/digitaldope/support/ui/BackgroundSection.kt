package com.digitaldope.support.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.digitaldope.support.background.BackgroundSupport
import com.digitaldope.support.background.TvPopupPrefs
import com.digitaldope.support.i18n.tr
import com.digitaldope.support.ui.components.DdaCard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

@Composable
fun BackgroundHost() {
    val context = LocalContext.current
    DisposableEffect(context) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        com.digitaldope.support.update.UpdateNotices.observe(context, scope)
        onDispose { scope.cancel() }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) BackgroundSupport.start(context)
    }
    LaunchedEffect(Unit) {
        if (BackgroundSupport.enabled(context)) {
            if (Build.VERSION.SDK_INT >= 33 && !BackgroundSupport.notificationsAllowed(context)) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            else BackgroundSupport.start(context)
        }
    }
}

@Composable
fun BackgroundSection() {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(BackgroundSupport.enabled(context)) }
    var message by remember { mutableStateOf<String?>(null) }
    var tvPopups by remember { mutableStateOf(TvPopupPrefs.enabled(context)) }
    val overlayPermission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (!Settings.canDrawOverlays(context)) {
            TvPopupPrefs.setEnabled(context, false)
            tvPopups = false
            message = tr("Zonder overlaytoestemming blijven gewone meldingen beschikbaar.")
        } else {
            TvPopupPrefs.setEnabled(context, true)
            tvPopups = true
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) { BackgroundSupport.setEnabled(context, true); enabled = true }
        else message = tr("Sta meldingen toe om de achtergrondmodus te gebruiken.")
    }
    DdaCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tr("Achtergrondmodus"), style = MaterialTheme.typography.titleSmall)
                Text(tr("Automatisch starten na toestelherstart"), style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = enabled, onCheckedChange = { value ->
                if (value && Build.VERSION.SDK_INT >= 33 && !BackgroundSupport.notificationsAllowed(context)) {
                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else { BackgroundSupport.setEnabled(context, value); enabled = value }
            })
        }
        Text(tr("Android toont een blijvende melding. Batterijbesparing of geforceerd stoppen kan de verbinding onderbreken."), style = MaterialTheme.typography.bodySmall)
        if (LocalIsTelevision.current) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Berichtpop-ups boven andere apps"), modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Switch(checked = tvPopups, onCheckedChange = { value ->
                    if (!value) {
                        TvPopupPrefs.setEnabled(context, false)
                        tvPopups = false
                    } else if (Settings.canDrawOverlays(context)) {
                        TvPopupPrefs.setEnabled(context, true)
                        tvPopups = true
                    } else {
                        try {
                            overlayPermission.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:${context.packageName}")))
                        } catch (_: Exception) {
                            message = tr("Instellingen konden niet worden geopend.")
                        }
                    }
                })
            }
            Text(tr("Toont berichttekst boven andere apps en neemt tijdelijk de afstandsbediening over. Sluit met Terug. Alleen met jouw toestemming en actieve achtergrondmodus."),
                style = MaterialTheme.typography.bodySmall)
        }
        if (!BackgroundSupport.notificationsAllowed(context)) Text(tr("Sta meldingen toe om de achtergrondmodus te gebruiken."), style = MaterialTheme.typography.bodySmall)
        message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        OutlinedButton(onClick = {
            try { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))) }
            catch (_: Exception) { message = tr("Instellingen konden niet worden geopend.") }
        }, modifier = Modifier.fillMaxWidth()) { Text(tr("Batterij en automatisch starten instellen")) }
    }
}
