package com.digitaldope.support.litechat

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.media.MediaRecorder
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.tasks.await
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random
import javax.crypto.spec.SecretKeySpec
import org.webrtc.SurfaceViewRenderer

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LiteChatScreen(
    roomId: String = LITE_ROOM_ID,
    key: SecretKeySpec,
    mySender: String,
    title: String,
    subtitle: String = "E2E versleuteld",
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("dda_lite_chat", Context.MODE_PRIVATE) }
    var chatBgUri by remember { mutableStateOf(prefs.getString("chat_bg_uri", null)) }
    var showBgPicker by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var messages by remember { mutableStateOf<List<LiteMessage>>(emptyList()) }
    var presences by remember { mutableStateOf<Map<String, LitePresence>>(emptyMap()) }
    var reactions by remember { mutableStateOf<Map<String, List<LiteReaction>>>(emptyMap()) }
    var error by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var audioRecorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var audioFile by remember { mutableStateOf<File?>(null) }
    val listState = rememberLazyListState()
    var lastNotifiedId by remember { mutableStateOf<String?>(null) }
    var lastSentId by remember { mutableStateOf<String?>(null) }
    var pendingUndoJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var pendingUndoText by remember { mutableStateOf<String?>(null) }
    var confirmDeleteAll by remember { mutableStateOf(false) }
    data class PendingMedia(val bytes: ByteArray, val name: String, val mime: String, val type: LiteMessageType)
    var pendingMedia by remember { mutableStateOf<PendingMedia?>(null) }
    var actionMsg by remember { mutableStateOf<LiteMessage?>(null) }
    var replyTo by remember { mutableStateOf<LiteMessage?>(null) }
    var lastTypingSent by remember { mutableStateOf(0L) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var muted by remember { mutableStateOf(prefs.getBoolean("mute_notifications", false)) }
    var retentionDays by remember { mutableStateOf(prefs.getInt("retention_days", 0)) }
    var callState by remember { mutableStateOf(LiteCallState()) }
    var voicemailMode by remember { mutableStateOf(false) }
    var showGreetingDialog by remember { mutableStateOf(false) }
    var greetingDraft by remember { mutableStateOf("") }
    var myGreetingAudioPath by remember { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }
    val callSession = remember(roomId, mySender) { LiteCallSession(context, scope, roomId, mySender) { callState = it } }
    DisposableEffect(callSession) { callSession.observeIncoming(); onDispose { callSession.release() } }
    var pendingCallMode by remember { mutableStateOf<String?>(null) }
    val requestCallPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { perms ->
        val ok = perms[Manifest.permission.RECORD_AUDIO] == true
        if (ok) pendingCallMode?.let { callSession.startCall(it) } else error = "Microfoon-toestemming nodig"
        pendingCallMode = null
    }
    fun startCallWithPermissions(mode: String) {
        val needs = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (mode == "video") needs += Manifest.permission.CAMERA
        val missing = needs.filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) callSession.startCall(mode) else { pendingCallMode = mode; requestCallPermissions.launch(missing.toTypedArray()) }
    }
    val pickBackground = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            prefs.edit().putString("chat_bg_uri", uri.toString()).apply()
            chatBgUri = uri.toString()
        }
    }

    fun readBytes(uri: Uri): ByteArray? = runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()

    fun stageBytes(uri: Uri, type: LiteMessageType, fallbackName: String, fallbackMime: String) {
        scope.launch {
            error = null
            runCatching {
                val bytes = withContext(Dispatchers.IO) { readBytes(uri) } ?: error("Kan bestand niet lezen")
                if (bytes.size > 15_000_000) error("Bestand te groot (max 15MB)")
                val mime = context.contentResolver.getType(uri) ?: fallbackMime
                val name = queryDisplayName(context, uri) ?: fallbackName
                if (bytes.size <= 15_000_000) pendingMedia = PendingMedia(bytes, name, mime, type)
            }.onFailure { e -> error = e.message ?: "Bestand laden mislukt" }
        }
    }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) stageBytes(uri, LiteMessageType.IMAGE, "foto.jpg", "image/jpeg") }
    val pickVideo = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) stageBytes(uri, LiteMessageType.VIDEO, "video.mp4", "video/mp4") }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) stageBytes(uri, LiteMessageType.FILE, "bestand", "application/octet-stream") }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = pendingCameraUri
        if (ok && uri != null) stageBytes(uri, LiteMessageType.IMAGE, "camera.jpg", "image/jpeg")
    }
    val takeVideo = rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()) { ok ->
        val uri = pendingCameraUri
        if (ok && uri != null) stageBytes(uri, LiteMessageType.VIDEO, "camera.mp4", "video/mp4")
    }
    var showCameraChoice by remember { mutableStateOf(false) }
    var pendingCameraAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val requestCameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) pendingCameraAction?.invoke() else error = "Cameratoestemming nodig"
        pendingCameraAction = null
    }
    fun launchCameraPhoto() {
        val action: () -> Unit = {
            val dir = File(context.cacheDir, "captures").apply { mkdirs() }
            val f = File.createTempFile("dda_cam_", ".jpg", dir)
            val uri = FileProvider.getUriForFile(context, context.packageName + ".captureprovider", f)
            pendingCameraUri = uri
            takePhoto.launch(uri)
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) action()
        else { pendingCameraAction = action; requestCameraPermission.launch(Manifest.permission.CAMERA) }
    }
    fun launchCameraVideo() {
        val action: () -> Unit = {
            val dir = File(context.cacheDir, "captures").apply { mkdirs() }
            val f = File.createTempFile("dda_vid_", ".mp4", dir)
            val uri = FileProvider.getUriForFile(context, context.packageName + ".captureprovider", f)
            pendingCameraUri = uri
            takeVideo.launch(uri)
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) action()
        else { pendingCameraAction = action; requestCameraPermission.launch(Manifest.permission.CAMERA) }
    }
    fun launchCamera() { showCameraChoice = true }
    val pickProfilePhoto = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                val bytes = withContext(Dispatchers.IO) { readBytes(uri) } ?: error("Kan foto niet lezen")
                val small = withContext(Dispatchers.IO) { shrinkImage(bytes, 256, 60_000) }
                val dataUrl = "data:image/jpeg;base64," + android.util.Base64.encodeToString(small, android.util.Base64.NO_WRAP)
                LiteChatRepository.setPresence(roomId, mySender, photoUrl = dataUrl)
            }.onFailure { e -> error = e.message ?: "Profielfoto mislukt" }
        }
    }

    LaunchedEffect(roomId, key) {
        launch {
            LiteChatRepository.messages(roomId, key).collectLatest { msgs ->
                val incoming = msgs.lastOrNull { it.sender != mySender && !it.pending && !it.decryptError }
                if (incoming != null && incoming.id != lastNotifiedId && lastNotifiedId != null) {
                    notifyLiteMessage(context, title, incoming.text.ifBlank { incoming.type.name })
                }
                if (incoming != null) lastNotifiedId = incoming.id
                messages = msgs; error = null
                runCatching { LiteChatRepository.markRead(roomId, mySender, msgs) }
            }
        }
        launch { LiteChatRepository.presence(roomId).collectLatest { presences = it } }
        launch { LiteChatRepository.reactions(roomId).collectLatest { reactions = it } }
    }
    LaunchedEffect(messages.size) { if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex) }
    LaunchedEffect(input) {
        if (input.isNotBlank()) {
            kotlinx.coroutines.delay(4000)
            if (input.isNotBlank()) runCatching { LiteChatRepository.setPresence(roomId, mySender, typing = false, lastSeenAt = System.currentTimeMillis()) }
        }
    }
    LaunchedEffect(roomId, mySender) {
        while (true) {
            runCatching { LiteChatRepository.setPresence(roomId, mySender, lastSeenAt = System.currentTimeMillis()) }
            kotlinx.coroutines.delay(60_000)
        }
    }

    val myPhoto = presences[mySender]?.photoUrl.orEmpty()
    val otherSender = if (mySender == LITE_SENDER_ASK_FOR_ME) LITE_SENDER_SUPPORT else LITE_SENDER_ASK_FOR_ME
    val otherPresence = presences[otherSender]
    val incomingLiveRequest = messages.lastOrNull { it.type == LiteMessageType.LIVE_REQUEST && it.sender != mySender }
    val liveAccepted = messages.any { it.type == LiteMessageType.LIVE_ACCEPT && it.createdAtMillis != null }
    val liveEnded = messages.lastOrNull { it.type == LiteMessageType.LIVE_END }
    val liveActive = liveAccepted && (liveEnded == null || (messages.lastOrNull { it.type == LiteMessageType.LIVE_ACCEPT }?.createdAtMillis ?: 0L) > (liveEnded.createdAtMillis ?: 0L))
    var showLive by remember { mutableStateOf(false) }
    LaunchedEffect(liveActive) { if (liveActive) showLive = true }

    Box(modifier.fillMaxSize().background(Color(0xFF0B1016))) {
        val bg = chatBgUri
        if (!bg.isNullOrBlank()) {
            if (bg.startsWith("preset:")) {
                val resId = presetBgRes(bg.removePrefix("preset:"))
                if (resId != 0) Image(painter = androidx.compose.ui.res.painterResource(resId), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                val bmp = remember(bg) { runCatching { context.contentResolver.openInputStream(Uri.parse(bg))?.use { BitmapFactory.decodeStream(it) } }.getOrNull() }
                if (bmp != null) Image(bmp.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            Box(Modifier.fillMaxSize().background(Color(0x66000000)))
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp)) {
        val otherTyping = otherPresence?.typing == true
        val now = System.currentTimeMillis()
        val lastSeen = otherPresence?.lastSeenAt ?: 0L
        val statusText = when {
            otherTyping -> "typt…"
            lastSeen > 0L && now - lastSeen < 90_000L -> "online"
            lastSeen > 0L -> "laatst gezien " + timeLabel(lastSeen)
            else -> subtitle
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(statusText, style = MaterialTheme.typography.labelSmall, color = if (otherTyping || statusText == "online") Color(0xFF80CBC4) else Color(0xFF8CA3B8), maxLines = 1)
            }
            ProfileAvatar(photo = myPhoto, size = 36, onClick = { pickProfilePhoto.launch("image/*") })
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { startCallWithPermissions("video") }, modifier = Modifier.size(32.dp)) { Text("📹", style = MaterialTheme.typography.bodyMedium) }
            IconButton(onClick = { startCallWithPermissions("audio") }, modifier = Modifier.size(32.dp)) { Text("📞", style = MaterialTheme.typography.bodyMedium) }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { showSettings = true }, modifier = Modifier.size(32.dp)) { Text("⚙", style = MaterialTheme.typography.bodyMedium) }
        }

        Spacer(Modifier.height(4.dp))
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        if (showSearch) {
            OutlinedTextField(value = searchQuery, onValueChange = { searchQuery = it }, modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp), placeholder = { Text("Zoek in chat…") }, singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = Color(0xFF80CBC4), unfocusedBorderColor = Color(0xFF455A64), cursorColor = Color.White))
        }
        if (showCameraChoice) {
            AlertDialog(onDismissRequest = { showCameraChoice = false }, title = { Text("Camera") },
                text = { Column { TextButton(onClick = { showCameraChoice = false; launchCameraPhoto() }) { Text("📷 Foto maken") }; TextButton(onClick = { showCameraChoice = false; launchCameraVideo() }) { Text("🎬 Video maken") } } },
                confirmButton = {}, dismissButton = { TextButton(onClick = { showCameraChoice = false }) { Text("Sluiten") } })
        }

        if (showSettings) {
            AlertDialog(
                onDismissRequest = { showSettings = false },
                title = { Text("Instellingen", style = MaterialTheme.typography.titleSmall) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        TextButton(onClick = { showSettings = false; showSearch = !showSearch; if (!showSearch) searchQuery = "" }, modifier = Modifier.fillMaxWidth()) { Text(if (showSearch) "Zoeken verbergen" else "Zoeken in chat", modifier = Modifier.fillMaxWidth()) }
                        TextButton(onClick = { muted = !muted; prefs.edit().putBoolean("mute_notifications", muted).apply() }, modifier = Modifier.fillMaxWidth()) { Text(if (muted) "Meldingen inschakelen" else "Meldingen dempen", modifier = Modifier.fillMaxWidth()) }
                        TextButton(onClick = { showSettings = false; showBgPicker = true }, modifier = Modifier.fillMaxWidth()) { Text("Achtergrond", modifier = Modifier.fillMaxWidth()) }
                        TextButton(onClick = { showSettings = false; pickProfilePhoto.launch("image/*") }, modifier = Modifier.fillMaxWidth()) { Text("Profielfoto wijzigen", modifier = Modifier.fillMaxWidth()) }
                        TextButton(onClick = { greetingDraft = ""; showSettings = false; scope.launch { runCatching { val snap = com.google.firebase.firestore.FirebaseFirestore.getInstance().collection("liteChats").document(roomId).collection("presence").document(mySender).get().await(); greetingDraft = snap.getString("voicemailGreeting").orEmpty(); myGreetingAudioPath = snap.getString("voicemailGreetingAudioPath").orEmpty() }; showGreetingDialog = true } }, modifier = Modifier.fillMaxWidth()) { Text("Voicemail groet", modifier = Modifier.fillMaxWidth()) }
                        TextButton(onClick = { val next = when(retentionDays){0->30;30->90;else->0}; retentionDays=next; prefs.edit().putInt("retention_days",next).apply(); if(next>0) scope.launch { runCatching { LiteChatRepository.deleteOlderThan(roomId, System.currentTimeMillis()-next*86400000L) } } }, modifier = Modifier.fillMaxWidth()) { Text("Retentie: ${if(retentionDays==0) "uit" else "${retentionDays} dagen"}", modifier = Modifier.fillMaxWidth()) }
                        TextButton(onClick = { showSettings=false; exportChat(context, messages, mySender) }, modifier = Modifier.fillMaxWidth()) { Text("Chat exporteren", modifier = Modifier.fillMaxWidth()) }
                        TextButton(onClick = { showSettings=false; confirmDeleteAll=true }, modifier = Modifier.fillMaxWidth()) { Text("Mijn chatdata verwijderen", color = Color(0xFFFF8A80), modifier = Modifier.fillMaxWidth()) }
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = { showSettings = false }) { Text("Sluiten") } }
            )
        }
        if (showGreetingDialog) {
            var rec by remember { mutableStateOf<android.media.MediaRecorder?>(null) }
            var recFile by remember { mutableStateOf<File?>(null) }
            var recBusy by remember { mutableStateOf(false) }
            var recErr by remember { mutableStateOf<String?>(null) }
            AlertDialog(
                onDismissRequest = { runCatching { rec?.stop(); rec?.release() }; showGreetingDialog = false },
                title = { Text("Voicemail groet") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Tekst-groet (fallback) of neem een audio-groet op.", style = MaterialTheme.typography.bodySmall)
                        androidx.compose.material3.OutlinedTextField(value = greetingDraft, onValueChange = { greetingDraft = it.take(500) }, label = { Text("Tekst begroeting") }, modifier = Modifier.fillMaxWidth())
                        if (myGreetingAudioPath.isNotBlank()) Text("Audio-groet ingesteld", color = Color(0xFF80CBC4), style = MaterialTheme.typography.bodySmall)
                        recErr?.let { Text(it, color = Color(0xFFFF8A80), style = MaterialTheme.typography.bodySmall) }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(onClick = {
                                if (rec != null) {
                                    runCatching { rec?.stop(); rec?.release() }; rec = null
                                    val f = recFile
                                    if (f != null && f.exists()) {
                                        recBusy = true
                                        scope.launch {
                                            runCatching {
                                                val bytes = withContext(Dispatchers.IO) { f.readBytes() }
                                                val path = LiteChatRepository.uploadMedia(roomId, key, mySender, bytes, "voicemail-groet.m4a", "audio/mp4")
                                                LiteChatRepository.setPresence(roomId, mySender, photoUrl = myPhoto, typing = false, lastSeenAt = System.currentTimeMillis(), voicemailGreeting = greetingDraft.trim(), voicemailGreetingAudioPath = path, voicemailGreetingAudioMime = "audio/mp4", voicemailGreetingAudioName = "voicemail-groet.m4a")
                                                myGreetingAudioPath = path
                                                withContext(Dispatchers.IO) { f.delete() }
                                            }.onFailure { e -> recErr = e.message }
                                            recBusy = false
                                        }
                                    }
                                } else {
                                    runCatching {
                                        val dir = File(context.cacheDir, "voicemail").apply { mkdirs() }
                                        val f = File(dir, "greeting_${System.currentTimeMillis()}.m4a")
                                        val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) android.media.MediaRecorder(context) else @Suppress("DEPRECATION") android.media.MediaRecorder()
                                        r.setAudioSource(android.media.MediaRecorder.AudioSource.MIC)
                                        r.setOutputFormat(android.media.MediaRecorder.OutputFormat.MPEG_4)
                                        r.setAudioEncoder(android.media.MediaRecorder.AudioEncoder.AAC)
                                        r.setAudioEncodingBitRate(128000)
                                        r.setAudioSamplingRate(44100)
                                        r.setOutputFile(f.absolutePath)
                                        r.prepare(); r.start()
                                        rec = r; recFile = f; recErr = null
                                    }.onFailure { e -> recErr = e.message }
                                }
                            }) { Text(if (rec != null) "Stop & opslaan" else "Audio opnemen") }
                            if (myGreetingAudioPath.isNotBlank()) {
                                TextButton(onClick = {
                                    scope.launch { runCatching { LiteChatRepository.setPresence(roomId, mySender, photoUrl = myPhoto, typing = false, lastSeenAt = System.currentTimeMillis(), voicemailGreeting = greetingDraft.trim(), voicemailGreetingAudioPath = "", voicemailGreetingAudioMime = "", voicemailGreetingAudioName = "") }; myGreetingAudioPath = "" }
                                }) { Text("Audio verwijderen") }
                            }
                        }
                        if (recBusy) Text("Uploaden…", style = MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val text = greetingDraft.trim()
                        scope.launch { runCatching { LiteChatRepository.setPresence(roomId, mySender, photoUrl = myPhoto, typing = false, lastSeenAt = System.currentTimeMillis(), voicemailGreeting = text) } }
                        showGreetingDialog = false
                    }) { Text("Opslaan tekst") }
                },
                dismissButton = { TextButton(onClick = { runCatching { rec?.stop(); rec?.release() }; showGreetingDialog = false }) { Text("Sluiten") } }
            )
        }
        if (showBgPicker) {
            AlertDialog(
                onDismissRequest = { showBgPicker = false },
                title = { Text("Achtergrond kiezen") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        val presets = listOf("Kerst" to "bg_preset_christmas", "Valentijn" to "bg_preset_valentine", "Soft" to "bg_preset_soft", "Zakelijk" to "bg_preset_business", "Efteling-achtig" to "bg_preset_efteling")
                        presets.forEach { (label, name) ->
                            val resId = presetBgRes(name)
                            Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).clickable { val v = "preset:$name"; prefs.edit().putString("chat_bg_uri", v).apply(); chatBgUri = v; showBgPicker = false }.padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (resId != 0) Image(painter = androidx.compose.ui.res.painterResource(resId), contentDescription = label, modifier = Modifier.size(40.dp).clip(RoundedCornerShape(4.dp)), contentScale = ContentScale.Crop)
                                Spacer(Modifier.width(8.dp))
                                Text(label, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        TextButton(onClick = { showBgPicker = false; pickBackground.launch(arrayOf("image/*")) }, modifier = Modifier.fillMaxWidth()) { Text("Eigen foto", modifier = Modifier.fillMaxWidth()) }
                        TextButton(onClick = { prefs.edit().remove("chat_bg_uri").apply(); chatBgUri = null; showBgPicker = false }, modifier = Modifier.fillMaxWidth()) { Text("Geen achtergrond", modifier = Modifier.fillMaxWidth()) }
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = { showBgPicker = false }) { Text("Sluiten") } }
            )
        }

        if (callState.status == "incoming") {
            DisposableEffect(callState.status) {
                val vibrator = runCatching {
                    val v = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as android.os.VibratorManager).defaultVibrator else @Suppress("DEPRECATION") context.getSystemService(Context.VIBRATOR_SERVICE) as android.os.Vibrator
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) v.vibrate(android.os.VibrationEffect.createWaveform(longArrayOf(0, 500, 500, 500), 0)) else @Suppress("DEPRECATION") v.vibrate(longArrayOf(0, 500, 500, 500), 0)
                    v
                }.getOrNull()
                val ringtone = runCatching {
                    val uri = android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_RINGTONE)
                        ?: android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION)
                    android.media.MediaPlayer().apply {
                        setAudioAttributes(android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION_RINGTONE).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                        setDataSource(context, uri)
                        isLooping = true
                        prepare()
                        start()
                    }
                }.getOrNull()
                onDispose {
                    runCatching { vibrator?.cancel() }
                    runCatching { ringtone?.stop(); ringtone?.release() }
                }
            }
            Surface(color = Color(0xFF1B3A2B), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (callState.mode == "audio") "Inkomend audiogesprek…" else "Inkomend videogesprek…", color = Color.White, modifier = Modifier.weight(1f))
                    TextButton(onClick = { callSession.acceptIncoming() }) { Text("Opnemen") }
                    TextButton(onClick = { callSession.decline() }) { Text("Weiger") }
                }
            }
        }
        LaunchedEffect(callState.status) {
            if (callState.status == "declined") {
                runCatching {
                    val tg = android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC, 90)
                    tg.startTone(android.media.ToneGenerator.TONE_SUP_BUSY, 900)
                    kotlinx.coroutines.delay(950)
                    tg.release()
                }
                voicemailMode = true
            }
        }
        if (callState.status == "requesting" || callState.status == "connecting" || callState.status == "active") {
            CallPanel(callState = callState, session = callSession, onEnd = { callSession.end() })
        }
        if (voicemailMode || callState.status == "declined") {
            VoicemailPanel(
                roomId = roomId, key = key, mySender = mySender, otherSender = otherSender, otherPhoto = otherPresence?.photoUrl.orEmpty(),
                onClose = { voicemailMode = false; callSession.dismissDeclined() }
            )
        }
        if (liveActive) {
            Surface(color = Color(0xFF1B2A1B), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Live verbinding actief", color = Color.White, modifier = Modifier.weight(1f))
                    TextButton(onClick = { showLive = true }) { Text("Open") }
                    TextButton(onClick = { scope.launch { runCatching { LiteChatRepository.sendLiveSignal(roomId, key, mySender, LiteMessageType.LIVE_END, "gestopt") }; runCatching { LiteChatRepository.endLiveFrame(roomId, mySender) } } }) { Text("Stop") }
                }
            }
        }
        if (showLive && liveActive) {
            LivePanel(roomId = roomId, key = key, mySender = mySender, otherSender = otherSender, myPhoto = myPhoto, otherPhoto = otherPresence?.photoUrl.orEmpty(), onClose = {
                showLive = false
                scope.launch { runCatching { LiteChatRepository.sendLiveSignal(roomId, key, mySender, LiteMessageType.LIVE_END, "gestopt") }; runCatching { LiteChatRepository.endLiveFrame(roomId, mySender) } }
            })
        }

        val displayMessages = remember(messages, searchQuery) { if (searchQuery.isBlank()) messages else messages.filter { it.text.contains(searchQuery, ignoreCase = true) || it.mediaName.contains(searchQuery, ignoreCase = true) } }
        Box(Modifier.weight(1f).fillMaxWidth()) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(displayMessages.size, key = { displayMessages[it].id }) { idx ->
                val msg = displayMessages[idx]
                val mine = msg.sender == mySender
                val day = msg.createdAtMillis?.let { dayLabel(it) }
                val prevDay = displayMessages.getOrNull(idx - 1)?.createdAtMillis?.let { dayLabel(it) }
                if (day != null && day != prevDay) {
                    Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
                        Surface(color = Color(0xFF223040), shape = RoundedCornerShape(10.dp)) {
                            Text(day, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp), color = Color(0xFFCFD8DC), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                    Surface(color = if (mine) Color(0xFF1B5E54) else Color(0xFF182635), shape = RoundedCornerShape(14.dp), modifier = Modifier.widthIn(max = 320.dp).combinedClickable(onClick = {}, onDoubleClick = { scope.launch { runCatching { LiteChatRepository.setReaction(roomId, msg.id, mySender, "👍") } } }, onLongClick = { actionMsg = msg })) {
                        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                            if (msg.forwarded) Text("Doorgestuurd", color = Color(0xFFB0BEC5), style = MaterialTheme.typography.labelSmall, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
                            if (msg.replyPreview.isNotBlank()) {
                                Surface(color = Color(0x22000000), shape = RoundedCornerShape(6.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp).clickable {
                                    val targetId = msg.replyToId
                                    if (targetId.isNotBlank()) {
                                        val idx = displayMessages.indexOfFirst { it.id == targetId }
                                        if (idx >= 0) scope.launch { listState.animateScrollToItem(idx) }
                                    }
                                }) {
                                    Text(msg.replyPreview, modifier = Modifier.padding(6.dp), color = Color(0xFFCFD8DC), style = MaterialTheme.typography.labelSmall, maxLines = 2)
                                }
                            }
                            if (msg.decryptError) {
                                Text("Kan bericht niet ontsleutelen", color = Color(0xFFFFCC80), style = MaterialTheme.typography.bodySmall)
                            } else {
                                MessageBody(msg = msg, key = key, context = context)
                            }
                            Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                                if (msg.pending) Text("Verzenden… ", color = Color(0xFFB0BEC5), style = MaterialTheme.typography.labelSmall)
                                Text(msg.createdAtMillis?.let { timeLabel(it) } ?: "", color = Color(0xFFB0BEC5), style = MaterialTheme.typography.labelSmall)
                                if (mine && !msg.pending) {
                                    val tick = when (msg.status) { "read" -> " ✓✓"; "delivered" -> " ✓✓"; else -> " ✓" }
                                    val tickColor = if (msg.status == "read") Color(0xFF80D8FF) else Color(0xFFB0BEC5)
                                    Text(tick, color = tickColor, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            val msgReactions = reactions[msg.id].orEmpty()
                            if (msgReactions.isNotEmpty()) {
                                Row(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    msgReactions.groupBy { it.emoji }.forEach { (emoji, list) ->
                                        Surface(color = Color(0x33000000), shape = RoundedCornerShape(10.dp)) {
                                            Text("${emoji}${if (list.size > 1) " ${list.size}" else ""}", modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), color = Color.White, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        val atBottom = !listState.canScrollForward
        if (!atBottom && displayMessages.isNotEmpty()) {
            SmallFloatingActionButton(onClick = { scope.launch { listState.animateScrollToItem(displayMessages.lastIndex) } }, modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp), containerColor = Color(0xFF1B5E54), contentColor = Color.White) { Text("↓") }
        }
        }

        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val pending = pendingUndoJob?.isActive == true
            TextButton(onClick = {
                if (pending) {
                    pendingUndoJob?.cancel(); pendingUndoJob = null
                    pendingUndoText?.let { input = it }; pendingUndoText = null
                } else {
                    val id = lastSentId
                    if (id != null) scope.launch { runCatching { LiteChatRepository.deleteMessage(roomId, id) }; lastSentId = null }
                }
            }, enabled = pending || lastSentId != null) { Text(if (pending) "Ongedaan verzenden (5s)" else "Ongedaan") }
            TextButton(onClick = { confirmDeleteAll = true }) { Text("Alles wissen") }
        }
        if (confirmDeleteAll) {
            AlertDialog(onDismissRequest = { confirmDeleteAll = false }, title = { Text("Alles verwijderen?") }, text = { Text("Dit verwijdert alle berichten in deze chat.") },
                confirmButton = { TextButton(onClick = { confirmDeleteAll = false; scope.launch { runCatching { LiteChatRepository.deleteAllMessages(roomId) }; lastSentId = null } }) { Text("Verwijder") } },
                dismissButton = { TextButton(onClick = { confirmDeleteAll = false }) { Text("Annuleer") } })
        }
        actionMsg?.let { am ->
            AlertDialog(onDismissRequest = { actionMsg = null }, title = { Text("Bericht") }, text = {
                Column {
                    val info = buildString {
                        append(if (am.sender == mySender) "Jij" else "Ander")
                        am.createdAtMillis?.let { append(" • "); append(dayLabel(it)); append(" "); append(timeLabel(it)) }
                        if (am.sender == mySender) append(" • ").append(when(am.status){ "read"->"Gelezen"; "delivered"->"Afgeleverd"; else->"Verzonden" })
                    }
                    Text(info, style = MaterialTheme.typography.labelSmall, color = Color(0xFFB0BEC5))
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("👍","❤️","😂","😮","😢","🔥").forEach { emoji ->
                            TextButton(onClick = { val m = am; actionMsg = null; scope.launch { runCatching { LiteChatRepository.setReaction(roomId, m.id, mySender, emoji) } } }) { Text(emoji) }
                        }
                    }
                    val myReaction = reactions[am.id]?.firstOrNull { it.sender == mySender }
                    if (myReaction != null) {
                        TextButton(onClick = { val m = am; actionMsg = null; scope.launch { runCatching { LiteChatRepository.removeReaction(roomId, m.id, mySender) } } }) { Text("Reactie verwijderen") }
                    }
                    TextButton(onClick = { copyToClipboard(context, am.text.ifBlank { am.mediaName.ifBlank { "[media]" } }); actionMsg = null }) { Text("Kopiëren") }
                    TextButton(onClick = { replyTo = am; actionMsg = null }) { Text("Beantwoorden") }
                    TextButton(onClick = { val m = am; actionMsg = null; scope.launch { runCatching { LiteChatRepository.forwardMessage(roomId, key, mySender, m) }.onFailure { e -> error = e.message } } }) { Text("Doorsturen") }
                    TextButton(onClick = { val m = am; actionMsg = null; scope.launch { runCatching { LiteChatRepository.deleteMessage(roomId, m.id) }; if (lastSentId == m.id) lastSentId = null } }) { Text("Verwijderen", color = Color(0xFFFF8A80)) }
                }
            }, confirmButton = {}, dismissButton = { TextButton(onClick = { actionMsg = null }) { Text("Sluiten") } })
        }
        pendingMedia?.let { pm ->
            AlertDialog(
                onDismissRequest = { pendingMedia = null },
                title = { Text("Bijlage versturen?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (pm.type == LiteMessageType.IMAGE) {
                            val bmp = remember(pm) { BitmapFactory.decodeByteArray(pm.bytes, 0, pm.bytes.size) }
                            if (bmp != null) Image(bmp.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
                        } else {
                            Text("${pm.type.name.lowercase().replaceFirstChar { it.uppercase() }}: ${pm.name}", color = Color.White)
                        }
                        Text("${(pm.bytes.size / 1024)} KB", style = MaterialTheme.typography.bodySmall, color = Color(0xFFB0BEC5))
                        if (pm.bytes.size > 5_000_000) Text("Groot bestand - verzenden kan langer duren.", color = Color(0xFFFFCC80), style = MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val media = pm; val rt = replyTo
                        pendingMedia = null; replyTo = null
                        scope.launch {
                            sending = true; error = null
                            runCatching { lastSentId = LiteChatRepository.sendMedia(roomId, key, mySender, media.bytes, media.name, media.mime, media.type, replyTo = rt) }
                                .onFailure { e -> error = e.message ?: "Verzenden mislukt"; replyTo = rt }
                            sending = false
                        }
                    }) { Text("Verstuur") }
                },
                dismissButton = { TextButton(onClick = { pendingMedia = null }) { Text("Annuleer") } }
            )
        }
        if (audioRecorder != null) {
            Surface(color = Color(0xFF3A1B1B), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("● Opname bezig…", color = Color(0xFFFF8A80), modifier = Modifier.weight(1f))
                    TextButton(onClick = {
                        runCatching { audioRecorder?.stop(); audioRecorder?.release() }
                        audioRecorder = null
                        audioFile?.delete(); audioFile = null
                    }) { Text("Annuleer") }
                }
            }
        }
        replyTo?.let { rt ->
            Surface(color = Color(0xFF182635), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Beantwoorden", color = Color(0xFF80CBC4), style = MaterialTheme.typography.labelSmall)
                        Text(rt.text.ifBlank { rt.mediaName.ifBlank { rt.type.name } }, color = Color(0xFFCFD8DC), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    }
                    TextButton(onClick = { replyTo = null }) { Text("✕") }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Surface(shape = RoundedCornerShape(24.dp), color = Color(0xFF182635), modifier = Modifier.weight(1f)) {
                Row(Modifier.padding(start = 8.dp, end = 2.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = input, onValueChange = { v ->
                            input = v
                            val now = System.currentTimeMillis()
                            if (v.isNotBlank() && now - lastTypingSent > 2500) {
                                lastTypingSent = now
                                scope.launch { runCatching { LiteChatRepository.setPresence(roomId, mySender, typing = true, lastSeenAt = now) } }
                            }
                            if (v.isBlank()) {
                                scope.launch { runCatching { LiteChatRepository.setPresence(roomId, mySender, typing = false, lastSeenAt = System.currentTimeMillis()) } }
                            }
                        }, modifier = Modifier.weight(1f),
                        placeholder = { Text("Bericht", color = Color(0xFF90A4AE)) }, maxLines = 5,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent,
                            focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                            focusedTextColor = Color.White, unfocusedTextColor = Color.White, cursorColor = Color.White
                        )
                    )
                    IconButton(onClick = { pickFile.launch(arrayOf("*/*")) }) { Text("📎") }
                    IconButton(onClick = { launchCamera() }) { Text("📷") }
                }
            }
            Spacer(Modifier.width(6.dp))
            val hasText = input.trim().isNotBlank()
            Surface(shape = CircleShape, color = Color(0xFF1B5E54), modifier = Modifier.size(48.dp)) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().clickable {
                    if (hasText) {
                        val text = input; val rt = replyTo; input = ""; replyTo = null
                        pendingUndoJob?.cancel()
                        pendingUndoText = text
                        pendingUndoJob = scope.launch {
                            kotlinx.coroutines.delay(5000)
                            sending = true
                            runCatching { LiteChatRepository.setPresence(roomId, mySender, typing = false, lastSeenAt = System.currentTimeMillis()) }
                            runCatching { lastSentId = LiteChatRepository.send(roomId, key, mySender, text, replyTo = rt) }
                                .onFailure { e -> error = e.message ?: "Verzenden mislukt"; input = text; replyTo = rt }
                            sending = false
                            pendingUndoJob = null; pendingUndoText = null
                        }
                    } else {
                        val rec = audioRecorder
                        if (rec != null) {
                            runCatching { rec.stop(); rec.release() }
                            audioRecorder = null
                            val f = audioFile
                            if (f != null && f.exists()) {
                                scope.launch {
                                    runCatching {
                                        val bytes = withContext(Dispatchers.IO) { f.readBytes() }
                                        pendingMedia = PendingMedia(bytes, f.name, "audio/mp4", LiteMessageType.AUDIO)
                                    }.onFailure { e -> error = e.message ?: "Audio laden mislukt" }
                                }
                            }
                        } else {
                            val doStart: () -> Unit = {
                                runCatching {
                                    val dir = File(context.cacheDir, "captures").apply { mkdirs() }
                                    val f = File(dir, "audio_${System.currentTimeMillis()}.m4a")
                                    val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
                                    r.setAudioSource(MediaRecorder.AudioSource.MIC)
                                    r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                                    r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                                    r.setOutputFile(f.absolutePath)
                                    r.prepare(); r.start()
                                    audioFile = f; audioRecorder = r
                                }.onFailure { e -> error = e.message ?: "Opnemen mislukt" }
                                Unit
                            }
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) doStart()
                            else { pendingCameraAction = doStart; requestCameraPermission.launch(Manifest.permission.RECORD_AUDIO) }
                        }
                    }
                }) { Text(if (hasText) "➤" else if (audioRecorder != null) "⏹" else "🎤", color = Color.White) }
            }
        }
        }
    }
}

