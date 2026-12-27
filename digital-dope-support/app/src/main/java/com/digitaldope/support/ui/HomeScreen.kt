package com.digitaldope.support.ui

import com.digitaldope.support.i18n.tr

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import android.content.Intent
import android.net.Uri
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.digitaldope.support.support.SupportContact
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.digitaldope.support.notes.NotesRepository
import com.digitaldope.support.tickets.Ticket
import com.digitaldope.support.tickets.TicketRules
import com.digitaldope.support.tickets.TicketStatus
import com.digitaldope.support.tickets.TicketsRepository
import com.digitaldope.support.ui.components.ActionCard
import com.digitaldope.support.ui.components.DdaCard
import com.digitaldope.support.ui.components.DdaLogo
import com.digitaldope.support.ui.components.EmptyState
import com.digitaldope.support.ui.components.ErrorState
import com.digitaldope.support.ui.components.SectionHeader
import com.digitaldope.support.ui.components.SkeletonBlock
import com.digitaldope.support.ui.components.TicketRow
import com.digitaldope.support.ui.components.rememberNowMillis
import com.digitaldope.support.ui.components.StatusChip
import com.digitaldope.support.ui.theme.accentColor
import com.digitaldope.support.ui.theme.BrandOnline
import com.digitaldope.support.ui.theme.primaryColor
import com.digitaldope.support.ui.theme.DdaIcons
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    email: String,
    modifier: Modifier,
    onOpenChat: (String, String) -> Unit,
    onOpenFiles: () -> Unit,
    onOpenScreen: () -> Unit,
    onOpenNotes: () -> Unit,
    onOpenTicket: (String, String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var starting by remember { mutableStateOf(false) }
    var startError by remember { mutableStateOf<String?>(null) }
    val now = rememberNowMillis()

    val isSupport by produceState<Boolean?>(initialValue = null) {
        value = runCatching { TicketsRepository.isSupport() }.getOrDefault(false)
    }
    val members by produceState<List<Long?>?>(initialValue = null) {
        TicketsRepository.supportMembers().catch { value = emptyList() }.collect { value = it }
    }
    val tickets by produceState<List<Ticket>?>(initialValue = null, key1 = isSupport) {
        val support = isSupport ?: return@produceState
        TicketsRepository.tickets(asSupport = support).catch { value = emptyList() }.collect { value = it }
    }

    val context = LocalContext.current
    var supportContact by remember { mutableStateOf<String?>(null) }
    var showContact by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { supportContact = runCatching { SupportContact.number() }.getOrNull() }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            DdaLogo(Modifier.height(48.dp))
            Spacer(Modifier.weight(1f))
            if (!supportContact.isNullOrBlank()) {
                IconButton(onClick = { showContact = true }) {
                    Icon(DdaIcons.Phone, contentDescription = tr("Contact opnemen"), tint = primaryColor)
                }
            }
        }
        DdaCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier.size(44.dp).background(primaryColor.copy(alpha = 0.12f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(DdaIcons.Person, contentDescription = null, tint = primaryColor, modifier = Modifier.size(22.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(tr("Welkom, ${email.substringBefore('@').replaceFirstChar { it.uppercase() }}"), style = MaterialTheme.typography.titleLarge)
                    Text(email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Text(tr("Snelle acties"), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)

        SupportStatusCard(members = members, now = now)

        ActionCard(
            title = tr("Chat starten"),
            subtitle = tr("Direct een supportgesprek openen"),
            icon = DdaIcons.Chat,
            accent = primaryColor,
            onClick = {
                if (starting) return@ActionCard
                starting = true
                startError = null
                scope.launch {
                    try {
                        val open = tickets.orEmpty().firstOrNull { it.status != TicketStatus.CLOSED && it.customerUid == TicketsRepository.currentUid() }
                        if (open != null) {
                            onOpenChat(open.id, open.title)
                        } else {
                            val id = TicketsRepository.createTicket("Support-gesprek", runCatching { NotesRepository.myShareCode() }.getOrNull())
                            onOpenChat(id, "Support-gesprek")
                        }
                    } catch (e: Exception) {
                        startError = tr("Chat kon niet worden gestart. Controleer je verbinding.")
                    } finally {
                        starting = false
                    }
                }
            },
        )
        if (!LocalIsTelevision.current) ActionCard(
            title = tr("Scherm delen met support"),
            subtitle = tr("Support kan je scherm zien, na jouw toestemming"),
            icon = DdaIcons.Screen,
            accent = accentColor,
            onClick = onOpenScreen,
        )
        ActionCard(
            title = tr("Bestand sturen"),
            subtitle = tr("Documenten, afbeeldingen en logs delen"),
            icon = DdaIcons.File,
            accent = accentColor,
            onClick = onOpenFiles,
        )
        ActionCard(
            title = tr("Notities"),
            subtitle = tr("Notities maken, bewerken en delen"),
            icon = DdaIcons.Note,
            accent = primaryColor,
            onClick = onOpenNotes,
        )
        startError?.let { ErrorState(text = it, onRetry = null) }

        SectionHeader(tr("Gesprekken"))
        when {
            tickets == null -> {
                SkeletonBlock()
                SkeletonBlock()
            }
            tickets!!.isEmpty() -> EmptyState(
                icon = DdaIcons.Ticket,
                title = tr("Nog geen gesprekken"),
                text = tr("Zodra je een gesprek start, verschijnt het hier met de actuele status."),
            )
            else -> tickets!!.forEach { ticket ->
                TicketRow(ticket = ticket, asSupport = isSupport == true, onClick = { onOpenTicket(ticket.id, ticket.title) })
            }
        }
    }

    if (showContact && !supportContact.isNullOrBlank()) {
        val number = supportContact!!
        AlertDialog(
            onDismissRequest = { showContact = false },
            title = { Text(tr("Contact opnemen")) },
            text = { Text(number) },
            confirmButton = {
                TextButton(onClick = {
                    showContact = false
                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${SupportContact.normalizeForTel(number)}")))
                }) { Text(tr("Bellen")) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showContact = false
                    val wa = "https://wa.me/${SupportContact.normalizeForWhatsApp(number)}"
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(wa)))
                }) { Text(tr("WhatsApp")) }
            },
        )
    }
}

/** Shows only real availability: online when a support member sent a heartbeat recently. */
@Composable
private fun SupportStatusCard(members: List<Long?>?, now: Long) {
    DdaCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text(tr("Support"), style = MaterialTheme.typography.titleMedium)
                Text(
                    when {
                        members == null -> tr("Status laden…")
                        members.isEmpty() -> tr("Er zijn nog geen supportmedewerkers ingesteld.")
                        members.any { TicketRules.isOnline(it, now) } -> tr("Er is nu iemand beschikbaar.")
                        else -> tr("Niemand is nu online. Je bericht wordt bewaard tot er iemand reageert.")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            when {
                members == null -> Spacer(Modifier.width(0.dp))
                members.isEmpty() -> StatusChip(tr("Niet ingesteld"), MaterialTheme.colorScheme.onSurfaceVariant)
                members.any { TicketRules.isOnline(it, now) } -> StatusChip(tr("Online"), BrandOnline)
                else -> StatusChip(tr("Offline"), MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
