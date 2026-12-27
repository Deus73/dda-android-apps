package com.digitaldope.support.codes

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom

/** An invite code that support made. A code works once: when it is used, the account is created with it. */
data class InviteCode(val code: String, val used: Boolean, val createdAtMillis: Long?)

/**
 * Codes that support makes: invite codes for new accounts, and a new share code for a customer.
 * See firestore.rules: only support members may do this, and only for the fields listed there.
 */
object AccessCodes {
    /** The same letters and digits as the share codes, without look-alikes such as 0, O, 1 and I. */
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private const val LENGTH = 8

    private val db get() = FirebaseFirestore.getInstance()

    private fun uid(): String = FirebaseAuth.getInstance().currentUser?.uid ?: throw IllegalStateException("not signed in")

    fun newCode(random: SecureRandom = SecureRandom()): String =
        (1..LENGTH).map { ALPHABET[random.nextInt(ALPHABET.length)] }.joinToString("")

    /** A new invite code, which the next person can use to create an account. */
    suspend fun createInvite(): String {
        val code = newCode()
        db.collection(INVITES).document(code).set(
            mapOf("used" to false, "createdBy" to uid(), "createdAt" to FieldValue.serverTimestamp()),
        ).await()
        return code
    }

    /** The invite codes this support member made, newest first. */
    fun myInvites(): Flow<List<InviteCode>> = callbackFlow {
        val registration = db.collection(INVITES).whereEqualTo("createdBy", uid())
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                trySend(
                    snapshot?.documents?.map { it.toInvite() }.orEmpty()
                        .sortedByDescending { it.createdAtMillis ?: Long.MAX_VALUE },
                )
            }
        awaitClose { registration.remove() }
    }

    /** Withdraws a code that nobody has used yet. */
    suspend fun revokeInvite(code: String) {
        db.collection(INVITES).document(code).delete().await()
    }

    /**
     * A new share code for a customer. The old code is removed in the same batch, so it stops working.
     * The customer's profile shows the new code straight away, because it is stored on the account.
     */
    suspend fun renewShareCode(customerUid: String, oldCode: String?): String {
        val code = newCode()
        val batch = db.batch()
        batch.set(
            db.collection(SHARE_CODES).document(code),
            mapOf("uid" to customerUid, "createdBy" to uid(), "createdAt" to FieldValue.serverTimestamp()),
        )
        batch.update(db.collection(USERS).document(customerUid), "shareCode", code)
        if (!oldCode.isNullOrBlank()) {
            batch.delete(db.collection(SHARE_CODES).document(oldCode))
        }
        batch.commit().await()
        return code
    }

    private fun DocumentSnapshot.toInvite() = InviteCode(
        code = id,
        used = getBoolean("used") == true,
        createdAtMillis = getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time,
    )

    private const val INVITES = "invites"
    private const val SHARE_CODES = "shareCodes"
    private const val USERS = "users"
}