@Composable
private fun ProfileAvatar(photo: String, size: Int, onClick: () -> Unit) {
    val bmp = remember(photo) { decodeDataUrl(photo) }
    Box(Modifier.size(size.dp).clip(CircleShape).background(Color(0xFF263238)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        if (bmp != null) Image(bmp.asImageBitmap(), contentDescription = "Profielfoto", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Text("＋", color = Color.White, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun MessageBody(msg: LiteMessage, key: SecretKeySpec, context: Context) {
    when (msg.type) {
        LiteMessageType.TEXT -> LinkifiedText(msg.text)
        LiteMessageType.IMAGE -> MediaPreview(msg, key, context, "Foto")
        LiteMessageType.VIDEO -> MediaPreview(msg, key, context, "Video")
        LiteMessageType.FILE -> MediaPreview(msg, key, context, "Bestand")
        LiteMessageType.AUDIO -> MediaPreview(msg, key, context, "Audio")
        LiteMessageType.LIVE_REQUEST -> Text("📹 Live videobeeld aangevraagd", color = Color(0xFFFFE082))
        LiteMessageType.LIVE_ACCEPT -> Text("✅ Live videobeeld geaccepteerd", color = Color(0xFFA5D6A7))
        LiteMessageType.LIVE_END -> Text("Live videobeeld beëindigd ${msg.text}".trim(), color = Color(0xFFB0BEC5))
    }
}

@Composable
private fun LinkifiedText(text: String) {
    val linkColor = Color(0xFF90CAF9)
    val annotated = remember(text) {
        val regex = Regex("(https?://[\\w\\-._~:/?#\\[\\]@!$&'()*+,;=%]+)")
        androidx.compose.ui.text.buildAnnotatedString {
            var last = 0
            regex.findAll(text).forEach { m ->
                append(text.substring(last, m.range.first))
                pushLink(androidx.compose.ui.text.LinkAnnotation.Url(m.value, androidx.compose.ui.text.TextLinkStyles(style = androidx.compose.ui.text.SpanStyle(color = linkColor, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline))))
                append(m.value)
                pop()
                last = m.range.last + 1
            }
            if (last < text.length) append(text.substring(last))
        }
    }
    Text(text = annotated, style = MaterialTheme.typography.bodyMedium.copy(color = Color.White))
}

@Composable
private fun MediaPreview(msg: LiteMessage, key: SecretKeySpec, context: Context, label: String) {
    val scope = rememberCoroutineScope()
    var bytes by remember(msg.id) { mutableStateOf<ByteArray?>(null) }
    var loading by remember(msg.id) { mutableStateOf(false) }
    var err by remember(msg.id) { mutableStateOf<String?>(null) }
    Column {
        if (msg.text.isNotBlank()) Text(msg.text, color = Color.White, style = MaterialTheme.typography.bodySmall)
        if (bytes == null && !loading) {
            TextButton(onClick = {
                loading = true; err = null
                scope.launch {
                    runCatching { withContext(Dispatchers.IO) { LiteChatRepository.downloadMedia(msg.mediaPath, key) } }
                        .onSuccess { bytes = it }
                        .onFailure { e -> err = e.message }
                    loading = false
                }
            }) { Text("Laden $label") }
        }
        if (loading) Text("Laden…", color = Color(0xFFB0BEC5), style = MaterialTheme.typography.bodySmall)
        err?.let { Text(it, color = Color(0xFFFF8A80), style = MaterialTheme.typography.bodySmall) }
        val b = bytes
        if (b != null) {
            when (msg.type) {
                LiteMessageType.IMAGE -> {
                    val bmp = remember(b) { BitmapFactory.decodeByteArray(b, 0, b.size) }
                    var fullScreen by remember(msg.id, b.size) { mutableStateOf(false) }
                    if (bmp != null) {
                        Image(bmp.asImageBitmap(), contentDescription = msg.mediaName, modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp).clip(RoundedCornerShape(8.dp)).clickable { fullScreen = true }, contentScale = ContentScale.Crop)
                        if (fullScreen) {
                            androidx.compose.ui.window.Dialog(onDismissRequest = { fullScreen = false }, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
                                Box(Modifier.fillMaxSize().background(Color.Black).clickable { fullScreen = false }, contentAlignment = Alignment.Center) {
                                    Image(bmp.asImageBitmap(), contentDescription = msg.mediaName, modifier = Modifier.fillMaxWidth(), contentScale = ContentScale.Fit)
                                }
                            }
                        }
                    }
                }
                LiteMessageType.AUDIO -> InAppAudioPlayer(b, msg.mediaName.ifBlank { "audio.m4a" }, context)
                LiteMessageType.VIDEO -> InAppVideoPlayer(b, msg.mediaName.ifBlank { "video.mp4" }, context)
                else -> TextButton(onClick = { openBytes(context, b, msg.mediaName.ifBlank { label }, msg.mediaMime.ifBlank { "application/octet-stream" }) }) { Text("Open ${msg.mediaName.ifBlank { label }}") }
            }
            if (msg.type == LiteMessageType.IMAGE || msg.type == LiteMessageType.VIDEO) {
                TextButton(onClick = {
                    runCatching { saveToGallery(context, b, msg.mediaName.ifBlank { if (msg.type == LiteMessageType.IMAGE) "foto.jpg" else "video.mp4" }, msg.mediaMime.ifBlank { if (msg.type == LiteMessageType.IMAGE) "image/jpeg" else "video/mp4" }, msg.type == LiteMessageType.VIDEO) }
                        .onFailure { e -> err = e.message }
                }) { Text("Opslaan in galerij") }
            }
        }
    }
}

@Composable
private fun InAppAudioPlayer(bytes: ByteArray, name: String, context: Context) {
    val file = remember(bytes, name) { cacheBytes(context, bytes, name) }
    val player = remember(file) { runCatching { android.media.MediaPlayer().apply { setDataSource(file.absolutePath); prepare() } }.getOrNull() }
    var playing by remember(file) { mutableStateOf(false) }
    var pos by remember(file) { mutableStateOf(0) }
    val dur = player?.duration ?: 0
    DisposableEffect(player) { onDispose { runCatching { player?.stop(); player?.release() } } }
    LaunchedEffect(playing, player) {
        while (playing && player != null) {
            pos = runCatching { player.currentPosition }.getOrDefault(0)
            if (!player.isPlaying) { playing = false; pos = 0 }
            kotlinx.coroutines.delay(250)
        }
    }
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = {
                val p = player ?: return@TextButton
                if (p.isPlaying) { p.pause(); playing = false } else { p.start(); playing = true }
            }) { Text(if (playing) "⏸" else "▶") }
            Text("${pos / 1000}s / ${dur / 1000}s", color = Color(0xFFCFD8DC), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun InAppVideoPlayer(bytes: ByteArray, name: String, context: Context) {
    val file = remember(bytes, name) { cacheBytes(context, bytes, name) }
    var playing by remember(file) { mutableStateOf(false) }
    if (!playing) {
        TextButton(onClick = { playing = true }) { Text("▶ Video afspelen") }
    } else {
        androidx.compose.ui.viewinterop.AndroidView(factory = { ctx ->
            android.widget.VideoView(ctx).apply {
                setVideoURI(Uri.fromFile(file))
                setOnPreparedListener { mp -> mp.isLooping = false; start() }
                setOnCompletionListener { playing = false }
            }
        }, modifier = Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(8.dp)))
        TextButton(onClick = { playing = false }) { Text("Sluiten") }
    }
}

private fun cacheBytes(context: Context, bytes: ByteArray, name: String): File {
    val dir = File(context.cacheDir, "lite_media").apply { mkdirs() }
    val safe = name.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "bestand" }
    val f = File(dir, "${bytes.size}_$safe")
    if (!f.exists()) f.writeBytes(bytes)
    return f
}


private fun saveToGallery(context: Context, bytes: ByteArray, name: String, mime: String, isVideo: Boolean): Uri? {
    val resolver = context.contentResolver
    val collection = if (isVideo) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) else MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    val values = android.content.ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, name.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { if (isVideo) "video.mp4" else "foto.jpg" })
        put(MediaStore.MediaColumns.MIME_TYPE, mime)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.MediaColumns.RELATIVE_PATH, if (isVideo) "Movies/DDA Lite" else "Pictures/DDA Lite")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
    }
    val uri = resolver.insert(collection, values) ?: return null
    resolver.openOutputStream(uri)?.use { it.write(bytes) }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        values.clear(); values.put(MediaStore.MediaColumns.IS_PENDING, 0); resolver.update(uri, values, null, null)
    }
    return uri
}



