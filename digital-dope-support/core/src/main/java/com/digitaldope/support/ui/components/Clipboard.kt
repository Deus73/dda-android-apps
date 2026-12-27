package com.digitaldope.support.ui.components

import android.widget.Toast
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import com.digitaldope.support.i18n.tr

/** "Plakken" for a text field. It also works with the TV remote, where long-pressing is not possible. */
@Composable
fun PasteAction(onPaste: (String) -> Unit) {
    val clipboard = LocalClipboardManager.current
    TextButton(onClick = { clipboard.getText()?.text?.trim()?.let(onPaste) }) {
        Text(tr("Plakken"))
    }
}

/** Copies [text] to the clipboard and confirms it with a short message. */
@Composable
fun CopyButton(text: String, label: String) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    OutlinedButton(
        onClick = {
            clipboard.setText(AnnotatedString(text))
            Toast.makeText(context, tr("Gekopieerd"), Toast.LENGTH_SHORT).show()
        },
    ) {
        Text(label)
    }
}
