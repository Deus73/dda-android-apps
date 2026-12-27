package com.digitaldope.support.codes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessCodesTest {
    @Test
    fun codesAreEightCharactersWithoutLookAlikes() {
        repeat(200) {
            val code = AccessCodes.newCode()
            assertEquals(8, code.length)
            assertTrue(code.all { it in "ABCDEFGHJKLMNPQRSTUVWXYZ23456789" })
            assertFalse(code.any { it in "0O1I" })
        }
    }

    @Test
    fun codesDiffer() {
        val codes = (1..200).map { AccessCodes.newCode() }.toSet()
        assertEquals(200, codes.size)
    }
}