@Composable
private fun VoicemailPanel(roomId: String, key: SecretKeySpec, mySender: String, otherSender: String, otherPhoto: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("dda_lite_chat", Context.MODE_PRIVATE) }
    var phase by remember { mutableStateOf("greeting") } // greeting, ready, recording, recorded, sending, sent
    var recordingFile by remember { mutableStateOf<File?>(null) }
    var recorder by remember { mutableStateOf<android.media.MediaRecorder?>(null) }
    var player by remember { mutableStateOf<android.media.MediaPlayer?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var greetingText by remember { mutableStateOf("") }
    var greetingAudioPath by remember { mutableStateOf("") }

    LaunchedEffect(otherSender) {
        runCatching {
            val snap = com.google.firebase.firestore.FirebaseFirestore.getInstance().collection("liteChats").document(roomId).collection("presence").document(otherSender).get().await()
            greetingText = snap.getString("voicemailGreeting").orEmpty().trim()
            greetingAudioPath = snap.getString("voicemailGreetingAudioPath").orEmpty().trim()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { player?.stop(); player?.release() }
            runCatching { recorder?.stop(); recorder?.release() }
        }
    }

    fun playGreeting() {
        if (greetingAudioPath.isNotBlank()) {
            scope.launch {
                runCatching {
                    val bytes = withContext(Dispatchers.IO) { LiteChatRepository.downloadMedia(greetingAudioPath, key) }
                    val f = File(context.cacheDir, "vm_greeting_${greetingAudioPath.hashCode()}.m4a")
                    withContext(Dispatchers.IO) { f.writeBytes(bytes) }
                    runCatching { player?.stop(); player?.release() }
                    val p = android.media.MediaPlayer().apply {
                        setDataSource(f.absolutePath)
                        setOnCompletionListener { phase = "ready" }
                        setOnErrorListener { _, _, _ -> phase = "ready"; true }
                        prepare(); start()
                    }
                    player = p
                }.onFailure { phase = "ready" }
            }
            return
        }
        val text = greetingText.ifBlank { "Hallo, ik kan nu niet opnemen. Spreek je bericht in na de piep." }
        val ttsRef = arrayOfNulls<android.speech.tts.TextToSpeech>(1)
        ttsRef[0] = android.speech.tts.TextToSpeech(context) { st ->
            val t = ttsRef[0]
            if (st == android.speech.tts.TextToSpeech.SUCCESS && t != null) {
                t.language = java.util.Locale("nl", "NL")
                t.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) { phase = "ready"; runCatching { t.shutdown() } }
                    @Deprecated("Deprecated") override fun onError(utteranceId: String?) { phase = "ready"; runCatching { t.shutdown() } }
                })
                val params = android.os.Bundle()
                t.speak(text, android.speech.tts.TextToSpeech.QUEUE_FLUSH, params, "vm_greeting")
            } else { phase = "ready"; runCatching { t?.shutdown() } }
        }
    }

    LaunchedEffect(Unit) {
        phase = "greeting"
        playGreeting()
    }

    Surface(color = Color(0xFF1A2430), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Oproep geweigerd - voicemail", color = Color.White, fontWeight = FontWeight.Bold)
            Text(if (greetingText.isBlank()) "Standaard begroeting wordt afgespeeld." else "Begroeting: $greetingText", color = Color(0xFFB0BEC5), style = MaterialTheme.typography.bodySmall)
            err?.let { Text(it, color = Color(0xFFFF8A80), style = MaterialTheme.typography.bodySmall) }
            when (phase) {
                "greeting" -> Text("Begroeting wordt afgespeeld…", color = Color(0xFF80CBC4))
                "ready", "recorded" -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            runCatching {
                                val dir = File(context.cacheDir, "voicemail").apply { mkdirs() }
                                val f = File(dir, "vm_${System.currentTimeMillis()}.m4a")
                                val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) android.media.MediaRecorder(context) else @Suppress("DEPRECATION") android.media.MediaRecorder()
                                r.setAudioSource(android.media.MediaRecorder.AudioSource.MIC)
                                r.setOutputFormat(android.media.MediaRecorder.OutputFormat.MPEG_4)
                                r.setAudioEncoder(android.media.MediaRecorder.AudioEncoder.AAC)
                                r.setAudioEncodingBitRate(128000)
                                r.setAudioSamplingRate(44100)
                                r.setOutputFile(f.absolutePath)
                                r.prepare(); r.start()
                                recorder = r; recordingFile = f; phase = "recording"; err = null
                            }.onFailure { e -> err = e.message }
                        }) { Text("Opnemen") }
                        if (phase == "recorded") {
                            TextButton(onClick = {
                                val f = recordingFile ?: return@TextButton
                                runCatching { player?.stop(); player?.release() }
                                runCatching {
                                    val p = android.media.MediaPlayer().apply { setDataSource(f.absolutePath); prepare(); start() }
                                    player = p
                                }.onFailure { e -> err = e.message }
                            }) { Text("Afspelen") }
                            TextButton(onClick = { runCatching { recordingFile?.delete() }; recordingFile = null; phase = "ready" }) { Text("Verwijderen") }
                            Button(onClick = {
                                val f = recordingFile ?: return@Button
                                phase = "sending"
                                scope.launch {
                                    runCatching {
                                        val bytes = withContext(Dispatchers.IO) { f.readBytes() }
                                        LiteChatRepository.sendMedia(roomId, key, mySender, bytes, "voicemail.m4a", "audio/mp4", LiteMessageType.AUDIO)
                                        withContext(Dispatchers.IO) { f.delete() }
                                        phase = "sent"
                                    }.onFailure { e -> err = e.message; phase = "recorded" }
                                }
                            }) { Text("Versturen") }
                        }
                    }
                }
                "recording" -> {
                    Button(onClick = {
                        runCatching { recorder?.stop(); recorder?.release() }; recorder = null; phase = "recorded"
                    }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB71C1C))) { Text("Stop opname") }
                }
                "sending" -> Text("Versturen…", color = Color(0xFF80CBC4))
                "sent" -> Text("Voicemail verstuurd.", color = Color(0xFF80CBC4))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onClose) { Text("Sluiten") }
            }
        }
    }
}
private fun presetBgRes(name: String): Int = when (name) {
    "bg_preset_christmas" -> com.digitaldope.support.core.R.drawable.bg_preset_christmas
    "bg_preset_valentine" -> com.digitaldope.support.core.R.drawable.bg_preset_valentine
    "bg_preset_soft" -> com.digitaldope.support.core.R.drawable.bg_preset_soft
    "bg_preset_business" -> com.digitaldope.support.core.R.drawable.bg_preset_business
    "bg_preset_efteling" -> com.digitaldope.support.core.R.drawable.bg_preset_efteling
    else -> 0
}

