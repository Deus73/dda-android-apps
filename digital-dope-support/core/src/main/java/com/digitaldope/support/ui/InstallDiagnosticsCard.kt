package com.digitaldope.support.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.digitaldope.support.i18n.tr
import com.digitaldope.support.install.InstallDiagnosis
import com.digitaldope.support.install.PlayProtect
import com.digitaldope.support.ui.components.DdaCard
import com.digitaldope.support.update.AppUpdates

@Composable
fun InstallDiagnosticsCard(diagnosis: InstallDiagnosis, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    DdaCard(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(diagnosis.title, style = MaterialTheme.typography.titleSmall)
            Text(diagnosis.explanation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            diagnosis.steps.forEachIndexed { i, step ->
                Text("${i + 1}. $step", style = MaterialTheme.typography.bodySmall)
            }
            if (diagnosis.canOpenUnknownSources) {
                OutlinedButton(onClick = { AppUpdates.openInstallPermission(context) }, modifier = Modifier.fillMaxWidth()) {
                    Text(tr("Onbekende apps toestaan"))
                }
            }
            if (diagnosis.canOpenPlayProtect) {
                OutlinedButton(onClick = { PlayProtect.open(context) }, modifier = Modifier.fillMaxWidth()) {
                    Text(tr("Play Protect-instellingen openen"))
                }
            }
        }
    }
}
