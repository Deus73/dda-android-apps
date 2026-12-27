package com.digitaldope.support.ui

import com.digitaldope.support.ui.components.DdaChip

import com.digitaldope.support.i18n.trf

import com.digitaldope.support.i18n.tr
import com.digitaldope.support.i18n.AppLanguage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.digitaldope.support.notes.Note
import com.digitaldope.support.notes.NotesRepository
import com.digitaldope.support.tickets.Ticket
import com.digitaldope.support.tickets.TicketsRepository
import com.digitaldope.support.ui.components.DdaCard
import com.digitaldope.support.ui.components.ErrorState
import com.digitaldope.support.ui.theme.DdaIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.catch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Milliseconds of quiet typing before a draft is saved. */
private const val AUTOSAVE_DELAY_MS = 1_200L

@Composable
fun NoteEditScreen(note: Note?, modifier: Modifier, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    val me = NotesRepository.currentUid()
    val isOwner = note == null || note.ownerUid == me

    var noteId by remember { mutableStateOf(note?.id) }
    var title by remember { mutableStateOf(note?.title.orEmpty()) }
    var body by remember { mutableStateOf(note?.body.orEmpty()) }
    var ticketId by remember { mutableStateOf(note?.ticketId) }
    var savedAt by remember { mutableStateOf(note?.updatedAt?.toDate()?.time) }
    var lastSaved by remember { mutableStateOf(Triple(note?.title.orEmpty(), note?.body.orEmpty(), note?.ticketId)) }
    var shareInput by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val live by produceState(initialValue = note, key1 = noteId) {
        val id = noteId ?: return@produceState
        NotesRepository.noteFlow(id).catch { }.collect { value = it }
    }
    val sharedWith = live?.sharedWith.orEmpty()

    val tickets by produceState<List<Ticket>?>(initialValue = null) {
        val support = runCatching { TicketsRepository.isSupport() }.getOrDefault(false)
        TicketsRepository.tickets(asSupport = support).catch { value = emptyList() }.collect { value = it }
    }

    // Autosave: a draft is written shortly after the last change, for new and existing notes.
    LaunchedEffect(title, body, ticketId) {
        if (!isOwner) return@LaunchedEffect
        val current = Triple(title, body, ticketId)
        if (current == lastSaved) return@LaunchedEffect
        if (title.isBlank() && body.isBlank() && noteId == null) return@LaunchedEffect
        delay(AUTOSAVE_DELAY_MS)
        runCatching {
            val id = noteId
            if (id == null) {
                noteId = NotesRepository.createNote(title.trim(), body, ticketId)
            } else {
                NotesRepository.saveNote(id, title.trim(), body, ticketId)
            }
            lastSaved = current
            savedAt = System.currentTimeMillis()
        }.onFailure { message = tr("Concept kon niet worden bewaard. Het wordt opnieuw geprobeerd.") }
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            IconButton(onClick = onDone) { Icon(DdaIcons.Back, contentDescription = tr("Terug")) }
            Column(modifier = Modifier.weight(1f)) {
                Text(if (note == null) tr("Nieuwe notitie") else tr("Notitie"), style = MaterialTheme.typography.headlineMedium)
                Text(
                    savedAt?.let { trf("Bewaard om %s", SimpleDateFormat("HH:mm", AppLanguage.locale).format(Date(it))) }
                        ?: tr("Concept wordt automatisch bewaard"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (!isOwner) {
            DdaCard {
                Text(
                    tr("Gedeeld met jou. Je kunt deze notitie lezen, maar niet wijzigen."),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text(tr("Titel")) },
            singleLine = true,
            enabled = isOwner,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = body,
            onValueChange = { body = it },
            label = { Text(tr("Tekst")) },
            enabled = isOwner,
            minLines = 6,
            modifier = Modifier.fillMaxWidth(),
        )

        if (isOwner) {
            Text(tr("Koppelen aan ticket"), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DdaChip(label = tr("Geen"), selected = ticketId == null, onClick = { ticketId = null })
            }
            tickets.orEmpty().take(6).forEach { ticket ->
                DdaChip(
                    label = ticket.title,
                    selected = ticketId == ticket.id,
                    onClick = { ticketId = ticket.id },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        message?.let { ErrorState(text = it, onRetry = null) }

        if (isOwner) {
            Button(
                onClick = {
                    busy = true
                    message = null
                    scope.launch {
                        try {
                            val id = noteId
                            if (id == null) {
                                noteId = NotesRepository.createNote(title.trim(), body, ticketId)
                            } else {
                                NotesRepository.saveNote(id, title.trim(), body, ticketId)
                            }
                            lastSaved = Triple(title, body, ticketId)
                            onDone()
                        } catch (e: Exception) {
                            message = tr("Opslaan mislukt. Controleer je verbinding.")
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = !busy && (title.isNotBlank() || body.isNotBlank()),
                modifier = Modifier.fillMaxWidth(),
            ) { Text(tr("Opslaan")) }
        }

        if (noteId != null && isOwner) {
            HorizontalDivider()
            Text(tr("Delen"), style = MaterialTheme.typography.titleMedium)
            Text(
                trf("Gedeeld met %d persoon/personen.", sharedWith.size),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = shareInput,
                onValueChange = { shareInput = it },
                label = { Text(tr("Deelcode van de ontvanger")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    val id = noteId ?: return@Button
                    busy = true
                    message = null
                    scope.launch {
                        try {
                            NotesRepository.shareNote(id, shareInput)
                            shareInput = ""
                            message = tr("Notitie gedeeld.")
                        } catch (e: Exception) {
                            message = tr("Delen mislukt. Controleer de deelcode.")
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = !busy && shareInput.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text(tr("Delen")) }
            sharedWith.forEach { uid ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(trf("Gedeeld met …%s", uid.takeLast(6)), style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick = {
                        scope.launch { runCatching { NotesRepository.unshareNote(noteId!!, uid) } }
                    }) { Text(tr("Intrekken")) }
                }
            }
            HorizontalDivider()
            OutlinedButton(
                onClick = { confirmDelete = true },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(tr("Notitie verwijderen")) }
        }

        if (confirmDelete) {
            AlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text(tr("Notitie verwijderen?")) },
                text = { Text(tr("Dit kan niet ongedaan worden gemaakt. De notitie verdwijnt ook voor mensen met wie je hem deelde.")) },
                confirmButton = {
                    Button(onClick = {
                        confirmDelete = false
                        val id = noteId
                        scope.launch {
                            try {
                                if (id != null) NotesRepository.deleteNote(id)
                                onDone()
                            } catch (e: Exception) {
                                message = tr("Verwijderen mislukt.")
                            }
                        }
                    }) { Text(tr("Verwijderen")) }
                },
                dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(tr("Annuleren")) } },
            )
        }
    }
}
