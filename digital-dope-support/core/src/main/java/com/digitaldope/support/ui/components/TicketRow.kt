package com.digitaldope.support.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.digitaldope.support.tickets.Ticket
import com.digitaldope.support.tickets.TicketStatus
import com.digitaldope.support.ui.theme.accentColor
import com.digitaldope.support.ui.theme.primaryColor
import kotlinx.coroutines.delay

@Composable
fun TicketRow(ticket: Ticket, asSupport: Boolean, onClick: () -> Unit) {
    DdaCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text(ticket.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    ticket.lastMessage ?: "Nog geen berichten",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            StatusChip(if (asSupport) ticket.status.supportLabel else ticket.status.label, ticketColor(ticket.status))
        }
    }
}

@Composable
fun ticketColor(status: TicketStatus): Color = when (status) {
    TicketStatus.OPEN -> accentColor
    TicketStatus.WAITING_SUPPORT -> primaryColor
    TicketStatus.WAITING_CUSTOMER -> Color(0xFFF59E0B)
    TicketStatus.CLOSED -> Color(0xFF8A97AD)
}

/** Current time that refreshes every 30 seconds, so the online state stays accurate. */
@Composable
fun rememberNowMillis(): Long {
    val now = remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            now.longValue = System.currentTimeMillis()
        }
    }
    return now.longValue
}