private fun exportChat(context: Context, messages: List<LiteMessage>, mySender: String) {
    runCatching {
        val text = buildString {
            appendLine("Mecum Lite / Support Lite chat export")
            appendLine()
            messages.forEach { m ->
                val who = if (m.sender == mySender) "Ik" else "Ander"
                val time = m.createdAtMillis?.let { java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date(it)) } ?: ""
                val body = when (m.type) {
                    LiteMessageType.TEXT -> m.text
                    LiteMessageType.AUDIO -> "[Audio] ${m.mediaName}"
                    LiteMessageType.IMAGE -> "[Afbeelding] ${m.mediaName}"
                    LiteMessageType.VIDEO -> "[Video] ${m.mediaName}"
                    LiteMessageType.FILE -> "[Bestand] ${m.mediaName}"
                    else -> "[${m.type}] ${m.text}"
                }
                appendLine("[$time] $who: $body")
            }
        }
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val f = File(dir, "chat-export-${System.currentTimeMillis()}.txt")
        f.writeText(text)
        val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".captureprovider", f)
        val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, "Chat exporteren"))
    }
}
private fun openBytes(context: Context, bytes: ByteArray, name: String, mime: String) {
    runCatching {
        val dir = File(context.cacheDir, "lite_media").apply { mkdirs() }
        val f = File(dir, name.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "bestand" })
        f.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(context, context.packageName + ".captureprovider", f)
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, "Open bestand"))
    }
}

