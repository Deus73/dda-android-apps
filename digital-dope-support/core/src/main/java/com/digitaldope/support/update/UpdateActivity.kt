package com.digitaldope.support.update

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.digitaldope.support.i18n.AppLanguage
import com.digitaldope.support.i18n.tr
import com.digitaldope.support.ui.UpdateSection
import com.digitaldope.support.ui.theme.DdaTheme
import com.digitaldope.support.ui.theme.ThemeMode
import com.digitaldope.support.ui.theme.ThemePrefs

class UpdateActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLanguage.load(this)
        setContent {
            DdaTheme(darkTheme = ThemePrefs.get(this) != ThemeMode.LIGHT) {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.padding(24.dp).verticalScroll(rememberScrollState())) {
                        Text(tr("Updates"), style = MaterialTheme.typography.headlineMedium)
                        UpdateSection(AppUpdates.installedVersion(this@UpdateActivity), autoCheck = true)
                        TextButton(onClick = { finish() }) { Text(tr("Sluiten")) }
                    }
                }
            }
        }
    }
}
