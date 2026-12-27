package com.digitaldope.support.staff

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import com.digitaldope.support.tickets.Ticket
import com.digitaldope.support.tickets.TicketStatus
import com.digitaldope.support.tickets.TicketsRepository
import com.digitaldope.support.ui.ChatScreen
import com.digitaldope.support.ui.components.DdaCard
import com.digitaldope.support.ui.components.StatusChip
import com.digitaldope.support.ui.components.ticketColor
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/** The conversation with a customer, with the ticket controls for support staff above the input. */
@Composable
fun StaffChatScreen(
    ticketId: String,
    title: String,
    modifier: Modifier,
    onBack: () -> Unit,
    onOpenScreen: (String) -> Unit,
    onOpenTermux: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val me = TicketsRepository.currentUid()
    val ticket by produceState<Ticket?>(initialValue = null, key1 = ticketId) {
        TicketsRepository.ticket(ticketId).catch { }.collect { value = it }
    }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(ticket?.customerUid) {
        ticket?.customerUid?.let { uid ->
            try { com.digitaldope.support.profile.AvatarRepository.shareWith(uid) }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { }
        }
    }

    fun act(action: suspend () -> Unit) {
        busy = true
        error = null
        scope.launch {
            try {
                action()
            } catch (e: Exception) {
                error = "Dat is niet gelukt. Controleer je verbinding en probeer het opnieuw."
            } finally {
                busy = false
            }
        }
    }

    ChatScreen(
        ticketId = ticketId,
        title = ticket?.title ?: title,
        modifier = modifier,
        onBack = onBack,
        onOpenScreen = { onOpenScreen(ticket?.customerShareCode.orEmpty()) },
        below = {
            ticket?.let { current ->
                TicketControls(
                    ticket = current,
                    me = me,
                    busy = busy,
                    error = error,
                    onTake = { act { TicketsRepository.takeTicket(ticketId) } },
                    onRelease = { act { TicketsRepository.releaseTicket(ticketId) } },
                    onWaitCustomer = { act { TicketsRepository.setStatus(ticketId, TicketStatus.WAITING_CUSTOMER) } },
                    onClose = { act { TicketsRepository.setStatus(ticketId, TicketStatus.CLOSED) } },
                    onReopen = { act { TicketsRepository.setStatus(ticketId, TicketStatus.WAITING_SUPPORT) } },
                    onScreen = { onOpenScreen(current.customerShareCode.orEmpty()) },
                    onOpenLibrary = { onOpenTermux(current.customerUid) },
                )
            }
        },
    )
}

@Composable
private fun TicketControls(
    ticket: Ticket,
    me: String?,
    busy: Boolean,
    error: String?,
    onTake: () -> Unit,
    onRelease: () -> Unit,
    onWaitCustomer: () -> Unit,
    onClose: () -> Unit,
    onReopen: () -> Unit,
    onScreen: () -> Unit,
    onOpenLibrary: () -> Unit,
) {
    DdaCard(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    ticket.customerEmail ?: "Onbekende klant",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                )
                Text(
                    assignedLabel(ticket, me),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            StatusChip(ticket.status.supportLabel, ticketColor(ticket.status))
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (ticket.assignedUid == me) {
                OutlinedButton(onClick = onRelease, enabled = !busy, modifier = Modifier.weight(1f)) {
                    Text("Vrijgeven")
                }
            } else {
                Button(onClick = onTake, enabled = !busy, modifier = Modifier.weight(1f)) {
                    Text("Oppakken")
                }
            }
            OutlinedButton(onClick = onScreen, enabled = !busy, modifier = Modifier.weight(1f)) {
                Text("Scherm bekijken")
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (ticket.status == TicketStatus.CLOSED) {
                Button(onClick = onReopen, enabled = !busy, modifier = Modifier.weight(1f)) {
                    Text("Heropenen")
                }
            } else {
                OutlinedButton(
                    onClick = onWaitCustomer,
                    enabled = !busy && ticket.status != TicketStatus.WAITING_CUSTOMER,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Wacht op klant")
                }
                OutlinedButton(onClick = onClose, enabled = !busy, modifier = Modifier.weight(1f)) {
                    Text("Sluiten")
                }
            }
        }

        StaffTermuxPanel(
            customerUid = ticket.customerUid,
            onOpenLibrary = onOpenLibrary,
            modifier = Modifier.padding(top = 4.dp),
        )

        error?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

private fun assignedLabel(ticket: Ticket, me: String?): String = when {
    ticket.assignedUid == null -> "Niet opgepakt"
    ticket.assignedUid == me -> "Opgepakt door jou"
    else -> "Opgepakt door ${ticket.assignedEmail ?: "een collega"}"
}
