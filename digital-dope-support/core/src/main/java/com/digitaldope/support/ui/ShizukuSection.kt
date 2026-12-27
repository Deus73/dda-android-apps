package com.digitaldope.support.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.digitaldope.support.i18n.tr
import com.digitaldope.support.shizuku.SHIZUKU_DOWNLOAD_URL
import com.digitaldope.support.shizuku.SHIZUKU_GITHUB_RELEASES_URL
import com.digitaldope.support.shizuku.SHIZUKU_PACKAGE
import com.digitaldope.support.shizuku.shizukuStatus

/**
 * Separate Shizuku helper. Links only to official RikkaApps sources, never auto-installs,
 * never selects beta builds, and requires explicit user action.
 */
@Composable
fun ShizukuSection() {
    val context = LocalContext.current
    val status = remember { shizukuStatus(context) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            if (status.installed) tr("Shizuku is geïnstalleerd.")
            else tr("Shizuku is niet geïnstalleerd. Installeer het alleen via een officiële bron."),
            style = MaterialTheme.typography.bodySmall,
        )
        if (status.installed) {
            val details = buildString {
                append(tr("Pakket") + ": ${status.packageName}")
                if (!status.versionName.isNullOrBlank() || status.versionCode != null) {
                    append("\n" + tr("Versie") + ": ${status.versionName ?: "?"}")
                    status.versionCode?.let { append(" ($it)") }
                }
                if (!status.installerPackage.isNullOrBlank()) {
                    append("\n" + tr("Geïnstalleerd via") + ": ${status.installerPackage}")
                }
            }
            Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                tr("Controleer altijd zelf of dit de officiële Shizuku-app van RikkaApps is (pakketnaam en versie). Gebruik geen aangepaste of onbekende builds."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            tr("Shizuku is een aparte app. Download en installeer updates alleen zelf via de officiële Shizuku-bronnen (geen automatische installatie of beta). Gebruik Shizuku alleen als je begrijpt waarvoor het nodig is en controleer compatibiliteit met je Android-versie."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (status.installed) {
            OutlinedButton(
                onClick = {
                    context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
                        ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        ?.let { context.startActivity(it) }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(tr("Shizuku openen"))
            }
        }
        OutlinedButton(
            onClick = {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(SHIZUKU_DOWNLOAD_URL))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(tr("Officiële Shizuku-download"))
        }
        OutlinedButton(
            onClick = {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(SHIZUKU_GITHUB_RELEASES_URL))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(tr("Officiële GitHub-releases (RikkaApps)"))
        }
    }
}
