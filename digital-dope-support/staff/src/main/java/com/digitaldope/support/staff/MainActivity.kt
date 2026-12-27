package com.digitaldope.support.staff

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.digitaldope.support.auth.AuthRepository
import com.digitaldope.support.diagnostics.CrashReporter
import com.digitaldope.support.safety.SafetyPrefs
import com.digitaldope.support.tickets.TicketsRepository
import com.digitaldope.support.tvremote.TvRemote
import com.digitaldope.support.ui.LoginScreen
import com.digitaldope.support.ui.SafetyScreen
import com.digitaldope.support.ui.components.DdaLogo
import com.digitaldope.support.ui.theme.DdaTheme
import com.digitaldope.support.ui.theme.ThemeMode
import com.digitaldope.support.ui.theme.ThemePrefs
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
        CrashReporter.install(this, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE, packageName)
        handleIncomingIntent(intent)
        setContent {
            var themeMode by remember { mutableStateOf(ThemePrefs.get(this@MainActivity)) }
            val dark = when (themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            val pendingCatalogAddUri by sharedCatalogUriState
            val pendingTvPairUri by pendingTvPairUriState
            DdaTheme(darkTheme = dark) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    StaffApp(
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

/** Sign-in gate: only accounts marked as support staff get past it. */
@Composable
private fun StaffApp(
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
    pendingCatalogAddUri: Uri?,
    onPendingCatalogAddConsumed: () -> Unit,
    pendingTvPairUri: Uri?,
    onPendingTvPairConsumed: () -> Unit,
) {
    val context = LocalContext.current
    var user by remember { mutableStateOf<FirebaseUser?>(AuthRepository.currentUser()) }
    var rulesAccepted by remember { mutableStateOf(SafetyPrefs.rulesAccepted(context)) }
    var isStaff by remember { mutableStateOf<Boolean?>(null) }

    DisposableEffect(Unit) {
        val listener = AuthRepository.addAuthListener { user = it }
        onDispose { AuthRepository.removeAuthListener(listener) }
    }
    LaunchedEffect(user?.uid) {
        isStaff = null
        if (user != null) isStaff = runCatching { TicketsRepository.isSupport() }.getOrDefault(false)
    }

    LaunchedEffect(pendingTvPairUri, user?.uid, isStaff, rulesAccepted) {
        val uri = pendingTvPairUri ?: return@LaunchedEffect
        if (user == null || isStaff != true || !rulesAccepted) return@LaunchedEffect
        val info = TvRemote.parsePairUri(uri)
        if (info == null) {
            Toast.makeText(context, "Ongeldige TV-koppellink.", Toast.LENGTH_LONG).show()
            onPendingTvPairConsumed()
            return@LaunchedEffect
        }
        Toast.makeText(context, "Koppelen met Android TV…", Toast.LENGTH_SHORT).show()
        val result = withContext(Dispatchers.IO) { runCatching { TvRemote.pair(context, info) } }
        result.onSuccess { session ->
            Toast.makeText(context, "Gekoppeld met ${'$'}{session.name}. Je kunt nu apps naar deze TV sturen.", Toast.LENGTH_LONG).show()
        }.onFailure { e ->
            Toast.makeText(context, e.message ?: "Koppelen met Android TV mislukt.", Toast.LENGTH_LONG).show()
        }
        onPendingTvPairConsumed()
    }

    when {
        user == null -> LoginScreen(
            title = "Support inloggen",
            badge = "MEDEWERKERS",
            hint = "Alleen voor supportmedewerkers. Heb je geen account? Vraag de beheerder.",
        )
        isStaff == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        isStaff == false -> NoAccessScreen(onSignOut = { AuthRepository.signOut() })
        !rulesAccepted -> SafetyScreen(onAccept = {
            SafetyPrefs.acceptRules(context)
            rulesAccepted = true
        })
        else -> StaffShell(
            email = user?.email.orEmpty(),
            themeMode = themeMode,
            onThemeMode = onThemeMode,
            onSignOut = { AuthRepository.signOut() },
            pendingCatalogAddUri = pendingCatalogAddUri,
            onPendingCatalogAddConsumed = onPendingCatalogAddConsumed,
        )
    }
}

@Composable
private fun NoAccessScreen(onSignOut: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        DdaLogo(Modifier.height(56.dp))
        Text(
            "Geen toegang",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(top = 24.dp),
        )
        Text(
            "Dit account is nog geen supportmedewerker. Vraag de beheerder om toegang.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 12.dp),
        )
        Button(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) { Text("Uitloggen") }
    }
}
