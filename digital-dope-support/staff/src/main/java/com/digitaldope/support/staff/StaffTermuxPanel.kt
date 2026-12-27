package com.digitaldope.support.staff

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.digitaldope.support.i18n.tr
import com.digitaldope.support.i18n.trf
import com.digitaldope.support.termux.TermuxCommand
import com.digitaldope.support.termux.TermuxRequest
import com.digitaldope.support.termux.TermuxRequests
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/** Support asks for a read-only Termux command on the customer's device. The customer must allow it first. */
@Composable
fun StaffTermuxPanel(customerUid: String, onOpenLibrary: () -> Unit, modifier: Modifier = Modifier) {
    StaffTermuxMenu(customerUid, modifier) { close ->
        StaffTermuxCommands(
            customerUid = customerUid,
            onOpenLibrary = {
                close()
                onOpenLibrary()
            },
            modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
        )
    }
}

@Composable
internal fun StaffTermuxMenu(
    customerUid: String,
    modifier: Modifier = Modifier,
    content: @Composable (() -> Unit) -> Unit,
) {
    var expanded by remember(customerUid) { mutableStateOf(false) }

    OutlinedButton(
        onClick = { expanded = true },
        modifier = modifier.fillMaxWidth(),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant),
    ) {
        Text(tr("Termux-opdracht"))
    }

    if (expanded) {
        AlertDialog(
            onDismissRequest = { expanded = false },
            title = { Text(tr("Termux-opdracht")) },
            text = {
                content { expanded = false }
            },
            confirmButton = {
                TextButton(
                    onClick = { expanded = false },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                ) { Text(tr("Sluiten")) }
            },
        )
    }
}

@Composable
private fun StaffTermuxCommands(customerUid: String, onOpenLibrary: () -> Unit, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val requests by produceState<List<TermuxRequest>>(initialValue = emptyList(), key1 = customerUid) {
        TermuxRequests.forCustomer(customerUid).catch {
            message = tr("Dat is niet gelukt. Controleer je verbinding en probeer het opnieuw.")
        }.collect { value = it }
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            tr("Vraag een vaste, alleen-lezen opdracht aan. De klant moet die eerst toestaan."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TermuxCommand.entries.chunked(2).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { command ->
                    OutlinedButton(
                        onClick = {
                            message = null
                            busy = true
                            scope.launch {
                                runCatching { TermuxRequests.create(customerUid, command) }
                                    .onFailure { message = tr("Dat is niet gelukt. Controleer je verbinding en probeer het opnieuw.") }
                                busy = false
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant),
                    ) {
                        Text(tr(command.label))
                    }
                }
            }
        }
        OutlinedButton(
            onClick = onOpenLibrary,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant),
        ) {
            Text(tr("Alle Termux-commando's"))
        }
        requests.firstOrNull()?.let { latest ->
            val command = TermuxCommand.byId(latest.commandId)
            Text(
                trf("%s: %s", tr(command?.label ?: latest.commandId), statusText(latest.status)),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (latest.result.isNotBlank()) {
                Text(
                    latest.result,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        message?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    }
}

private fun statusText(status: String): String = when (status) {
    "requested" -> tr("Aangevraagd")
    "approved" -> tr("Toegestaan")
    "denied" -> tr("Geweigerd")
    "done" -> tr("Klaar")
    "failed" -> tr("Mislukt")
    else -> status
}
