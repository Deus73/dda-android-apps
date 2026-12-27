package com.digitaldope.support.notes

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

data class Note(
    val id: String,
    val ownerUid: String,
    val title: String,
    val body: String,
    val sharedWith: List<String>,
    val updatedAt: Timestamp?,
    val ticketId: String? = null,
)

object NotesRepository {
    private const val NOTES = "notes"

    private val db get() = FirebaseFirestore.getInstance()

    fun currentUid(): String? = FirebaseAuth.getInstance().currentUser?.uid

    private fun requireUid(): String = currentUid() ?: throw IllegalStateException("not signed in")

    /** Notes I own, live from Firestore. Also works offline: Firestore keeps a local copy. */
    fun ownNotes(): Flow<List<Note>> =
        listen(db.collection(NOTES).whereEqualTo("ownerUid", requireUid()))

    /** Notes other people shared with me. */
    fun sharedWithMe(): Flow<List<Note>> =
        listen(db.collection(NOTES).whereArrayContains("sharedWith", requireUid()))

    /** One note, live. Emits null when the note no longer exists. */
    fun noteFlow(id: String): Flow<Note?> = callbackFlow {
        val registration = db.collection(NOTES).document(id).addSnapshotListener { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            trySend(snapshot?.takeIf { it.exists() }?.toNote())
        }
        awaitClose { registration.remove() }
    }

    suspend fun myShareCode(): String? {
        val doc = db.collection("users").document(requireUid()).get().await()
        return doc.getString("shareCode")
    }

    suspend fun createNote(title: String, body: String, ticketId: String? = null): String {
        val ref = db.collection(NOTES).document()
        ref.set(
            mapOf(
                "ownerUid" to requireUid(),
                "title" to title,
                "body" to body,
                "ticketId" to ticketId,
                "sharedWith" to emptyList<String>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ),
        ).await()
        return ref.id
    }

    suspend fun saveNote(id: String, title: String, body: String, ticketId: String? = null) {
        db.collection(NOTES).document(id).update(
            mapOf(
                "title" to title,
                "body" to body,
                "ticketId" to ticketId,
                "updatedAt" to FieldValue.serverTimestamp(),
            ),
        ).await()
    }

    suspend fun deleteNote(id: String) {
        db.collection(NOTES).document(id).delete().await()
    }

    /** Shares a note with the person who owns [shareCode]. Only the owner can do this. */
    suspend fun shareNote(id: String, shareCode: String) {
        val code = shareCode.trim().uppercase()
        val target = db.collection("shareCodes").document(code).get().await()
        val targetUid = target.getString("uid") ?: throw IllegalArgumentException("unknown share code")
        require(targetUid != requireUid()) { "cannot share with yourself" }
        db.collection(NOTES).document(id)
            .update("sharedWith", FieldValue.arrayUnion(targetUid)).await()
    }

    suspend fun unshareNote(id: String, targetUid: String) {
        db.collection(NOTES).document(id)
            .update("sharedWith", FieldValue.arrayRemove(targetUid)).await()
    }

    private fun listen(query: Query): Flow<List<Note>> = callbackFlow {
        val registration = query.addSnapshotListener { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            val notes = snapshot?.documents?.mapNotNull { it.toNote() }.orEmpty()
            trySend(notes.sortedByDescending { it.updatedAt?.seconds ?: 0L })
        }
        awaitClose { registration.remove() }
    }

    private fun DocumentSnapshot.toNote(): Note? {
        val owner = getString("ownerUid") ?: return null
        return Note(
            id = id,
            ownerUid = owner,
            title = getString("title").orEmpty(),
            body = getString("body").orEmpty(),
            sharedWith = (get("sharedWith") as? List<*>)?.filterIsInstance<String>().orEmpty(),
            updatedAt = getTimestamp("updatedAt"),
            ticketId = getString("ticketId"),
        )
    }
}
