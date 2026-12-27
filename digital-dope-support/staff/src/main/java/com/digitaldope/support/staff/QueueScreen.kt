package com.digitaldope.support.staff

import com.digitaldope.support.ui.components.DdaChip

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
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
import com.digitaldope.support.tickets.Ticket
import com.digitaldope.support.tickets.TicketRules
import com.digitaldope.support.tickets.TicketStatus
import com.digitaldope.support.tickets.TicketsRepository
import com.digitaldope.support.ui.components.DdaCard
import com.digitaldope.support.ui.components.EmptyState
import com.digitaldope.support.ui.components.ErrorState
import com.digitaldope.support.ui.components.SkeletonBlock
import com.digitaldope.support.ui.components.StatusChip
import com.digitaldope.support.ui.components.ticketColor
import com.digitaldope.support.ui.theme.DdaIcons
import kotlinx.coroutines.flow.catch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class QueueFilter(val label: String) {
    TODO("Te doen"),
    ALL_OPEN("Alle open"),
    CLOSED("Gesloten");

    /** "Te doen": open tickets that nobody took, or that are mine. */
    fun matches(ticket: Ticket, me: String?): Boolean = when (this) {
        TODO -> ticket.status != TicketStatus.CLOSED && (ticket.assignedUid == null || ticket.assignedUid == me)
        ALL_OPEN -> ticket.status != TicketStatus.CLOSED
        CLOSED -> ticket.status == TicketStatus.CLOSED
    }
}

@Composable
fun QueueScreen(modifier: Modifier, onOpen: (Ticket) -> Unit) {
    val me = TicketsRepository.currentUid()
    var filter by remember { mutableStateOf(QueueFilter.TODO) }
    var failed by remember { mutableStateOf(false) }
    val tickets by produceState<List<Ticket>?>(initialValue = null) {
        TicketsRepository.tickets(asSupport = true)
            .catch {
                failed = true
                value = emptyList()
            }
            .collect { value = it }
    }
    val visible = tickets.orEmpty()
        .filter { filter.matches(it, me) }
        .sortedWith(compareBy<Ticket> { TicketRules.queueRank(it.status) }.thenByDescending { it.updatedAtMillis ?: 0L })

    LazyColumn(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Wachtrij", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Beheer gesprekken van klanten en pak tickets snel op.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QueueFilter.entries.forEach { option ->
                        DdaChip(label = option.label, selected = filter == option, onClick = { filter = option })
                    }
                }
            }
        }
        if (failed) {
            item {
                ErrorState(
                    text = "De wachtrij kon niet worden geladen. Controleer je internetverbinding.",
                    onRetry = null,
                )
            }
        }
        when {
            tickets == null -> items(3) { SkeletonBlock() }
            visible.isEmpty() -> item {
                EmptyState(
                    icon = DdaIcons.Ticket,
                    title = emptyTitle(filter),
                    text = emptyText(filter),
                )
            }
            else -> items(visible, key = { it.id }) { ticket ->
                QueueCard(ticket = ticket, me = me, onClick = { onOpen(ticket) })
            }
        }
    }
}

@Composable
private fun QueueCard(ticket: Ticket, me: String?, onClick: () -> Unit) {
    DdaCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    ticket.customerEmail ?: "Onbekende klant",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                )
                Text(
                    ticket.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            StatusChip(ticket.status.supportLabel, ticketColor(ticket.status))
        }
        Text(
            ticket.lastMessage ?: "Nog geen berichten",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            modifier = Modifier.padding(top = 8.dp),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                assignedText(ticket, me),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                timeText(ticket.updatedAtMillis),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun assignedText(ticket: Ticket, me: String?): String = when {
    ticket.assignedUid == null -> "Niet opgepakt"
    ticket.assignedUid == me -> "Van jou"
    else -> "Opgepakt door ${ticket.assignedEmail ?: "een collega"}"
}

private fun timeText(millis: Long?): String =
    millis?.let { SimpleDateFormat("d MMM HH:mm", Locale.forLanguageTag("nl-NL")).format(Date(it)) }.orEmpty()

private fun emptyTitle(filter: QueueFilter): String = when (filter) {
    QueueFilter.TODO -> "Niets te doen"
    QueueFilter.ALL_OPEN -> "Geen open gesprekken"
    QueueFilter.CLOSED -> "Geen gesloten gesprekken"
}

private fun emptyText(filter: QueueFilter): String = when (filter) {
    QueueFilter.TODO -> "Er wacht nu niemand op jou. Nieuwe berichten verschijnen hier."
    QueueFilter.ALL_OPEN -> "Er staan nu geen gesprekken open."
    QueueFilter.CLOSED -> "Gesloten gesprekken verschijnen hier."
}
