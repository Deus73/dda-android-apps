package com.digitaldope.support.staff

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.digitaldope.support.codes.AccessCodes
import com.digitaldope.support.codes.InviteCode
import com.digitaldope.support.directory.DirectoryRepository
import com.digitaldope.support.directory.DirectoryUser
import com.digitaldope.support.ui.components.DdaCard
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/** Support makes invite codes for new accounts, and a new share code for an existing customer. */
@Composable
fun CodesScreen(modifier: Modifier) {
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var renewFor by remember { mutableStateOf<DirectoryUser?>(null) }
    val invites by produceState<List<InviteCode>?>(initialValue = null) {
        AccessCodes.myInvites().catch { value = emptyList() }.collect { value = it }
    }
    val users by produceState<List<DirectoryUser>?>(initialValue = null) {
        DirectoryRepository.users().catch { value = emptyList() }.collect { value = it }
    }
    val customers = users.orEmpty().filter { !it.isSupport }.sortedBy { it.name.lowercase() }

    LazyColumn(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Codes", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Maak uitnodigingscodes voor nieuwe klanten of vernieuw deelcodes veilig.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            Button(
                onClick = {
                    busy = true
                    message = null
                    scope.launch {
                        message = runCatching { AccessCodes.createInvite() }
                            .fold(
                                onSuccess = { code ->
                                    clipboard.setText(AnnotatedString(code))
                                    "Uitnodigingscode $code gemaakt en gekopieerd."
                                },
                                onFailure = { "Dat is niet gelukt. Controleer je verbinding en probeer het opnieuw." },
                            )
                        busy = false
                    }
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Nieuwe uitnodigingscode")
            }
        }
        item { Text("Uitnodigingscodes van jou", style = MaterialTheme.typography.titleMedium) }
        val list = invites
        when {
            list == null -> item { Text("Laden…", style = MaterialTheme.typography.bodySmall) }
            list.isEmpty() -> item {
                Text(
                    "Nog geen uitnodigingscodes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            else -> items(list, key = { it.code }) { invite ->
                DdaCard {
                    Text(invite.code, style = MaterialTheme.typography.titleSmall, fontFamily = FontFamily.Monospace)
                    Text(
                        if (invite.used) "Gebruikt" else "Nog niet gebruikt",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OutlinedButton(onClick = {
                            clipboard.setText(AnnotatedString(invite.code))
                            message = "Uitnodigingscode ${invite.code} gekopieerd."
                        }) { Text("Kopieer") }
                        if (!invite.used) {
                            OutlinedButton(onClick = {
                                scope.launch {
                                    message = runCatching { AccessCodes.revokeInvite(invite.code) }
                                        .fold(
                                            onSuccess = { "Uitnodigingscode ${invite.code} ingetrokken." },
                                            onFailure = { "Intrekken is niet gelukt." },
                                        )
                                }
                            }) { Text("Intrekken") }
                        }
                    }
                }
            }
        }
        item { Text("Deelcode per klant", style = MaterialTheme.typography.titleMedium) }
        items(customers, key = { it.uid }) { customer ->
            DdaCard {
                Text(customer.name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                Text(
                    "Deelcode: ${customer.shareCode ?: "geen"}",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = { renewFor = customer },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                ) { Text("Nieuwe deelcode") }
            }
        }
        message?.let { text ->
            item { Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
        }
    }

    renewFor?.let { customer ->
        AlertDialog(
            onDismissRequest = { renewFor = null },
            title = { Text("Nieuwe deelcode maken?") },
            text = {
                Text("De huidige deelcode van ${customer.name} werkt daarna niet meer. De klant ziet de nieuwe code in het profiel.")
            },
            confirmButton = {
                Button(onClick = {
                    renewFor = null
                    busy = true
                    message = null
                    scope.launch {
                        message = runCatching { AccessCodes.renewShareCode(customer.uid, customer.shareCode) }
                            .fold(
                                onSuccess = { code ->
                                    clipboard.setText(AnnotatedString(code))
                                    "Nieuwe deelcode voor ${customer.name}: $code. Gekopieerd."
                                },
                                onFailure = { "Dat is niet gelukt. Probeer het opnieuw." },
                            )
                        busy = false
                    }
                }) { Text("Nieuwe deelcode") }
            },
            dismissButton = { TextButton(onClick = { renewFor = null }) { Text("Annuleren") } },
        )
    }
}
