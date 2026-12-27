package com.digitaldope.support.loaner

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

object LoanerRepository {
    private val db get() = FirebaseFirestore.getInstance()
    private val auth get() = FirebaseAuth.getInstance()

    fun currentUid(): String? = auth.currentUser?.uid

    private fun doc(uid: String) = db.collection("loanerDevices").document(uid)
    private fun commands(uid: String) = doc(uid).collection("commands")

    fun observeConfig(uid: String): Flow<LoanerConfig?> = callbackFlow {
        val reg = doc(uid).addSnapshotListener { snap, _ ->
            trySend(snap?.data?.toLoanerConfig())
        }
        awaitClose { reg.remove() }
    }

    fun observeCommands(uid: String): Flow<List<LoanerCommand>> = callbackFlow {
        val reg = commands(uid)
            .whereEqualTo("handled", false)
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .limit(20)
            .addSnapshotListener { snap, _ ->
                val list = snap?.documents?.mapNotNull { d ->
                    val data = d.data ?: return@mapNotNull null
                    LoanerCommand(
                        id = d.id,
                        type = data["type"] as? String ?: "",
                        message = data["message"] as? String,
                        ownerContact = data["ownerContact"] as? String,
                        locationIntervalMinutes = (data["locationIntervalMinutes"] as? Number)?.toInt(),
                        url = data["url"] as? String,
                        createdAt = (data["createdAt"] as? Number)?.toLong() ?: 0L,
                        handled = data["handled"] as? Boolean ?: false,
                    )
                } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun ensureDevice(uid: String, deviceName: String) {
        val ref = doc(uid)
        val snap = ref.get().await()
        if (!snap.exists()) {
            ref.set(
                mapOf(
                    "enabled" to false,
                    "locked" to false,
                    "message" to LoanerConfig().message,
                    "ownerContact" to "",
                    "locationIntervalMinutes" to 15,
                    "deviceName" to deviceName,
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        } else if (deviceName.isNotBlank()) {
            ref.set(mapOf("deviceName" to deviceName), SetOptions.merge()).await()
        }
    }

    suspend fun setConfig(uid: String, config: LoanerConfig) {
        doc(uid).set(
            mapOf(
                "enabled" to config.enabled,
                "locked" to config.locked,
                "message" to config.message,
                "ownerContact" to config.ownerContact,
                "locationIntervalMinutes" to LoanerDefaults.clampInterval(config.locationIntervalMinutes),
                "deviceName" to config.deviceName,
                "borrowerName" to config.borrowerName,
                "borrowerPhone" to config.borrowerPhone,
                "loanStatus" to config.loanStatus,
                "loanNotes" to config.loanNotes,
                "loanedAtMillis" to config.loanedAtMillis,
                "updatedAt" to FieldValue.serverTimestamp(),
            ),
            SetOptions.merge()
        ).await()
    }

    suspend fun setLocked(uid: String, locked: Boolean) {
        doc(uid).set(mapOf("locked" to locked, "updatedAt" to FieldValue.serverTimestamp()), SetOptions.merge()).await()
    }

    suspend fun updateLocation(uid: String, lat: Double, lon: Double, accuracy: Float?) {
        val data = mutableMapOf<String, Any>(
            "lastLatitude" to lat,
            "lastLongitude" to lon,
            "lastLocationAt" to FieldValue.serverTimestamp(),
            "lastLocationAtMillis" to System.currentTimeMillis(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (accuracy != null) data["lastLocationAccuracy"] = accuracy
        doc(uid).set(data, SetOptions.merge()).await()
    }

    suspend fun sendCommand(uid: String, command: LoanerCommand) {
        commands(uid).add(
            mapOf(
                "type" to command.type,
                "message" to command.message,
                "ownerContact" to command.ownerContact,
                "locationIntervalMinutes" to command.locationIntervalMinutes,
                "url" to command.url,
                "createdAt" to FieldValue.serverTimestamp(),
                "createdAtMillis" to System.currentTimeMillis(),
                "handled" to false,
            )
        ).await()
    }

    suspend fun markCommandHandled(uid: String, commandId: String) {
        commands(uid).document(commandId).set(
            mapOf("handled" to true, "handledAt" to FieldValue.serverTimestamp()),
            SetOptions.merge()
        ).await()
    }

    suspend fun uploadPhoto(uid: String, jpegBase64: String, width: Int, height: Int) {
        doc(uid).collection("photos").add(
            mapOf(
                "uid" to uid,
                "jpegBase64" to jpegBase64,
                "width" to width,
                "height" to height,
                "createdAt" to FieldValue.serverTimestamp(),
                "createdAtMillis" to System.currentTimeMillis(),
            )
        ).await()
        doc(uid).set(mapOf("lastPhotoAtMillis" to System.currentTimeMillis(), "updatedAt" to FieldValue.serverTimestamp()), SetOptions.merge()).await()
    }

    suspend fun uploadVideoChunk(uid: String, videoId: String, index: Int, total: Int, dataBase64: String) {
        doc(uid).collection("videos").document(videoId)
            .collection("chunks").document(index.toString())
            .set(mapOf("i" to index, "t" to total, "d" to dataBase64)).await()
    }

    suspend fun finalizeVideo(uid: String, videoId: String, total: Int, sizeBytes: Int) {
        doc(uid).collection("videos").document(videoId).set(
            mapOf("uid" to uid, "total" to total, "sizeBytes" to sizeBytes, "createdAt" to FieldValue.serverTimestamp(), "createdAtMillis" to System.currentTimeMillis()),
            SetOptions.merge()
        ).await()
        doc(uid).set(mapOf("lastVideoAtMillis" to System.currentTimeMillis(), "updatedAt" to FieldValue.serverTimestamp()), SetOptions.merge()).await()
    }

    suspend fun getConfig(uid: String): LoanerConfig? {
        return runCatching { doc(uid).get().await().data?.toLoanerConfig() }.getOrNull()
    }

    private fun Map<String, Any>.toLoanerConfig(): LoanerConfig {
        return LoanerConfig(
            enabled = this["enabled"] as? Boolean ?: false,
            locked = this["locked"] as? Boolean ?: false,
            message = this["message"] as? String ?: LoanerConfig().message,
            ownerContact = this["ownerContact"] as? String ?: "",
            locationIntervalMinutes = LoanerDefaults.clampInterval((this["locationIntervalMinutes"] as? Number)?.toInt() ?: 15),
            lastLatitude = (this["lastLatitude"] as? Number)?.toDouble(),
            lastLongitude = (this["lastLongitude"] as? Number)?.toDouble(),
            lastLocationAt = (this["lastLocationAtMillis"] as? Number)?.toLong() ?: 0L,
            lastLocationAccuracy = (this["lastLocationAccuracy"] as? Number)?.toFloat(),
            updatedAt = (this["updatedAtMillis"] as? Number)?.toLong() ?: 0L,
            deviceName = this["deviceName"] as? String ?: "",
            borrowerName = this["borrowerName"] as? String ?: "",
            borrowerPhone = this["borrowerPhone"] as? String ?: "",
            loanStatus = this["loanStatus"] as? String ?: "available",
            loanNotes = this["loanNotes"] as? String ?: "",
            loanedAtMillis = (this["loanedAtMillis"] as? Number)?.toLong() ?: 0L,
        )
    }
}
