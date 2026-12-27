package com.digitaldope.support.calls

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/** A screen-share session. Status: requested, accepted, declined, active, ended. */
data class Session(
    val id: String,
    val hostUid: String,
    val viewerUid: String,
    val viewerEmail: String?,
    val status: String,
    val offerSdp: String?,
    val answerSdp: String?,
)

data class TrustedViewer(
    val uid: String,
    val email: String?,
    val control: Boolean,
)

data class IceCandidateData(
    val sdpMid: String?,
    val sdpMLineIndex: Int,
    val sdp: String,
)

/**
 * Signaling through Firestore. The host and the viewer only exchange the session
 * setup here; the video itself travels peer to peer (WebRTC).
 */
object SessionRepository {
    private const val SESSIONS = "sessions"
    private const val CANDIDATES = "candidates"

    private val db get() = FirebaseFirestore.getInstance()

    fun currentUid(): String? = FirebaseAuth.getInstance().currentUser?.uid

    private fun requireUid(): String = currentUid() ?: throw IllegalStateException("not signed in")

    suspend fun hostUidForShareCode(shareCode: String): String? {
        val doc = db.collection("shareCodes").document(shareCode.trim().uppercase()).get().await()
        return doc.getString("uid")
    }

    /** The viewer asks [hostUid] for access. Returns the session id. */
    suspend fun requestSession(hostUid: String): String {
        val ref = db.collection(SESSIONS).document()
        ref.set(
            mapOf(
                "hostUid" to hostUid,
                "viewerUid" to requireUid(),
                "viewerEmail" to FirebaseAuth.getInstance().currentUser?.email,
                "status" to "requested",
                "createdAt" to FieldValue.serverTimestamp(),
            ),
        ).await()
        return ref.id
    }

    /** Requests waiting for this device (as host). */
    fun incomingRequests(): Flow<List<Session>> = callbackFlow {
        val query = db.collection(SESSIONS)
            .whereEqualTo("hostUid", requireUid())
            .whereEqualTo("status", "requested")
        val registration = query.addSnapshotListener { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            trySend(snapshot?.documents?.mapNotNull { it.toSession() }.orEmpty())
        }
        awaitClose { registration.remove() }
    }

    fun observe(sessionId: String): Flow<Session?> = callbackFlow {
        val registration = db.collection(SESSIONS).document(sessionId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                trySend(snapshot?.takeIf { it.exists() }?.toSession())
            }
        awaitClose { registration.remove() }
    }

    /** Candidates from the other side only. */
    fun remoteCandidates(sessionId: String, fromSide: String): Flow<List<IceCandidateData>> = callbackFlow {
        val query = db.collection(SESSIONS).document(sessionId).collection(CANDIDATES)
            .whereEqualTo("side", fromSide)
        val registration = query.addSnapshotListener { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            val list = snapshot?.documents?.mapNotNull { doc ->
                val sdp = doc.getString("sdp") ?: return@mapNotNull null
                IceCandidateData(
                    sdpMid = doc.getString("sdpMid"),
                    sdpMLineIndex = (doc.getLong("sdpMLineIndex") ?: 0L).toInt(),
                    sdp = sdp,
                )
            }.orEmpty()
            trySend(list)
        }
        awaitClose { registration.remove() }
    }

    suspend fun accept(sessionId: String) = setStatus(sessionId, "accepted")
    suspend fun decline(sessionId: String) = setStatus(sessionId, "declined")
    suspend fun end(sessionId: String) = setStatus(sessionId, "ended")
    suspend fun markActive(sessionId: String) = setStatus(sessionId, "active")

    private suspend fun setStatus(sessionId: String, status: String) {
        db.collection(SESSIONS).document(sessionId).update("status", status).await()
    }

    suspend fun setOffer(sessionId: String, sdp: String) {
        db.collection(SESSIONS).document(sessionId).update("offerSdp", sdp).await()
    }

    suspend fun setAnswer(sessionId: String, sdp: String) {
        db.collection(SESSIONS).document(sessionId).update("answerSdp", sdp).await()
    }

    suspend fun addCandidate(sessionId: String, side: String, candidate: IceCandidateData) {
        db.collection(SESSIONS).document(sessionId).collection(CANDIDATES).add(
            mapOf(
                "side" to side,
                "sdpMid" to candidate.sdpMid,
                "sdpMLineIndex" to candidate.sdpMLineIndex,
                "sdp" to candidate.sdp,
            ),
        ).await()
    }

    private fun trustedRef(viewerUid: String) =
        db.collection("users").document(requireUid()).collection("trusted").document(viewerUid)

    /** Stores that the host has approved this viewer once. Later requests need no question. */
    suspend fun trustViewer(viewerUid: String, email: String?) {
        trustedRef(viewerUid).set(
            mapOf(
                "email" to email,
                "createdAt" to FieldValue.serverTimestamp(),
            ),
            com.google.firebase.firestore.SetOptions.merge(),
        ).await()
    }

    suspend fun isTrusted(viewerUid: String): Boolean = trustedRef(viewerUid).get().await().exists()

    /** Remembers that this viewer may also operate the device (approved once). */
    suspend fun setControlTrusted(viewerUid: String) {
        trustedRef(viewerUid).set(
            mapOf("control" to true),
            com.google.firebase.firestore.SetOptions.merge(),
        ).await()
    }

    suspend fun isControlTrusted(viewerUid: String): Boolean {
        val doc = trustedRef(viewerUid).get().await()
        return doc.getBoolean("control") == true
    }

    suspend fun listTrusted(): List<TrustedViewer> {
        val snapshot = db.collection("users").document(requireUid()).collection("trusted").get().await()
        return snapshot.documents.map { doc ->
            TrustedViewer(
                uid = doc.id,
                email = doc.getString("email"),
                control = doc.getBoolean("control") == true,
            )
        }
    }

    suspend fun revokeTrust(viewerUid: String) {
        trustedRef(viewerUid).delete().await()
    }

    private fun DocumentSnapshot.toSession(): Session? {
        val host = getString("hostUid") ?: return null
        val viewer = getString("viewerUid") ?: return null
        return Session(
            id = id,
            hostUid = host,
            viewerUid = viewer,
            viewerEmail = getString("viewerEmail"),
            status = getString("status").orEmpty(),
            offerSdp = getString("offerSdp"),
            answerSdp = getString("answerSdp"),
        )
    }
}
