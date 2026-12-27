package com.digitaldope.support.ui

import com.digitaldope.support.i18n.tr
import com.digitaldope.support.i18n.AppLanguage

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.digitaldope.support.capture.CameraCapture
import com.digitaldope.support.drive.DriveFilesRepository
import com.digitaldope.support.drive.DriveService
import com.digitaldope.support.drive.rememberDriveAccess
import com.digitaldope.support.tickets.MessageKind
import com.digitaldope.support.profile.AvatarRepository
import com.digitaldope.support.tickets.MessagesState
import com.digitaldope.support.tickets.TicketMessage
import com.digitaldope.support.tickets.TicketStatus
import com.digitaldope.support.tickets.TicketsRepository
import com.digitaldope.support.ui.components.Avatar
import com.digitaldope.support.ui.components.ErrorState
import com.digitaldope.support.ui.theme.primaryColor
import com.digitaldope.support.ui.theme.DdaIcons
import com.digitaldope.support.ui.theme.accentColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.catch

@Composable
fun ChatScreen(
    ticketId: String,
    title: String,
    modifier: Modifier,
    onBack: () -> Unit,
    onOpenScreen: () -> Unit,
    below: (@Composable () -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val me = TicketsRepository.currentUid()

    val isSupport by produceState<Boolean?>(initialValue = null) {
        value = runCatching { TicketsRepository.isSupport() }.getOrDefault(false)
    }
    val state by produceState<MessagesState?>(initialValue = null, key1 = ticketId) {
        TicketsRepository.messages(ticketId).catch { value = MessagesState(emptyList(), fromCache = true) }
            .collect { value = it }
    }

    var input by remember { mutableStateOf("") }
    var sendError by remember { mutableStateOf<String?>(null) }
    var uploading by remember { mutableStateOf(false) }
    var pendingFile by rememberSaveable { mutableStateOf<Uri?>(null) }
    var pendingIsCapture by rememberSaveable { mutableStateOf(false) }
    var captureTarget by rememberSaveable { mutableStateOf<Uri?>(null) }
    var attachMenu by remember { mutableStateOf(false) }
    var showQuick by remember { mutableStateOf(false) }
    val hasCamera = remember { CameraCapture.hasCamera(context) }
    var closing by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    // A photo or video from the camera is deleted once it is sent, or when sending is stopped.
    var uploadCapture by rememberSaveable { mutableStateOf<Uri?>(null) }
    fun dropUploadCapture() {
        uploadCapture?.let { CameraCapture.discard(context, it) }
        uploadCapture = null
    }
    val driveAccess = rememberDriveAccess(
        onError = {
            sendError = it
            uploading = false
            dropUploadCapture()
        },
        onCanceled = {
            uploading = false
            dropUploadCapture()
        },
    )
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            pendingIsCapture = false
            pendingFile = uri
        }
    }
    val takeMedia = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val target = captureTarget
        captureTarget = null
        if (target == null) return@rememberLauncherForActivityResult
        val size = runCatching { context.contentResolver.openFileDescriptor(target, "r")?.use { it.statSize } ?: 0L }
            .getOrDefault(0L)
        when {
            result.resultCode != Activity.RESULT_OK -> CameraCapture.discard(context, target)
            size > 0 -> {
                pendingIsCapture = true
                pendingFile = target
            }
            else -> {
                CameraCapture.discard(context, target)
                sendError = tr("Opname is niet gelukt. Probeer het opnieuw.")
            }
        }
    }
    fun capture(photo: Boolean) {
        val target = CameraCapture.newTarget(context, photo)
        captureTarget = target
        val intent = if (photo) CameraCapture.photoIntent(target) else CameraCapture.videoIntent(target)
        runCatching { takeMedia.launch(intent) }.onFailure {
            captureTarget = null
            CameraCapture.discard(context, target)
            sendError = tr("Geen camera-app gevonden.")
        }
    }
    fun dropPending() {
        pendingFile?.let { if (pendingIsCapture) CameraCapture.discard(context, it) }
        pendingFile = null
        pendingIsCapture = false
    }

    val messages = state?.messages.orEmpty()
    val senderIds = remember(messages) { messages.map { it.senderUid }.distinct() }
    var senderAvatars by remember(ticketId) { mutableStateOf<Map<String, ImageBitmap?>>(emptyMap()) }
    LaunchedEffect(senderIds) {
        senderIds.filterNot { senderAvatars.containsKey(it) }.forEach { uid ->
            val image = try {
                withContext(Dispatchers.IO) { AvatarRepository.load(uid)?.let(AvatarRepository::toImage) }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { null }
            senderAvatars = senderAvatars + (uid to image)
        }
    }
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    Column(modifier = modifier.imePadding().background(MaterialTheme.colorScheme.background)) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(DdaIcons.Back, contentDescription = tr("Terug")) }
            Column(modifier = Modifier.weight(1f).padding(start = 2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (isSupport == true) tr("Supportgesprek") else tr("Gesprek met support"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!LocalIsTelevision.current) IconButton(onClick = onOpenScreen) { Icon(DdaIcons.Screen, contentDescription = tr("Scherm delen"), tint = MaterialTheme.colorScheme.primary) }
            IconButton(onClick = { confirmDelete = true }, enabled = !deleting) {
                Icon(DdaIcons.Trash, contentDescription = tr("Gesprek verwijderen"), tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f))
            }
            if (below == null) TextButton(
                onClick = {
                    closing = true
                    scope.launch {
                        try {
                            TicketsRepository.setStatus(ticketId, TicketStatus.CLOSED)
                            onBack()
                        } catch (e: Exception) {
                            sendError = tr("Gesprek kon niet worden gesloten.")
                        } finally {
                            closing = false
                        }
                    }
                },
                enabled = !closing,
            ) { Text(tr("Sluiten")) }
        }

        below?.invoke()

        if (state?.fromCache == true) {
            ConnectionBanner()
        }

        // Messages
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val doodle = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
            val accentDoodle = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.08f)
            Canvas(modifier = Modifier.matchParentSize()) {
                fun robot(x: Float, y: Float, s: Float) {
                    drawRoundRect(doodle, topLeft = Offset(x, y), size = Size(28f * s, 22f * s), cornerRadius = CornerRadius(6f * s), style = Stroke(2f * s))
                    drawCircle(doodle, 2.5f * s, Offset(x + 9f * s, y + 11f * s), style = Stroke(2f * s))
                    drawCircle(doodle, 2.5f * s, Offset(x + 19f * s, y + 11f * s), style = Stroke(2f * s))
                    drawLine(doodle, Offset(x + 10f * s, y + 17f * s), Offset(x + 18f * s, y + 17f * s), 2f * s)
                    drawLine(doodle, Offset(x + 14f * s, y + 22f * s), Offset(x + 14f * s, y + 30f * s), 2f * s)
                }
                fun smile(x: Float, y: Float, s: Float) {
                    drawCircle(doodle, 12f * s, Offset(x, y), style = Stroke(2f * s))
                    drawCircle(doodle, 1.8f * s, Offset(x - 4f * s, y - 2f * s))
                    drawCircle(doodle, 1.8f * s, Offset(x + 4f * s, y - 2f * s))
                    val p = Path().apply { moveTo(x - 5f * s, y + 4f * s); quadraticBezierTo(x, y + 8f * s, x + 5f * s, y + 4f * s) }
                    drawPath(p, doodle, style = Stroke(2f * s))
                }
                val step = 180f
                var yy = 20f
                var row = 0
                while (yy < size.height + 40f) {
                    var xx = if (row % 2 == 0) 20f else 100f
                    while (xx < size.width + 40f) {
                        if ((row + (xx / step).toInt()) % 3 == 0) robot(xx, yy, 1f) else smile(xx + 10f, yy + 10f, 1f)
                        drawCircle(accentDoodle, 3f, Offset(xx + 55f, yy + 45f))
                        xx += step
                    }
                    yy += step
                    row++
                }
            }
            when {
                state == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                messages.isEmpty() -> Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                    Text(
                        tr("Stuur een bericht om het gesprek te starten. Je krijgt antwoord zodra een medewerker online is."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp),
                ) {
                    items(messages, key = { it.id }) { message ->
                        MessageBubble(
                            message = message,
                            mine = message.senderUid == me,
                            avatar = senderAvatars[message.senderUid],
                            onOpenLink = { link ->
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
                            },
                        )
                    }
                }
            }
        }

        if (uploading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = accentColor)
        sendError?.let { ErrorState(text = it, onRetry = null, modifier = Modifier.padding(horizontal = 12.dp)) }

        // Input bar
        Row(
            modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box {
                IconButton(onClick = { showQuick = true }, enabled = !uploading) {
                    Icon(DdaIcons.Bolt, contentDescription = tr("Snelle berichten"), tint = accentColor)
                }
                DropdownMenu(expanded = showQuick, onDismissRequest = { showQuick = false }) {
                    listOf(
                        tr("Contacteer mij op het volgende WhatsApp-nummer: "),
                        tr("Contacteer mij op het volgende telefoonnummer: "),
                        tr("Help graag; internetproblemen"),
                        tr("Help graag; websitefout"),
                        tr("Help graag; groenten nodig"),
                        tr("Help graag; antivirus nodig"),
                        tr("Help graag; printer werkt niet"),
                        tr("Help graag; computer is traag"),
                        tr("Bel me terug als het kan"),
                    ).forEach { item ->
                        DropdownMenuItem(text = { Text(item, maxLines = 2, overflow = TextOverflow.Ellipsis) }, onClick = {
                            input = if (input.isBlank()) item else input.trimEnd() + " " + item
                            showQuick = false
                        })
                    }
                }
            }
            Box {
                IconButton(
                    onClick = { attachMenu = true },
                    enabled = !uploading,
                ) { Icon(DdaIcons.Plus, contentDescription = tr("Bijlage toevoegen"), tint = primaryColor) }
                DropdownMenu(expanded = attachMenu, onDismissRequest = { attachMenu = false }) {
                    DropdownMenuItem(
                        text = { Text(tr("Bestand kiezen")) },
                        onClick = {
                            attachMenu = false
                            pickFile.launch(arrayOf("*/*"))
                        },
                    )
                    if (hasCamera) {
                        DropdownMenuItem(
                            text = { Text(tr("Foto maken")) },
                            onClick = {
                                attachMenu = false
                                capture(photo = true)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(tr("Video opnemen")) },
                            onClick = {
                                attachMenu = false
                                capture(photo = false)
                            },
                        )
                    }
                }
            }
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text(tr("Typ een bericht…")) },
                maxLines = 4,
                shape = MaterialTheme.shapes.large,
            )
            IconButton(
                onClick = {
                    val text = input.trim()
                    if (text.isEmpty()) return@IconButton
                    input = ""
                    sendError = null
                    scope.launch {
                        try {
                            TicketsRepository.sendText(ticketId, text, fromSupport = isSupport == true)
                        } catch (e: Exception) {
                            if (input.isEmpty()) input = text
                            sendError = tr("Bericht kon niet worden verstuurd. Probeer het opnieuw.")
                        }
                    }
                },
                enabled = input.isNotBlank(),
            ) { Icon(DdaIcons.Send, contentDescription = tr("Versturen"), tint = if (input.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(tr("Gesprek verwijderen?")) },
            text = {
                Text(
                    tr("Het gesprek en alle berichten verdwijnen voor jou én voor de ander. Dit kan niet ongedaan worden."),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = false
                        deleting = true
                        scope.launch {
                            try {
                                TicketsRepository.deleteTicket(ticketId)
                                onBack()
                            } catch (e: Exception) {
                                sendError = tr("Gesprek kon niet worden verwijderd.")
                            } finally {
                                deleting = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text(tr("Verwijderen")) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(tr("Annuleren")) } },
        )
    }

    pendingFile?.let { uri ->
        AlertDialog(
            onDismissRequest = { dropPending() },
            title = { Text(tr("Bestand delen")) },
            text = {
                Text(
                    tr("Het bestand wordt geüpload naar jouw Google Drive en via een link gedeeld. ") +
                        tr("Iedereen met die link kan het bestand openen. Alleen doorgaan als je dat wilt."),
                )
            },
            confirmButton = {
                Button(onClick = {
                    uploadCapture = if (pendingIsCapture) uri else null
                    pendingFile = null
                    pendingIsCapture = false
                    uploading = true
                    sendError = null
                    driveAccess.withToken { token ->
                        val resolver = context.contentResolver
                        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "bestand"
                        val size = resolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: -1L
                        if (size < 0 || size > DriveService.MAX_UPLOAD_BYTES) {
                            sendError = tr("Bestand is te groot (maximaal 50 MB) of onbekend.")
                            uploading = false
                            dropUploadCapture()
                            return@withToken
                        }
                        val mime = resolver.getType(uri) ?: "application/octet-stream"
                        val bytes = withContext(Dispatchers.IO) {
                            resolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IllegalStateException("geen stream")
                        }
                        val uploaded = withContext(Dispatchers.IO) { DriveService.upload(context, token, name, mime, bytes) }
                        val link = withContext(Dispatchers.IO) { DriveService.createAnyoneLink(token, uploaded.id) }
                        DriveFilesRepository.save(uploaded.id, name, size)
                        TicketsRepository.sendFile(ticketId, name, mime, link, fromSupport = isSupport == true)
                        dropUploadCapture()
                        uploading = false
                    }
                }) { Text(tr("Doorgaan")) }
            },
            dismissButton = { TextButton(onClick = { dropPending() }) { Text(tr("Annuleren")) } },
        )
    }
}

@Composable
private fun ConnectionBanner() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.errorContainer)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(
            tr("Geen verbinding. Berichten worden verstuurd zodra je weer online bent."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
        )
    }
}

