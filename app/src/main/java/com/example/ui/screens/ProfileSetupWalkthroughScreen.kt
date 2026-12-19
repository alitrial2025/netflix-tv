@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class, androidx.tv.foundation.ExperimentalTvFoundationApi::class)
package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.*
import com.example.model.Profile
import com.example.ui.NetflixViewModel
import com.example.ui.reel.*
import com.example.ui.components.ProfileIcons
import com.example.ui.theme.NetflixBlack
import kotlinx.coroutines.delay

private data class GenreItem(
    val id: String,
    val color: Color,
    val subtitle: String
)

private val WALKTHROUGH_GENRES = listOf(
    GenreItem("Action", Color(0xFFE50914), "High-octane blockbusters"),
    GenreItem("Sci-Fi", Color(0xFF2B59FF), "Mind-bending futures"),
    GenreItem("Crime", Color(0xFF8B5CF6), "Gritty detectives"),
    GenreItem("Anime", Color(0xFFF59E0B), "Shonen hits"),
    GenreItem("Comedy", Color(0xFF10B981), "Laugh-out-loud favorites"),
    GenreItem("Documentary", Color(0xFF3B82F6), "Real stories"),
    GenreItem("Horror", Color(0xFF991B1B), "Spine-chilling scares"),
    GenreItem("Romance", Color(0xFFEC4899), "Heartfelt emotions")
)

enum class WalkthroughSubScreen {
    MAIN,
    ICON_PICKER,
    LANGUAGE_PICKER,
    NAME_EDITOR,
    PIN_EDITOR
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun ProfileSetupWalkthroughScreen(
    viewModel: NetflixViewModel,
    onComplete: (Profile) -> Unit,
    onCancel: (() -> Unit)? = null
) {
    var step by remember { mutableIntStateOf(1) }
    var currentSubScreen by remember { mutableStateOf(WalkthroughSubScreen.MAIN) }

    var returnTo by remember { mutableStateOf(WalkthroughSubScreen.MAIN) }
    fun edit(screen: WalkthroughSubScreen) {
        returnTo = screen
        currentSubScreen = screen
    }

    var name by remember { mutableStateOf("") }
    var avatarUrl by remember { mutableStateOf<String?>(ProfileIcons.ICONS.firstOrNull()) }
    var avatarColor by remember { mutableStateOf(Color(0xFFE50914)) }
    var language by remember { mutableStateOf("English") }
    var isKid by remember { mutableStateOf(false) }
    var maturityRating by remember { mutableStateOf("18+") }
    var pin by remember { mutableStateOf("") }
    var favoriteGenres by remember { mutableStateOf(setOf<String>()) }
    var setupError by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = currentSubScreen != WalkthroughSubScreen.MAIN || step > 1 || onCancel != null) {
        if (currentSubScreen != WalkthroughSubScreen.MAIN) {
            currentSubScreen = WalkthroughSubScreen.MAIN
        } else if (step > 1) {
            step--
        } else {
            onCancel?.invoke()
        }
    }

