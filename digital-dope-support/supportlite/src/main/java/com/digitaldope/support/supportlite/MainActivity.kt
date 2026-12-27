package com.digitaldope.support.supportlite

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.digitaldope.support.auth.AuthRepository
import com.digitaldope.support.litechat.LITE_ROOM_ID
import com.digitaldope.support.litechat.LITE_SENDER_SUPPORT
import com.digitaldope.support.litechat.LiteChatRepository
import com.digitaldope.support.litechat.LiteChatNotificationService
import com.digitaldope.support.litechat.LiteChatScreen
import com.digitaldope.support.tickets.TicketsRepository
import com.digitaldope.support.ui.LoginScreen
import com.digitaldope.support.ui.UpdateSection
import com.digitaldope.support.update.AppVersion
import com.google.firebase.auth.FirebaseUser

class MainActivity : ComponentActivity() {
    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize(), color = Color(0xFF0F1418)) {
                    SupportLiteApp()
                }
            }
        }
    }
}

@Composable
private fun SupportLiteApp() {
    var user by remember { mutableStateOf<FirebaseUser?>(AuthRepository.currentUser()) }
    var isStaff by remember { mutableStateOf<Boolean?>(null) }
    val key = remember { LiteChatRepository.deriveKey("1973", LITE_ROOM_ID) }
    var confirmSignOut by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener = AuthRepository.addAuthListener { user = it }
        onDispose { AuthRepository.removeAuthListener(listener) }
    }
    LaunchedEffect(user?.uid) {
        isStaff = null
        if (user != null) isStaff = runCatching { TicketsRepository.isSupport() }.getOrDefault(false)
    }

    when {
        user == null -> Column(Modifier.fillMaxSize().background(Color(0xFF0F1418))) {
            Box(Modifier.weight(1f)) {
                LoginScreen(
                    title = "Support Lite inloggen",
                    badge = "DDA SUPPORT LITE",
                    hint = "Log in met je supportaccount om 1-op-1 gesprekken veilig te openen.",
                )
            }
            Box(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                UpdateSection(AppVersion("supportLite", BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME))
            }
        }
        isStaff == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = Color(0xFF7CC89A))
                Spacer(Modifier.height(12.dp))
                Text("Toegang controleren…", color = Color(0xFFAAB6AF), style = MaterialTheme.typography.bodyMedium)
            }
        }
        isStaff == false -> Column(
            Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.Start,
        ) {
            Text("DIGITAL DOPE ADVISORS", color = Color(0xFF8EA39A), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            Text("Geen toegang", style = MaterialTheme.typography.headlineMedium, color = Color(0xFFF4F6F4), fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Text(
                "Dit account heeft geen supportrechten. Log in met een geautoriseerd supportaccount.",
                color = Color(0xFFAAB6AF),
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = { confirmSignOut = true },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color(0xFF2F7A57), contentColor = Color.White)
            ) { Text("Uitloggen", fontWeight = FontWeight.SemiBold) }
            Spacer(Modifier.height(20.dp))
            UpdateSection(AppVersion("supportLite", BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME))
        }
        else -> Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                val ctx = androidx.compose.ui.platform.LocalContext.current
                LaunchedEffect(Unit) { LiteChatNotificationService.start(ctx, LITE_ROOM_ID, LITE_SENDER_SUPPORT, "Support Lite") }
                LiteChatScreen(
                    roomId = LITE_ROOM_ID,
                    key = key,
                    mySender = LITE_SENDER_SUPPORT,
                    title = "Support Lite",
                    subtitle = "Beveiligd met E2E-versleuteling",
                )
            }
            androidx.compose.material3.OutlinedButton(
                onClick = { confirmSignOut = true },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp).height(48.dp),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
            ) { Text("Uitloggen") }
        }
    }
    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text("Uitloggen?") },
            text = { Text("Weet je zeker dat je wilt uitloggen?") },
            confirmButton = { TextButton(onClick = { confirmSignOut = false; AuthRepository.signOut() }) { Text("Uitloggen") } },
            dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text("Annuleren") } }
        )
    }
}