private fun decodeDataUrl(dataUrl: String): android.graphics.Bitmap? {
    if (!dataUrl.startsWith("data:image")) return null
    return runCatching {
        val b64 = dataUrl.substringAfter("base64,", "")
        val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }.getOrNull()
}

private fun shrinkImage(bytes: ByteArray, maxPx: Int, maxBytes: Int): ByteArray {
    val src = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return bytes
    val scale = minOf(maxPx.toFloat() / src.width, maxPx.toFloat() / src.height, 1f)
    val bmp = if (scale < 1f) android.graphics.Bitmap.createScaledBitmap(src, (src.width * scale).toInt().coerceAtLeast(1), (src.height * scale).toInt().coerceAtLeast(1), true) else src
    var q = 90
    var out: ByteArray
    do {
        val bos = java.io.ByteArrayOutputStream()
        bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, q, bos)
        out = bos.toByteArray()
        q -= 10
    } while (out.size > maxBytes && q > 30)
    return out
}

private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }
}.getOrNull()



private fun dayLabel(millis: Long): String = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(Date(millis))
private fun timeLabel(millis: Long): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(millis))
private fun copyToClipboard(context: Context, text: String) {
    if (text.isBlank()) return
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
    cm.setPrimaryClip(android.content.ClipData.newPlainText("bericht", text))
}

