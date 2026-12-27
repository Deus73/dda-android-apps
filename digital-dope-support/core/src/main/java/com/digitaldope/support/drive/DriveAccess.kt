package com.digitaldope.support.drive

import com.digitaldope.support.i18n.tr

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private const val DRIVE_SCOPE = "https://www.googleapis.com/auth/drive.file"

fun openGoogleAccountSettings(context: android.content.Context): Boolean {
    val intents = listOf(
        Intent(Settings.ACTION_ADD_ACCOUNT).putExtra(Settings.EXTRA_ACCOUNT_TYPES, arrayOf("com.google")),
        Intent(Settings.ACTION_SYNC_SETTINGS),
        Intent(Settings.ACTION_SETTINGS),
    )
    for (intent in intents) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
            return true
        } catch (_: ActivityNotFoundException) {
        } catch (_: SecurityException) {
        } catch (_: Exception) {
        }
    }
    return false
}

private fun isNoGoogleAccountError(e: Exception): Boolean {
    val msg = e.message.orEmpty()
    val name = e.javaClass.simpleName.orEmpty()
    return msg.contains("SIGN_IN_REQUIRED", true) ||
        msg.contains("NO_ACCOUNT", true) ||
        msg.contains("no account", true) ||
        (msg.contains("account", true) && msg.contains("not found", true)) ||
        name.contains("SignInRequired", true)
}

/** Gives the caller an access token for Google Drive, asking the user for consent when needed. */
class DriveAccess internal constructor(private val run: (suspend (String) -> Unit) -> Unit) {
    fun withToken(action: suspend (String) -> Unit) = run(action)
}

/**
 * Consent is only asked for the drive.file scope: the app sees only the files it creates.
 * [onError] receives a Dutch message; [onCanceled] runs when the user declines consent.
 * [onNeedsAccount] is called when no Google account is available; call retry() after the user logs in.
 */
@Composable
fun rememberDriveAccess(
    onError: (String) -> Unit,
    onCanceled: () -> Unit,
    onNeedsAccount: ((retry: () -> Unit) -> Unit)? = null,
): DriveAccess {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var afterConsent by remember { mutableStateOf<(suspend (String) -> Unit)?>(null) }

    val consentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val action = afterConsent
        afterConsent = null
        val data = result.data
        if (result.resultCode != Activity.RESULT_OK || data == null || action == null) {
            onCanceled()
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            try {
                val token = Identity.getAuthorizationClient(context)
                    .getAuthorizationResultFromIntent(data).accessToken
                    ?: throw IllegalStateException("geen token")
                action(token)
            } catch (e: Exception) {
                if (isNoGoogleAccountError(e) && onNeedsAccount != null) {
                    onNeedsAccount { scope.launch { runCatching { action(Identity.getAuthorizationClient(context).authorize(
                        AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(DRIVE_SCOPE))).build()
                    ).await().accessToken ?: throw IllegalStateException("geen token")) }.onFailure { err -> onError(tr("Actie mislukt") + ": " + (err.message ?: tr("onbekende fout"))) }.onSuccess { } } }
                } else {
                    onError(tr("Actie mislukt") + ": " + (e.message ?: tr("onbekende fout")))
                }
            }
        }
    }

    fun runAction(action: suspend (String) -> Unit) {
        scope.launch {
            try {
                val request = AuthorizationRequest.builder()
                    .setRequestedScopes(listOf(Scope(DRIVE_SCOPE)))
                    .build()
                val result = Identity.getAuthorizationClient(context).authorize(request).await()
                val pending = result.pendingIntent
                if (result.hasResolution() && pending != null) {
                    afterConsent = action
                    consentLauncher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
                    return@launch
                }
                val token = result.accessToken ?: throw IllegalStateException("geen token")
                action(token)
            } catch (e: Exception) {
                if (isNoGoogleAccountError(e) && onNeedsAccount != null) {
                    onNeedsAccount { runAction(action) }
                } else if (isNoGoogleAccountError(e)) {
                    onError(tr("Geen Google-account gevonden op dit apparaat. Log in met een Google-account en probeer opnieuw."))
                } else {
                    val msg = e.message.orEmpty()
                    val hint = when {
                        msg.contains("NETWORK_ERROR", true) || msg.contains("network", true) ->
                            tr("Controleer de internetverbinding en probeer opnieuw.")
                        else -> (e.message ?: tr("onbekende fout"))
                    }
                    onError(tr("Google-toestemming voor Drive mislukt") + ": " + hint)
                }
            }
        }
    }

    return DriveAccess { action -> runAction(action) }
}
