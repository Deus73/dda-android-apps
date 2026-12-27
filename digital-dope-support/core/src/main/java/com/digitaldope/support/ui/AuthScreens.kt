package com.digitaldope.support.ui

import com.digitaldope.support.ui.components.PasteAction
import com.digitaldope.support.i18n.tr
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.digitaldope.support.auth.AuthRepository
import com.digitaldope.support.ui.theme.accentColor
import com.digitaldope.support.ui.components.DdaCard
import kotlinx.coroutines.launch

private const val MIN_PASSWORD_LENGTH = 8

@Composable
fun LoginScreen(
    onRegister: (() -> Unit)? = null,
    title: String = tr("Inloggen"),
    badge: String? = null,
    hint: String? = null,
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            com.digitaldope.support.ui.components.DdaLogo(Modifier.height(52.dp))
            badge?.let { com.digitaldope.support.ui.components.StatusChip(it, accentColor) }
            Spacer(Modifier.height(4.dp))
            Text(title, style = MaterialTheme.typography.headlineMedium)
            hint?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        DdaCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                EmailField(email) { email = it }
                PasswordField(password) { password = it }
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Button(
                    onClick = {
                        busy = true
                        error = null
                        scope.launch {
                            try {
                                AuthRepository.signIn(email, password)
                            } catch (e: Exception) {
                                error = tr("Inloggen mislukt. Controleer je e-mailadres en wachtwoord.")
                            } finally {
                                busy = false
                            }
                        }
                    },
                    enabled = !busy && email.isNotBlank() && password.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    if (busy) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary) else Text(tr("Inloggen"), fontWeight = FontWeight.SemiBold)
                }
            }
        }

        if (onRegister != null) {
            OutlinedButton(onClick = onRegister, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Text(tr("Account aanmaken met uitnodigingscode"))
            }
        }
    }
}

@Composable
fun RegisterScreen(
    busy: Boolean,
    error: String?,
    onBack: () -> Unit,
    onRegister: (email: String, password: String, inviteCode: String) -> Unit,
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var inviteCode by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            com.digitaldope.support.ui.components.DdaLogo(Modifier.height(52.dp))
            Spacer(Modifier.height(4.dp))
            Text(tr("Account aanmaken"), style = MaterialTheme.typography.headlineMedium)
            Text(
                tr("Je hebt een uitnodigingscode nodig. Elke code kan maar één keer gebruikt worden."),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        DdaCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = inviteCode,
                    onValueChange = { inviteCode = it },
                    label = { Text(tr("Uitnodigingscode")) },
                    singleLine = true,
                    trailingIcon = { PasteAction { inviteCode = it } },
                    modifier = Modifier.fillMaxWidth(),
                )
                EmailField(email) { email = it }
                PasswordField(password) { password = it }
                Text(
                    "Wachtwoord: minimaal $MIN_PASSWORD_LENGTH tekens.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                Button(
                    onClick = { onRegister(email, password, inviteCode) },
                    enabled = !busy && inviteCode.isNotBlank() && email.isNotBlank() && password.length >= MIN_PASSWORD_LENGTH,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    if (busy) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary) else Text(tr("Account aanmaken"), fontWeight = FontWeight.SemiBold)
                }
            }
        }

        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().height(48.dp)) {
            Text(tr("Terug naar inloggen"))
        }
    }
}

@Composable
private fun EmailField(value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(tr("E-mailadres")) },
        singleLine = true,
        trailingIcon = { PasteAction(onChange) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun PasswordField(value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(tr("Wachtwoord")) },
        singleLine = true,
        trailingIcon = { PasteAction(onChange) },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
}