private fun notifyLiteMessage(context: Context, title: String, text: String) {
    val muted = context.getSharedPreferences("dda_lite_chat", Context.MODE_PRIVATE).getBoolean("mute_notifications", false)
    if (muted) return
    val channelId = "dda_lite_chat"
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        nm.createNotificationChannel(NotificationChannel(channelId, "Lite chat berichten", NotificationManager.IMPORTANCE_HIGH))
    }
    val preview = text.take(140).ifBlank { "Nieuw bericht ontvangen" }
    val notification = NotificationCompat.Builder(context, channelId)
        .setSmallIcon(android.R.drawable.ic_dialog_email)
        .setContentTitle("Nieuw bericht — $title")
        .setContentText(preview)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text.take(500).ifBlank { "Nieuw bericht ontvangen" }))
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setCategory(NotificationCompat.CATEGORY_MESSAGE)
        .setAutoCancel(true)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .build()
    try { NotificationManagerCompat.from(context).notify(7701, notification) } catch (_: SecurityException) {}
}

@Composable
private fun LivePanel(roomId: String, key: SecretKeySpec, mySender: String, otherSender: String, myPhoto: String, otherPhoto: String, onClose: () -> Unit) {
    val context = LocalContext.current
    var remoteFrame by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var remoteActive by remember { mutableStateOf(true) }
    val hasCamera = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }

    LaunchedEffect(roomId, otherSender) {
        LiteChatRepository.liveFrame(roomId, otherSender, key).collectLatest { (active, bytes) ->
            remoteActive = active
            remoteFrame = bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
        }
    }

    // Stuur eigen beeld: geen camera/geen live-camera => avatar + sterke ruis/storing
    LaunchedEffect(roomId, mySender, hasCamera, myPhoto) {
        while (true) {
            val bmp = makeNoiseAvatar(myPhoto, strong = !hasCamera)
            runCatching {
                val bos = java.io.ByteArrayOutputStream()
                bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 45, bos)
                LiteChatRepository.sendLiveFrame(roomId, key, mySender, bos.toByteArray(), active = true)
            }
            delay(700)
        }
    }

    Surface(color = Color(0xFF000000), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Column(Modifier.padding(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Live", color = Color.White, fontWeight = FontWeight.Bold)
                TextButton(onClick = onClose) { Text("Sluit/Stop") }
            }
            Box(Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF111111)), contentAlignment = Alignment.Center) {
                remoteFrame?.let { Image(it.asImageBitmap(), null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                    ?: Text(if (remoteActive) "Wachten op beeld…" else "Geen beeld", color = Color.White)
            }
        }
    }
}

