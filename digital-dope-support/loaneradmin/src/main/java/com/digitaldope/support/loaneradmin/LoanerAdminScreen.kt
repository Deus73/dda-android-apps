package com.digitaldope.support.loaneradmin

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.digitaldope.support.loaner.LoanerCommand
import com.digitaldope.support.loaner.LoanerCommandType
import com.digitaldope.support.loaner.LoanerConfig
import com.digitaldope.support.loaner.LoanerRepository
import com.digitaldope.support.ui.components.DdaCard
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private fun loanerStatusColor(status: String) = when (status.lowercase()) {
    "available" -> 0xFF4DE3C1.toInt()
    "loaned" -> 0xFF7CC7FF.toInt()
    "maintenance" -> 0xFFD4B483.toInt()
    "stolen" -> 0xFFFF5252.toInt()
    "returned" -> 0xFF9DB1C5.toInt()
    else -> 0xFF9DB1C5.toInt()
}

private data class LoanerDevice(val uid: String, val config: LoanerConfig)

private fun observeLoanerDevices() = callbackFlow {
    val reg = FirebaseFirestore.getInstance().collection("loanerDevices")
        .addSnapshotListener { snap, _ ->
            val list = snap?.documents?.map { d ->
                val data = d.data ?: emptyMap()
                LoanerDevice(
                    uid = d.id,
                    config = LoanerConfig(
                        enabled = data["enabled"] as? Boolean ?: false,
                        locked = data["locked"] as? Boolean ?: false,
                        message = data["message"] as? String ?: "",
                        ownerContact = data["ownerContact"] as? String ?: "",
                        locationIntervalMinutes = (data["locationIntervalMinutes"] as? Number)?.toInt() ?: 15,
                        lastLatitude = (data["lastLatitude"] as? Number)?.toDouble(),
                        lastLongitude = (data["lastLongitude"] as? Number)?.toDouble(),
                        lastLocationAt = (data["lastLocationAtMillis"] as? Number)?.toLong() ?: 0L,
                        deviceName = data["deviceName"] as? String ?: "",
                        borrowerName = data["borrowerName"] as? String ?: "",
                        borrowerPhone = data["borrowerPhone"] as? String ?: "",
                        loanStatus = data["loanStatus"] as? String ?: "available",
                        loanNotes = data["loanNotes"] as? String ?: "",
                        loanedAtMillis = (data["loanedAtMillis"] as? Number)?.toLong() ?: 0L,
                    )
                )
            } ?: emptyList()
            trySend(list)
        }
    awaitClose { reg.remove() }
}

