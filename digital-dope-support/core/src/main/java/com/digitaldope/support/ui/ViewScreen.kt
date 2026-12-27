package com.digitaldope.support.ui

import com.digitaldope.support.ui.components.PasteAction

import com.digitaldope.support.i18n.tr

import android.view.MotionEvent
import android.view.ViewGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.digitaldope.support.calls.SessionRepository
import com.digitaldope.support.calls.ViewerSession
import com.digitaldope.support.calls.WebRtc
import kotlinx.coroutines.launch
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack
import kotlin.math.min
import kotlin.math.sqrt

private const val TAP_MAX_MOVE_PX = 24f

@Composable
fun ViewScreen(modifier: Modifier = Modifier, initialCode: String = "", onBack: (() -> Unit)? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var code by remember(initialCode) { mutableStateOf(initialCode) }
    var status by remember { mutableStateOf("Vul de deelcode van de persoon in die je wilt helpen.") }
    var controlStatus by remember { mutableStateOf<String?>(null) }
    var controlGranted by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var viewer by remember { mutableStateOf<ViewerSession?>(null) }
    var video by remember { mutableStateOf<VideoTrack?>(null) }
    var renderer by remember { mutableStateOf<SurfaceViewRenderer?>(null) }
    var frame by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    // Show the incoming video in the renderer as soon as both exist.
    LaunchedEffect(video, renderer) {
        val r = renderer ?: return@LaunchedEffect
        val track = video ?: return@LaunchedEffect
        track.addSink(r)
    }

    DisposableEffect(Unit) {
        onDispose {
            viewer?.close(endSession = true)
            viewer = null
            renderer?.release()
            renderer = null
        }
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(tr("Scherm bekijken"), style = MaterialTheme.typography.headlineMedium)
        Text(status, style = MaterialTheme.typography.bodyMedium)

        if (viewer == null) {
            OutlinedTextField(
                value = code,
                onValueChange = { code = it },
                label = { Text(tr("Deelcode van de persoon")) },
                singleLine = true,
                trailingIcon = { PasteAction { code = it } },
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    busy = true
                    scope.launch {
                        try {
                            val hostUid = SessionRepository.hostUidForShareCode(code)
                            if (hostUid == null) {
                                status = tr("Deelcode niet gevonden.")
                                return@launch
                            }
                            val sessionId = SessionRepository.requestSession(hostUid)
                            val session = ViewerSession(
                                context = context,
                                scope = scope,
                                sessionId = sessionId,
                                onVideo = { track -> video = track },
                                onState = { text -> status = text },
                                onControl = { state ->
                                    when {
                                        state == "granted" -> {
                                            controlGranted = true
                                            controlStatus = tr("Je kunt het scherm nu bedienen.")
                                        }
                                        state == "stopped" -> {
                                            controlGranted = false
                                            controlStatus = tr("Bediening is gestopt.")
                                        }
                                        state.startsWith("denied:no-accessibility") -> {
                                            controlGranted = false
                                            controlStatus = tr("De ander moet eerst bediening toestaan in de instellingen van de app.")
                                        }
                                        state.startsWith("denied") -> {
                                            controlGranted = false
                                            controlStatus = tr("De ander heeft bediening geweigerd.")
                                        }
                                    }
                                },
                            )
                            viewer = session
                            session.start()
                        } catch (e: Exception) {
                            status = tr("Verbinden mislukt. Controleer je verbinding.")
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = !busy && code.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(tr("Verzoek sturen"))
            }
        } else {
            val current = viewer
            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(360.dp),
                factory = { ctx ->
                    SurfaceViewRenderer(ctx).apply {
                        init(
                            WebRtc.eglBase.eglBaseContext,
                            object : RendererCommon.RendererEvents {
                                override fun onFirstFrameRendered() {}
                                override fun onFrameResolutionChanged(width: Int, height: Int, rotation: Int) {
                                    // A 90 or 270 degree rotation means the picture is shown with width and height swapped.
                                    frame = if (rotation % 180 == 0) width to height else height to width
                                }
                            },
                        )
                        setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FIT)
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        // Touches go straight to the video view, so no Compose layer has to pass them on.
                        var downX = 0f
                        var downY = 0f
                        var downTime = 0L
                        setOnTouchListener { view, event ->
                            if (!controlGranted) return@setOnTouchListener false
                            when (event.actionMasked) {
                                MotionEvent.ACTION_DOWN -> {
                                    downX = event.x
                                    downY = event.y
                                    downTime = event.eventTime
                                }
                                MotionEvent.ACTION_UP -> {
                                    val w = view.width.toFloat()
                                    val h = view.height.toFloat()
                                    val v = viewer
                                    // The host's screen shape is authoritative; the renderer may report a different frame.
                                    val shape = v?.screenAspect?.let { 1000 to (1000f / it).toInt() } ?: frame
                                    val a = normalize(Offset(downX, downY), w, h, shape)
                                    val b = normalize(Offset(event.x, event.y), w, h, shape)
                                    if (a != null && b != null && v != null) {
                                        if (distance(Offset(downX, downY), Offset(event.x, event.y)) <= TAP_MAX_MOVE_PX) {
                                            v.tap(a.first, a.second)
                                        } else {
                                            v.swipe(a.first, a.second, b.first, b.second, event.eventTime - downTime)
                                        }
                                    }
                                }
                            }
                            true
                        }
                        renderer = this
                    }
                },
            )

            controlStatus?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            if (!controlGranted) {
                Button(
                    onClick = {
                        controlStatus = tr("Wachten op toestemming voor bediening...")
                        current?.requestControl()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(tr("Bedienen aanvragen"))
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(onClick = { current?.back() }, modifier = Modifier.weight(1f)) {
                        Text(tr("Terug"))
                    }
                    OutlinedButton(onClick = { current?.home() }, modifier = Modifier.weight(1f)) {
                        Text(tr("Home"))
                    }
                }
                Button(
                    onClick = {
                        current?.stopControl()
                        controlGranted = false
                        controlStatus = tr("Bediening is gestopt.")
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(tr("Bediening stoppen"))
                }
            }

            Button(
                onClick = {
                    viewer?.close(endSession = true)
                    viewer = null
                    video = null
                    controlGranted = false
                    controlStatus = null
                    status = tr("Gestopt.")
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(tr("Stoppen"))
            }
        }

        if (onBack != null) {
            OutlinedButton(
                onClick = {
                    viewer?.close(endSession = true)
                    viewer = null
                    onBack()
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(tr("Terug"))
            }
        }
    }
}

/** Converts a point on the view to a fraction of the shared screen, or null outside the picture. */
private fun normalize(
    point: Offset,
    viewWidth: Float,
    viewHeight: Float,
    frame: Pair<Int, Int>?,
): Pair<Float, Float>? {
    val (fw, fh) = frame ?: return null
    if (fw <= 0 || fh <= 0 || viewWidth <= 0f || viewHeight <= 0f) return null
    val scale = min(viewWidth / fw, viewHeight / fh)
    val drawnWidth = fw * scale
    val drawnHeight = fh * scale
    val left = (viewWidth - drawnWidth) / 2f
    val top = (viewHeight - drawnHeight) / 2f
    val x = (point.x - left) / drawnWidth
    val y = (point.y - top) / drawnHeight
    if (x < 0f || x > 1f || y < 0f || y > 1f) return null
    return x to y
}

private fun distance(a: Offset, b: Offset): Float {
    val dx = a.x - b.x
    val dy = a.y - b.y
    return sqrt(dx * dx + dy * dy)
}