private fun makeNoiseAvatar(photoDataUrl: String, strong: Boolean = false): android.graphics.Bitmap {
    val size = 320
    val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bmp)
    val base = decodeDataUrl(photoDataUrl)
    if (base != null) {
        val scaled = android.graphics.Bitmap.createScaledBitmap(base, size, size, true)
        canvas.drawBitmap(scaled, 0f, 0f, null)
    } else {
        canvas.drawColor(android.graphics.Color.rgb(30, 30, 30))
    }
    val paint = android.graphics.Paint()
    val noiseCount = if (strong) 7000 else 2200
    val alphaMin = if (strong) 80 else 40
    val alphaMax = if (strong) 220 else 140
    for (i in 0 until noiseCount) {
        val x = Random.nextInt(size).toFloat()
        val y = Random.nextInt(size).toFloat()
        val alpha = Random.nextInt(alphaMin, alphaMax)
        val gray = Random.nextInt(256)
        paint.color = android.graphics.Color.argb(alpha, gray, gray, gray)
        canvas.drawRect(x, y, x + Random.nextInt(1, if (strong) 8 else 5), y + if (strong) 2f else 1f, paint)
    }
    paint.color = android.graphics.Color.argb(if (strong) 110 else 50, 0, 0, 0)
    var y = Random.nextInt(0, 4)
    while (y < size) { canvas.drawRect(0f, y.toFloat(), size.toFloat(), y + if (strong) 2f else 1f, paint); y += if (strong) 3 else 4 }
    if (strong) {
        // extra glitch blocks
        for (i in 0 until 24) {
            paint.color = android.graphics.Color.argb(Random.nextInt(60, 160), Random.nextInt(256), Random.nextInt(256), Random.nextInt(256))
            val by = Random.nextInt(size - 20)
            canvas.drawRect(0f, by.toFloat(), size.toFloat(), (by + Random.nextInt(2, 14)).toFloat(), paint)
        }
    }
    return bmp
}

