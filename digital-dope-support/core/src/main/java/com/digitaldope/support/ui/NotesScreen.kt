package com.digitaldope.support.ui

import com.digitaldope.support.ui.components.DdaChip

import com.digitaldope.support.i18n.tr
import com.digitaldope.support.i18n.AppLanguage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.digitaldope.support.notes.Note
import com.digitaldope.support.notes.NotesRepository
import com.digitaldope.support.ui.components.DdaCard
import com.digitaldope.support.ui.components.EmptyState
import com.digitaldope.support.ui.components.SkeletonBlock
import com.digitaldope.support.ui.components.StatusChip
import com.digitaldope.support.ui.theme.accentColor
import com.digitaldope.support.ui.theme.DdaIcons
import kotlinx.coroutines.flow.catch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun NotesScreen(modifier: Modifier, onOpen: (Note) -> Unit, onNew: () -> Unit) {
    var sharedTab by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }

    val own by produceState<List<Note>?>(initialValue = null) {
        NotesRepository.ownNotes().catch { value = emptyList() }.collect { value = it }
    }
    val shared by produceState<List<Note>?>(initialValue = null) {
        NotesRepository.sharedWithMe().catch { value = emptyList() }.collect { value = it }
    }

    val source = (if (sharedTab) shared else own).orEmpty()
    val visible = if (query.isBlank()) source else source.filter {
        it.title.contains(query, ignoreCase = true) || it.body.contains(query, ignoreCase = true)
    }
    val loading = if (sharedTab) shared == null else own == null

    LazyColumn(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(tr("Notities"), style = MaterialTheme.typography.headlineMedium)
                    Text(tr("Bewaar snel ideeën, afspraken en belangrijke info."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(onClick = onNew, modifier = Modifier.fillMaxWidth()) { Text(tr("Nieuwe notitie")) }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(tr("Zoeken in notities")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DdaChip(label = tr("Mijn notities"), selected = !sharedTab, onClick = { sharedTab = false })
                    DdaChip(label = tr("Gedeeld met mij"), selected = sharedTab, onClick = { sharedTab = true })
                }
            }
        }
        when {
            loading -> items(3) { SkeletonBlock() }
            visible.isEmpty() -> item {
                EmptyState(
                    icon = DdaIcons.Note,
                    title = when {
                        query.isNotBlank() -> tr("Geen notities gevonden")
                        sharedTab -> tr("Niets gedeeld met jou")
                        else -> tr("Nog geen notities")
                    },
                    text = if (sharedTab) tr("Notities die iemand met je deelt, verschijnen hier. Je kunt ze alleen lezen.")
                    else tr("Maak een notitie voor jezelf. Alleen jij en mensen met wie je deelt kunnen hem lezen."),
                )
            }
            else -> items(visible, key = { it.id }) { note -> NoteCard(note = note, onClick = { onOpen(note) }) }
        }
    }
}

@Composable
fun NoteCard(note: Note, onClick: () -> Unit) {
    DdaCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                note.title.ifBlank { tr("(geen titel)") },
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
            note.updatedAt?.let {
                Text(
                    SimpleDateFormat("d MMM HH:mm", AppLanguage.locale).format(Date(it.toDate().time)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            note.body.lineSequence().firstOrNull().orEmpty().ifBlank { tr("Geen tekst") },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
        )
        if (note.ticketId != null) {
            Row(modifier = Modifier.padding(top = 8.dp)) {
                StatusChip(tr("Gekoppeld aan ticket"), accentColor)
            }
        }
    }
}
