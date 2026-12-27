package com.digitaldope.support.staff

import com.digitaldope.support.update.AppVersion

import com.digitaldope.support.staff.BuildConfig

import androidx.activity.compose.BackHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector
import com.digitaldope.support.notes.Note
import com.digitaldope.support.tickets.TicketsRepository
import com.digitaldope.support.ui.DriveScreen
import com.digitaldope.support.ui.NoteEditScreen
import com.digitaldope.support.ui.NotesScreen
import com.digitaldope.support.ui.ProfileScreen
import com.digitaldope.support.ui.ViewScreen
import com.digitaldope.support.ui.theme.DdaIcons
import com.digitaldope.support.ui.theme.ThemeMode
import kotlinx.coroutines.delay

sealed interface StaffRoute {
    data object Queue : StaffRoute
    data object Users : StaffRoute
    data class Chat(val ticketId: String, val title: String) : StaffRoute
    data class Screen(val code: String = "") : StaffRoute
    data class Termux(val customerUid: String = "") : StaffRoute
    data object Codes : StaffRoute
    data object Notes : StaffRoute
    data class NoteEdit(val note: Note?) : StaffRoute
    data object Remote : StaffRoute
    data object Files : StaffRoute
    data object Profile : StaffRoute
    data object Apps : StaffRoute
    data object AuditLog : StaffRoute
    data object Loaner : StaffRoute
}

private enum class StaffTab(val label: String, val icon: ImageVector, val root: StaffRoute) {
    QUEUE("Wachtrij", DdaIcons.Ticket, StaffRoute.Queue),
    USERS("Gebruikers", DdaIcons.Group, StaffRoute.Users),
    NOTES("Notities", DdaIcons.Note, StaffRoute.Notes),
    REMOTE("Remote", DdaIcons.Game, StaffRoute.Remote),
    FILES("Bestanden", DdaIcons.File, StaffRoute.Files),
    APPS("Apps", DdaIcons.Apps, StaffRoute.Apps),
    PROFILE("Profiel", DdaIcons.Person, StaffRoute.Profile),
}

private fun tabOf(root: StaffRoute): StaffTab = when (root) {
    StaffRoute.Queue, is StaffRoute.Chat -> StaffTab.QUEUE
    StaffRoute.Users, is StaffRoute.Screen, StaffRoute.Codes, StaffRoute.Loaner -> StaffTab.USERS
    is StaffRoute.Termux -> StaffTab.PROFILE
    StaffRoute.Notes, is StaffRoute.NoteEdit -> StaffTab.NOTES
    StaffRoute.Remote -> StaffTab.REMOTE
    StaffRoute.Files -> StaffTab.FILES
    StaffRoute.Profile, StaffRoute.AuditLog -> StaffTab.PROFILE
    StaffRoute.Apps -> StaffTab.APPS
}

/**
 * Keeps a stack of screens. A tab starts a new stack; opening a ticket or a
 * note pushes onto it, so Back returns to where the user came from.
 */
@Composable
fun StaffShell(
    email: String,
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
    onSignOut: () -> Unit,
    pendingCatalogAddUri: android.net.Uri? = null,
    onPendingCatalogAddConsumed: () -> Unit = {},
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var stack by remember { mutableStateOf<List<StaffRoute>>(listOf(StaffRoute.Queue)) }
    val route = stack.last()
    val tab = tabOf(stack.first())
    val isRoot = stack.size == 1

    LaunchedEffect(pendingCatalogAddUri) {
        if (pendingCatalogAddUri != null) {
            stack = listOf(StaffRoute.Apps)
        }
    }

    fun push(next: StaffRoute) {
        stack = stack + next
    }

    fun pop() {
        if (stack.size > 1) stack = stack.dropLast(1)
    }

    fun selectTab(next: StaffTab) {
        stack = listOf(next.root)
    }

    // Keeps this account visible as online for customers, while the app is running.
    LaunchedEffect(Unit) {
        while (true) {
            runCatching {
                TicketsRepository.heartbeat(
                    appVersionName = BuildConfig.VERSION_NAME,
                    appVersionCode = BuildConfig.VERSION_CODE,
                    appPackage = context.packageName,
                )
            }
            delay(60_000L)
        }
    }

    BackHandler(enabled = !isRoot) { pop() }
    com.digitaldope.support.ui.BackgroundHost()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            if (isRoot) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp,
                ) {
                    StaffTab.entries.forEach { item ->
                        NavigationBarItem(
                            selected = item == tab,
                            onClick = { selectTab(item) },
                            icon = { Icon(item.icon, contentDescription = item.label) },
                            label = { Text(item.label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall) },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }
            }
        },
    ) { inner ->
        val screenModifier = Modifier.fillMaxSize().padding(inner)
        when (val current = route) {
            StaffRoute.Apps -> com.digitaldope.support.ui.AppsScreen(modifier = screenModifier, canManage = true, pendingAddFileUri = pendingCatalogAddUri, onPendingAddFileConsumed = onPendingCatalogAddConsumed)
            StaffRoute.Queue -> QueueScreen(
                modifier = screenModifier,
                onOpen = { push(StaffRoute.Chat(it.id, it.title)) },
            )
            StaffRoute.Users -> UsersScreen(
                modifier = screenModifier,
                onChat = { ticketId, title -> push(StaffRoute.Chat(ticketId, title)) },
                onHelp = { code -> push(StaffRoute.Screen(code)) },
                onEnterCode = { push(StaffRoute.Screen()) },
                onOpenCodes = { push(StaffRoute.Codes) },
                onLoaner = { push(StaffRoute.Loaner) },
            )
            is StaffRoute.Chat -> StaffChatScreen(
                ticketId = current.ticketId,
                title = current.title,
                modifier = screenModifier,
                onBack = { pop() },
                onOpenScreen = { code -> push(StaffRoute.Screen(code)) },
                onOpenTermux = { customer -> push(StaffRoute.Termux(customer)) },
            )
            is StaffRoute.Screen -> ViewScreen(
                modifier = screenModifier,
                initialCode = current.code,
                onBack = if (isRoot) null else ({ pop() }),
            )
            StaffRoute.Codes -> CodesScreen(modifier = screenModifier)
            is StaffRoute.Termux -> TermuxLibraryScreen(
                modifier = screenModifier,
                customerUid = current.customerUid,
            )
            StaffRoute.Notes -> NotesScreen(
                modifier = screenModifier,
                onOpen = { push(StaffRoute.NoteEdit(it)) },
                onNew = { push(StaffRoute.NoteEdit(null)) },
            )
            is StaffRoute.NoteEdit -> NoteEditScreen(
                note = current.note,
                modifier = screenModifier,
                onDone = { pop() },
            )
            StaffRoute.Remote -> com.digitaldope.support.ui.RemoteControlScreen(modifier = screenModifier)
            StaffRoute.Files -> DriveScreen(modifier = screenModifier)
            StaffRoute.Profile -> ProfileScreen(
                version = AppVersion("staff", BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME),
                email = email,
                themeMode = themeMode,
                onThemeMode = onThemeMode,
                modifier = screenModifier,
                onOpenTermuxLibrary = { push(StaffRoute.Termux()) },
                onOpenAuditLog = { push(StaffRoute.AuditLog) },
                onSignOut = onSignOut,
            )
            StaffRoute.AuditLog -> AuditLogScreen(modifier = screenModifier)
            StaffRoute.Loaner -> LoanerScreen(modifier = screenModifier)
        }
    }
}
