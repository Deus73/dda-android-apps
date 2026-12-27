package com.digitaldope.support.loaner

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Base64
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.digitaldope.support.ui.theme.DdaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

class LoanerLockActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val km = getSystemService(KeyguardManager::class.java)
            km?.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        tryStartLockTask()
        val autoPhoto = intent?.getBooleanExtra("capturePhoto", false) == true
        val autoVideo = intent?.getBooleanExtra("captureVideo", false) == true
        setContent {
            DdaTheme(darkTheme = true) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    LoanerLockScreen(onUnlock = { finishLock() }, autoPhoto = autoPhoto, autoVideo = autoVideo)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (!LoanerStore.isLocked(this) && !LoanerStore.isEnabled(this)) {
            finishLock()
        } else {
            tryStartLockTask()
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (LoanerStore.isLocked(this)) {
            // Best effort: bring lock screen back.
            LoanerLockActivity.show(this)
        }
    }

    private fun tryStartLockTask() {
        runCatching {
            val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as android.app.admin.DevicePolicyManager
            val comp = LoanerAdminReceiver.componentName(this)
            if (dpm.isDeviceOwnerApp(packageName) || dpm.isLockTaskPermitted(packageName)) {
                startLockTask()
            } else if (dpm.isAdminActive(comp)) {
                // not full lock task, but admin active
            }
        }
    }

    private fun finishLock() {
        runCatching { stopLockTask() }
        finish()
    }

    @Deprecated("Back disabled while locked")
    override fun onBackPressed() {
        if (!LoanerStore.isLocked(this)) super.onBackPressed()
    }

    companion object {
        fun show(context: Context) {
            val i = Intent(context, LoanerLockActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            context.startActivity(i)
        }
    }
}

@Composable
private fun LoanerLockScreen(onUnlock: () -> Unit, autoPhoto: Boolean = false, autoVideo: Boolean = false) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cfg by remember { mutableStateOf(LoanerStore.get(context)) }
    var showPin by remember { mutableStateOf(false) }
    var pin by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }
    var photoStatus by remember { mutableStateOf<String?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap: Bitmap? ->
        if (bitmap == null) { photoStatus = "Foto geannuleerd."; return@rememberLauncherForActivityResult }
        scope.launch {
            photoStatus = "Foto uploaden..."
            val ok = runCatching {
                val out = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, 70, out)
                val bytes = out.toByteArray()
                val b64 = withContext(Dispatchers.Default) { Base64.encodeToString(bytes, Base64.NO_WRAP) }
                val uid = LoanerRepository.currentUid() ?: error("Geen gebruiker ingelogd")
                LoanerRepository.uploadPhoto(uid, b64, bitmap.width, bitmap.height)
            }.isSuccess
            photoStatus = if (ok) "Foto verzonden naar support." else "Foto upload mislukt."
        }
    }

    val videoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (uri == null) { photoStatus = "Video geannuleerd."; return@rememberLauncherForActivityResult }
        scope.launch {
            photoStatus = "Video uploaden..."
            val ok = runCatching {
                val uid = LoanerRepository.currentUid() ?: error("Geen gebruiker ingelogd")
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("Video leeg")
                val b64 = withContext(Dispatchers.Default) { Base64.encodeToString(bytes, Base64.NO_WRAP) }
                val chunkSize = 200_000
                val total = (b64.length + chunkSize - 1) / chunkSize
                val videoId = "v${System.currentTimeMillis()}"
                for (i in 0 until total) {
                    val part = b64.substring(i * chunkSize, minOf(b64.length, (i + 1) * chunkSize))
                    LoanerRepository.uploadVideoChunk(uid, videoId, i, total, part)
                }
                LoanerRepository.finalizeVideo(uid, videoId, total, bytes.size)
            }.isSuccess
            photoStatus = if (ok) "Video verzonden naar support." else "Video upload mislukt."
        }
    }

    fun launchVideo() {
        val intent = Intent(android.provider.MediaStore.ACTION_VIDEO_CAPTURE).apply {
            putExtra(android.provider.MediaStore.EXTRA_DURATION_LIMIT, 15)
            putExtra(android.provider.MediaStore.EXTRA_VIDEO_QUALITY, 0)
        }
        videoLauncher.launch(intent)
    }

    LaunchedEffect(autoPhoto, autoVideo) {
        if (autoPhoto) runCatching { cameraLauncher.launch() }
        if (autoVideo) runCatching { launchVideo() }
    }

    LaunchedEffect(Unit) {
        while (true) {
            cfg = LoanerStore.get(context)
            if (!cfg.locked) { onUnlock(); return@LaunchedEffect }
            delay(1500)
        }
    }

    BackHandler(enabled = cfg.locked) { /* blocked */ }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF101418))
            .padding(24.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(24.dp))
        Text("🔒", style = MaterialTheme.typography.displaySmall)
        Text(
            "Leentoestel beveiligd",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.Center
        )
        Text(
            cfg.message.ifBlank { "Dit toestel is eigendom van de beheerder." },
            style = MaterialTheme.typography.bodyLarge,
            color = Color(0xFFD7E3F0),
            textAlign = TextAlign.Center
        )
        if (cfg.ownerContact.isNotBlank()) {
            Text(
                "Contact eigenaar: ${cfg.ownerContact}",
                style = MaterialTheme.typography.titleMedium,
                color = Color(0xFF9FD3FF),
                textAlign = TextAlign.Center
            )
            OutlinedButton(onClick = { dial(context, cfg.ownerContact) }) {
                Text("Bel eigenaar")
            }
        }

        Spacer(Modifier.height(8.dp))
        Text("Noodnummers", style = MaterialTheme.typography.titleMedium, color = Color.White)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            LoanerDefaults.EMERGENCY_NUMBERS.take(3).forEach { (number, label) ->
                Button(
                    onClick = { dial(context, number) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB3261E))
                ) { Text(number) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            LoanerDefaults.EMERGENCY_NUMBERS.drop(3).forEach { (number, _) ->
                OutlinedButton(onClick = { dial(context, number) }, modifier = Modifier.weight(1f)) {
                    Text(number)
                }
            }
        }
        Text(
            "Noodnummers blijven altijd beschikbaar.",
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFFB8C7D8),
            textAlign = TextAlign.Center
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { runCatching { cameraLauncher.launch() } }) { Text("Maak foto") }
            OutlinedButton(onClick = { runCatching { launchVideo() } }) { Text("Maak video (15s)") }
        }
        photoStatus?.let { Text(it, color = Color(0xFFD7E3F0), style = MaterialTheme.typography.bodySmall) }

        Spacer(Modifier.height(16.dp))
        if (!showPin) {
            OutlinedButton(onClick = { showPin = true }) { Text("Beheerder ontgrendelen") }
        } else {
            OutlinedTextField(
                value = pin,
                onValueChange = { pin = it; pinError = null },
                label = { Text("Beheerder-pincode") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            pinError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    val ok = LoanerSecurity.verifyPin(context, pin)
                    if (ok) {
                        LoanerStore.setLocked(context, false)
                        onUnlock()
                    } else {
                        pinError = "Onjuiste pincode."
                    }
                }) { Text("Ontgrendelen") }
                OutlinedButton(onClick = { showPin = false; pin = ""; pinError = null }) { Text("Annuleren") }
            }
        }
    }
}

private fun dial(context: Context, number: String) {
    val clean = number.filter { it.isDigit() || it == '+' }
    if (clean.isBlank()) return
    // Allow emergency numbers; for others use DIAL.
    val action = if (clean in LoanerDefaults.EMERGENCY_SET) Intent.ACTION_DIAL else Intent.ACTION_DIAL
    val intent = Intent(action, Uri.parse("tel:$clean")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}
