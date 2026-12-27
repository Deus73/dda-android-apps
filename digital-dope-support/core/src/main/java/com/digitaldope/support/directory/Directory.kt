package com.digitaldope.support.directory

import com.digitaldope.support.tickets.TicketRules
import com.digitaldope.support.tickets.TicketsRepository
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.QuerySnapshot
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** One account as support sees it: name, e-mail, share code and the last heartbeat. */
data class DirectoryUser(
    val uid: String,
    val email: String,
    val firstName: String,
    val lastName: String,
    val shareCode: String?,
    val isSupport: Boolean,
    val lastSeenMillis: Long?,
    val appVersionName: String? = null,
    val appVersionCode: Int? = null,
    val appPackage: String? = null,
    val tvVersionName: String? = null,
    val tvVersionCode: Int? = null,
) {
    val name: String
        get() = listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ").ifBlank { email }

    fun isOnline(nowMillis: Long): Boolean = TicketRules.isOnline(lastSeenMillis, nowMillis)
}

object DirectoryRules {
    /** Online accounts first, then by name. */
    fun sorted(users: List<DirectoryUser>, nowMillis: Long): List<DirectoryUser> =
        users.sortedWith(compareBy<DirectoryUser> { !it.isOnline(nowMillis) }.thenBy { it.name.lowercase() })
}

/**
 * Every account for support: name, e-mail, share code and whether it is online.
 * Only support members can read these collections (see firestore.rules).
 */
object DirectoryRepository {
    private val db get() = FirebaseFirestore.getInstance()

    fun users(): Flow<List<DirectoryUser>> = callbackFlow {
        var accounts: QuerySnapshot? = null
        var profiles: QuerySnapshot? = null
        var presence: QuerySnapshot? = null

        fun publish() {
            val accountDocs = accounts?.documents ?: return
            val names = profiles?.documents.orEmpty().associateBy { it.id }
            val seen = presence?.documents.orEmpty().associateBy { it.id }
            trySend(accountDocs.map { it.toUser(names[it.id], seen[it.id]) })
        }

        val registrations = listOf(
            db.collection("users").addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                accounts = snapshot
                publish()
            },
            db.collection("profiles").addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                profiles = snapshot
                publish()
            },
            db.collection(TicketsRepository.PRESENCE).addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                presence = snapshot
                publish()
            },
        )
        awaitClose { registrations.forEach { it.remove() } }
    }

    private fun DocumentSnapshot.toUser(profile: DocumentSnapshot?, presence: DocumentSnapshot?) = DirectoryUser(
        uid = id,
        email = getString("email").orEmpty(),
        firstName = profile?.getString("firstName").orEmpty(),
        lastName = profile?.getString("lastName").orEmpty(),
        shareCode = getString("shareCode"),
        isSupport = presence?.getBoolean("support") == true,
        lastSeenMillis = presence?.getTimestamp("lastSeen", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?.toDate()?.time,
        appVersionName = presence?.getString("appVersionName"),
        appVersionCode = presence?.getLong("appVersionCode")?.toInt(),
        appPackage = presence?.getString("appPackage"),
        tvVersionName = presence?.getString("tvVersionName"),
        tvVersionCode = presence?.getLong("tvVersionCode")?.toInt(),
    )
}
