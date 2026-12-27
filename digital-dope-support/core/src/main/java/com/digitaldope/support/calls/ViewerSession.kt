package com.digitaldope.support.calls

import com.digitaldope.support.i18n.tr

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.nio.ByteBuffer
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SessionDescription
import org.webrtc.VideoTrack
import org.webrtc.DataChannel

/**
 * Viewer side of a screen share: waits for the host, answers the offer and
 * hands the incoming video track to the screen.
 */
class ViewerSession(
    private val context: Context,
    private val scope: CoroutineScope,
    private val sessionId: String,
    private val onVideo: (VideoTrack?) -> Unit,
    private val onState: (String) -> Unit,
    private val onControl: (String) -> Unit,
) {
    private var control: DataChannel? = null

    /** Width divided by height of the host's screen, known once control is granted. */
    @Volatile
    var screenAspect: Float? = null
        private set

    private val jobs = mutableListOf<Job>()
    private var peer: PeerConnection? = null
    private var remoteSet = false
    private val pending = mutableListOf<IceCandidate>()
    private var closed = false

    fun start() {
        jobs += scope.launch {
            SessionRepository.observe(sessionId).catch { onState(tr("Verbinding verbroken")) }.collect { session ->
                if (session == null || closed) return@collect
                when (session.status) {
                    "requested" -> onState(tr("Wachten tot de ander toestemming geeft..."))
                    "accepted" -> onState(tr("Toestemming gegeven, verbinden..."))
                    "active" -> onState(tr("Verbonden"))
                    "declined" -> {
                        onState(tr("De ander heeft het verzoek geweigerd."))
                        close(endSession = false)
                    }
                    "ended" -> {
                        onState(tr("Schermdeling gestopt."))
                        close(endSession = false)
                    }
                }
                val offer = session.offerSdp
                if (offer != null && peer == null) {
                    runCatching { setupPeer(offer) }.onFailure { onState(tr("Verbinden mislukt.")) }
                }
            }
        }
        jobs += scope.launch {
            SessionRepository.remoteCandidates(sessionId, "host").catch { }.collect { list ->
                list.forEach { c -> addRemoteCandidate(IceCandidate(c.sdpMid, c.sdpMLineIndex, c.sdp)) }
            }
        }
    }

    private suspend fun setupPeer(offerSdp: String) {
        val factory = WebRtc.factory(context)
        val pc = factory.createPeerConnection(WebRtc.configuration(), observer()) ?: return
        peer = pc
        pc.setRemoteSuspend(SessionDescription(SessionDescription.Type.OFFER, offerSdp))
        remoteSet = true
        synchronized(pending) {
            pending.forEach { pc.addIceCandidate(it) }
            pending.clear()
        }
        val answer = pc.createAnswerSuspend(MediaConstraints())
        pc.setLocalSuspend(answer)
        SessionRepository.setAnswer(sessionId, answer.description)
    }

    private fun addRemoteCandidate(candidate: IceCandidate) {
        val pc = peer
        if (pc == null || !remoteSet) {
            synchronized(pending) { pending += candidate }
        } else {
            pc.addIceCandidate(candidate)
        }
    }

    private fun observer() = object : PeerConnection.Observer {
        override fun onIceCandidate(candidate: IceCandidate) {
            scope.launch {
                SessionRepository.addCandidate(
                    sessionId,
                    "viewer",
                    IceCandidateData(candidate.sdpMid, candidate.sdpMLineIndex, candidate.sdp),
                )
            }
        }

        override fun onTrack(transceiver: RtpTransceiver?) {
            val track = transceiver?.receiver?.track()
            if (track is VideoTrack) onVideo(track)
        }

        override fun onConnectionChange(newState: PeerConnection.PeerConnectionState) {
            if (newState == PeerConnection.PeerConnectionState.CONNECTED) {
                scope.launch { runCatching { SessionRepository.markActive(sessionId) } }
            }
            if (newState == PeerConnection.PeerConnectionState.FAILED) {
                onState(tr("Verbinding mislukt."))
                close(endSession = false)
            }
        }

        override fun onSignalingChange(state: PeerConnection.SignalingState?) {}
        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {}
        override fun onIceConnectionReceivingChange(receiving: Boolean) {}
        override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}
        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
        override fun onAddStream(stream: MediaStream?) {}
        override fun onRemoveStream(stream: MediaStream?) {}
        override fun onDataChannel(channel: DataChannel?) {
            if (channel == null) return
            control = channel
            channel.registerObserver(object : DataChannel.Observer {
                override fun onBufferedAmountChange(previousAmount: Long) {}
                override fun onStateChange() {}
                override fun onMessage(buffer: DataChannel.Buffer) {
                    val bytes = ByteArray(buffer.data.remaining()).also { buffer.data.get(it) }
                    handleHostMessage(String(bytes, Charsets.UTF_8))
                }
            })
        }
        override fun onRenegotiationNeeded() {}
        override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {}
    }

    private fun handleHostMessage(text: String) {
        val json = runCatching { JSONObject(text) }.getOrNull() ?: return
        when (json.optString("t")) {
            "control-granted" -> {
                val w = json.optDouble("w", 0.0)
                val h = json.optDouble("h", 0.0)
                if (w > 0 && h > 0) screenAspect = (w / h).toFloat()
                onControl("granted")
            }
            "control-denied" -> onControl("denied:" + json.optString("reason"))
            "control-stopped" -> onControl("stopped")
        }
    }

    fun requestControl() = send(JSONObject().put("t", "control-request"))

    fun stopControl() = send(JSONObject().put("t", "control-stop"))

    fun tap(x: Float, y: Float) = send(JSONObject().put("t", "tap").put("x", x.toDouble()).put("y", y.toDouble()))

    fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, ms: Long) = send(
        JSONObject().put("t", "swipe")
            .put("x1", x1.toDouble()).put("y1", y1.toDouble())
            .put("x2", x2.toDouble()).put("y2", y2.toDouble())
            .put("ms", ms),
    )

    fun back() = send(JSONObject().put("t", "back"))

    fun home() = send(JSONObject().put("t", "home"))

    private fun send(message: JSONObject) {
        val channel = control ?: return
        if (channel.state() != DataChannel.State.OPEN) return
        val bytes = message.toString().toByteArray(Charsets.UTF_8)
        channel.send(DataChannel.Buffer(ByteBuffer.wrap(bytes), false))
    }

    /** Ends the viewing. With [endSession] the host is told that the viewer has stopped. */
    fun close(endSession: Boolean) {
        if (closed) return
        closed = true
        jobs.forEach { it.cancel() }
        jobs.clear()
        onVideo(null)
        peer?.close()
        peer = null
        if (endSession) {
            scope.launch { runCatching { SessionRepository.end(sessionId) } }
        }
    }
}
