package com.digitaldope.support.loaneradmin

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.digitaldope.support.auth.AuthRepository
import com.digitaldope.support.tickets.TicketsRepository
import com.digitaldope.support.ui.LoginScreen
import com.digitaldope.support.ui.components.DdaLogo
import com.digitaldope.support.ui.theme.DdaTheme
import com.google.firebase.auth.FirebaseUser

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            DdaTheme(darkTheme = true) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    LoanerAdminApp()
                }
            }
        }
    }
}

@Composable
private fun LoanerAdminApp() {
    var user by remember { mutableStateOf<FirebaseUser?>(AuthRepository.currentUser()) }
    var isStaff by remember { mutableStateOf<Boolean?>(null) }
    var logoutStep by remember { mutableStateOf(0) } // 0=none,1=confirm,2=double confirm

    DisposableEffect(Unit) {
        val listener = AuthRepository.addAuthListener { user = it }
        onDispose { AuthRepository.removeAuthListener(listener) }
    }
    LaunchedEffect(user?.uid) {
        isStaff = null
        if (user != null) isStaff = runCatching { TicketsRepository.isSupport() }.getOrDefault(false)
    }

    when {
        user == null -> LoginScreen(
            title = "DDA Loaner Admin",
            badge = "ALLEEN SUPPORT ADMINS",
            hint = "Log in met een support-admin account.",
        )
        isStaff == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        isStaff == false -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(24.dp)) {
                DdaLogo()
                Text("Geen toegang", style = MaterialTheme.typography.headlineMedium)
                Text("Alleen support admins kunnen deze app gebruiken.")
                Button(onClick = { AuthRepository.signOut() }) { Text("Uitloggen") }
            }
        }
        else -> Scaffold(
            topBar = {
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("DDA Loaner Admin", style = MaterialTheme.typography.titleLarge)
                        Text(user?.email.orEmpty(), style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedButton(onClick = { logoutStep = 1 }) { Text("Uitloggen") }
                }
            }
        ) { padding ->
            Box(Modifier.padding(padding)) {
                LoanerAdminScreen(modifier = Modifier.fillMaxSize())
            }
        }
    }

    if (logoutStep == 1) {
        AlertDialog(
            onDismissRequest = { logoutStep = 0 },
            title = { Text("Uitloggen?") },
            text = { Text("Weet je zeker dat je wilt uitloggen?") },
            confirmButton = { Button(onClick = { logoutStep = 2 }) { Text("Ja, doorgaan") } },
            dismissButton = { TextButton(onClick = { logoutStep = 0 }) { Text("Annuleren") } }
        )
    }
    if (logoutStep == 2) {
        AlertDialog(
            onDismissRequest = { logoutStep = 0 },
            title = { Text("Extra bevestiging") },
            text = { Text("Tweede bevestiging: echt uitloggen uit DDA Loaner Admin?") },
            confirmButton = { Button(onClick = { logoutStep = 0; AuthRepository.signOut() }) { Text("Ja, echt uitloggen") } },
            dismissButton = { TextButton(onClick = { logoutStep = 0 }) { Text("Annuleren") } }
        )
    }
}
