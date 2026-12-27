package com.digitaldope.support.staff

import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.digitaldope.support.termux.TERMUX_PERMISSION
import com.digitaldope.support.termux.TermuxEntry
import com.digitaldope.support.termux.TermuxLibrary
import com.digitaldope.support.termux.TermuxRequests
import com.digitaldope.support.termux.termuxInstalled
import com.digitaldope.support.termux.typeIntoTermux
import com.digitaldope.support.ui.components.DdaCard
import com.digitaldope.support.ui.components.DdaChip
import kotlinx.coroutines.launch

/** Allows Termux to receive commands from other apps. Pasted once in Termux, followed by Enter. */
private const val ALLOW_OUTSIDE_APPS =
    "mkdir -p ~/.termux && sed -i '/^allow-external-apps/d' ~/.termux/termux.properties 2>/dev/null; " +
        "echo 'allow-external-apps = true' >> ~/.termux/termux.properties && termux-reload-settings"

/**
 * The Termux handbook for support. A command can be copied, typed into Termux (not run; the user presses Enter),
 * or, when it is read-only, asked for from the customer in [customerUid].
 */
@Composable
fun TermuxLibraryScreen(modifier: Modifier, customerUid: String) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val entries = remember { TermuxLibrary.load(context) }
    val categories = remember(entries) { entries.map { it.category }.distinct() }
    val termuxOk = remember { termuxInstalled(context) }
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var waiting by remember { mutableStateOf<TermuxEntry?>(null) }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val entry = waiting
        waiting = null
        message = if (granted && entry != null) {
            typeReport(context, entry)
        } else {
            "Zonder toestemming voor Termux kan het commando niet worden ingevuld."
        }
    }

    fun copy(entry: TermuxEntry) {
        clipboard.setText(AnnotatedString(entry.command))
        message = "Gekopieerd. Plak het in Termux en druk op Enter."
    }

    fun typeIn(entry: TermuxEntry) {
        if (ContextCompat.checkSelfPermission(context, TERMUX_PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            waiting = entry
            permission.launch(TERMUX_PERMISSION)
        } else {
            message = typeReport(context, entry)
        }
    }

    fun ask(entry: TermuxEntry) {
        val command = entry.remote ?: return
        message = null
        scope.launch {
            message = runCatching { TermuxRequests.create(customerUid, command) }
                .fold(
                    onSuccess = { "Verzoek verstuurd. De klant moet het eerst toestaan." },
                    onFailure = { "Dat is niet gelukt. Controleer je verbinding en probeer het opnieuw." },
                )
        }
    }

    val shown = entries.withIndex().filter { (_, entry) ->
        (category == null || entry.category == category) &&
            (query.isBlank() || entry.command.contains(query, ignoreCase = true) || entry.description.contains(query, ignoreCase = true))
    }

    LazyColumn(
        modifier = modifier.padding(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Column {
                    Text("Termux-commando's", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "${entries.size} commando's uit de handleiding. Commando's worden nooit uitgevoerd zonder dat jij op Enter drukt.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (termuxOk) {
                    DdaCard {
                        Text("Eenmalig instellen", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Termux moet externe apps toestaan. Kopieer deze regel, plak hem in Termux en druk op Enter.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(ALLOW_OUTSIDE_APPS))
                                message = "Instelling gekopieerd. Plak hem in Termux en druk op Enter."
                            },
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        ) {
                            Text("Instelling kopiëren")
                        }
                    }
                } else {
                    Text(
                        "Termux is op dit toestel niet geïnstalleerd. Je kunt de commando's wel kopiëren.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text("Zoek op commando of uitleg") },
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { DdaChip(label = "Alle", selected = category == null, onClick = { category = null }) }
                    items(categories) { name ->
                        DdaChip(label = name, selected = category == name, onClick = { category = name })
                    }
                }
            }
        }
        message?.let { text ->
            item { Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
        }
        item {
            Text(
                "${shown.size} commando's",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items(shown, key = { it.index }) { (_, entry) ->
            EntryCard(
                entry = entry,
                termuxOk = termuxOk,
                canAsk = entry.remote != null && customerUid.isNotBlank(),
                onCopy = { copy(entry) },
                onType = { typeIn(entry) },
                onAsk = { ask(entry) },
            )
        }
    }
}

@Composable
private fun EntryCard(
    entry: TermuxEntry,
    termuxOk: Boolean,
    canAsk: Boolean,
    onCopy: () -> Unit,
    onType: () -> Unit,
    onAsk: () -> Unit,
) {
    DdaCard {
        Text(
            entry.command,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = FontFamily.Monospace,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            entry.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        tagsOf(entry)?.let { tags ->
            Text(tags, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OutlinedButton(onClick = onCopy) { Text("Kopieer") }
            if (termuxOk) Button(onClick = onType) { Text("In Termux") }
            if (canAsk) OutlinedButton(onClick = onAsk) { Text("Vraag aan klant") }
        }
    }
}

private fun tagsOf(entry: TermuxEntry): String? {
    val tags = buildList {
        if (entry.remote != null) add("Op afstand")
        if (entry.changes) add("Wijzigt iets")
        if (entry.privateData) add("Privé-gegevens")
    }
    return tags.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

private fun typeReport(context: Context, entry: TermuxEntry): String =
    if (typeIntoTermux(context, entry.command)) {
        "In Termux gezet. Controleer het commando en druk op Enter."
    } else {
        "Termux kon het niet ontvangen. Zet 'Externe apps toestaan' aan (zie boven)."
    }
