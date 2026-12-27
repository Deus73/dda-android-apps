package com.digitaldope.support.askformelite

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.digitaldope.support.litechat.LITE_ROOM_ID
import com.digitaldope.support.litechat.LITE_SENDER_ASK_FOR_ME
import com.digitaldope.support.litechat.LiteChatRepository
import com.digitaldope.support.litechat.LiteChatNotificationService
import com.digitaldope.support.litechat.LiteChatScreen
import com.digitaldope.support.ui.UpdateSection
import com.digitaldope.support.update.AppVersion
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize(), color = Color(0xFF0B1016)) {
                    AskForMeLiteApp()
                }
            }
        }
    }
}

@Composable
private fun AskForMeLiteApp() {
    val scope = rememberCoroutineScope()
    var unlocked by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val key = remember(unlocked) {
        if (unlocked) LiteChatRepository.deriveKey("1973", LITE_ROOM_ID) else null
    }

    if (unlocked && key != null) {
        val ctx = androidx.compose.ui.platform.LocalContext.current
        LaunchedEffect(Unit) { LiteChatNotificationService.start(ctx, LITE_ROOM_ID, LITE_SENDER_ASK_FOR_ME, "Mecum Lite") }
        LiteChatScreen(
            roomId = LITE_ROOM_ID,
            key = key,
            mySender = LITE_SENDER_ASK_FOR_ME,
            title = "Mecum Lite",
            subtitle = "Beveiligd met E2E-versleuteling",
        )
    } else {
        Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0F1418))) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val fieldWidth = if (maxWidth < 420.dp) maxWidth * 0.9f else 380.dp
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 20.dp, vertical = 24.dp)
                        .width(fieldWidth),
                    horizontalAlignment = Alignment.Start,
                ) {
                    Text("DIGITAL DOPE ADVISORS", color = Color(0xFF8EA39A), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(10.dp))
                    Text("Mecum Lite", color = Color(0xFFF4F6F4), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Direct en privé contact. Berichten zijn beveiligd met end-to-end versleuteling.",
                        color = Color(0xFFAAB6AF),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(28.dp))
                    Text("Toegang", color = Color(0xFFDCE6E0), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it.take(16); error = null },
                        singleLine = true,
                        label = { Text("Wachtwoord") },
                        placeholder = { Text("Voer wachtwoord in") },
                        visualTransformation = PasswordVisualTransformation(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color(0xFFF4F6F4),
                            focusedBorderColor = Color(0xFF7CC89A),
                            unfocusedBorderColor = Color(0xFF4A5A52),
                            focusedContainerColor = Color(0xFF171D1B),
                            unfocusedContainerColor = Color(0xFF171D1B),
                            focusedLabelColor = Color(0xFF9FD8B4),
                            unfocusedLabelColor = Color(0xFF9AA7A0),
                            cursorColor = Color.White,
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(12.dp))
                    error?.let {
                        Text(
                            it,
                            color = Color(0xFFFFC9C2),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF3A1F1D), RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                    Button(
                        enabled = !busy && password.isNotBlank(),
                        onClick = {
                            if (password.trim() != "1973") {
                                error = "Onjuist wachtwoord. Controleer de code en probeer opnieuw."
                                return@Button
                            }
                            busy = true
                            error = null
                            scope.launch {
                                runCatching { LiteChatRepository.ensureAnonymousAuth() }
                                    .onSuccess { unlocked = true }
                                    .onFailure { e -> error = e.message ?: "Verbinden mislukt. Controleer je internet." }
                                busy = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF2F7A57),
                            contentColor = Color.White,
                            disabledContainerColor = Color(0xFF2A3430),
                            disabledContentColor = Color(0xFF8A9690)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    ) { Text(if (busy) "Verbinden…" else "Open chat", fontWeight = FontWeight.SemiBold) }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "Alleen voor gemachtigde gebruikers.",
                        color = Color(0xFF7F8B86),
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Column(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    UpdateSection(AppVersion("askForMeLite", BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME))
                }
            }
        }
    }
}
