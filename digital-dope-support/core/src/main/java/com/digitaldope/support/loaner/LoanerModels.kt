package com.digitaldope.support.loaner

data class LoanerConfig(
    val enabled: Boolean = false,
    val locked: Boolean = false,
    val message: String = "Dit toestel is eigendom van Digital Dope Advisors. Neem contact op met de eigenaar.",
    val ownerContact: String = "",
    val locationIntervalMinutes: Int = 15,
    val lastLatitude: Double? = null,
    val lastLongitude: Double? = null,
    val lastLocationAt: Long = 0L,
    val lastLocationAccuracy: Float? = null,
    val updatedAt: Long = 0L,
    val deviceName: String = "",
    val borrowerName: String = "",
    val borrowerPhone: String = "",
    val loanStatus: String = "available", // available, loaned, maintenance, stolen, returned
    val loanNotes: String = "",
    val loanedAtMillis: Long = 0L,
)

data class LoanerCommand(
    val id: String = "",
    val type: String = "", // LOCK, UNLOCK, MESSAGE, LOCATE, ALARM, PHOTO, VIDEO, INSTALL_URL, OPEN_URL
    val message: String? = null,
    val ownerContact: String? = null,
    val locationIntervalMinutes: Int? = null,
    val url: String? = null,
    val createdAt: Long = 0L,
    val handled: Boolean = false,
)

object LoanerCommandType {
    const val LOCK = "LOCK"
    const val UNLOCK = "UNLOCK"
    const val MESSAGE = "MESSAGE"
    const val LOCATE = "LOCATE"
    const val ALARM = "ALARM"
    const val ALARM_STOP = "ALARM_STOP"
    const val PHOTO = "PHOTO"
    const val VIDEO = "VIDEO"
    const val INSTALL_URL = "INSTALL_URL"
    const val OPEN_URL = "OPEN_URL"
}

object LoanerDefaults {
    const val MIN_INTERVAL_MINUTES = 5
    const val MAX_INTERVAL_MINUTES = 1440
    fun clampInterval(value: Int): Int = value.coerceIn(MIN_INTERVAL_MINUTES, MAX_INTERVAL_MINUTES)

    val EMERGENCY_NUMBERS = listOf(
        "112" to "112 (noodnummer)",
        "101" to "101 (politie BE)",
        "100" to "100 (brandweer/ambulance BE)",
        "102" to "102 (medische hulp BE)",
        "911" to "911",
    )
    val EMERGENCY_SET = setOf("112", "101", "100", "102", "911", "999", "110")
}
