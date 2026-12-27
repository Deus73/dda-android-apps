package com.digitaldope.support.tickets

import com.digitaldope.support.i18n.tr

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** A ticket status. Stored as [key]. [label] is shown to the customer, [supportLabel] to support staff. */
enum class TicketStatus(val key: String, private val nlLabel: String, private val nlSupportLabel: String) {
    OPEN("open", "Open", "Open"),
    WAITING_SUPPORT("waiting_support", "Wacht op support", "Antwoord nodig"),
    WAITING_CUSTOMER("waiting_customer", "Wacht op jouw antwoord", "Wacht op klant"),
    CLOSED("closed", "Gesloten", "Gesloten");

    val label: String get() = tr(nlLabel)
    val supportLabel: String get() = tr(nlSupportLabel)

    companion object {
        fun fromKey(key: String?): TicketStatus = entries.firstOrNull { it.key == key } ?: OPEN
    }
}

data class Ticket(
    val id: String,
    val customerUid: String,
    val customerEmail: String?,
    /** The customer's share code, so support can ask for a screen share without typing it. Null on older tickets. */
    val customerShareCode: String?,
    val title: String,
    val status: TicketStatus,
    val lastMessage: String?,
    val updatedAtMillis: Long?,
    val assignedUid: String?,
    val assignedEmail: String?,
)

enum class MessageKind { TEXT, FILE }

data class TicketMessage(
    val id: String,
    val senderUid: String,
    val fromSupport: Boolean,
    val kind: MessageKind,
    val text: String?,
    val fileName: String?,
    val fileLink: String?,
    val createdAtMillis: Long?,
    /** True while the message is only on this device and not yet on the server. */
    val pending: Boolean,
)

data class MessagesState(val messages: List<TicketMessage>, val fromCache: Boolean)

/** Pure rules, kept separate so they can be unit-tested. */
object TicketRules {
    /** A support member counts as online when it sent a heartbeat in the last three minutes. */
    const val ONLINE_WINDOW_MS = 3 * 60 * 1000L

    /** Devices and the server can differ by a few seconds; a heartbeat slightly in the future still counts. */
    const val CLOCK_TOLERANCE_MS = 60 * 1000L

    fun isOnline(lastSeenMillis: Long?, nowMillis: Long): Boolean =
        lastSeenMillis != null && nowMillis - lastSeenMillis in -CLOCK_TOLERANCE_MS..ONLINE_WINDOW_MS

    /** Status after a message: the other side has to answer next. */
    fun statusAfterMessage(fromSupport: Boolean): TicketStatus =
        if (fromSupport) TicketStatus.WAITING_CUSTOMER else TicketStatus.WAITING_SUPPORT

    /** The conversation to reuse when support starts a chat: the newest one that is not closed. */
    fun openTicketId(tickets: List<Ticket>): String? =
        tickets.filter { it.status != TicketStatus.CLOSED }.maxByOrNull { it.updatedAtMillis ?: 0L }?.id

    /** Lower comes first in the support queue: waiting for support, then open, then the rest, closed last. */
    fun queueRank(status: TicketStatus): Int = when (status) {
        TicketStatus.WAITING_SUPPORT -> 0
        TicketStatus.OPEN -> 1
        TicketStatus.WAITING_CUSTOMER -> 2
        TicketStatus.CLOSED -> 3
    }
}

object TicketsRepository {
    private val db get() = FirebaseFirestore.getInstance()
    private val heartbeatMutex = Mutex()
    private var heartbeatUid: String? = null
    private var lastHeartbeat: Long? = null

    fun currentUid(): String? = FirebaseAuth.getInstance().currentUser?.uid

    private fun requireUid(): String = currentUid() ?: throw IllegalStateException("not signed in")

