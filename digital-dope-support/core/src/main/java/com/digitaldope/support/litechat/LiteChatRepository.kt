package com.digitaldope.support.litechat

import android.net.Uri
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import javax.crypto.spec.SecretKeySpec
import java.util.UUID

const val LITE_ROOM_ID = "dda-lite-main"
const val LITE_SENDER_ASK_FOR_ME = "askforme"
const val LITE_SENDER_SUPPORT = "support"
private const val COLLECTION = "liteChats"
private const val MESSAGES = "messages"

enum class LiteMessageType { TEXT, IMAGE, VIDEO, FILE, AUDIO, LIVE_REQUEST, LIVE_ACCEPT, LIVE_END }

data class LiteMessage(
    val id: String,
    val sender: String,
    val type: LiteMessageType = LiteMessageType.TEXT,
    val text: String = "",
    val mediaPath: String = "",
    val mediaName: String = "",
    val mediaMime: String = "",
    val mediaSize: Long = 0L,
    val createdAtMillis: Long? = null,
    val pending: Boolean = false,
    val decryptError: Boolean = false,
    val status: String = "sent",
    val replyToId: String = "",
    val replyToSender: String = "",
    val replyPreview: String = "",
    val forwarded: Boolean = false,
)

data class LitePresence(
    val sender: String = "",
    val photoUrl: String = "",
    val liveStatus: String = "",
    val liveRoom: String = "",
    val typing: Boolean = false,
    val lastSeenAt: Long = 0L,
    val voicemailGreeting: String = "",
    val voicemailGreetingAudioPath: String = "",
    val voicemailGreetingAudioMime: String = "",
    val voicemailGreetingAudioName: String = "",
)

data class LiteReaction(val messageId: String = "", val sender: String = "", val emoji: String = "")

object LiteChatRepository {
    private val db get() = FirebaseFirestore.getInstance()
    private val auth get() = FirebaseAuth.getInstance()

    private fun roomRef(roomId: String = LITE_ROOM_ID) = db.collection(COLLECTION).document(roomId)
    private fun messagesRef(roomId: String = LITE_ROOM_ID) = roomRef(roomId).collection(MESSAGES)
    private fun presenceRef(roomId: String = LITE_ROOM_ID, sender: String) = roomRef(roomId).collection("presence").document(sender)

    suspend fun ensureAnonymousAuth() {
        if (auth.currentUser == null) auth.signInAnonymously().await()
    }

