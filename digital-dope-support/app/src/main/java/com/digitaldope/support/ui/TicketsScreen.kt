package com.digitaldope.support.ui

import com.digitaldope.support.i18n.tr

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.digitaldope.support.tickets.Ticket
import com.digitaldope.support.tickets.TicketsRepository
import com.digitaldope.support.ui.components.EmptyState
import com.digitaldope.support.ui.components.TicketRow
import com.digitaldope.support.ui.components.ErrorState
import com.digitaldope.support.ui.components.SkeletonBlock
import com.digitaldope.support.ui.theme.DdaIcons
import kotlinx.coroutines.flow.catch

@Composable
fun TicketsScreen(modifier: Modifier, onOpen: (String, String) -> Unit) {
    val isSupport by produceState<Boolean?>(initialValue = null) {
        value = runCatching { TicketsRepository.isSupport() }.getOrDefault(false)
    }
    var reload by remember { mutableIntStateOf(0) }
    var failed by remember { mutableIntStateOf(0) }
    val tickets by produceState<List<Ticket>?>(initialValue = null, key1 = isSupport, key2 = reload) {
        val support = isSupport ?: return@produceState
        failed = 0
        TicketsRepository.tickets(asSupport = support)
            .catch { failed = 1; value = emptyList() }
            .collect { value = it }
    }

    LazyColumn(
        modifier = modifier.padding(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Column {
                Text(tr("Tickets"), style = MaterialTheme.typography.headlineMedium)
                Text(
                    if (isSupport == true) "Alle gesprekken die je als supportmedewerker ziet."
                    else tr("Jouw gesprekken met support en hun actuele status."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (failed == 1) {
            item {
                ErrorState(
                    text = tr("Tickets konden niet worden geladen. Controleer je internetverbinding."),
                    onRetry = { reload++ },
                )
            }
        }
        when {
            tickets == null -> items(3) { SkeletonBlock() }
            tickets!!.isEmpty() && failed == 0 -> item {
                EmptyState(
                    icon = DdaIcons.Ticket,
                    title = tr("Nog geen tickets"),
                    text = tr("Start een chat vanaf het startscherm. Dan verschijnt het gesprek hier."),
                )
            }
            else -> items(tickets!!, key = { it.id }) { ticket ->
                TicketRow(ticket = ticket, asSupport = isSupport == true, onClick = { onOpen(ticket.id, ticket.title) })
            }
        }
    }
}
