package com.digitaldope.support.ui

import com.digitaldope.support.i18n.tr

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

internal fun safetyRules(): List<String> = listOf(
    tr("Deel nooit je wachtwoord, pincode of codes uit je e-mail of SMS met iemand."),
    tr("Medewerkers van Digital Dope Advisors vragen nooit naar je wachtwoord of bankgegevens."),
    tr("Geef alleen schermtoegang aan iemand die je zelf hebt gebeld of gesproken."),
    tr("Als je schermdeling aanzet, ziet de andere persoon alles wat op je scherm staat."),
    tr("Je kunt de schermdeling op elk moment stoppen. Doe dat meteen als iets niet klopt."),
)

@Composable
fun SafetyScreen(onAccept: () -> Unit) {
    var understood by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(tr("Veiligheidsregels"), style = MaterialTheme.typography.headlineMedium)
        Text(
            tr("Lees deze regels voordat je de app gebruikt."),
            style = MaterialTheme.typography.bodyMedium,
        )
        safetyRules().forEach { rule ->
            Text("• $rule", style = MaterialTheme.typography.bodyLarge)
        }
        Row(
            modifier = Modifier.fillMaxWidth().clickable { understood = !understood },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = understood, onCheckedChange = { understood = it })
            Text(tr("Ik heb de veiligheidsregels gelezen en begrepen."))
        }
        Button(
            onClick = onAccept,
            enabled = understood,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(tr("Doorgaan"))
        }
    }
}
