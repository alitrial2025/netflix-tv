package com.example.ui.screens

import android.app.Application
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.example.ui.components.ProfilePinEntryScreen
import com.example.ui.theme.NetflixProTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w960dp-h540dp-land-mdpi", sdk = [34], application = Application::class)
class IdentityRemoteTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun press(code: Int, held: Boolean = false) {
        rule.runOnUiThread {
            rule.activity.dispatchKeyEvent(KeyEvent(0, 0, KeyEvent.ACTION_DOWN, code, 0))
            if (held) rule.activity.dispatchKeyEvent(KeyEvent(0, 100, KeyEvent.ACTION_DOWN, code, 1))
            rule.activity.dispatchKeyEvent(KeyEvent(0, 200, KeyEvent.ACTION_UP, code, 0))
        }
        rule.waitForIdle()
    }

    @Test fun pinStaysMaskedAndRequiresExplicitConfirmation() {
        val submitted = mutableListOf<String>()
        rule.setContent {
            NetflixProTheme {
                ProfilePinEntryScreen("Alex", "Profile lock", "Enter PIN", "Continue", { submitted.add(it) }, {})
            }
        }
        rule.waitForIdle()
        press(KeyEvent.KEYCODE_1, held = true)
        press(KeyEvent.KEYCODE_2)
        press(KeyEvent.KEYCODE_3)
        press(KeyEvent.KEYCODE_DEL)
        press(KeyEvent.KEYCODE_4)
        press(KeyEvent.KEYCODE_5)
        rule.onNodeWithText("1245").assertDoesNotExist()
        rule.onNode(hasStateDescription("4 of 4 digits entered")).assertExists()
        assertEquals(0, submitted.size)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(listOf("1245"), submitted)
    }

    @Test fun remoteCanEnterAndLeaveKeyboardAndSaveOnce() {
        val saved = mutableListOf<String>()
        rule.setContent {
            NetflixProTheme {
                ProfileTextEditorScreen("Name", "", "Profile name", emptyList(), onDismiss = {},
                    onSave = { saved.add(it) })
            }
        }
        rule.waitForIdle()
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        press(KeyEvent.KEYCODE_DPAD_CENTER, held = true)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        rule.onNodeWithText("ab", useUnmergedTree = true).assertExists()
        press(KeyEvent.KEYCODE_DPAD_LEFT)
        press(KeyEvent.KEYCODE_DPAD_LEFT)
        rule.onNodeWithContentDescription("Profile name").assertIsFocused()
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        rule.onNodeWithContentDescription("Save Changes").assertIsFocused()
        press(KeyEvent.KEYCODE_DPAD_CENTER, held = true)
        assertEquals(listOf("ab"), saved)
    }
}
