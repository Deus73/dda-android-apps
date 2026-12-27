package com.digitaldope.support.termux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TermuxLibraryTest {
    private val entries by lazy {
        TermuxLibrary.parse(File("src/main/res/raw/termux_library.tsv").readText())
    }

    @Test
    fun handbookHasAllCommandsInSixteenCategories() {
        assertEquals(317, entries.size)
        assertEquals(16, entries.map { it.category }.distinct().size)
    }

    @Test
    fun brokenCurlRowIsRepaired() {
        assertTrue(entries.any { it.command == "curl -w '%{http_code}' -o /dev/null -s https://example.com" })
    }

    @Test
    fun readOnlyCommandsCanBeAskedForRemotely() {
        assertEquals(TermuxCommand.UPTIME, entries.first { it.command == "uptime" }.remote)
        assertEquals(TermuxCommand.DATE, entries.first { it.command == "date" }.remote)
        assertEquals(TermuxCommand.MEMORY, entries.first { it.command == "free -h" }.remote)
        assertEquals(TermuxCommand.CPU, entries.first { it.command == "nproc" }.remote)
    }

    @Test
    fun changingCommandsAreNeverRemote() {
        val rm = entries.first { it.command == "rm -i nieuw.txt" }
        assertTrue(rm.changes)
        assertNull(rm.remote)
    }

    @Test
    fun personalDataCommandsAreFlagged() {
        val sms = entries.first { it.command.startsWith("termux-sms-list") }
        assertTrue(sms.privateData)
        assertNull(sms.remote)
    }

    @Test
    fun typingOnlyCommandsAreNotFlaggedAsChanges() {
        assertFalse(TermuxLibrary.changes("pwd"))
        assertFalse(TermuxLibrary.changes("cat test.txt 2>/dev/null"))
        assertFalse(TermuxLibrary.changes("npm audit"))
        assertTrue(TermuxLibrary.changes("printf 'hallo' > index.html"))
        assertTrue(TermuxLibrary.changes("git add ."))
    }
}