    // Step 4 auto-completion
    LaunchedEffect(step) {
        if (step == 4) {
            delay(1800)
            val finalPin = pin.takeIf { it.length == 4 && it.all(Char::isDigit) }
            val newProfile = try {
                viewModel.addProfile(
                    name = name.ifBlank { if (isKid) "Kids" else "User" },
                    avatarUrl = avatarUrl,
                    avatarColor = if (isKid) Color(0xFFFF9D2B) else Color(0xFFE50914),
                    isKid = isKid,
                    pin = finalPin,
                    language = language,
                    maturityRating = if (isKid) "7+" else maturityRating,
                    favoriteGenres = favoriteGenres.toList()
                )
            } catch (e: Exception) {
                android.util.Log.e("Walkthrough", "Failed to add profile", e)
                setupError = e.message ?: "Profile could not be created. Please try again."
                step = 3
                return@LaunchedEffect
            }
            try {
                viewModel.selectProfile(newProfile)
            } catch (e: Exception) {
                android.util.Log.e("Walkthrough", "Failed to select profile", e)
            }
            onComplete(newProfile)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NetflixBlack)
    ) {
        AnimatedContent(
            targetState = currentSubScreen,
            transitionSpec = {
                (slideInHorizontally(
                    animationSpec = tween(280, easing = FastOutSlowInEasing),
                    initialOffsetX = { fullWidth -> if (targetState != WalkthroughSubScreen.MAIN) (fullWidth * 0.12f).toInt() else (-fullWidth * 0.12f).toInt() }
                ) + fadeIn(animationSpec = tween(240, easing = FastOutSlowInEasing)))
                .togetherWith(
                    slideOutHorizontally(
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                        targetOffsetX = { fullWidth -> if (targetState != WalkthroughSubScreen.MAIN) (-fullWidth * 0.08f).toInt() else (fullWidth * 0.08f).toInt() }
                    ) + fadeOut(animationSpec = tween(180, easing = FastOutSlowInEasing))
                )
            },
            label = "WalkthroughNavigation"
        ) { subScreen ->
            when (subScreen) {
                WalkthroughSubScreen.MAIN -> {
                    AnimatedContent(
                        targetState = step,
                        transitionSpec = {
                            val isForward = targetState > initialState
                            (slideInHorizontally(
                                animationSpec = tween(280, easing = FastOutSlowInEasing),
                                initialOffsetX = { fullWidth -> if (isForward) (fullWidth * 0.12f).toInt() else (-fullWidth * 0.12f).toInt() }
                            ) + fadeIn(animationSpec = tween(240, easing = FastOutSlowInEasing)))
                            .togetherWith(
                                slideOutHorizontally(
                                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                                    targetOffsetX = { fullWidth -> if (isForward) (-fullWidth * 0.08f).toInt() else (fullWidth * 0.08f).toInt() }
                                ) + fadeOut(animationSpec = tween(180, easing = FastOutSlowInEasing))
                            )
                        },
                        label = "WalkthroughStepTransition"
                    ) { currentStep ->
                        when (currentStep) {
                            1 -> WalkthroughStep1(
                                returnTo = returnTo,
                                name = name,
                                avatarUrl = avatarUrl,
                                avatarColor = avatarColor,
                                onNameClick = { edit(WalkthroughSubScreen.NAME_EDITOR) },
                                onIconClick = { edit(WalkthroughSubScreen.ICON_PICKER) },
                                onNext = { step = 2 }
                            )
                            2 -> WalkthroughStep2(
                                returnTo = returnTo,
                                name = name,
                                isKid = isKid,
                                language = language,
                                maturityRating = maturityRating,
                                pin = pin,
                                avatarUrl = avatarUrl,
                                avatarColor = avatarColor,
                                onKidToggle = {
                                    isKid = !isKid
                                    maturityRating = if (isKid) "7+" else "18+"
                                    avatarColor = if (isKid) Color(0xFFFF9D2B) else Color(0xFFE50914)
                                },
                                onLanguageClick = { edit(WalkthroughSubScreen.LANGUAGE_PICKER) },
                                onMaturityClick = {
                                    if (!isKid) {
                                        val levels = listOf("All Ages", "7+", "13+", "16+", "18+")
                                        val idx = levels.indexOf(maturityRating)
                                        maturityRating = levels[(idx + 1) % levels.size]
                                    }
                                },
                                onPinClick = { edit(WalkthroughSubScreen.PIN_EDITOR) },
                                onNext = { step = 3 }
                            )
                            3 -> WalkthroughStep3(
                                name = name,
                                favoriteGenres = favoriteGenres,
                                errorMessage = setupError,
                                avatarUrl = avatarUrl,
                                avatarColor = avatarColor,
                                onToggleGenre = { g ->
                                    if (favoriteGenres.contains(g)) favoriteGenres = favoriteGenres - g
                                    else favoriteGenres = favoriteGenres + g
                                },
                                onNext = { setupError = null; step = 4 }
                            )
                            4 -> WalkthroughStep4(
                                name = name,
                                avatarUrl = avatarUrl,
                                isKid = isKid
                            )
                        }
                    }
                }
                WalkthroughSubScreen.ICON_PICKER -> {
                    UpdateProfileIconView(
                        currentProfileName = name.ifBlank { "New Profile" },
                        currentAvatarUrl = avatarUrl,
                        currentAvatarColor = avatarColor,
                        onSelectIcon = { avatarUrl = it; currentSubScreen = WalkthroughSubScreen.MAIN },
                        onDone = { currentSubScreen = WalkthroughSubScreen.MAIN }
                    )
                }
                WalkthroughSubScreen.LANGUAGE_PICKER -> {
                    UpdateProfileLanguageView(
                        selectedLanguage = language,
                        onSelectLanguage = { language = it },
                        onDone = { currentSubScreen = WalkthroughSubScreen.MAIN }
                    )
                }
                WalkthroughSubScreen.NAME_EDITOR -> {
                    ProfileTextEditorScreen(
                        title = "Profile Name",
                        currentText = name,
                        label = "Name",
                        quickSuggestions = listOf("Alex", "Home", "Cinema Fan", "Family"),
                        onDismiss = { currentSubScreen = WalkthroughSubScreen.MAIN },
                        onSave = {
                            name = it
                            currentSubScreen = WalkthroughSubScreen.MAIN
                        }
                    )
                }
                WalkthroughSubScreen.PIN_EDITOR -> {
                    ProfilePinEditorScreen(
                        profileName = name.ifBlank { "this" },
                        currentPin = pin,
                        onDismiss = { currentSubScreen = WalkthroughSubScreen.MAIN },
                        onSavePin = { updatedPin ->
                            pin = updatedPin.orEmpty()
                            currentSubScreen = WalkthroughSubScreen.MAIN
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun WalkthroughStep1(returnTo: WalkthroughSubScreen, name: String, avatarUrl: String?, avatarColor: Color, onNameClick: () -> Unit,
                             onIconClick: () -> Unit, onNext: () -> Unit) {
    IdentityPage(name, avatarUrl, avatarColor, Ice, 1, "Make it yours", "Your profile") {
        val first = initialControl()
        val picture = returnTo == WalkthroughSubScreen.ICON_PICKER
        Label("Choose the name and picture you'll see on this TV.", 16, color = Mist, bold = false, lines = 2)
        Spacer(Modifier.height(32.dp))
        Setting("Profile name", name.ifBlank { "Add a name" }, Icons.Default.Person,
            Modifier.fillMaxWidth().then(if (picture) Modifier else Modifier.focusRequester(first)), action = onNameClick)
        Spacer(Modifier.height(10.dp))
        Setting("Profile picture", "Choose", Icons.Default.Mood,
            Modifier.fillMaxWidth().then(if (picture) Modifier.focusRequester(first) else Modifier), action = onIconClick)
        Spacer(Modifier.height(38.dp))
        ActionPill("Continue", Modifier.width(156.dp), action = onNext)
    }
}

@Composable
private fun WalkthroughStep2(returnTo: WalkthroughSubScreen, name: String, isKid: Boolean, language: String, maturityRating: String,
                             pin: String, avatarUrl: String?, avatarColor: Color, onKidToggle: () -> Unit,
                             onLanguageClick: () -> Unit, onMaturityClick: () -> Unit,
                             onPinClick: () -> Unit, onNext: () -> Unit) {
    val accent = if (isKid) Cream else Lilac
    IdentityPage(name, avatarUrl, avatarColor, accent, 2, "Viewing preferences",
        listOfNotNull(if (isKid) "Kids" else null, language, maturityRating).joinToString("  ·  ")) {
        val first = initialControl()
        val target = when (returnTo) {
            WalkthroughSubScreen.LANGUAGE_PICKER, WalkthroughSubScreen.PIN_EDITOR -> returnTo
            else -> WalkthroughSubScreen.MAIN
        }
        fun field(screen: WalkthroughSubScreen) = Modifier.fillMaxWidth()
            .then(if (target == screen) Modifier.focusRequester(first) else Modifier)
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Setting("Kids profile", if (isKid) "On" else "Off", Icons.Default.ChildCare,
                field(WalkthroughSubScreen.MAIN), isKid, accent, onKidToggle)
            Setting("Language", language, Icons.Default.Translate, field(WalkthroughSubScreen.LANGUAGE_PICKER),
                accent = accent, action = onLanguageClick)
            if (!isKid) Setting("Age rating", maturityRating, Icons.Default.VerifiedUser, Modifier.fillMaxWidth(),
                accent = accent, action = onMaturityClick)
            else Label("Kids profiles use the family catalog.", 14, Modifier.height(48.dp)
                .padding(top = 6.dp), Cream, false, 2)
            Setting("Profile PIN", if (pin.isBlank()) "Add PIN" else "On", Icons.Default.Lock,
                field(WalkthroughSubScreen.PIN_EDITOR), accent = accent, action = onPinClick)
        }
        Spacer(Modifier.height(25.dp))
        ActionPill("Continue", Modifier.width(156.dp), accent, onNext)
    }
}

@Composable
private fun WalkthroughStep3(name: String, favoriteGenres: Set<String>, errorMessage: String?,
                             avatarUrl: String?, avatarColor: Color, onToggleGenre: (String) -> Unit,
                             onNext: () -> Unit) {
    val icons = listOf(Icons.Default.Bolt, Icons.Default.RocketLaunch, Icons.Default.Fingerprint,
        Icons.Default.AutoAwesome, Icons.Default.Mood, Icons.Default.Public, Icons.Default.DarkMode, Icons.Default.Favorite)
    var hovered by remember { mutableIntStateOf(0) }
    val genre = WALKTHROUGH_GENRES[hovered]
    val accent = androidx.compose.ui.graphics.lerp(genre.color, Color.White, .54f)
    IdentityPage(name, avatarUrl, avatarColor, accent, 3, "What do you love?",
        if (favoriteGenres.isEmpty()) "Pick your favorites" else "${favoriteGenres.size} selected") {
        val first = initialControl()
        Label("Choose as many genres as you like.", 15, color = Mist, bold = false)
        Spacer(Modifier.height(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(4) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    repeat(2) { col ->
                        val i = row * 2 + col
                        val item = WALKTHROUGH_GENRES[i]
                        val chosen = item.id in favoriteGenres
                        val mod = if (i == 0) Modifier.focusRequester(first) else Modifier
                        Setting(item.id, if (chosen) "✓" else "", icons[i],
                            mod.weight(1f).onFocusChanged { if (it.isFocused) hovered = i },
                            chosen, androidx.compose.ui.graphics.lerp(item.color, Color.White, .5f)) { onToggleGenre(item.id) }
                    }
                }
            }
        }
        Label(errorMessage ?: genre.subtitle, 14, Modifier.height(47.dp).padding(top = 7.dp),
            if (errorMessage == null) Mist else Coral, false, 2)
        ActionPill(if (favoriteGenres.isEmpty()) "Skip and finish" else "Finish setup", color = accent, action = onNext)
    }
}

@Composable
private fun WalkthroughStep4(name: String, avatarUrl: String?, isKid: Boolean) {
    val display = name.ifBlank { if (isKid) "Kids" else "User" }
    val accent = if (isKid) Cream else Ice
    ReelStage {
        NightSky(accent, .5f, .43f)
        Box(Modifier.offset(379.dp, 131.dp).size(202.dp).border(3.dp, Color.White, CircleShape).padding(7.dp)) {
            Portrait(display, avatarUrl, accent, 188)
        }
        Column(Modifier.offset(y = 428.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Heading("Welcome, $display", 27)
            Kicker("Setting up your profile", accent, Modifier.padding(top = 8.dp))
        }
    }
}
