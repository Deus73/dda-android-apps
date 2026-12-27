package com.digitaldope.support.staff

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.digitaldope.support.ui.theme.DdaTheme
import com.digitaldope.support.ui.components.CompactSection
import org.junit.Rule
import org.junit.Test

class StaffTermuxMenuTest {
    @get:Rule val compose = createComposeRule()

    @Test fun profileSectionsStartClosedAndToggle() {
        compose.setContent {
            DdaTheme(darkTheme = true) {
                CompactSection("Weergave") { Text("TEST SETTINGS CONTENT") }
            }
        }
        compose.onNodeWithText("TEST SETTINGS CONTENT").assertDoesNotExist()
        compose.onNodeWithText("Weergave").performClick()
        compose.onNodeWithText("TEST SETTINGS CONTENT").assertIsDisplayed()
        compose.onNodeWithText("Weergave").performClick()
        compose.onNodeWithText("TEST SETTINGS CONTENT").assertDoesNotExist()
    }

    @Test fun startsCollapsedAndReturnsToChatAfterDismissal() {
        compose.setContent {
            DdaTheme(darkTheme = true) {
                StaffTermuxMenu("test-customer") {
                    Text("TEST COMMAND CONTENT")
                }
            }
        }
        compose.onNodeWithText("TEST COMMAND CONTENT").assertDoesNotExist()
        compose.onNodeWithText("Termux-opdracht").performClick()
        compose.onNodeWithText("TEST COMMAND CONTENT").assertIsDisplayed()
        android.os.ParcelFileDescriptor.AutoCloseInputStream(
            InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("input keyevent 4"),
        ).use { it.readBytes() }
        compose.waitForIdle()
        compose.onNodeWithText("TEST COMMAND CONTENT").assertDoesNotExist()
    }

    @Test fun libraryNavigationAndCustomerChangeCollapseTheMenu() {
        val customer = mutableStateOf("first")
        compose.setContent {
            DdaTheme(darkTheme = false) {
                StaffTermuxMenu(customer.value) { close ->
                    TextButton(onClick = close) { Text("TEST LIBRARY") }
                }
            }
        }
        compose.onNodeWithText("Termux-opdracht").performClick()
        compose.onNodeWithText("TEST LIBRARY").performClick()
        compose.onNodeWithText("TEST LIBRARY").assertDoesNotExist()
        compose.onNodeWithText("Termux-opdracht").performClick()
        compose.runOnIdle { customer.value = "second" }
        compose.onNodeWithText("TEST LIBRARY").assertDoesNotExist()
    }
}
