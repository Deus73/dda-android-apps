package com.digitaldope.support.litechat

import android.content.Context
import com.digitaldope.support.calls.WebRtc
import com.digitaldope.support.calls.createAnswerSuspend
import com.digitaldope.support.calls.createOfferSuspend
import com.digitaldope.support.calls.setLocalSuspend
import com.digitaldope.support.calls.setRemoteSuspend
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.digitaldope.support.calls.WebRtc as WebRtcCfg
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.webrtc.*

data class LiteCallState(
    val status: String = "idle", // idle, requesting, incoming, connecting, active, ended
    val mode: String = "video", // video, audio
    val incomingFrom: String = "",
    val remoteVideo: VideoTrack? = null,
    val localVideo: VideoTrack? = null,
    val error: String? = null,
)

class LiteCallSession(
    private val context: Context,
    private val scope: CoroutineScope,
    private val roomId: String,
    private val mySender: String,
    private val onState: (LiteCallState) -> Unit,
) {
    private val db get() = FirebaseFirestore.getInstance()
    private val uid get() = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
    private val callRef get() = db.collection("liteChats").document(roomId).collection("call").document("current")
    private val candidatesRef get() = callRef.collection("candidates")

    private var peer: PeerConnection? = null
    private var localAudio: AudioTrack? = null
    private var localVideo: VideoTrack? = null
    private var capturer: CameraVideoCapturer? = null
    private var surfaceHelper: SurfaceTextureHelper? = null
    private var callListener: ListenerRegistration? = null
    private var candListener: ListenerRegistration? = null
    private var remoteSet = false
    private val pendingIce = mutableListOf<IceCandidate>()
    private var currentMode = "video"
    private var isCaller = false
    private var state = LiteCallState()
    var micEnabled = true
        private set
    var speakerEnabled = false
        private set
    var cameraEnabled = true
        private set

    private fun emit(s: LiteCallState) { state = s; onState(s) }

    fun observeIncoming() {
        callListener?.remove()
        callListener = callRef.addSnapshotListener { snap, _ ->
            val status = snap?.getString("status").orEmpty()
            val from = snap?.getString("from").orEmpty()
            val mode = snap?.getString("mode") ?: "video"
            if (status == "requested" && from.isNotBlank() && from != mySender && state.status == "idle") {
                currentMode = mode
                emit(LiteCallState(status = "incoming", mode = mode, incomingFrom = from))
            } else if (status == "declined" && isCaller && (state.status == "requesting" || state.status == "connecting")) {
                cleanup(emitEnded = false)
                emit(LiteCallState(status = "declined", mode = currentMode))
            } else if (status == "ended" && state.status != "idle") {
                cleanup(emitEnded = true)
            } else if (status == "accepted" && isCaller && state.status == "requesting") {
                val answer = snap?.getString("answerSdp")
                if (answer != null) scope.launch { runCatching { applyAnswer(answer) }.onFailure { emit(state.copy(error = it.message, status = "ended")) } }
            }
        }
    }

    fun startCall(mode: String) {
        if (state.status != "idle") return
        isCaller = true
        currentMode = mode
        emit(LiteCallState(status = "requesting", mode = mode))
        scope.launch {
            runCatching {
                setupPeer(mode)
                val offer = peer!!.createOfferSuspend(MediaConstraints().apply { mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true")); mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true")) })
                peer!!.setLocalSuspend(offer)
                callRef.set(hashMapOf("status" to "requested", "mode" to mode, "from" to mySender, "uid" to uid, "offerSdp" to offer.description, "createdAt" to FieldValue.serverTimestamp())).await()
                listenCandidates("callee")
            }.onFailure { emit(LiteCallState(status = "ended", error = it.message ?: "Bellen mislukt")); cleanup(emitEnded = false) }
        }
    }

    fun acceptIncoming() {
        if (state.status != "incoming") return
        isCaller = false
        emit(state.copy(status = "connecting"))
        scope.launch {
            runCatching {
                val snap = callRef.get().await()
                val offer = snap?.getString("offerSdp") ?: error("Geen aanbod")
                val mode = snap.getString("mode") ?: currentMode
                currentMode = mode
                setupPeer(mode)
                peer!!.setRemoteSuspend(SessionDescription(SessionDescription.Type.OFFER, offer))
                remoteSet = true
                flushIce()
                val answer = peer!!.createAnswerSuspend(MediaConstraints())
                peer!!.setLocalSuspend(answer)
                callRef.update(hashMapOf<String, Any>("status" to "accepted", "answerSdp" to answer.description, "answerUid" to uid)).await()
                listenCandidates("caller")
            }.onFailure { emit(LiteCallState(status = "ended", error = it.message ?: "Accepteren mislukt")); cleanup(emitEnded = false) }
        }
    }

    private suspend fun applyAnswer(answerSdp: String) {
        peer?.setRemoteSuspend(SessionDescription(SessionDescription.Type.ANSWER, answerSdp))
        remoteSet = true
        flushIce()
        callRef.update("status", "active").await()
        emit(state.copy(status = "active", localVideo = localVideo))
    }

    private suspend fun loadIceServers(): List<PeerConnection.IceServer> = runCatching {
        val snap = db.collection("appConfig").document("calls").get().await()
        val dynamicUrl = snap.getString("turnCredentialsUrl")?.trim().orEmpty()
        if (dynamicUrl.isNotBlank()) {
            val dynamic = withContext(Dispatchers.IO) {
                val conn = java.net.URL(dynamicUrl).openConnection() as java.net.HttpURLConnection
                conn.connectTimeout = 8000
                conn.readTimeout = 8000
                conn.inputStream.bufferedReader().use { it.readText() }
            }
            val arr = org.json.JSONArray(dynamic)
            val out = mutableListOf<PeerConnection.IceServer>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val urlsAny = obj.opt("urls")
                val urls: List<String> = when (urlsAny) {
                    is String -> listOf(urlsAny)
                    is org.json.JSONArray -> (0 until urlsAny.length()).mapNotNull { j -> urlsAny.optString(j).takeIf { it.isNotBlank() } }
                    else -> emptyList()
                }
                if (urls.isEmpty()) continue
                val b = PeerConnection.IceServer.builder(urls)
                obj.optString("username").takeIf { it.isNotBlank() }?.let { b.setUsername(it) }
                obj.optString("credential").takeIf { it.isNotBlank() }?.let { b.setPassword(it) }
                runCatching { b.createIceServer() }.getOrNull()?.let { out.add(it) }
            }
            if (out.isNotEmpty()) return@runCatching out.toList()
        }
        WebRtc.iceServersFromConfig(snap.get("iceServers"))
    }.getOrDefault(emptyList())

    private fun setCallAudioMode(active: Boolean) {
        runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
            if (active) {
                am.mode = android.media.AudioManager.MODE_IN_COMMUNICATION
                am.isSpeakerphoneOn = speakerEnabled
            } else {
                am.mode = android.media.AudioManager.MODE_NORMAL
                am.isSpeakerphoneOn = false
            }
        }
    }

    private suspend fun setupPeer(mode: String) {
        setCallAudioMode(true)
        val factory = WebRtc.factory(context)
        val ice = loadIceServers()
        val pc = factory.createPeerConnection(WebRtc.configuration(ice), observer()) ?: error("PeerConnection mislukt")
        peer = pc

        val audioSource = factory.createAudioSource(MediaConstraints())
        localAudio = factory.createAudioTrack("AUDIO", audioSource).also { pc.addTrack(it) }

        if (mode == "video") {
            val cam = createCapturer()
            if (cam != null) {
                capturer = cam
                val helper = SurfaceTextureHelper.create("lite-capture", WebRtc.eglBase.eglBaseContext)
                surfaceHelper = helper
                val videoSource = factory.createVideoSource(cam.isScreencast)
                cam.initialize(helper, context, videoSource.capturerObserver)
                cam.startCapture(640, 480, 24)
                localVideo = factory.createVideoTrack("VIDEO", videoSource).also { pc.addTrack(it) }
                emit(state.copy(localVideo = localVideo))
            }
        }
    }

    private fun createCapturer(): CameraVideoCapturer? {
        val enumerator = Camera2Enumerator(context)
        for (name in enumerator.deviceNames) {
            if (enumerator.isFrontFacing(name)) enumerator.createCapturer(name, null)?.let { return it }
        }
        for (name in enumerator.deviceNames) {
            enumerator.createCapturer(name, null)?.let { return it }
        }
        return null
    }

    private fun observer() = object : PeerConnection.Observer {
        override fun onIceCandidate(c: IceCandidate) {
            val side = if (isCaller) "caller" else "callee"
            candidatesRef.add(hashMapOf("side" to side, "sdpMid" to c.sdpMid, "sdpMLineIndex" to c.sdpMLineIndex, "sdp" to c.sdp, "uid" to uid))
        }
        override fun onTrack(transceiver: RtpTransceiver?) {
            val track = transceiver?.receiver?.track()
            if (track is VideoTrack) emit(state.copy(status = "active", remoteVideo = track, localVideo = localVideo))
            if (track is AudioTrack) track.setEnabled(true)
        }
        override fun onConnectionChange(newState: PeerConnection.PeerConnectionState) {
            if (newState == PeerConnection.PeerConnectionState.CONNECTED) emit(state.copy(status = "active", localVideo = localVideo))
            if (newState == PeerConnection.PeerConnectionState.FAILED || newState == PeerConnection.PeerConnectionState.DISCONNECTED) {
                emit(state.copy(status = "ended", error = "Verbinding verbroken"))
                cleanup(emitEnded = false)
            }
        }
        override fun onSignalingChange(p0: PeerConnection.SignalingState?) {}
        override fun onIceConnectionChange(p0: PeerConnection.IceConnectionState?) {}
        override fun onIceConnectionReceivingChange(p0: Boolean) {}
        override fun onIceGatheringChange(p0: PeerConnection.IceGatheringState?) {}
        override fun onIceCandidatesRemoved(p0: Array<out IceCandidate>?) {}
        override fun onAddStream(p0: MediaStream?) {}
        override fun onRemoveStream(p0: MediaStream?) {}
        override fun onDataChannel(p0: DataChannel?) {}
        override fun onRenegotiationNeeded() {}
        override fun onAddTrack(p0: RtpReceiver?, p1: Array<out MediaStream>?) {}
    }

    private fun listenCandidates(fromSide: String) {
        candListener?.remove()
        candListener = candidatesRef.whereEqualTo("side", fromSide).addSnapshotListener { snap, _ ->
            snap?.documentChanges?.forEach { ch ->
                if (ch.type.name != "ADDED") return@forEach
                val d = ch.document
                val sdp = d.getString("sdp") ?: return@forEach
                val cand = IceCandidate(d.getString("sdpMid"), (d.getLong("sdpMLineIndex") ?: 0L).toInt(), sdp)
                val pc = peer
                if (pc == null || !remoteSet) synchronized(pendingIce) { pendingIce += cand } else pc.addIceCandidate(cand)
            }
        }
    }

    private fun flushIce() { val pc = peer ?: return; synchronized(pendingIce) { pendingIce.forEach { pc.addIceCandidate(it) }; pendingIce.clear() } }

    fun toggleMic() { micEnabled = !micEnabled; localAudio?.setEnabled(micEnabled) }
    fun toggleSpeaker(context: Context) {
        speakerEnabled = !speakerEnabled
        val am = context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
        am.isSpeakerphoneOn = speakerEnabled
    }
    fun switchCamera() { capturer?.switchCamera(null) }

    fun decline() { scope.launch { runCatching { callRef.update("status", "declined") } }; cleanup(emitEnded = true) }
    fun end() { scope.launch { runCatching { callRef.update("status", "ended") } }; cleanup(emitEnded = true) }
    fun dismissDeclined() { if (state.status == "declined") emit(LiteCallState(status = "idle")) }

    private fun cleanup(emitEnded: Boolean) {
        candListener?.remove(); candListener = null
        runCatching { capturer?.stopCapture() }; runCatching { capturer?.dispose() }; capturer = null
        runCatching { surfaceHelper?.dispose() }; surfaceHelper = null
        localVideo?.dispose(); localVideo = null
        localAudio?.dispose(); localAudio = null
        peer?.close(); peer = null
        remoteSet = false
        pendingIce.clear()
        setCallAudioMode(false)
        if (emitEnded) emit(LiteCallState(status = "idle"))
        else emit(LiteCallState(status = "idle", error = state.error))
    }

    fun release() { callListener?.remove(); cleanup(emitEnded = false) }
}
