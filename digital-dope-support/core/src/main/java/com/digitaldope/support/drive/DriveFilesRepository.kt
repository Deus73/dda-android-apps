package com.digitaldope.support.drive

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

data class DriveFile(
    val id: String,
    val driveFileId: String,
    val name: String,
    val link: String?,
    val sizeBytes: Long?,
    val createdAtMillis: Long?,
)

/** Remembers which Drive files the app uploaded, so they are still listed after a restart. */
object DriveFilesRepository {
    private const val COLLECTION = "driveFiles"

    private val db get() = FirebaseFirestore.getInstance()

    private fun requireUid(): String =
        FirebaseAuth.getInstance().currentUser?.uid ?: throw IllegalStateException("not signed in")

    fun myFiles(): Flow<List<DriveFile>> = callbackFlow {
        val query = db.collection(COLLECTION).whereEqualTo("ownerUid", requireUid())
        val registration = query.addSnapshotListener { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            val files = snapshot?.documents?.mapNotNull { doc ->
                val driveFileId = doc.getString("driveFileId") ?: return@mapNotNull null
                DriveFile(
                    id = doc.id,
                    driveFileId = driveFileId,
                    name = doc.getString("name").orEmpty(),
                    link = doc.getString("link"),
                    sizeBytes = doc.getLong("sizeBytes"),
                    createdAtMillis = doc.getTimestamp("createdAt")?.toDate()?.time,
                )
            }.orEmpty()
            trySend(files.sortedByDescending { it.createdAtMillis ?: 0L })
        }
        awaitClose { registration.remove() }
    }

    suspend fun save(driveFileId: String, name: String, sizeBytes: Long?): String {
        val ref = db.collection(COLLECTION).document()
        ref.set(
            mapOf(
                "ownerUid" to requireUid(),
                "driveFileId" to driveFileId,
                "name" to name,
                "sizeBytes" to sizeBytes,
                "createdAt" to FieldValue.serverTimestamp(),
            ),
        ).await()
        return ref.id
    }

    suspend fun saveLink(id: String, link: String) {
        db.collection(COLLECTION).document(id).update("link", link).await()
    }

    /** Only the list entry is removed. The file stays in Google Drive. */
    suspend fun forget(id: String) {
        db.collection(COLLECTION).document(id).delete().await()
    }
}
