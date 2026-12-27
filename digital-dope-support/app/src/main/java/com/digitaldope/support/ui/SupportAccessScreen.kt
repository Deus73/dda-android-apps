package com.digitaldope.support.ui

import com.digitaldope.support.i18n.tr

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.digitaldope.support.calls.HostService
import com.digitaldope.support.notes.NotesRepository
import com.digitaldope.support.ui.components.DdaCard
import com.digitaldope.support.ui.components.StatusChip
import com.digitaldope.support.ui.theme.BrandOnline
import com.digitaldope.support.ui.theme.DdaIcons

/** Explains how support can see the screen, and shows whether this device can be reached. */
@Composable
fun SupportAccessScreen(modifier: Modifier, onBack: () -> Unit, onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    val reachable = HostService.isEnabled(context)
    val shareCode by produceState<String?>(initialValue = null) {
        value = runCatching { NotesRepository.myShareCode() }.getOrNull()
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            IconButton(onClick = onBack) { Icon(DdaIcons.Back, contentDescription = tr("Terug")) }
            Column {
                Text(tr("Scherm delen"), style = MaterialTheme.typography.headlineMedium)
                Text(tr("Laat support veilig meekijken op je toestel."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        DdaCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(tr("Klaar voor ondersteuning"), style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (reachable) tr("Support kan dit toestel bereiken.")
                        else tr("Support kan dit toestel nu niet bereiken."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                StatusChip(
                    if (reachable) tr("Aan") else tr("Uit"),
                    if (reachable) BrandOnline else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        DdaCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("Zo werkt het"), style = MaterialTheme.typography.titleMedium)
                listOf(
                    tr("Support vraagt in de chat om je scherm."),
                    tr("Je krijgt een melding op dit toestel."),
                    tr("Tik op Toestaan (eerste keer vraagt Android toestemming)."),
                    tr("Je kunt altijd stoppen via de melding."),
                ).forEachIndexed { i, step ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                        Text("${i+1}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(step, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        DdaCard {
            Text(tr("Jouw deelcode"), style = MaterialTheme.typography.titleMedium)
            Text(
                shareCode ?: tr("Nog niet beschikbaar"),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 4.dp),
            )
            shareCode?.let {
                com.digitaldope.support.ui.components.CopyButton(text = it, label = tr("Kopieer deelcode"))
            }
            Text(
                tr("Geef deze code alleen aan support als zij erom vragen."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
            Text(tr("Instellingen en toestemmingen"))
        }
    }
}