@Composable
fun LoanerAdminScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val devices by remember { observeLoanerDevices() }.collectAsState(initial = emptyList())
    var manualUid by remember { mutableStateOf("") }
    var deviceName by remember { mutableStateOf("") }
    var borrowerName by remember { mutableStateOf("") }
    var borrowerPhone by remember { mutableStateOf("") }
    var loanStatus by remember { mutableStateOf("available") }
    var loanNotes by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("Dit toestel is eigendom van Digital Dope Advisors. Neem contact op met de eigenaar.") }
    var ownerContact by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var appUrl by remember { mutableStateOf("") }
    var photoUid by remember { mutableStateOf<String?>(null) }
    var photoBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }

    fun loadPhoto(uid: String) {
        scope.launch {
            runCatching {
                val snap = FirebaseFirestore.getInstance().collection("loanerDevices").document(uid)
                    .collection("photos").orderBy("createdAtMillis", com.google.firebase.firestore.Query.Direction.DESCENDING).limit(1).get().await()
                val b64 = snap.documents.firstOrNull()?.getString("jpegBase64") ?: error("Geen foto gevonden")
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                photoBitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                photoUid = uid
                status = "Laatste foto geladen."
            }.onFailure { status = "Foto laden mislukt: ${it.message}" }
        }
    }

    fun loadVideo(uid: String) {
        scope.launch {
            runCatching {
                status = "Video laden..."
                val videoSnap = FirebaseFirestore.getInstance().collection("loanerDevices").document(uid)
                    .collection("videos").orderBy("createdAtMillis", com.google.firebase.firestore.Query.Direction.DESCENDING).limit(1).get().await()
                val videoDoc = videoSnap.documents.firstOrNull() ?: error("Geen video gevonden")
                val total = (videoDoc.getLong("total") ?: 0L).toInt()
                if (total <= 0) error("Video ongeldig")
                val chunks = FirebaseFirestore.getInstance().collection("loanerDevices").document(uid)
                    .collection("videos").document(videoDoc.id).collection("chunks").get().await()
                val byIndex = chunks.documents.mapNotNull { d -> val i = (d.getLong("i") ?: return@mapNotNull null).toInt(); val data = d.getString("d") ?: return@mapNotNull null; i to data }.toMap()
                val b64 = buildString { for (i in 0 until total) append(byIndex[i] ?: error("Chunk $i ontbreekt")) }
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                val dir = File(context.cacheDir, "loaner_videos").apply { mkdirs() }
                val file = File(dir, "loaner_${uid.take(8)}_${videoDoc.id}.mp4")
                file.writeBytes(bytes)
                val uri = FileProvider.getUriForFile(context, context.packageName + ".captureprovider", file)
                val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                context.startActivity(Intent.createChooser(intent, "Video openen"))
                status = "Video geopend."
            }.onFailure { status = "Video laden mislukt: ${it.message}" }
        }
    }

    fun send(uid: String, type: String, msg: String? = null, contact: String? = null) {
        scope.launch {
            runCatching {
                if (type == LoanerCommandType.MESSAGE || type == LoanerCommandType.LOCK) {
                    val cfg = LoanerRepository.getConfig(uid) ?: LoanerConfig()
                    LoanerRepository.setConfig(uid, cfg.copy(enabled = true, locked = type == LoanerCommandType.LOCK || cfg.locked, message = msg ?: cfg.message, ownerContact = contact ?: cfg.ownerContact))
                }
                if (type == LoanerCommandType.UNLOCK) {
                    LoanerRepository.setLocked(uid, false)
                }
                LoanerRepository.sendCommand(uid, LoanerCommand(type = type, message = msg, ownerContact = contact))
                status = "Commando $type verzonden."
            }.onFailure { status = "Mislukt: ${it.message}" }
        }
    }

    fun saveInventory(uid: String) {
        scope.launch {
            runCatching {
                val cfg = LoanerRepository.getConfig(uid) ?: LoanerConfig()
                LoanerRepository.setConfig(uid, cfg.copy(
                    enabled = true,
                    deviceName = deviceName.ifBlank { cfg.deviceName },
                    borrowerName = borrowerName,
                    borrowerPhone = borrowerPhone,
                    loanStatus = loanStatus,
                    loanNotes = loanNotes,
                    ownerContact = ownerContact.ifBlank { cfg.ownerContact },
                    message = message.ifBlank { cfg.message },
                    loanedAtMillis = if (loanStatus == "loaned" && cfg.loanedAtMillis == 0L) System.currentTimeMillis() else cfg.loanedAtMillis,
                ))
                status = "Inventaris opgeslagen."
            }.onFailure { status = "Opslaan mislukt: ${it.message}" }
        }
    }

    fun markStolen(uid: String) {
        scope.launch {
            runCatching {
                val cfg = LoanerRepository.getConfig(uid) ?: LoanerConfig()
                val stolenMsg = "GESTOLEN TOESTEL. Dit toestel is eigendom van Digital Dope Advisors. Neem direct contact op: ${ownerContact.ifBlank { cfg.ownerContact }}".trim()
                LoanerRepository.setConfig(uid, cfg.copy(enabled = true, locked = true, loanStatus = "stolen", message = stolenMsg, ownerContact = ownerContact.ifBlank { cfg.ownerContact }, locationIntervalMinutes = 5))
                LoanerRepository.sendCommand(uid, LoanerCommand(type = LoanerCommandType.LOCK, message = stolenMsg, ownerContact = ownerContact.ifBlank { cfg.ownerContact }))
                LoanerRepository.sendCommand(uid, LoanerCommand(type = LoanerCommandType.LOCATE))
                LoanerRepository.sendCommand(uid, LoanerCommand(type = LoanerCommandType.ALARM))
                status = "Gestolen-modus geactiveerd (lock+locatie+alarm)."
            }.onFailure { status = "Mislukt: ${it.message}" }
        }
    }

    fun disableAll(uid: String) {
        scope.launch {
            runCatching {
                val cfg = LoanerRepository.getConfig(uid) ?: LoanerConfig()
                LoanerRepository.setConfig(uid, cfg.copy(enabled = false, locked = false, loanStatus = "returned"))
                LoanerRepository.sendCommand(uid, LoanerCommand(type = LoanerCommandType.ALARM_STOP))
                LoanerRepository.sendCommand(uid, LoanerCommand(type = LoanerCommandType.UNLOCK))
                status = "Alles uitgeschakeld op toestel."
            }.onFailure { status = "Mislukt: ${it.message}" }
        }
    }

    LazyColumn(modifier = modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Leentoestellen", style = MaterialTheme.typography.headlineMedium)
            Text("Beheer leentoestellen: vergrendel, locatie, alarm, bericht.", style = MaterialTheme.typography.bodySmall)
        }
        item {
            DdaCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Toestel toevoegen / bijwerken", style = MaterialTheme.typography.titleMedium)
                    Text("Vul de UID in om een toestel te beheren.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(manualUid, { manualUid = it.trim() }, label = { Text("Firebase UID van toestel") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(deviceName, { deviceName = it }, label = { Text("Toestelnaam") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(borrowerName, { borrowerName = it }, label = { Text("Uitgeleend aan (naam)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(borrowerPhone, { borrowerPhone = it }, label = { Text("Telefoon lener") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(loanStatus, { loanStatus = it }, label = { Text("Status (available/loaned/maintenance/stolen/returned)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(loanNotes, { loanNotes = it }, label = { Text("Notities") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                    OutlinedTextField(message, { message = it }, label = { Text("Bericht op toestel") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                    OutlinedTextField(ownerContact, { ownerContact = it }, label = { Text("Contact eigenaar") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { if (manualUid.isNotBlank()) saveInventory(manualUid) }, enabled = manualUid.isNotBlank()) { Text("Inventaris opslaan") }
                        OutlinedButton(onClick = { if (manualUid.isNotBlank()) markStolen(manualUid) }, enabled = manualUid.isNotBlank()) { Text("GESTOLEN activeren") }
                        OutlinedButton(onClick = { if (manualUid.isNotBlank()) disableAll(manualUid) }, enabled = manualUid.isNotBlank()) { Text("Alles uitschakelen") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { if (manualUid.isNotBlank()) send(manualUid, LoanerCommandType.LOCK, message, ownerContact) }, enabled = manualUid.isNotBlank()) { Text("Vergrendel") }
                        OutlinedButton(onClick = { if (manualUid.isNotBlank()) send(manualUid, LoanerCommandType.UNLOCK) }, enabled = manualUid.isNotBlank()) { Text("Ontgrendel") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { if (manualUid.isNotBlank()) send(manualUid, LoanerCommandType.LOCATE) }, enabled = manualUid.isNotBlank()) { Text("Locatie nu") }
                        OutlinedButton(onClick = { if (manualUid.isNotBlank()) send(manualUid, LoanerCommandType.ALARM) }, enabled = manualUid.isNotBlank()) { Text("Alarm") }
                        OutlinedButton(onClick = { if (manualUid.isNotBlank()) send(manualUid, LoanerCommandType.ALARM_STOP) }, enabled = manualUid.isNotBlank()) { Text("Stop alarm") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { if (manualUid.isNotBlank()) send(manualUid, LoanerCommandType.MESSAGE, message, ownerContact) }, enabled = manualUid.isNotBlank()) { Text("Bericht bijwerken") }
                        OutlinedButton(onClick = { if (manualUid.isNotBlank()) send(manualUid, LoanerCommandType.PHOTO) }, enabled = manualUid.isNotBlank()) { Text("Foto vragen") }
                    }
                    OutlinedTextField(appUrl, { appUrl = it }, label = { Text("App/APK URL (installeren of openen)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { if (manualUid.isNotBlank() && appUrl.isNotBlank()) scope.launch { runCatching { LoanerRepository.sendCommand(manualUid, LoanerCommand(type = LoanerCommandType.INSTALL_URL, url = appUrl)) ; status="Installatie-opdracht verzonden." }.onFailure { status="Mislukt: ${it.message}" } } }, enabled = manualUid.isNotBlank() && appUrl.isNotBlank()) { Text("Installeer/update app") }
                        OutlinedButton(onClick = { if (manualUid.isNotBlank() && appUrl.isNotBlank()) scope.launch { runCatching { LoanerRepository.sendCommand(manualUid, LoanerCommand(type = LoanerCommandType.OPEN_URL, url = appUrl)); status="Open-URL opdracht verzonden." }.onFailure { status="Mislukt: ${it.message}" } } }, enabled = manualUid.isNotBlank() && appUrl.isNotBlank()) { Text("Open URL") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { if (manualUid.isNotBlank()) loadPhoto(manualUid) }, enabled = manualUid.isNotBlank()) { Text("Laatste foto laden") }
                        OutlinedButton(onClick = { if (manualUid.isNotBlank()) send(manualUid, LoanerCommandType.VIDEO) }, enabled = manualUid.isNotBlank()) { Text("Video vragen") }
                    }
                    OutlinedButton(onClick = { if (manualUid.isNotBlank()) loadVideo(manualUid) }, enabled = manualUid.isNotBlank()) { Text("Laatste video openen") }
                    status?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
                }
            }
        }

        item { Text("Geregistreerde toestellen", style = MaterialTheme.typography.titleMedium) }
        if (photoBitmap != null) {
            item {
                DdaCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Laatste foto (${photoUid?.take(8) ?: ""})", style = MaterialTheme.typography.titleMedium)
                        Image(bitmap = photoBitmap!!.asImageBitmap(), contentDescription = "Laatste foto", modifier = Modifier.fillMaxWidth().height(280.dp))
                    }
                }
            }
        }
        items(devices, key = { it.uid }) { device ->
            val c = device.config
            DdaCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(c.deviceName.ifBlank { "Toestel ${device.uid.take(8)}" }, style = MaterialTheme.typography.titleMedium)
                    Text(c.loanStatus.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }, style = MaterialTheme.typography.labelMedium, color = androidx.compose.ui.graphics.Color(loanerStatusColor(c.loanStatus)))
                }
                Text("UID: ${device.uid}", style = MaterialTheme.typography.bodySmall)
                Text(
                    if (c.locked) "🔒 VERGRENDELD" else if (!c.enabled) "⏹ UIT" else "✓ ACTIEF",
                    style = MaterialTheme.typography.labelSmall,
                    color = when { c.locked -> MaterialTheme.colorScheme.error; c.enabled -> MaterialTheme.colorScheme.primary; else -> MaterialTheme.colorScheme.onSurfaceVariant },
                )
                    if (c.borrowerName.isNotBlank()) Text("Uitgeleend aan: ${c.borrowerName} ${c.borrowerPhone}")
                    if (c.loanNotes.isNotBlank()) Text("Notities: ${c.loanNotes}", style = MaterialTheme.typography.bodySmall)
                    if (c.lastLatitude != null && c.lastLongitude != null) {
                        Text("Locatie: ${c.lastLatitude}, ${c.lastLongitude}")
                        Text("Laatste locatie: ${c.lastLocationAt}")
                    } else {
                        Text("Locatie: nog niet bekend")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { send(device.uid, LoanerCommandType.LOCK, c.message, c.ownerContact) }) { Text("Vergrendel") }
                        OutlinedButton(onClick = { send(device.uid, LoanerCommandType.UNLOCK) }) { Text("Ontgrendel") }
                        OutlinedButton(onClick = { send(device.uid, LoanerCommandType.LOCATE) }) { Text("Locatie") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { loadPhoto(device.uid) }) { Text("Laatste foto") }
                        OutlinedButton(onClick = { loadVideo(device.uid) }) { Text("Laatste video") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { markStolen(device.uid) }) { Text("Gestolen") }
                        OutlinedButton(onClick = { disableAll(device.uid) }) { Text("Alles uit") }
                    }
                }
            }
        }
    }
}