    fun messages(roomId: String = LITE_ROOM_ID, key: SecretKeySpec): Flow<List<LiteMessage>> = callbackFlow {
        val reg: ListenerRegistration = messagesRef(roomId)
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
                if (err != null) { close(err); return@addSnapshotListener }
                val items = snap?.documents.orEmpty().map { doc ->
                    val sender = doc.getString("sender").orEmpty()
                    val iv = doc.getString("iv").orEmpty()
                    val ciphertext = doc.getString("ciphertext").orEmpty()
                    val ts = doc.getTimestamp("createdAt")
                    val plain = runCatching { LiteChatCrypto.decrypt(iv, ciphertext, key) }.getOrNull()
                    val parsed = parseEnvelope(plain)
                    LiteMessage(
                        id = doc.id,
                        sender = sender,
                        type = parsed.type,
                        text = parsed.text,
                        mediaPath = parsed.path,
                        mediaName = parsed.name,
                        mediaMime = parsed.mime,
                        mediaSize = parsed.size,
                        createdAtMillis = ts?.toDate()?.time,
                        pending = doc.metadata.hasPendingWrites(),
                        decryptError = plain == null && ciphertext.isNotBlank(),
                        status = doc.getString("status") ?: "sent",
                        replyToId = parsed.replyToId,
                        replyToSender = parsed.replyToSender,
                        replyPreview = parsed.replyPreview,
                        forwarded = parsed.forwarded,
                    )
                }
                trySend(items)
            }
        awaitClose { reg.remove() }
    }

    private data class ParsedEnvelope(val type: LiteMessageType, val text: String, val path: String, val name: String, val mime: String, val size: Long, val replyToId: String = "", val replyToSender: String = "", val replyPreview: String = "", val forwarded: Boolean = false)

    private fun parseEnvelope(plain: String?): ParsedEnvelope {
        if (plain == null) return ParsedEnvelope(LiteMessageType.TEXT, "", "", "", "", 0L)
        return runCatching {
            val o = JSONObject(plain)
            val t = when (o.optString("t", "text")) {
                "image" -> LiteMessageType.IMAGE
                "video" -> LiteMessageType.VIDEO
                "file" -> LiteMessageType.FILE
                "audio" -> LiteMessageType.AUDIO
                "live_request" -> LiteMessageType.LIVE_REQUEST
                "live_accept" -> LiteMessageType.LIVE_ACCEPT
                "live_end" -> LiteMessageType.LIVE_END
                else -> LiteMessageType.TEXT
            }
            ParsedEnvelope(t, o.optString("text", ""), o.optString("path", ""), o.optString("name", ""), o.optString("mime", ""), o.optLong("size", 0L), o.optString("replyId",""), o.optString("replySender",""), o.optString("replyPreview",""), o.optBoolean("forwarded", false))
        }.getOrElse { ParsedEnvelope(LiteMessageType.TEXT, plain, "", "", "", 0L) }
    }

    private fun envelope(type: LiteMessageType, text: String = "", path: String = "", name: String = "", mime: String = "", size: Long = 0L, replyTo: LiteMessage? = null, forwarded: Boolean = false): String =
        JSONObject().apply {
            put("t", when(type){ LiteMessageType.TEXT->"text"; LiteMessageType.IMAGE->"image"; LiteMessageType.VIDEO->"video"; LiteMessageType.FILE->"file"; LiteMessageType.AUDIO->"audio"; LiteMessageType.LIVE_REQUEST->"live_request"; LiteMessageType.LIVE_ACCEPT->"live_accept"; LiteMessageType.LIVE_END->"live_end" })
            if (text.isNotBlank()) put("text", text)
            if (path.isNotBlank()) put("path", path)
            if (name.isNotBlank()) put("name", name)
            if (mime.isNotBlank()) put("mime", mime)
            if (size > 0) put("size", size)
            if (replyTo != null) {
                put("replyId", replyTo.id)
                put("replySender", replyTo.sender)
                put("replyPreview", replyTo.text.ifBlank { replyTo.mediaName.ifBlank { replyTo.type.name } }.take(120))
            }
            if (forwarded) put("forwarded", true)
        }.toString()

    suspend fun send(roomId: String = LITE_ROOM_ID, key: SecretKeySpec, sender: String, text: String, replyTo: LiteMessage? = null, forwarded: Boolean = false): String? {
        val clean = text.trim().take(4000)
        if (clean.isBlank()) return null
        return sendEnvelope(roomId, key, sender, envelope(LiteMessageType.TEXT, text = clean, replyTo = replyTo, forwarded = forwarded))
    }

    suspend fun uploadMedia(roomId: String = LITE_ROOM_ID, key: SecretKeySpec, sender: String, bytes: ByteArray, fileName: String, mime: String): String {
        val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_").take(120).ifBlank { "bestand" }
        val encrypted = LiteChatCrypto.encryptBytes(bytes, key)
        val b64 = android.util.Base64.encodeToString(encrypted, android.util.Base64.NO_WRAP)
        val chunkSize = 600_000
        val chunks = b64.chunked(chunkSize)
        require(chunks.size <= 40) { "Bestand te groot (max ~15MB)" }
        val mediaId = UUID.randomUUID().toString()
        val mediaRef = roomRef(roomId).collection("media").document(mediaId)
        val uid = auth.currentUser?.uid ?: ""
        mediaRef.set(hashMapOf(
            "sender" to sender, "uid" to uid, "name" to safeName, "mime" to mime,
            "size" to bytes.size, "totalChunks" to chunks.size, "createdAt" to FieldValue.serverTimestamp()
        )).await()
        chunks.forEachIndexed { i, data ->
            mediaRef.collection("chunks").document(i.toString()).set(hashMapOf("i" to i, "data" to data, "uid" to uid)).await()
        }
        return "firestore://liteChats/$roomId/media/$mediaId"
    }

    suspend fun sendMedia(roomId: String = LITE_ROOM_ID, key: SecretKeySpec, sender: String, bytes: ByteArray, fileName: String, mime: String, type: LiteMessageType, replyTo: LiteMessage? = null, forwarded: Boolean = false): String {
        val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_").take(120).ifBlank { "bestand" }
        val path = uploadMedia(roomId, key, sender, bytes, safeName, mime)
        return sendEnvelope(roomId, key, sender, envelope(type, text = safeName, path = path, name = safeName, mime = mime, size = bytes.size.toLong(), replyTo = replyTo, forwarded = forwarded))
    }

    suspend fun sendLiveSignal(roomId: String = LITE_ROOM_ID, key: SecretKeySpec, sender: String, type: LiteMessageType, text: String = "") {
        require(type == LiteMessageType.LIVE_REQUEST || type == LiteMessageType.LIVE_ACCEPT || type == LiteMessageType.LIVE_END)
        sendEnvelope(roomId, key, sender, envelope(type, text = text))
    }

    suspend fun forwardMessage(roomId: String = LITE_ROOM_ID, key: SecretKeySpec, sender: String, msg: LiteMessage): String {
        return sendEnvelope(roomId, key, sender, envelope(msg.type, text = msg.text, path = msg.mediaPath, name = msg.mediaName, mime = msg.mediaMime, size = msg.mediaSize, forwarded = true))
    }

    private suspend fun sendEnvelope(roomId: String, key: SecretKeySpec, sender: String, plain: String): String {
        val (iv, ciphertext) = LiteChatCrypto.encrypt(plain, key)
        val ref = messagesRef(roomId).add(
            hashMapOf(
                "sender" to sender,
                "iv" to iv,
                "ciphertext" to ciphertext,
                "createdAt" to FieldValue.serverTimestamp(),
                "uid" to (auth.currentUser?.uid ?: ""),
                "status" to "sent",
            )
        ).await()
        return ref.id
    }

    suspend fun downloadMedia(path: String, key: SecretKeySpec): ByteArray {
        // path: firestore://liteChats/{roomId}/media/{mediaId}
        val prefix = "firestore://liteChats/"
        require(path.startsWith(prefix)) { "Onbekend mediapad" }
        val rest = path.removePrefix(prefix) // {roomId}/media/{mediaId}
        val parts = rest.split("/")
        require(parts.size >= 3) { "Ongeldig mediapad" }
        val roomId = parts[0]
        val mediaId = parts[2]
        val mediaRef = roomRef(roomId).collection("media").document(mediaId)
        val meta = mediaRef.get().await()
        val total = (meta.getLong("totalChunks") ?: 0L).toInt()
        require(total > 0) { "Media niet gevonden" }
        val sb = StringBuilder()
        for (i in 0 until total) {
            val chunk = mediaRef.collection("chunks").document(i.toString()).get().await()
            sb.append(chunk.getString("data").orEmpty())
        }
        val encrypted = android.util.Base64.decode(sb.toString(), android.util.Base64.NO_WRAP)
        return LiteChatCrypto.decryptBytes(encrypted, key)
    }

    fun presence(roomId: String = LITE_ROOM_ID): Flow<Map<String, LitePresence>> = callbackFlow {
        val reg = roomRef(roomId).collection("presence").addSnapshotListener { snap, err ->
            if (err != null) { close(err); return@addSnapshotListener }
            val map = snap?.documents.orEmpty().associate { d ->
                val s = d.getString("sender").orEmpty().ifBlank { d.id }
                s to LitePresence(s, d.getString("photoUrl").orEmpty(), d.getString("liveStatus").orEmpty(), d.getString("liveRoom").orEmpty(), d.getBoolean("typing") == true, d.getLong("lastSeenAt") ?: 0L, d.getString("voicemailGreeting").orEmpty(), d.getString("voicemailGreetingAudioPath").orEmpty(), d.getString("voicemailGreetingAudioMime").orEmpty(), d.getString("voicemailGreetingAudioName").orEmpty())
            }
            trySend(map)
        }
        awaitClose { reg.remove() }
    }

    suspend fun setPresence(roomId: String = LITE_ROOM_ID, sender: String, photoUrl: String? = null, liveStatus: String? = null, liveRoom: String? = null, typing: Boolean? = null, lastSeenAt: Long? = null, voicemailGreeting: String? = null, voicemailGreetingAudioPath: String? = null, voicemailGreetingAudioMime: String? = null, voicemailGreetingAudioName: String? = null) {
        val data = hashMapOf<String, Any>(
            "sender" to sender,
            "uid" to (auth.currentUser?.uid ?: ""),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        photoUrl?.let { data["photoUrl"] = it }
        liveStatus?.let { data["liveStatus"] = it }
        liveRoom?.let { data["liveRoom"] = it }
        typing?.let { data["typing"] = it }
        lastSeenAt?.let { data["lastSeenAt"] = it }
        voicemailGreeting?.let { data["voicemailGreeting"] = it }
        voicemailGreetingAudioPath?.let { data["voicemailGreetingAudioPath"] = it }
        voicemailGreetingAudioMime?.let { data["voicemailGreetingAudioMime"] = it }
        voicemailGreetingAudioName?.let { data["voicemailGreetingAudioName"] = it }
        presenceRef(roomId, sender).set(data, com.google.firebase.firestore.SetOptions.merge()).await()
    }

    suspend fun sendLiveFrame(roomId: String = LITE_ROOM_ID, key: SecretKeySpec, sender: String, jpegBytes: ByteArray, active: Boolean = true) {
        val encrypted = LiteChatCrypto.encryptBytes(jpegBytes, key)
        val b64 = android.util.Base64.encodeToString(encrypted, android.util.Base64.NO_WRAP)
        roomRef(roomId).collection("live").document(sender).set(
            hashMapOf("sender" to sender, "uid" to (auth.currentUser?.uid ?: ""), "frame" to b64, "active" to active, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
    }

    fun liveFrame(roomId: String = LITE_ROOM_ID, sender: String, key: SecretKeySpec): Flow<Pair<Boolean, ByteArray?>> = callbackFlow {
        val reg = roomRef(roomId).collection("live").document(sender).addSnapshotListener { snap, err ->
            if (err != null) { close(err); return@addSnapshotListener }
            val active = snap?.getBoolean("active") ?: false
            val b64 = snap?.getString("frame").orEmpty()
            val bytes = if (b64.isNotBlank()) runCatching { LiteChatCrypto.decryptBytes(android.util.Base64.decode(b64, android.util.Base64.NO_WRAP), key) }.getOrNull() else null
            trySend(active to bytes)
        }
        awaitClose { reg.remove() }
    }

    suspend fun endLiveFrame(roomId: String = LITE_ROOM_ID, sender: String) {
        runCatching { roomRef(roomId).collection("live").document(sender).update("active", false, "frame", "", "updatedAt", FieldValue.serverTimestamp()).await() }
    }

    suspend fun deleteMessage(roomId: String = LITE_ROOM_ID, messageId: String) {
        messagesRef(roomId).document(messageId).delete().await()
    }

    suspend fun deleteAllMessages(roomId: String = LITE_ROOM_ID) {
        val snap = messagesRef(roomId).get().await()
        for (doc in snap.documents) { runCatching { doc.reference.delete().await() } }
    }

    suspend fun deleteOlderThan(roomId: String = LITE_ROOM_ID, olderThanMillis: Long) {
        val snap = messagesRef(roomId).get().await()
        for (doc in snap.documents) {
            val ts = doc.getTimestamp("createdAt")?.toDate()?.time ?: continue
            if (ts < olderThanMillis) runCatching { doc.reference.delete().await() }
        }
    }

    suspend fun markDelivered(roomId: String = LITE_ROOM_ID, mySender: String, messages: List<LiteMessage>) {
        messages.filter { it.sender != mySender && it.status == "sent" && !it.pending }.forEach { msg ->
            runCatching { messagesRef(roomId).document(msg.id).update("status", "delivered").await() }
        }
    }

    suspend fun markRead(roomId: String = LITE_ROOM_ID, mySender: String, messages: List<LiteMessage>) {
        messages.filter { it.sender != mySender && (it.status == "sent" || it.status == "delivered") && !it.pending }.forEach { msg ->
            runCatching { messagesRef(roomId).document(msg.id).update("status", "read").await() }
        }
    }

    fun reactions(roomId: String = LITE_ROOM_ID): Flow<Map<String, List<LiteReaction>>> = callbackFlow {
        val reg = roomRef(roomId).collection("reactions").addSnapshotListener { snap, err ->
            if (err != null) { close(err); return@addSnapshotListener }
            val map = mutableMapOf<String, MutableList<LiteReaction>>()
            snap?.documents.orEmpty().forEach { d ->
                val msgId = d.getString("messageId").orEmpty()
                val sender = d.getString("sender").orEmpty()
                val emoji = d.getString("emoji").orEmpty()
                if (msgId.isNotBlank() && emoji.isNotBlank()) map.getOrPut(msgId) { mutableListOf() }.add(LiteReaction(msgId, sender, emoji))
            }
            trySend(map)
        }
        awaitClose { reg.remove() }
    }

    suspend fun setReaction(roomId: String = LITE_ROOM_ID, messageId: String, sender: String, emoji: String) {
        val id = "${messageId}_${sender}"
        roomRef(roomId).collection("reactions").document(id).set(
            hashMapOf("messageId" to messageId, "sender" to sender, "emoji" to emoji, "uid" to (auth.currentUser?.uid ?: ""), "updatedAt" to FieldValue.serverTimestamp())
        ).await()
    }

    suspend fun removeReaction(roomId: String = LITE_ROOM_ID, messageId: String, sender: String) {
        val id = "${messageId}_${sender}"
        runCatching { roomRef(roomId).collection("reactions").document(id).delete().await() }
    }

    fun deriveKey(password: String, roomId: String = LITE_ROOM_ID): SecretKeySpec =
        LiteChatCrypto.deriveKey(password, roomId)
}
