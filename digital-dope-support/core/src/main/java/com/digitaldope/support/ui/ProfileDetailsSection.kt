package com.digitaldope.support.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.digitaldope.support.i18n.tr
import com.digitaldope.support.profile.ProfileDetails
import com.digitaldope.support.profile.ProfileRepository
import com.digitaldope.support.ui.components.DdaCard
import kotlinx.coroutines.launch

private val birthDatePattern = Regex("""\d{2}-\d{2}-\d{4}""")

/** Form with the personal details. Saving needs a birth date as dd-mm-yyyy and an e-mail address with an @. */
@Composable
fun ProfileDetailsCard(details: ProfileDetails, loginEmail: String, onSaved: () -> Unit) {
    val scope = rememberCoroutineScope()
    var firstName by remember { mutableStateOf(details.firstName) }
    var lastName by remember { mutableStateOf(details.lastName) }
    var birthDate by remember { mutableStateOf(details.birthDate) }
    var address by remember { mutableStateOf(details.address) }
    var whatsapp by remember { mutableStateOf(details.whatsapp) }
    var contactEmail by remember { mutableStateOf(details.contactEmail.ifBlank { loginEmail }) }
    var status by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    val birthOk = birthDate.isBlank() || birthDatePattern.matches(birthDate.trim())
    val emailOk = contactEmail.isBlank() || contactEmail.contains("@")

    DdaCard {
        Text(tr("Mijn gegevens"), style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = firstName,
                onValueChange = { firstName = it },
                label = { Text(tr("Voornaam")) },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = lastName,
                onValueChange = { lastName = it },
                label = { Text(tr("Achternaam")) },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
        }
        OutlinedTextField(
            value = birthDate,
            onValueChange = { birthDate = it },
            label = { Text(tr("Geboortedatum")) },
            placeholder = { Text(tr("dd-mm-jjjj")) },
            singleLine = true,
            isError = !birthOk,
            supportingText = { if (!birthOk) Text(tr("Gebruik dd-mm-jjjj.")) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = address,
            onValueChange = { address = it },
            label = { Text(tr("Adres")) },
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = whatsapp,
            onValueChange = { whatsapp = it },
            label = { Text(tr("WhatsApp-nummer")) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = contactEmail,
            onValueChange = { contactEmail = it },
            label = { Text(tr("E-mailadres")) },
            singleLine = true,
            isError = !emailOk,
            supportingText = { if (!emailOk) Text(tr("Vul een geldig e-mailadres in.")) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth(),
        )
        status?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Button(
            enabled = !busy && birthOk && emailOk,
            onClick = {
                busy = true
                status = null
                scope.launch {
                    val result = runCatching {
                        ProfileRepository.saveDetails(
                            ProfileDetails(firstName, lastName, birthDate, address, whatsapp, contactEmail),
                        )
                    }
                    failed = result.isFailure
                    status = if (result.isSuccess) tr("Gegevens opgeslagen.") else tr("Opslaan mislukt. Probeer het later opnieuw.")
                    busy = false
                    if (result.isSuccess) onSaved()
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(tr("Gegevens opslaan"))
        }
    }
}