@Composable
private fun MessageBubble(message: TicketMessage, mine: Boolean, avatar: ImageBitmap?, onOpenLink: (String) -> Unit) {
    val supportMessage = !mine && message.fromSupport
    val bubbleColor = when {
        mine -> MaterialTheme.colorScheme.primaryContainer
        supportMessage -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val textColor = when {
        mine -> MaterialTheme.colorScheme.onPrimaryContainer
        supportMessage -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val time = message.createdAtMillis?.let { SimpleDateFormat("HH:mm", AppLanguage.locale).format(Date(it)) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom,
    ) {
        if (!mine) {
            Avatar(name = if (message.fromSupport) tr("Support") else tr("Klant"), color = accentColor,
                modifier = Modifier.size(32.dp), image = avatar)
            Spacer(Modifier.width(8.dp))
        }
        Column(
            modifier = Modifier
                .background(
                    bubbleColor,
                    RoundedCornerShape(
                        topStart = 18.dp,
                        topEnd = 18.dp,
                        bottomStart = if (mine) 18.dp else 6.dp,
                        bottomEnd = if (mine) 6.dp else 18.dp,
                    ),
                )
                .padding(horizontal = 12.dp, vertical = 9.dp)
                .widthIn(max = 320.dp),
            horizontalAlignment = Alignment.Start,
        ) {
            if (!mine) {
                Text(
                    if (message.fromSupport) tr("Support") else tr("Klant"),
                    style = MaterialTheme.typography.labelSmall,
                    color = textColor.copy(alpha = 0.8f),
                )
            }
            when (message.kind) {
                MessageKind.TEXT -> Text(message.text.orEmpty(), style = MaterialTheme.typography.bodyLarge, color = textColor)
                MessageKind.FILE -> Column(
                    modifier = Modifier
                        .clickable(enabled = message.fileLink != null) { message.fileLink?.let(onOpenLink) },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(DdaIcons.File, contentDescription = null, tint = textColor, modifier = Modifier.size(24.dp))
                        Text(
                            message.fileName ?: tr("Bestand"),
                            style = MaterialTheme.typography.bodyLarge,
                            color = textColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        if (message.fileLink != null) tr("Tik om te openen") else tr("Link niet beschikbaar"),
                        style = MaterialTheme.typography.bodySmall,
                        color = textColor,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when {
                        message.pending -> tr("Verzenden…")
                        time != null -> time
                        else -> ""
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = textColor,
                )
            }
        }
        if (mine) {
            Spacer(Modifier.width(8.dp))
            Avatar(name = if (message.fromSupport) tr("Support") else tr("Klant"), color = accentColor,
                modifier = Modifier.size(32.dp), image = avatar)
        }
    }
}
