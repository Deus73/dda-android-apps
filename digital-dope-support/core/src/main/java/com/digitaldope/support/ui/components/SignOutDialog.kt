package com.digitaldope.support.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.digitaldope.support.i18n.tr

/** Asks twice before signing out, so an accidental tap does not log the user out. */
@Composable
fun SignOutDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    var secondStep by remember { mutableStateOf(false) }
    if (!secondStep) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(tr("Uitloggen?")) },
            text = { Text(tr("Je moet daarna opnieuw inloggen.")) },
            confirmButton = { Button(onClick = { secondStep = true }) { Text(tr("Doorgaan")) } },
            dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Annuleren")) } },
        )
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(tr("Weet je het zeker?")) },
            text = { Text(tr("Je wordt nu uitgelogd. Je gesprekken en notities blijven bewaard.")) },
            confirmButton = {
                Button(
                    onClick = onConfirm,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(tr("Ja, uitloggen"))
                }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Nee")) } },
        )
    }
}
