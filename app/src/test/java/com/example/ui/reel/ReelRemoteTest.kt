package com.example.ui.reel

import android.app.Application
import android.view.KeyEvent
import android.view.KeyEvent.*
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import com.example.model.Movie
import com.example.model.Profile
import com.example.ui.NetflixViewModel
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ProfileSetupWalkthroughScreen
import com.example.ui.theme.NetflixProTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w960dp-h540dp-land-mdpi", sdk = [34], application = Application::class)
class ReelRemoteTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val profile = Profile("tester", "Taylor", autoplayPreviews = false)
    private val titles = (1..14).map {
        Movie("fixture-$it", "Title $it", "A test title", "android.resource://android/drawable/ic_media_play", "",
            type = if (it % 2 == 0) "Series" else "Movie")
    }

    private fun settle() {
        ShadowLooper.idleMainLooper()
        rule.mainClock.advanceTimeBy(480)
        rule.waitForIdle()
    }

    private fun press(vararg codes: Int) {
        rule.runOnUiThread {
            for (code in codes) {
                rule.activity.dispatchKeyEvent(KeyEvent(ACTION_DOWN, code))
                rule.activity.dispatchKeyEvent(KeyEvent(ACTION_UP, code))
            }
        }
        settle()
    }

    private fun back() {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        settle()
    }

    private fun model(): NetflixViewModel {
        rule.mainClock.autoAdvance = false
        return rule.runOnIdle { ViewModelProvider(rule.activity)[NetflixViewModel::class.java] }
    }

    @Test fun rapidTurnsPlayTheVisibleTitleAndVerticalMovesRememberEachRow() {
        val vm = model()
        val played = mutableListOf<String>()
        rule.setContent {
            ReelStage {
                ReelHome(vm, profile, listOf("Featured" to titles, "New" to titles.reversed()),
                    true, emptySet(), emptySet(), emptyMap(), true, {}, {}, { played += it.title }, {}, {}, {})
            }
        }
        settle()
        press(KEYCODE_DPAD_RIGHT, KEYCODE_DPAD_RIGHT, KEYCODE_MEDIA_PLAY)
        press(KEYCODE_DPAD_DOWN, KEYCODE_DPAD_RIGHT, KEYCODE_MEDIA_PLAY)
        press(KEYCODE_DPAD_UP, KEYCODE_DPAD_CENTER)
        rule.onNode(hasContentDescription("Trailer") and isSelected()).assertExists()
        press(KEYCODE_DPAD_CENTER)
        assertEquals(listOf("Title 3", "Title 13", "Title 3"), played)
    }

    @Test fun headerMenusOpenDirectlyAndBackLeavesFocusOnTheTrigger() {
        val vm = model()
        @Suppress("UNCHECKED_CAST")
        fun <T> seed(name: String, value: T) {
            val field = NetflixViewModel::class.java.getDeclaredField(name).apply { isAccessible = true }
            (field.get(vm) as MutableStateFlow<T>).value = value
        }
        seed("_profiles", listOf(profile))
        seed("_selectedProfile", profile)
        seed("_categoryRows", listOf("Trending Now" to titles))
        seed("_isLoading", false)
        var switches = 0
        rule.setContent {
            NetflixProTheme { HomeScreen(vm, {}, {}, {}, onNavigateToProfiles = { switches++ }) }
        }
        rule.waitUntil(8_000) {
            settle()
            rule.onAllNodesWithContentDescription("Featured").fetchSemanticsNodes().isNotEmpty()
        }
        press(KEYCODE_DPAD_UP, KEYCODE_DPAD_CENTER)
        rule.onNodeWithContentDescription("Home").assertIsSelected()
        press(KEYCODE_DPAD_DOWN)
        rule.onNodeWithContentDescription("Series").assertIsSelected()
        back()
        rule.onNodeWithContentDescription("Featured").assertIsSelected()
        rule.onNodeWithText("Series").assertDoesNotExist()
        press(KEYCODE_DPAD_RIGHT, KEYCODE_DPAD_RIGHT, KEYCODE_DPAD_RIGHT, KEYCODE_DPAD_CENTER)
        rule.onNodeWithText("Switch Profiles").assertExists()
        rule.onNodeWithText("Watch together").assertExists()
        back()
        rule.onNodeWithContentDescription("Profile").assertIsSelected()
        press(KEYCODE_DPAD_CENTER)
        press(KEYCODE_DPAD_CENTER)
        assertEquals(1, switches)
        press(KEYCODE_MENU)
        press(KEYCODE_DPAD_CENTER)
        rule.onNodeWithContentDescription("Featured").assertIsNotSelected()
    }

    @Test fun searchCanReachResultsFromGenreAndUpDoesNotExitFromFirstLetter() {
        val vm = model()
        var exits = 0
        rule.setContent { ReelStage { ReelSearch(vm, titles, { exits++ }, {}) } }
        settle()
        press(KEYCODE_DPAD_UP)
        assertEquals(0, exits)
        repeat(9) { press(KEYCODE_DPAD_DOWN) }
        rule.onNode(hasContentDescription("Title 1") and isSelected()).assertExists()
        press(KEYCODE_DPAD_RIGHT, KEYCODE_DPAD_RIGHT)
        rule.onNode(hasContentDescription("Title 3") and isSelected()).assertExists()
        back()
        assertEquals(0, exits)
        back()
        assertEquals(1, exits)
    }

    @Test fun browseReapplyingTheCurrentFilterPreservesTheCard() {
        val vm = model()
        val opened = mutableListOf<String>()
        rule.setContent {
            ReelStage {
                ReelBrowse(vm, listOf("All titles" to titles, "Favorites" to titles.take(4)),
                    titles.first(), emptySet(), {}, {}, { opened += it.title })
            }
        }
        settle()
        press(KEYCODE_DPAD_RIGHT, KEYCODE_DPAD_RIGHT)
        press(KEYCODE_MENU)
        press(KEYCODE_DPAD_CENTER)
        press(KEYCODE_DPAD_CENTER)
        assertEquals(listOf("Title 3"), opened)
    }

    @Test fun closingPicturePickerRestoresPictureFocus() {
        val vm = model()
        rule.setContent { NetflixProTheme { ProfileSetupWalkthroughScreen(vm, {}) } }
        settle()
        press(KEYCODE_DPAD_DOWN)
        rule.onNodeWithContentDescription("Profile picture").assertIsFocused()
        press(KEYCODE_DPAD_CENTER)
        back()
        rule.onNodeWithContentDescription("Profile picture").assertIsFocused()
    }
}