@Composable
private fun CallPanel(callState: LiteCallState, session: LiteCallSession, onEnd: () -> Unit) {
    val context = LocalContext.current
    var seconds by remember(callState.status) { mutableStateOf(0) }
    LaunchedEffect(callState.status) {
        if (callState.status == "active") { while (true) { delay(1000); seconds++ } } else seconds = 0
    }
    Surface(color = Color(0xFF0D1B16), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Column(Modifier.padding(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text(
                        when (callState.status) {
                            "requesting" -> "Bellen…"
                            "connecting" -> "Verbinden…"
                            "active" -> if (callState.mode == "audio") "Audiogesprek actief" else "Videogesprek actief"
                            else -> "Gesprek"
                        }, color = Color.White, fontWeight = FontWeight.SemiBold
                    )
                    if (callState.status == "active") Text(String.format("%02d:%02d", seconds / 60, seconds % 60), color = Color(0xFFB0BEC5), style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = onEnd) { Text("Ophangen", color = Color(0xFFFF8A80)) }
            }
            callState.error?.let { Text(it, color = Color(0xFFFFCC80), style = MaterialTheme.typography.bodySmall) }
            val remote = callState.remoteVideo
            val local = callState.localVideo
            Box(Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF102820))) {
                if (remote != null) {
                    AndroidView(
                        factory = { ctx -> SurfaceViewRenderer(ctx).apply { init(com.digitaldope.support.calls.WebRtc.eglBase.eglBaseContext, null); setMirror(false); remote.addSink(this); tag = remote } },
                        update = { view -> val old = view.tag as? org.webrtc.VideoTrack; if (old !== remote) { old?.removeSink(view); remote.addSink(view); view.tag = remote } },
                        onRelease = { view -> (view.tag as? org.webrtc.VideoTrack)?.removeSink(view); view.release() },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(if (callState.mode == "audio") "🎧 Audio" else "Wachten op beeld…", color = Color.White) }
                }
                if (local != null && callState.mode == "video") {
                    AndroidView(
                        factory = { ctx -> SurfaceViewRenderer(ctx).apply { init(com.digitaldope.support.calls.WebRtc.eglBase.eglBaseContext, null); setMirror(true); setZOrderMediaOverlay(true); local.addSink(this); tag = local } },
                        update = { view -> val old = view.tag as? org.webrtc.VideoTrack; if (old !== local) { old?.removeSink(view); local.addSink(view); view.tag = local } },
                        onRelease = { view -> (view.tag as? org.webrtc.VideoTrack)?.removeSink(view); view.release() },
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(90.dp, 120.dp).clip(RoundedCornerShape(8.dp))
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                TextButton(onClick = { session.toggleMic() }) { Text(if (session.micEnabled) "🎙️" else "🔇") }
                TextButton(onClick = { session.toggleSpeaker(context) }) { Text(if (session.speakerEnabled) "🔊" else "🔈") }
                if (callState.mode == "video") TextButton(onClick = { session.switchCamera() }) { Text("🔄") }
            }
        }
    }
}
