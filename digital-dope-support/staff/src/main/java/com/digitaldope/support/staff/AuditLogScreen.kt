package com.digitaldope.support.staff

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.digitaldope.support.ui.components.DdaCard
import com.digitaldope.support.ui.components.EmptyState
import com.digitaldope.support.ui.components.ErrorState
import com.digitaldope.support.ui.components.SkeletonBlock
import com.digitaldope.support.ui.theme.DdaIcons
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class AuditEntry(
    val id: String,
    val action: String,
    val actorEmail: String,
    val targetType: String,
    val targetId: String,
    val details: String,
    val createdAtMillis: Long?,
)

@Composable
fun AuditLogScreen(modifier: Modifier = Modifier) {
    val entries by produceState<List<AuditEntry>?>(initialValue = null) {
        callbackFlow {
            val reg = FirebaseFirestore.getInstance().collection("staffAuditLog")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .addSnapshotListener { snap, err ->
                    if (err != null) { close(err); return@addSnapshotListener }
                    val list = snap?.documents.orEmpty().map { d ->
                        AuditEntry(
                            id = d.id,
                            action = d.getString("action").orEmpty(),
                            actorEmail = d.getString("actorEmail").orEmpty(),
                            targetType = d.getString("targetType").orEmpty(),
                            targetId = d.getString("targetId").orEmpty(),
                            details = d.getString("details").orEmpty(),
                            createdAtMillis = d.getTimestamp("createdAt")?.toDate()?.time,
                        )
                    }
                    trySend(list)
                }
            awaitClose { reg.remove() }
        }.catch { value = emptyList() }.collect { value = it }
    }

    LazyColumn(modifier = modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Auditlog", style = MaterialTheme.typography.headlineMedium)
                Text("Recente staff-acties in beheer en appstore.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        when {
            entries == null -> items(4) { SkeletonBlock() }
            entries!!.isEmpty() -> item { EmptyState(DdaIcons.Note, "Nog geen auditlog", "Staff-acties verschijnen hier zodra ze worden uitgevoerd.") }
            else -> items(entries!!, key = { it.id }) { e -> AuditRow(e) }
        }
    }
}

@Composable
private fun AuditRow(e: AuditEntry) {
    DdaCard(contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(formatAction(e.action), style = MaterialTheme.typography.titleSmall)
            Text(e.actorEmail.ifBlank { "Onbekende medewerker" }, style = MaterialTheme.typography.bodySmall)
            if (e.details.isNotBlank()) Text(e.details, style = MaterialTheme.typography.bodySmall)
            Text(formatTime(e.createdAtMillis), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun formatAction(action: String): String = when (action) {
    "app_publish" -> "App gepubliceerd"
    "app_update" -> "App bijgewerkt"
    "app_trash" -> "App naar prullenbak"
    "app_restore" -> "App hersteld"
    "app_purge" -> "App definitief verwijderd"
    "category_create" -> "Categorie aangemaakt"
    "category_update" -> "Categorie bijgewerkt"
    "drive_cleanup" -> "Drive opgeruimd"
    else -> action
}

private fun formatTime(millis: Long?): String {
    if (millis == null) return ""
    return SimpleDateFormat("d MMM yyyy HH:mm", Locale.forLanguageTag("nl-NL")).format(Date(millis))
}
