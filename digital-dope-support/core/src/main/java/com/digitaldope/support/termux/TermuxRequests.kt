package com.digitaldope.support.termux

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

data class TermuxRequest(
    val id: String,
    val customerUid: String,
    val requestedByUid: String,
    val commandId: String,
    val status: String,
    val result: String,
    val createdAtMillis: Long?,
)

/** Requests for a Termux command, stored in termuxRequests. See firestore.rules for who may do what. */
object TermuxRequests {
    private const val COLLECTION = "termuxRequests"
    private const val MAX_RESULT = 3500

    private fun db() = FirebaseFirestore.getInstance()
    private fun uid(): String? = FirebaseAuth.getInstance().currentUser?.uid

    /** Support asks for one command on one customer's device. */
    suspend fun create(customerUid: String, command: TermuxCommand) {
        val me = uid() ?: throw IllegalStateException("not signed in")
        db().collection(COLLECTION).add(
            mapOf(
                "customerUid" to customerUid,
                "requestedByUid" to me,
                "commandId" to command.id,
                "status" to "requested",
                "createdAt" to FieldValue.serverTimestamp(),
            ),
        ).await()
    }

    /** Requests that wait for the signed-in customer's answer. */
    fun pendingForMe(): Flow<List<TermuxRequest>> = observe(
        db().collection(COLLECTION)
            .whereEqualTo("customerUid", uid().orEmpty())
            .whereEqualTo("status", "requested"),
    )

    /** Requests that the signed-in support member made for one customer, newest first. */
    fun forCustomer(customerUid: String): Flow<List<TermuxRequest>> = observe(
        db().collection(COLLECTION)
            .whereEqualTo("customerUid", customerUid)
            .whereEqualTo("requestedByUid", uid().orEmpty()),
    ).map { list -> list.sortedByDescending { it.createdAtMillis ?: Long.MAX_VALUE } }

    /** The customer answers a request, or the app records the output of the command. */
    suspend fun setStatus(requestId: String, status: String, result: String? = null) {
        val data = mutableMapOf<String, Any>("status" to status)
        if (result != null) data["result"] = result.take(MAX_RESULT)
        db().collection(COLLECTION).document(requestId).update(data).await()
    }

    private fun observe(query: Query): Flow<List<TermuxRequest>> = callbackFlow {
        val registration = query.addSnapshotListener { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            trySend(snapshot?.documents?.mapNotNull { it.toRequest() }.orEmpty())
        }
        awaitClose { registration.remove() }
    }

    private fun DocumentSnapshot.toRequest(): TermuxRequest? {
        val customer = getString("customerUid") ?: return null
        return TermuxRequest(
            id = id,
            customerUid = customer,
            requestedByUid = getString("requestedByUid").orEmpty(),
            commandId = getString("commandId").orEmpty(),
            status = getString("status").orEmpty(),
            result = getString("result").orEmpty(),
            createdAtMillis = getTimestamp("createdAt")?.toDate()?.time,
        )
    }
}
