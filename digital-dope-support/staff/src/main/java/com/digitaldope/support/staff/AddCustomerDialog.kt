package com.digitaldope.support.staff

import android.content.Intent
import android.util.Patterns
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun AddCustomerDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var created by remember { mutableStateOf<CreatedCustomer?>(null) }
    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        title = { Text(if (created == null) "Gebruiker toevoegen" else "Gebruiker aangemaakt") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val result = created
                if (result == null) {
                    Text("Vul het e-mailadres in. De klant krijgt een e-mail om zelf een wachtwoord te kiezen.")
                    OutlinedTextField(name, { name = it.take(100) }, enabled = !busy, label = { Text("Naam (optioneel)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(email, { email = it.take(254) }, enabled = !busy, label = { Text("E-mailadres") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth())
                } else {
                    Text(result.email)
                    Text("Deelcode: ${result.shareCode}")
                    Text(if (result.emailSent) "De wachtwoordmail is verstuurd. Laat de klant ook de spammap controleren."
                        else "Het account is aangemaakt, maar de wachtwoordmail kon niet worden verstuurd. Probeer de mail opnieuw te sturen.")
                    OutlinedButton(enabled = !busy, onClick = {
                        busy = true; error = null
                        scope.launch {
                            try { CustomerAccounts.resend(result.email); created = result.copy(emailSent = true) }
                            catch (e: CancellationException) { throw e }
                            catch (_: Exception) { error = "Mail versturen mislukt. Probeer later opnieuw." }
                            finally { busy = false }
                        }
                    }) { Text("Wachtwoordmail opnieuw sturen") }
                    OutlinedButton(onClick = {
                        val text = "Je account voor ASK HELP DDA is aangemaakt: ${result.email}. Kies je wachtwoord via de e-mail en log daarna in. Download de klant-app: https://github.com/Deus73/digital-dope-support-downloads/releases/latest"
                        try { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text)
                        }, "Inloguitleg delen")) }
                        catch (_: Exception) { error = "Geen app beschikbaar om te delen." }
                    }) { Text("Inloguitleg delen") }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { Text(it) }
            }
        },
        confirmButton = {
            if (created != null) TextButton(enabled = !busy, onClick = onClose) { Text("Gereed") }
            else Button(enabled = !busy && Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches(), onClick = {
                busy = true; error = null
                scope.launch {
                    try { created = CustomerAccounts.create(context, name, email) }
                    catch (e: CancellationException) { throw e }
                    catch (_: FirebaseAuthUserCollisionException) { error = "Dit e-mailadres heeft al een account. Zoek de gebruiker in de lijst." }
                    catch (_: Exception) { error = "Gebruiker toevoegen mislukt. Controleer het e-mailadres en je verbinding." }
                    finally { busy = false }
                }
            }) { Text("Gebruiker aanmaken") }
        },
        dismissButton = { if (created == null) TextButton(enabled = !busy, onClick = onClose) { Text("Annuleren") } },
    )
}
