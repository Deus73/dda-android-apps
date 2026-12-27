package com.digitaldope.support.tickets

object HeartbeatPolicy {
    fun shouldSend(previousUid: String?, currentUid: String, previousTime: Long?, now: Long): Boolean =
        previousUid != currentUid || previousTime == null || now - previousTime !in 0 until 45_000L
}
