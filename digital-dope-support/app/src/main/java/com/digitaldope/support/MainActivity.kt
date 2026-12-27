package com.digitaldope.support

import com.digitaldope.support.ui.isTelevision

import com.digitaldope.support.i18n.tr
import com.digitaldope.support.i18n.trf

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import android.widget.Toast
import com.digitaldope.support.auth.AuthRepository
import com.digitaldope.support.calls.HostService
import com.digitaldope.support.safety.SafetyPrefs
import com.digitaldope.support.tvremote.TvRemote
import com.digitaldope.support.ui.AppShell
import com.digitaldope.support.ui.LoginScreen
import com.digitaldope.support.ui.RegisterScreen
import com.digitaldope.support.ui.SafetyScreen
import com.digitaldope.support.ui.theme.DdaTheme
import com.digitaldope.support.ui.theme.ThemeMode
import com.digitaldope.support.ui.theme.ThemePrefs
import com.digitaldope.support.ui.theme.systemDark
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val sharedCatalogUriState = mutableStateOf<Uri?>(null)
    private val pendingTvPairUriState = mutableStateOf<Uri?>(null)

    private fun extractSharedCatalogUri(intent: Intent?): Uri? {
        if (intent?.action != Intent.ACTION_SEND) return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
    }

    private fun extractTvPairUri(intent: Intent?): Uri? {
        if (intent?.action != Intent.ACTION_VIEW) return null
        val data = intent.data ?: return null
        return if (data.scheme == "dda-tv" && data.host == "pair") data else null
    }

    private fun handleIncomingIntent(intent: Intent?) {
        extractSharedCatalogUri(intent)?.let { sharedCatalogUriState.value = it }
        extractTvPairUri(intent)?.let { pendingTvPairUriState.value = it }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        if (com.digitaldope.support.loaner.LoanerStore.isEnabled(this)) {
            com.digitaldope.support.loaner.LoanerService.start(this)
            if (com.digitaldope.support.loaner.LoanerStore.isLocked(this)) {
                com.digitaldope.support.loaner.LoanerLockActivity.show(this)
            }
        }
        handleIncomingIntent(intent)
        setContent {
            var themeMode by remember { mutableStateOf(ThemePrefs.get(this@MainActivity)) }
            val dark = when (themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> systemDark() || isSystemInDarkTheme()
            }
            val pendingCatalogAddUri by sharedCatalogUriState
            val pendingTvPairUri by pendingTvPairUriState
            DdaTheme(darkTheme = dark) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    SupportApp(
                        themeMode = themeMode,
                        onThemeMode = {
                            themeMode = it
                            ThemePrefs.set(this@MainActivity, it)
                        },
                        pendingCatalogAddUri = pendingCatalogAddUri,
                        onPendingCatalogAddConsumed = { sharedCatalogUriState.value = null },
                        pendingTvPairUri = pendingTvPairUri,
                        onPendingTvPairConsumed = { pendingTvPairUriState.value = null },
                    )
                }
            }
        }
    }
}

@Composable
private fun SupportApp(
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
    pendingCatalogAddUri: Uri?,
    onPendingCatalogAddConsumed: () -> Unit,
    pendingTvPairUri: Uri?,
    onPendingTvPairConsumed: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var user by remember { mutableStateOf<FirebaseUser?>(AuthRepository.currentUser()) }
    var registering by remember { mutableStateOf(false) }
    var registerBusy by remember { mutableStateOf(false) }
    var registerError by remember { mutableStateOf<String?>(null) }
    var rulesAccepted by remember { mutableStateOf(SafetyPrefs.rulesAccepted(context)) }

    DisposableEffect(Unit) {
        val listener = AuthRepository.addAuthListener { user = it }
        onDispose { AuthRepository.removeAuthListener(listener) }
    }

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) HostService.start(context)
    }
    LaunchedEffect(user != null && rulesAccepted) {
        if (user != null && rulesAccepted) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (HostService.isEnabled(context) && !isTelevision(context)) HostService.start(context)
        }
    }

    LaunchedEffect(pendingTvPairUri, user?.uid, rulesAccepted) {
        val uri = pendingTvPairUri ?: return@LaunchedEffect
        if (user == null || !rulesAccepted) return@LaunchedEffect
        val info = TvRemote.parsePairUri(uri)
        if (info == null) {
            Toast.makeText(context, tr("Ongeldige TV-koppellink."), Toast.LENGTH_LONG).show()
            onPendingTvPairConsumed()
            return@LaunchedEffect
        }
        Toast.makeText(context, tr("Koppelen met Android TV…"), Toast.LENGTH_SHORT).show()
        val result = withContext(Dispatchers.IO) { runCatching { TvRemote.pair(context, info) } }
        result.onSuccess { session ->
            Toast.makeText(context, trf("Gekoppeld met %s. Je kunt nu apps naar deze TV sturen.", session.name), Toast.LENGTH_LONG).show()
        }.onFailure { e ->
            Toast.makeText(context, e.message ?: tr("Koppelen met Android TV mislukt."), Toast.LENGTH_LONG).show()
        }
        onPendingTvPairConsumed()
    }

    BackHandler(enabled = registering && user == null && !registerBusy) {
        registering = false
        registerError = null
    }

    // The registration screen stays up while the invite is checked. Creating the
    // account already signs the user in, and that must not skip the check.
    when {
        registering && (user == null || registerBusy) -> RegisterScreen(
            busy = registerBusy,
            error = registerError,
            onBack = {
                registering = false
                registerError = null
            },
            onRegister = { email, password, inviteCode ->
                registerBusy = true
                registerError = null
                scope.launch {
                    try {
                        AuthRepository.register(email, password, inviteCode)
                        registering = false
                    } catch (e: Exception) {
                        registerError = tr("Registreren mislukt. Controleer je gegevens en uitnodigingscode.")
                    } finally {
                        registerBusy = false
                    }
                }
            },
        )
        user == null -> LoginScreen(onRegister = { registering = true })
        !rulesAccepted -> SafetyScreen(onAccept = {
            SafetyPrefs.acceptRules(context)
            rulesAccepted = true
        })
        else -> AppShell(
            email = user?.email.orEmpty(),
            themeMode = themeMode,
            onThemeMode = onThemeMode,
            onSignOut = { AuthRepository.signOut() },
            onReadRules = { rulesAccepted = false },
            pendingCatalogAddUri = pendingCatalogAddUri,
            onPendingCatalogAddConsumed = onPendingCatalogAddConsumed,
        )
    }
}