    /** Heartbeat so support can see this device is in use. Writes lastSeen and optional app/TV version info. */
    suspend fun heartbeat(
        appVersionName: String? = null,
        appVersionCode: Int? = null,
        appPackage: String? = null,
        tvVersionName: String? = null,
        tvVersionCode: Int? = null,
    ) = heartbeatMutex.withLock {
        val uid = requireUid()
        val now = android.os.SystemClock.elapsedRealtime()
        if (!HeartbeatPolicy.shouldSend(heartbeatUid, uid, lastHeartbeat, now)) return@withLock
        val data = mutableMapOf<String, Any?>("lastSeen" to FieldValue.serverTimestamp())
        appVersionName?.let { data["appVersionName"] = it }
        appVersionCode?.let { data["appVersionCode"] = it }
        appPackage?.let { data["appPackage"] = it }
        tvVersionName?.let { data["tvVersionName"] = it }
        tvVersionCode?.let { data["tvVersionCode"] = it }
        db.collection(PRESENCE).document(uid).set(data, SetOptions.merge()).await()
        heartbeatUid = uid
        lastHeartbeat = android.os.SystemClock.elapsedRealtime()
    }

    /** Support members and their last heartbeat in milliseconds (null when never seen). */
    fun supportMembers(): Flow<List<Long?>> = callbackFlow {
        val registration = db.collection(PRESENCE).whereEqualTo("support", true)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                trySend(snapshot?.documents?.map { it.time("lastSeen") }.orEmpty())
            }
        awaitClose { registration.remove() }
    }

    /** Whether this account is a support member. Read once per screen. */
    suspend fun isSupport(): Boolean {
        val doc = db.collection(PRESENCE).document(requireUid()).get().await()
        return doc.getBoolean("support") == true
    }

    fun tickets(asSupport: Boolean): Flow<List<Ticket>> {
        val base: Query = db.collection(TICKETS)
        val query = if (asSupport) base else base.whereEqualTo("customerUid", requireUid())
        return callbackFlow {
            val registration = query.addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { it.toTicket() }.orEmpty()
                trySend(list.sortedByDescending { it.updatedAtMillis ?: 0L })
            }
            awaitClose { registration.remove() }
        }
    }

    /** One ticket, live. Null when it does not exist or cannot be read. */
    fun ticket(ticketId: String): Flow<Ticket?> = callbackFlow {
        val registration = db.collection(TICKETS).document(ticketId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                trySend(snapshot?.takeIf { it.exists() }?.toTicket())
            }
        awaitClose { registration.remove() }
    }

    suspend fun createTicket(title: String, shareCode: String?): String {
        val ref = db.collection(TICKETS).document()
        ref.set(
            mapOf(
                "customerUid" to requireUid(),
                "customerEmail" to FirebaseAuth.getInstance().currentUser?.email,
                "customerShareCode" to shareCode,
                "title" to title.trim().ifBlank { "Support-gesprek" },
                "status" to TicketStatus.OPEN.key,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ),
        ).await()
        return ref.id
    }

    /**
     * Support starts a conversation with a customer. The newest open conversation with that customer
     * is reused; otherwise a new one is created and waits for the customer to answer.
     */
    suspend fun startConversation(customerUid: String, customerEmail: String?, shareCode: String?): String {
        val existing = db.collection(TICKETS).whereEqualTo("customerUid", customerUid).get().await()
            .documents.mapNotNull { it.toTicket() }
        TicketRules.openTicketId(existing)?.let { return it }
        val ref = db.collection(TICKETS).document()
        ref.set(
            mapOf(
                "customerUid" to customerUid,
                "customerEmail" to customerEmail,
                "customerShareCode" to shareCode,
                "title" to "Support-gesprek",
                "status" to TicketStatus.WAITING_CUSTOMER.key,
                "assignedUid" to requireUid(),
                "assignedEmail" to FirebaseAuth.getInstance().currentUser?.email,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ),
        ).await()
        return ref.id
    }

    /** Removes the conversation and all its messages, for the customer and for support. */
    suspend fun deleteTicket(ticketId: String) {
        val ticket = db.collection(TICKETS).document(ticketId)
        ticket.collection(MESSAGES).get().await().documents.chunked(BATCH_LIMIT).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { batch.delete(it.reference) }
            batch.commit().await()
        }
        ticket.delete().await()
    }

    fun messages(ticketId: String): Flow<MessagesState> = callbackFlow {
        val query = db.collection(TICKETS).document(ticketId).collection(MESSAGES)
            .orderBy("createdAt", Query.Direction.ASCENDING)
        val registration = query.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            val list = snapshot?.documents?.mapNotNull { it.toMessage() }.orEmpty()
            trySend(MessagesState(list, fromCache = snapshot?.metadata?.isFromCache == true))
        }
        awaitClose { registration.remove() }
    }

    suspend fun sendText(ticketId: String, text: String, fromSupport: Boolean) {
        addMessage(ticketId, fromSupport, mapOf("kind" to MessageKind.TEXT.name, "text" to text.trim()))
    }

    suspend fun sendFile(ticketId: String, fileName: String, mime: String, link: String, fromSupport: Boolean) {
        addMessage(
            ticketId,
            fromSupport,
            mapOf("kind" to MessageKind.FILE.name, "fileName" to fileName, "fileMime" to mime, "fileLink" to link),
        )
    }

    /** Message and ticket update go in one batch, so the status never lags behind the message. */
    private suspend fun addMessage(ticketId: String, fromSupport: Boolean, content: Map<String, Any?>) {
        val ticket = db.collection(TICKETS).document(ticketId)
        val preview = (content["text"] as? String) ?: (content["fileName"] as? String)?.let { "Bestand: $it" }
        val batch = db.batch()
        batch.set(
            ticket.collection(MESSAGES).document(),
            content + mapOf(
                "senderUid" to requireUid(),
                "fromSupport" to fromSupport,
                "createdAt" to FieldValue.serverTimestamp(),
            ),
        )
        batch.update(
            ticket,
            mapOf(
                "status" to TicketRules.statusAfterMessage(fromSupport).key,
                "lastMessage" to preview?.take(120),
                "updatedAt" to FieldValue.serverTimestamp(),
            ),
        )
        batch.commit().await()
    }

    suspend fun setStatus(ticketId: String, status: TicketStatus) {
        db.collection(TICKETS).document(ticketId)
            .update(mapOf("status" to status.key, "updatedAt" to FieldValue.serverTimestamp())).await()
    }

    /** Support takes a ticket: it is assigned to this account. */
    suspend fun takeTicket(ticketId: String) {
        db.collection(TICKETS).document(ticketId).update(
            mapOf(
                "assignedUid" to requireUid(),
                "assignedEmail" to FirebaseAuth.getInstance().currentUser?.email,
                "updatedAt" to FieldValue.serverTimestamp(),
            ),
        ).await()
    }

    /** Support gives a ticket back, so anyone can take it. */
    suspend fun releaseTicket(ticketId: String) {
        db.collection(TICKETS).document(ticketId).update(
            mapOf(
                "assignedUid" to null,
                "assignedEmail" to null,
                "updatedAt" to FieldValue.serverTimestamp(),
            ),
        ).await()
    }

    private fun DocumentSnapshot.toTicket(): Ticket? {
        val customer = getString("customerUid") ?: return null
        return Ticket(
            id = id,
            customerUid = customer,
            customerEmail = getString("customerEmail"),
            customerShareCode = getString("customerShareCode"),
            title = getString("title").orEmpty(),
            status = TicketStatus.fromKey(getString("status")),
            lastMessage = getString("lastMessage"),
            updatedAtMillis = time("updatedAt"),
            assignedUid = getString("assignedUid"),
            assignedEmail = getString("assignedEmail"),
        )
    }

    private fun DocumentSnapshot.toMessage(): TicketMessage? {
        val sender = getString("senderUid") ?: return null
        val kind = runCatching { MessageKind.valueOf(getString("kind") ?: "TEXT") }.getOrDefault(MessageKind.TEXT)
        return TicketMessage(
            id = id,
            senderUid = sender,
            fromSupport = getBoolean("fromSupport") == true,
            kind = kind,
            text = getString("text"),
            fileName = getString("fileName"),
            fileLink = getString("fileLink"),
            createdAtMillis = time("createdAt"),
            pending = metadata.hasPendingWrites(),
        )
    }

    /** Server timestamps that are still pending get the local time, so they are not treated as missing. */
    private fun DocumentSnapshot.time(field: String): Long? =
        getTimestamp(field, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time

    const val PRESENCE = "presence"
    const val TICKETS = "tickets"
    const val MESSAGES = "messages"
    private const val BATCH_LIMIT = 400
}
