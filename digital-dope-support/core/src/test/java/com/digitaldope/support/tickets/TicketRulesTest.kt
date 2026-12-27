package com.digitaldope.support.tickets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TicketRulesTest {
    private val now = 1_000_000_000L

    @Test
    fun neverSeenIsOffline() {
        assertFalse(TicketRules.isOnline(null, now))
    }

    @Test
    fun recentHeartbeatIsOnline() {
        assertTrue(TicketRules.isOnline(now - 30_000L, now))
    }

    @Test
    fun heartbeatAtWindowEdgeIsOnline() {
        assertTrue(TicketRules.isOnline(now - TicketRules.ONLINE_WINDOW_MS, now))
    }

    @Test
    fun oldHeartbeatIsOffline() {
        assertFalse(TicketRules.isOnline(now - TicketRules.ONLINE_WINDOW_MS - 1, now))
    }

    @Test
    fun heartbeatSlightlyAheadOfDeviceClockIsOnline() {
        assertTrue(TicketRules.isOnline(now + 5_000L, now))
    }

    @Test
    fun heartbeatFarInTheFutureIsOffline() {
        assertFalse(TicketRules.isOnline(now + TicketRules.CLOCK_TOLERANCE_MS + 1, now))
    }

    @Test
    fun supportReplyWaitsForCustomer() {
        assertEquals(TicketStatus.WAITING_CUSTOMER, TicketRules.statusAfterMessage(fromSupport = true))
    }

    @Test
    fun customerMessageWaitsForSupport() {
        assertEquals(TicketStatus.WAITING_SUPPORT, TicketRules.statusAfterMessage(fromSupport = false))
    }

    @Test
    fun statusKeysRoundTrip() {
        TicketStatus.entries.forEach { status ->
            assertEquals(status, TicketStatus.fromKey(status.key))
        }
    }

    @Test
    fun queueWaitsForSupportFirstAndClosedLast() {
        val order = TicketStatus.entries.sortedBy { TicketRules.queueRank(it) }
        assertEquals(TicketStatus.WAITING_SUPPORT, order.first())
        assertEquals(TicketStatus.CLOSED, order.last())
    }

    @Test
    fun unknownOrMissingStatusFallsBackToOpen() {
        assertEquals(TicketStatus.OPEN, TicketStatus.fromKey(null))
        assertEquals(TicketStatus.OPEN, TicketStatus.fromKey("onbekend"))
    }

    @Test
    fun newestOpenConversationIsReused() {
        val tickets = listOf(
            ticket("oud", TicketStatus.WAITING_CUSTOMER, updated = 100L),
            ticket("gesloten", TicketStatus.CLOSED, updated = 900L),
            ticket("nieuw", TicketStatus.WAITING_SUPPORT, updated = 500L),
        )
        assertEquals("nieuw", TicketRules.openTicketId(tickets))
    }

    @Test
    fun onlyClosedConversationsMeanNewOne() {
        val tickets = listOf(ticket("gesloten", TicketStatus.CLOSED, updated = 900L))
        assertEquals(null, TicketRules.openTicketId(tickets))
        assertEquals(null, TicketRules.openTicketId(emptyList()))
    }

    private fun ticket(id: String, status: TicketStatus, updated: Long?) = Ticket(
        id = id,
        customerUid = "klant",
        customerEmail = null,
        customerShareCode = null,
        title = "Support-gesprek",
        status = status,
        lastMessage = null,
        updatedAtMillis = updated,
        assignedUid = null,
        assignedEmail = null,
    )
}
