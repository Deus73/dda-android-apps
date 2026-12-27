package com.digitaldope.support.directory

import org.junit.Assert.assertEquals
import org.junit.Test

class DirectoryRulesTest {
    private val now = 1_000_000_000L
    private val recent = now - 30_000L
    private val old = now - 60 * 60 * 1000L

    @Test
    fun onlineAccountsComeFirstThenByName() {
        val users = listOf(
            user("anna", lastSeen = old),
            user("zeta", lastSeen = recent),
            user("bram", lastSeen = recent),
        )
        val order = DirectoryRules.sorted(users, now).map { it.uid }
        assertEquals(listOf("bram", "zeta", "anna"), order)
    }

    @Test
    fun nameFallsBackToEmailWithoutProfile() {
        assertEquals("x@example.com", user("x", lastSeen = null, first = "", last = "").name)
        assertEquals("Anna Jansen", user("x", lastSeen = null, first = "Anna", last = "Jansen").name)
    }

    private fun user(uid: String, lastSeen: Long?, first: String = uid, last: String = "") = DirectoryUser(
        uid = uid,
        email = "$uid@example.com",
        firstName = first,
        lastName = last,
        shareCode = null,
        isSupport = false,
        lastSeenMillis = lastSeen,
    )
}
