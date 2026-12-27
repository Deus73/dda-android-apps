package com.digitaldope.support.tickets

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HeartbeatPolicyTest {
    @Test fun skipsDuplicateForegroundAndServiceWrites() {
        assertFalse(HeartbeatPolicy.shouldSend("one", "one", 100L, 200L))
        assertTrue(HeartbeatPolicy.shouldSend("one", "one", 100L, 45_100L))
    }

    @Test fun accountChangeAndFirstCallAlwaysWrite() {
        assertTrue(HeartbeatPolicy.shouldSend(null, "one", null, 0L))
        assertTrue(HeartbeatPolicy.shouldSend("one", "two", 100L, 200L))
        assertTrue(HeartbeatPolicy.shouldSend("one", "one", 200L, 100L))
    }
}
