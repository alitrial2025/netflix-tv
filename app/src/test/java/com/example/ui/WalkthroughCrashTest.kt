package com.example.ui

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import com.example.ui.screens.ProfileSetupWalkthroughScreen

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w1920dp-h1080dp")
class WalkthroughCrashTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun testLanguageSelectionCrash() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        composeTestRule.setContent {
            ProfileSetupWalkthroughScreen(viewModel = NetflixViewModel(app), onComplete = {}, onCancel = {})
        }
        
        composeTestRule.onNodeWithText("Make it yours").assertExists()
        composeTestRule.onNodeWithContentDescription("Continue").performClick()
        composeTestRule.onNodeWithText("Viewing preferences").assertExists()
        composeTestRule.onNodeWithContentDescription("Language").performClick()
        composeTestRule.onNodeWithContentDescription("Français").performClick()
        composeTestRule.onNodeWithText("Viewing preferences").assertExists()
        composeTestRule.onNodeWithText("Français", useUnmergedTree = true).assertExists()
    }
}
