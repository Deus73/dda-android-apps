package com.digitaldope.support.calls

import com.digitaldope.support.i18n.tr

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.digitaldope.support.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.ScreenCapturerAndroid
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import java.nio.ByteBuffer

/**
 * Host side of a screen share, including remote control when the person at this
 * device allows it. Runs only during a session and shows a notification with stop buttons.
 */
class ScreenShareService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = mutableListOf<Job>()

    private var sessionId: String? = null
    private var viewerUid: String? = null
    private var projection: MediaProjection? = null
    private var capturer: ScreenCapturerAndroid? = null
    private var surfaceHelper: SurfaceTextureHelper? = null
    private var videoSource: VideoSource? = null
    private var videoTrack: VideoTrack? = null
    private var peer: PeerConnection? = null
    private var control: DataChannel? = null
    private var answerApplied = false
    private var remoteSet = false
    private val pendingRemote = mutableListOf<IceCandidate>()
    private var controlAllowed = false

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSharing(endSession = true)
                return START_NOT_STICKY
            }
            ACTION_CONTROL_STOP -> {
                setControl(false, notifyViewer = true)
                return START_NOT_STICKY
            }
            ACTION_CONTROL_ALLOW -> {
                allowControl(intent.getStringExtra(EXTRA_SESSION))
                return START_NOT_STICKY
            }
            ACTION_CONTROL_DENY -> {
                denyControl(intent.getStringExtra(EXTRA_SESSION))
                return START_NOT_STICKY
            }
        }
        val id = intent?.getStringExtra(EXTRA_SESSION) ?: run {
            stopSelf()
            return START_NOT_STICKY
        }
        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
        @Suppress("DEPRECATION")
        val data = intent.getParcelableExtra<Intent>(EXTRA_DATA)
        if (data == null || resultCode == 0) {
            stopSelf()
            return START_NOT_STICKY
        }
        sessionId = id
        viewerUid = intent.getStringExtra(EXTRA_VIEWER)
        // Android 14 requires the foreground service to be running before capture starts.
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            activeNotification(),
            android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
        )
        scope.launch {
            try {
                startSharing(resultCode, data, id)
            } catch (e: Exception) {
                android.util.Log.e(TAG, "screen share failed", e)
                stopSharing(endSession = true)
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun startSharing(resultCode: Int, data: Intent, id: String) {
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val mp = manager.getMediaProjection(resultCode, data)
            ?: throw IllegalStateException("no media projection")
        projection = mp
        mp.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                stopSharing(endSession = true)
            }
        }, Handler(Looper.getMainLooper()))

        val factory = WebRtc.factory(this)
        val helper = SurfaceTextureHelper.create("ScreenCapture", WebRtc.eglBase.eglBaseContext)
        surfaceHelper = helper
        val source = factory.createVideoSource(true)
        videoSource = source
        val capture = ScreenCapturerAndroid(data, object : MediaProjection.Callback() {
            override fun onStop() {
                stopSharing(endSession = true)
            }
        })
        capturer = capture
        capture.initialize(helper, applicationContext, source.capturerObserver)
        capture.startCapture(1280, 720, 15)
        val track = factory.createVideoTrack("screen0", source)
        videoTrack = track

        val pc = factory.createPeerConnection(WebRtc.configuration(), observer(id))
            ?: throw IllegalStateException("peer connection failed")
        peer = pc
        pc.addTrack(track, listOf("screen"))
        // The control channel carries taps and swipes from the viewer.
        val channel = pc.createDataChannel("control", DataChannel.Init())
        control = channel
        channel.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(previousAmount: Long) {}
            override fun onStateChange() {}
            override fun onMessage(buffer: DataChannel.Buffer) {
                val bytes = ByteArray(buffer.data.remaining()).also { buffer.data.get(it) }
                scope.launch { handleViewerMessage(String(bytes, Charsets.UTF_8)) }
            }
        })

        val offer = pc.createOfferSuspend(MediaConstraints())
        pc.setLocalSuspend(offer)
        SessionRepository.setOffer(id, offer.description)

        jobs += scope.launch {
            SessionRepository.observe(id).catch { }.collect { session ->
                if (session == null) return@collect
                when (session.status) {
                    "ended", "declined" -> stopSharing(endSession = false)
                }
                val answer = session.answerSdp
                if (!answerApplied && answer != null) {
                    answerApplied = true
                    pc.setRemoteSuspend(SessionDescription(SessionDescription.Type.ANSWER, answer))
                    remoteSet = true
                    synchronized(pendingRemote) {
                        pendingRemote.forEach { pc.addIceCandidate(it) }
                        pendingRemote.clear()
                    }
                }
            }
        }
        jobs += scope.launch {
            SessionRepository.remoteCandidates(id, "viewer").catch { }.collect { list ->
                list.forEach { c ->
                    val candidate = IceCandidate(c.sdpMid, c.sdpMLineIndex, c.sdp)
                    if (remoteSet) {
                        pc.addIceCandidate(candidate)
                    } else {
                        synchronized(pendingRemote) { pendingRemote += candidate }
                    }
                }
            }
        }
    }

    // --- Remote control ---------------------------------------------------------

    private suspend fun handleViewerMessage(text: String) {
        val json = runCatching { JSONObject(text) }.getOrNull() ?: return
        when (json.optString("t")) {
            "control-request" -> requestControl()
            "control-stop" -> setControl(false, notifyViewer = true)
            "tap" -> if (canControl()) {
                RemoteControlService.instance?.tap(json.getDouble("x").toFloat(), json.getDouble("y").toFloat())
            }
            "swipe" -> if (canControl()) {
                RemoteControlService.instance?.swipe(
                    json.getDouble("x1").toFloat(),
                    json.getDouble("y1").toFloat(),
                    json.getDouble("x2").toFloat(),
                    json.getDouble("y2").toFloat(),
                    json.optLong("ms", 300L),
                )
            }
            "back" -> if (canControl()) RemoteControlService.instance?.back()
            "home" -> if (canControl()) RemoteControlService.instance?.home()
        }
    }

    private fun canControl() = controlAllowed && RemoteControlService.isEnabled(this)

    private suspend fun requestControl() {
        val viewer = viewerUid ?: return
        val session = sessionId ?: return
        if (!RemoteControlService.isEnabled(this)) {
            send(JSONObject().put("t", "control-denied").put("reason", "no-accessibility"))
            return
        }
        if (SessionRepository.isControlTrusted(viewer)) {
            allowControl(session)
        } else {
            showControlQuestion(session)
        }
    }

    @SuppressLint("MissingPermission")
    private fun showControlQuestion(session: String) {
        Notifications.ensureChannels(this)
        val allow = PendingIntent.getService(
            this, session.hashCode() + 3,
            Intent(this, ScreenShareService::class.java).setAction(ACTION_CONTROL_ALLOW).putExtra(EXTRA_SESSION, session),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val deny = PendingIntent.getService(
            this, session.hashCode() + 4,
            Intent(this, ScreenShareService::class.java).setAction(ACTION_CONTROL_DENY).putExtra(EXTRA_SESSION, session),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(this, Notifications.CHANNEL_REQUESTS)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(tr("Ondersteuner wil bedienen"))
            .setContentText(tr("Mag deze persoon je telefoon bedienen? Je kunt dit altijd stoppen."))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .addAction(0, tr("Toestaan"), allow)
            .addAction(0, tr("Weigeren"), deny)
            .build()
        try {
            NotificationManagerCompat.from(this).notify(CONTROL_TAG, NOTIFICATION_CONTROL, notification)
        } catch (_: SecurityException) {}
    }

    private fun allowControl(session: String?) {
        NotificationManagerCompat.from(this).cancel(CONTROL_TAG, NOTIFICATION_CONTROL)
        val viewer = viewerUid
        scope.launch {
            if (viewer != null) runCatching { SessionRepository.setControlTrusted(viewer) }
        }
        setControl(true, notifyViewer = true)
    }

    private fun denyControl(session: String?) {
        NotificationManagerCompat.from(this).cancel(CONTROL_TAG, NOTIFICATION_CONTROL)
        scope.launch { send(JSONObject().put("t", "control-denied").put("reason", "refused")) }
    }

    private fun setControl(allowed: Boolean, notifyViewer: Boolean) {
        controlAllowed = allowed
        if (notifyViewer) {
            scope.launch {
                val message = JSONObject().put("t", if (allowed) "control-granted" else "control-stopped")
                if (allowed) {
                    // The viewer needs the screen's shape to map its touches correctly.
                    val metrics = resources.displayMetrics
                    message.put("w", metrics.widthPixels).put("h", metrics.heightPixels)
                }
                send(message)
            }
        }
    }

    private fun send(message: JSONObject) {
        val channel = control ?: return
        if (channel.state() != DataChannel.State.OPEN) return
        val bytes = message.toString().toByteArray(Charsets.UTF_8)
        channel.send(DataChannel.Buffer(ByteBuffer.wrap(bytes), false))
    }

    // --- Connection ----------------------------------------------------------------

    private fun observer(id: String) = object : PeerConnection.Observer {
        override fun onIceCandidate(candidate: IceCandidate) {
            scope.launch {
                SessionRepository.addCandidate(
                    id,
                    "host",
                    IceCandidateData(candidate.sdpMid, candidate.sdpMLineIndex, candidate.sdp),
                )
            }
        }

        override fun onConnectionChange(newState: PeerConnection.PeerConnectionState) {
            if (newState == PeerConnection.PeerConnectionState.CONNECTED) {
                scope.launch { SessionRepository.markActive(id) }
            }
            if (newState == PeerConnection.PeerConnectionState.FAILED) {
                stopSharing(endSession = true)
            }
        }

        override fun onSignalingChange(state: PeerConnection.SignalingState?) {}
        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {}
        override fun onIceConnectionReceivingChange(receiving: Boolean) {}
        override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}
        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
        override fun onAddStream(stream: MediaStream?) {}
        override fun onRemoveStream(stream: MediaStream?) {}
        override fun onDataChannel(channel: DataChannel?) {}
        override fun onRenegotiationNeeded() {}
        override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {}
        override fun onTrack(transceiver: RtpTransceiver?) {}
    }

    /** Ends the capture, the connection and the notification. */
    private fun stopSharing(endSession: Boolean) {
        val id = sessionId
        sessionId = null
        viewerUid = null
        controlAllowed = false
        jobs.forEach { it.cancel() }
        jobs.clear()
        runCatching { capturer?.stopCapture() }
        capturer?.dispose()
        capturer = null
        videoTrack?.dispose()
        videoTrack = null
        videoSource?.dispose()
        videoSource = null
        surfaceHelper?.dispose()
        surfaceHelper = null
        control?.close()
        control = null
        peer?.close()
        peer = null
        projection?.stop()
        projection = null
        NotificationManagerCompat.from(this).cancel(CONTROL_TAG, NOTIFICATION_CONTROL)
        if (endSession && id != null) {
            scope.launch { runCatching { SessionRepository.end(id) } }
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopSharing(endSession = false)
        scope.cancel()
        super.onDestroy()
    }

    private fun activeNotification(): Notification {
        Notifications.ensureChannels(this)
        val stopShare = PendingIntent.getService(
            this, 1, Intent(this, ScreenShareService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopControl = PendingIntent.getService(
            this, 2, Intent(this, ScreenShareService::class.java).setAction(ACTION_CONTROL_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, Notifications.CHANNEL_ACTIVE)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(tr("Je scherm wordt gedeeld"))
            .setContentText(tr("Iemand kan meekijken zolang dit actief is."))
            .setOngoing(true)
            .addAction(0, tr("Bediening stoppen"), stopControl)
            .addAction(0, tr("Stoppen"), stopShare)
            .build()
    }

    companion object {
        private const val TAG = "ScreenShare"
        const val ACTION_STOP = "com.digitaldope.support.calls.STOP_SHARE"
        const val ACTION_CONTROL_STOP = "com.digitaldope.support.calls.CONTROL_STOP"
        const val ACTION_CONTROL_ALLOW = "com.digitaldope.support.calls.CONTROL_ALLOW"
        const val ACTION_CONTROL_DENY = "com.digitaldope.support.calls.CONTROL_DENY"
        const val EXTRA_SESSION = "session"
        const val EXTRA_VIEWER = "viewer"
        const val EXTRA_RESULT_CODE = "resultCode"
        const val EXTRA_DATA = "data"
        private const val NOTIFICATION_ID = 2001
        private const val NOTIFICATION_CONTROL = 2002
        private const val CONTROL_TAG = "control"

        fun start(context: Context, sessionId: String, viewerUid: String, resultCode: Int, data: Intent) {
            val intent = Intent(context, ScreenShareService::class.java)
                .putExtra(EXTRA_SESSION, sessionId)
                .putExtra(EXTRA_VIEWER, viewerUid)
                .putExtra(EXTRA_RESULT_CODE, resultCode)
                .putExtra(EXTRA_DATA, data)
            context.startForegroundService(intent)
        }
    }
}
