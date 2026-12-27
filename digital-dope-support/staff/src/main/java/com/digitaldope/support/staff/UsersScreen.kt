package com.digitaldope.support.staff

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.digitaldope.support.directory.DirectoryRepository
import com.digitaldope.support.directory.DirectoryRules
import com.digitaldope.support.directory.DirectoryUser
import com.digitaldope.support.tickets.TicketsRepository
import com.digitaldope.support.ui.components.DdaCard
import com.digitaldope.support.ui.components.CompactSection
import com.digitaldope.support.ui.components.DdaChip
import com.digitaldope.support.ui.components.EmptyState
import com.digitaldope.support.ui.components.ErrorState
import com.digitaldope.support.ui.components.SkeletonBlock
import com.digitaldope.support.ui.components.StatusChip
import com.digitaldope.support.ui.components.rememberNowMillis
import com.digitaldope.support.ui.theme.BrandOnline
import com.digitaldope.support.ui.theme.DdaIcons
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class UserFilter(val label: String) {
    ALL("Alle"),
    ONLINE("Online");

    fun matches(user: DirectoryUser, nowMillis: Long): Boolean = this == ALL || user.isOnline(nowMillis)
}

/** Every account, online ones first. Support can chat with someone or help them with their screen. */
@Composable
fun UsersScreen(
    modifier: Modifier,
    onChat: (ticketId: String, title: String) -> Unit,
    onHelp: (shareCode: String) -> Unit,
    onEnterCode: () -> Unit,
    onOpenCodes: () -> Unit,
    onLoaner: () -> Unit = {},
) {
    val me = TicketsRepository.currentUid()
    val scope = rememberCoroutineScope()
    val now = rememberNowMillis()
    var filter by remember { mutableStateOf(UserFilter.ALL) }
    var busyUid by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    var addingCustomer by remember { mutableStateOf(false) }
    if (addingCustomer) AddCustomerDialog(onClose = { addingCustomer = false })
    val users by produceState<List<DirectoryUser>?>(initialValue = null) {
        DirectoryRepository.users()
            .catch {
                failed = true
                value = emptyList()
            }
            .collect { value = it }
    }
    val visible = DirectoryRules.sorted(
        users.orEmpty().filter { it.uid != me && filter.matches(it, now) },
        now,
    )

    fun chat(user: DirectoryUser) {
        busyUid = user.uid
        error = null
        scope.launch {
            try {
                val ticketId = TicketsRepository.startConversation(user.uid, user.email, user.shareCode)
                onChat(ticketId, user.name)
            } catch (e: Exception) {
                error = "Het gesprek kon niet worden gestart. Probeer het opnieuw."
            } finally {
                busyUid = null
            }
        }
    }

    LazyColumn(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Gebruikers", style = MaterialTheme.typography.headlineMedium)
                    Text("Bekijk klanten, start een gesprek of help direct op afstand.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    UserFilter.entries.forEach { option ->
                        DdaChip(label = option.label, selected = filter == option, onClick = { filter = option })
                    }
                }
                CompactSection("Gebruikers beheren") {
                Button(onClick = { addingCustomer = true }) { Text("Gebruiker toevoegen") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onEnterCode, modifier = Modifier.weight(1f)) {
                        Text("Deelcode invoeren")
                    }
                    OutlinedButton(onClick = onOpenCodes, modifier = Modifier.weight(1f)) {
                        Text("Codes maken")
                    }
                }
                OutlinedButton(onClick = onLoaner, modifier = Modifier.fillMaxWidth()) { Text("Leentoestellen beveiligen") }
                }
            }
        }
        if (failed) {
            item {
                ErrorState(
                    text = "De gebruikers konden niet worden geladen. Controleer je internetverbinding.",
                    onRetry = null,
                )
            }
        }
        error?.let { message ->
            item { ErrorState(text = message, onRetry = null) }
        }
        when {
            users == null -> items(3) { SkeletonBlock() }
            visible.isEmpty() -> item {
                EmptyState(
                    icon = DdaIcons.Group,
                    title = if (filter == UserFilter.ONLINE) "Niemand is online" else "Nog geen gebruikers",
                    text = if (filter == UserFilter.ONLINE) "Kies Alle om iedereen te zien." else "Er zijn nog geen accounts.",
                )
            }
            else -> items(visible, key = { it.uid }) { user ->
                UserCard(
                    user = user,
                    nowMillis = now,
                    busy = busyUid == user.uid,
                    enabled = busyUid == null,
                    onChat = { chat(user) },
                    onHelp = { user.shareCode?.let(onHelp) },
                )
            }
        }
    }
}

@Composable
private fun UserCard(
    user: DirectoryUser,
    nowMillis: Long,
    busy: Boolean,
    enabled: Boolean,
    onChat: () -> Unit,
    onHelp: () -> Unit,
) {
    val online = user.isOnline(nowMillis)
    var expanded by remember { mutableStateOf(false) }
    DdaCard(onClick = { expanded = !expanded }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Initial(user.name)
            Column(modifier = Modifier.weight(1f)) {
                Text(user.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (online) "Online" else "Offline",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (online) FontWeight.Bold else FontWeight.Normal,
                    color = if (online) com.digitaldope.support.ui.theme.BrandBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = if (online) Modifier.background(BrandOnline, MaterialTheme.shapes.small)
                        .padding(horizontal = 6.dp, vertical = 2.dp) else Modifier,
                )
            }
            TextButton(onClick = onChat, enabled = enabled, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)) {
                Text(if (busy) "…" else "Chat")
            }
            TextButton(onClick = onHelp, enabled = enabled && user.shareCode != null,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)) {
                Text("Help")
            }
        }
        if (expanded) {
            if (user.name != user.email) Text(user.email, style = MaterialTheme.typography.bodySmall)
            Text(statusLine(user, nowMillis), style = MaterialTheme.typography.bodySmall)
            user.shareCode?.let { Text("Deelcode: $it", style = MaterialTheme.typography.bodySmall) }
            appVersionLine(user)?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            tvVersionLine(user)?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

/** Neutral circle with the first letter of the name. Profile pictures are not shown here. */
@Composable
private fun Initial(name: String) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.trim().firstOrNull()?.uppercase() ?: "?",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
    }
}

private fun statusLine(user: DirectoryUser, nowMillis: Long): String {
    val role = if (user.isSupport) "Medewerker" else "Klant"
    val seen = user.lastSeenMillis
    return when {
        user.isOnline(nowMillis) -> "$role · nu actief"
        seen == null -> "$role · nog niet gezien"
        else -> "$role · laatst gezien " +
            SimpleDateFormat("d MMM HH:mm", Locale.forLanguageTag("nl-NL")).format(Date(seen))
    }
}

private fun appVersionLine(user: DirectoryUser): String? {
    val name = user.appVersionName ?: return null
    val appLabel = when (user.appPackage) {
        "com.digitaldope.support" -> "ASK FOR HELP"
        "com.digitaldope.support.staff" -> "DDA SUPPORT"
        "com.digitaldope.support.tv" -> "DDA TV Receiver"
        else -> "App"
    }
    val code = user.appVersionCode?.let { " ($it)" }.orEmpty()
    return "$appLabel: $name$code"
}

private fun tvVersionLine(user: DirectoryUser): String? {
    val name = user.tvVersionName ?: return null
    val code = user.tvVersionCode?.let { " ($it)" }.orEmpty()
    return "DDA TV Receiver: $name$code"
}
