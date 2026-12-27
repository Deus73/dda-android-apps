package com.digitaldope.support.ui

import androidx.compose.ui.unit.dp

import com.digitaldope.support.update.AppVersion

import com.digitaldope.support.BuildConfig

import com.digitaldope.support.i18n.tr

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import com.digitaldope.support.notes.Note
import com.digitaldope.support.tickets.TicketsRepository
import com.digitaldope.support.ui.theme.DdaIcons
import com.digitaldope.support.ui.theme.ThemeMode
import kotlinx.coroutines.delay

sealed interface Route {
    data object Home : Route
    data object Notes : Route
    data object Remote : Route
    data object Profile : Route
    data object Apps : Route
    data class Chat(val ticketId: String, val title: String) : Route
    data class NoteEdit(val note: Note?) : Route
    data object Files : Route
    data object Support : Route
    data object Settings : Route
}

private enum class Tab(private val nlLabel: String, val icon: ImageVector, val route: Route) {
    HOME("Home", DdaIcons.Home, Route.Home),
    NOTES("Notities", DdaIcons.Note, Route.Notes),
    REMOTE("Remote", DdaIcons.Game, Route.Remote),
    APPS("Apps", DdaIcons.Apps, Route.Apps),
    PROFILE("Profiel", DdaIcons.Person, Route.Profile);

    val label: String get() = tr(nlLabel)
}

/** The tab a route belongs to; sub-screens return to the tab they were opened from. */
private fun tabOf(route: Route): Tab = when (route) {
    Route.Home, Route.Files, Route.Support, is Route.Chat -> Tab.HOME
    Route.Notes, is Route.NoteEdit -> Tab.NOTES
    Route.Remote -> Tab.REMOTE
    Route.Profile, Route.Settings -> Tab.PROFILE
    Route.Apps -> Tab.APPS
}

private fun parentOf(route: Route): Route = when (route) {
    is Route.Chat -> Route.Home
    is Route.NoteEdit -> Route.Notes
    Route.Files, Route.Support -> Route.Home
    Route.Settings -> Route.Profile
    else -> Route.Home
}

@Composable
fun AppShell(
    email: String,
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
    onSignOut: () -> Unit,
    onReadRules: () -> Unit,
    pendingCatalogAddUri: android.net.Uri? = null,
    onPendingCatalogAddConsumed: () -> Unit = {},
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var route by remember { mutableStateOf<Route>(Route.Home) }
    val currentTab = tabOf(route)
    val isTopLevel = route == currentTab.route

    LaunchedEffect(pendingCatalogAddUri) {
        if (pendingCatalogAddUri != null) route = Route.Apps
    }

    // Keeps this account visible as online for support, but only while the app is in use.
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

    BackHandler(enabled = !isTopLevel) { route = parentOf(route) }
    com.digitaldope.support.termux.TermuxRequestHost()
    BackgroundHost()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            if (isTopLevel) {
                NavigationBar(
                    containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp,
                ) {
                    Tab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = tab == currentTab,
                            onClick = { route = tab.route },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label, style = androidx.compose.material3.MaterialTheme.typography.labelSmall, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = androidx.compose.material3.MaterialTheme.colorScheme.primaryContainer,
                                selectedIconColor = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                                selectedTextColor = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                                unselectedIconColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }
            }
        },
    ) { inner ->
        val tvMargin = if (LocalIsTelevision.current) 48.dp else 0.dp
        val screenModifier = Modifier.fillMaxSize().padding(inner).padding(horizontal = tvMargin)
        val open: (Route) -> Unit = { route = it }
        when (val current = route) {
            Route.Apps -> AppsScreen(modifier = screenModifier, pendingAddFileUri = pendingCatalogAddUri, onPendingAddFileConsumed = onPendingCatalogAddConsumed)
            Route.Home -> HomeScreen(
                email = email,
                modifier = screenModifier,
                onOpenChat = { ticketId, title -> open(Route.Chat(ticketId, title)) },
                onOpenFiles = { open(Route.Files) },
                onOpenScreen = { open(Route.Support) },
                onOpenNotes = { open(Route.Notes) },
                onOpenTicket = { ticketId, title -> open(Route.Chat(ticketId, title)) },
            )
            is Route.Chat -> ChatScreen(
                ticketId = current.ticketId,
                title = current.title,
                modifier = screenModifier,
                onBack = { route = parentOf(current) },
                onOpenScreen = { open(Route.Support) },
            )
            Route.Notes -> NotesScreen(
                modifier = screenModifier,
                onOpen = { open(Route.NoteEdit(it)) },
                onNew = { open(Route.NoteEdit(null)) },
            )
            Route.Remote -> RemoteControlScreen(modifier = screenModifier)
            is Route.NoteEdit -> NoteEditScreen(
                note = current.note,
                modifier = screenModifier,
                onDone = { route = Route.Notes },
            )
            Route.Files -> DriveScreen(
                modifier = screenModifier,
                onBack = { route = Route.Home },
            )
            Route.Support -> SupportAccessScreen(
                modifier = screenModifier,
                onBack = { route = Route.Home },
                onOpenSettings = { open(Route.Settings) },
            )
            Route.Profile -> ProfileScreen(
                version = AppVersion("customer", BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME),
                email = email,
                themeMode = themeMode,
                onThemeMode = onThemeMode,
                modifier = screenModifier,
                onOpenSettings = { open(Route.Settings) },
                onSignOut = onSignOut,
            )
            Route.Settings -> SettingsScreen(
                email = email,
                modifier = screenModifier,
                onReadRules = onReadRules,
                onSignOut = onSignOut,
                onBack = { route = Route.Profile },
            )
        }
    }
}
