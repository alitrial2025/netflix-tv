@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class, androidx.tv.foundation.ExperimentalTvFoundationApi::class)
package com.example.ui.screens

import com.example.ui.components.ProfilePinEntryScreen
import com.example.ui.components.ProfilePinVerificationScreen

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.input.key.*
import android.view.KeyEvent
import androidx.tv.material3.*
import coil.compose.AsyncImage
import com.example.model.Profile
import com.example.ui.NetflixViewModel
import com.example.ui.reel.*
import com.example.ui.components.ProfileIcons
import com.example.ui.util.TvKeyPacer

enum class EditProfileSubScreen {
    MAIN,
    ICON_PICKER,
    LANGUAGE_PICKER,
    NAME_EDITOR,
    GAME_HANDLE_EDITOR,
    DELETE_CONFIRM,
    PIN_EDITOR
}

private val LANGUAGE_COLUMNS = listOf(
    listOf("Dansk", "Deutsch", "English", "Español", "Filipino", "Français", "Hrvatski"),
    listOf("Indonesia", "Italiano", "Magyar", "Melayu", "Nederlands", "Norsk bokmål", "Polski", "Português"),
    listOf("Română", "Suomi", "Svenska", "Tiếng Việt", "Türkçe", "Čeština", "Ελληνικά", "Русский"),
    listOf("Українська", "עברית", "العربية", "हिन्दी", "ไทย", "中文", "日本語", "한국어")
)

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun EditProfileScreen(
    profileId: String,
    viewModel: NetflixViewModel,
    onBack: () -> Unit
) {
    val isNewProfile = profileId == "new"
    val profiles by viewModel.profiles.collectAsState()
    val initialProfile = remember(profiles, profileId) {
        if (isNewProfile) {
            Profile(
                id = "new",
                name = "Home",
                avatarColor = Color(0xFFE50914),
                isKid = false,
                avatarUrl = ProfileIcons.ICONS.firstOrNull(),
                pin = null,
                language = "English",
                autoplayNext = true,
                autoplayPreviews = true,
                maturityRating = "18+",
                gameHandle = null
            )
        } else {
            profiles.find { it.id == profileId }
        }
    }

    if (initialProfile == null) {
        BackHandler(onBack = onBack)
        ReelStage {
            NightSky(Lilac, .5f, .5f, false)
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(22.dp)) {
                Heading(if (profiles.isEmpty()) "Loading profile…" else "Profile unavailable", 30)
                ActionPill("Go back", Modifier.focusRequester(initialControl()), action = onBack)
            }
        }
        return
    }

    var currentSubScreen by remember(profileId) { mutableStateOf(EditProfileSubScreen.MAIN) }

    var name by remember(profileId) { mutableStateOf(initialProfile.name) }
    var language by remember(profileId) { mutableStateOf(initialProfile.language) }
    var gameHandle by remember(profileId) { mutableStateOf(initialProfile.gameHandle ?: "") }
    var avatarUrl by remember(profileId) { mutableStateOf(initialProfile.avatarUrl ?: ProfileIcons.ICONS.firstOrNull()) }
    var avatarColor by remember(profileId) { mutableStateOf(initialProfile.avatarColor) }
    var isKid by remember(profileId) { mutableStateOf(initialProfile.isKid) }
    var maturityRating by remember(profileId) { mutableStateOf(initialProfile.maturityRating) }
    var autoplayNext by remember(profileId) { mutableStateOf(initialProfile.autoplayNext) }
    var autoplayPreviews by remember(profileId) { mutableStateOf(initialProfile.autoplayPreviews) }
    var newPin by remember(profileId) { mutableStateOf<String?>(null) }
    var pinRemoved by remember(profileId) { mutableStateOf(false) }
    val pin = if (pinRemoved) "" else newPin ?: initialProfile.pin.orEmpty()
    var returnTo by remember(profileId) { mutableStateOf(EditProfileSubScreen.NAME_EDITOR) }
    var isSaving by remember(profileId) { mutableStateOf(false) }
    var saveError by remember(profileId) { mutableStateOf<String?>(null) }

    fun openSubScreen(screen: EditProfileSubScreen) {
        if (currentSubScreen == EditProfileSubScreen.MAIN) {
            returnTo = screen
            currentSubScreen = screen
        }
    }

    fun closeSubScreen() {
        currentSubScreen = EditProfileSubScreen.MAIN
    }

    // Back handling
    BackHandler {
        if (currentSubScreen != EditProfileSubScreen.MAIN) {
            closeSubScreen()
        } else {
            onBack()
        }
    }

    fun saveProfileAndExit() {
        if (isSaving) return
        isSaving = true
        saveError = null
        // Validate the name: require 1..25 chars, fall back to "Profile" if blank,
        // and reject pure-whitespace or control-character names.
        val rawName = name.trim()
        val sanitizedName = if (rawName.isEmpty()) "Profile"
            else rawName.filterNot { it.isISOControl() }.take(25).ifBlank { "Profile" }
        // Preserve existing PIN hashes unless a verified edit replaced or removed one.
        val pinToStore = if (pinRemoved) null else newPin ?: initialProfile.pin
        val finalGameHandle = if (gameHandle.isBlank()) null else gameHandle.trim().take(20)
        try {
            if (isNewProfile) {
                viewModel.addProfile(
                    name = sanitizedName,
                    avatarUrl = avatarUrl,
                    avatarColor = avatarColor,
                    isKid = isKid,
                    pin = pinToStore,
                    language = language,
                    maturityRating = maturityRating,
                    gameHandle = finalGameHandle
                )
            } else {
                val updated = viewModel.updateProfile(
                    initialProfile.copy(
                        name = sanitizedName,
                        language = language,
                        isKid = isKid,
                        maturityRating = maturityRating,
                        autoplayNext = autoplayNext,
                        autoplayPreviews = autoplayPreviews,
                        pin = pinToStore,
                        avatarUrl = avatarUrl,
                        avatarColor = avatarColor,
                        gameHandle = finalGameHandle
                    )
                )
                if (!updated) error("This profile is no longer available.")
            }
            onBack()
        } catch (e: Exception) {
            saveError = e.message ?: "Could not save the profile. Please try again."
            isSaving = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F0F0F))
    ) {
        AnimatedContent(
            targetState = currentSubScreen,
            transitionSpec = {
                if (targetState != EditProfileSubScreen.MAIN) {
                    (slideInHorizontally(
                        animationSpec = tween(280, easing = FastOutSlowInEasing),
                        initialOffsetX = { fullWidth -> (fullWidth * 0.12f).toInt() }
                    ) + fadeIn(animationSpec = tween(240, easing = FastOutSlowInEasing)))
                    .togetherWith(
                        slideOutHorizontally(
                            animationSpec = tween(220, easing = FastOutSlowInEasing),
                            targetOffsetX = { fullWidth -> (-fullWidth * 0.08f).toInt() }
                        ) + fadeOut(animationSpec = tween(180, easing = FastOutSlowInEasing))
                    )
                } else {
                    (slideInHorizontally(
                        animationSpec = tween(280, easing = FastOutSlowInEasing),
                        initialOffsetX = { fullWidth -> (-fullWidth * 0.12f).toInt() }
                    ) + fadeIn(animationSpec = tween(240, easing = FastOutSlowInEasing)))
                    .togetherWith(
                        slideOutHorizontally(
                            animationSpec = tween(220, easing = FastOutSlowInEasing),
                            targetOffsetX = { fullWidth -> (fullWidth * 0.08f).toInt() }
                        ) + fadeOut(animationSpec = tween(180, easing = FastOutSlowInEasing))
                    )
                }
            },
            label = "EditProfileNavigation"
        ) { subScreen ->
            when (subScreen) {
                EditProfileSubScreen.MAIN -> {
                    EditProfileMainView(
                        returnTo = returnTo,
                        name = name,
                        language = language,
                        gameHandle = gameHandle,
                        avatarUrl = avatarUrl,
                        avatarColor = avatarColor,
                        isKid = isKid,
                        pin = pin,
                        errorMessage = saveError,
                        canDelete = !isNewProfile && profiles.size > 1,
                        onNameClick = { openSubScreen(EditProfileSubScreen.NAME_EDITOR) },
                        onIconClick = { openSubScreen(EditProfileSubScreen.ICON_PICKER) },
                        onKidsToggle = {
                            isKid = !isKid
                            if (isKid) {
                                maturityRating = "7+"
                                if (avatarColor == Color(0xFFE50914)) {
                                    avatarColor = Color(0xFFFF9D2B)
                                }
                            } else {
                                maturityRating = "18+"
                            }
                        },
                        onGameHandleClick = { openSubScreen(EditProfileSubScreen.GAME_HANDLE_EDITOR) },
                        onLanguageClick = { openSubScreen(EditProfileSubScreen.LANGUAGE_PICKER) },
                        onPinClick = { openSubScreen(EditProfileSubScreen.PIN_EDITOR) },
                        onDoneClick = { saveProfileAndExit() },
                        onDeleteClick = { openSubScreen(EditProfileSubScreen.DELETE_CONFIRM) },
                        maturity = maturityRating,
                        previews = autoplayPreviews, autoplay = autoplayNext,
                        togglePreviews = if (isNewProfile) null else ({ autoplayPreviews = !autoplayPreviews }),
                        toggleNext = { autoplayNext = !autoplayNext }
                    )
                }

                EditProfileSubScreen.PIN_EDITOR -> {
                    ProfilePinEditorScreen(
                        profileName = name,
                        currentPin = pin,
                        onDismiss = { closeSubScreen() },
                        onSavePin = { updatedPin ->
                            if (updatedPin == null) {
                                pinRemoved = true
                                newPin = null
                            } else {
                                pinRemoved = false
                                newPin = updatedPin
                            }
                            closeSubScreen()
                        }
                    )
                }

                EditProfileSubScreen.ICON_PICKER -> {
                    UpdateProfileIconView(
                        currentProfileName = name,
                        currentAvatarUrl = avatarUrl,
                        currentAvatarColor = avatarColor,
                        onSelectIcon = { selectedUrl ->
                            avatarUrl = selectedUrl
                        },
                        onDone = { closeSubScreen() }
                    )
                }

                EditProfileSubScreen.LANGUAGE_PICKER -> {
                    UpdateProfileLanguageView(
                        selectedLanguage = language,
                        onSelectLanguage = { selected ->
                            language = selected
                        },
                        onDone = { closeSubScreen() }
                    )
                }

                EditProfileSubScreen.NAME_EDITOR -> {
                    ProfileTextEditorScreen(
                        title = "Edit Profile Name",
                        currentText = name,
                        label = "Profile Name",
                        quickSuggestions = listOf("Home", "Derrick", "Karan", "Mom", "Kids", "Family", "Guest"),
                        onDismiss = { closeSubScreen() },
                        onSave = { newName ->
                            name = newName
                            closeSubScreen()
                        }
                    )
                }

                EditProfileSubScreen.GAME_HANDLE_EDITOR -> {
                    ProfileTextEditorScreen(
                        title = "Edit Game Handle",
                        currentText = gameHandle,
                        label = "Game Handle",
                        allowEmpty = true,
                        maxLength = 20,
                        quickSuggestions = listOf("GamerTag", "ProPlayer", "Shadow", "Speedy", "Legend", "Pixel"),
                        onDismiss = { closeSubScreen() },
                        onSave = { newHandle ->
                            gameHandle = newHandle
                            closeSubScreen()
                        }
                    )
                }

                EditProfileSubScreen.DELETE_CONFIRM -> {
                    DeleteProfileConfirmScreen(
                        profileName = name,
                        onDismiss = { closeSubScreen() },
                        onConfirmDelete = {
                            val deleted = runCatching { viewModel.deleteProfile(profileId) }.getOrDefault(false)
                            if (deleted) onBack()
                            deleted
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun EditProfileMainView(
    name: String,
    language: String,
    gameHandle: String,
    avatarUrl: String?,
    avatarColor: Color,
    isKid: Boolean,
    pin: String,
    errorMessage: String?,
    canDelete: Boolean,
    onNameClick: () -> Unit,
    onIconClick: () -> Unit,
    onKidsToggle: () -> Unit,
    onGameHandleClick: () -> Unit,
    onLanguageClick: () -> Unit,
    onPinClick: () -> Unit,
    onDoneClick: () -> Unit,
    onDeleteClick: () -> Unit,
    maturity: String = if (isKid) "7+" else "18+",
    previews: Boolean = true, autoplay: Boolean = true,
    togglePreviews: (() -> Unit)? = null, toggleNext: (() -> Unit)? = null,
    returnTo: EditProfileSubScreen = EditProfileSubScreen.NAME_EDITOR
) {
    val accent = if (isKid) Cream else Ice
    IdentityPage(name, avatarUrl, avatarColor, accent, 0, "Edit profile",
        listOfNotNull(if (isKid) "Kids" else null, language, maturity).joinToString("  ·  ")) {
        val first = initialControl()
        val target = if (returnTo == EditProfileSubScreen.DELETE_CONFIRM && !canDelete)
            EditProfileSubScreen.NAME_EDITOR else returnTo
        fun Modifier.restore(item: EditProfileSubScreen) = if (target == item) focusRequester(first) else this
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Setting("Name", name, Icons.Default.Person, Modifier.restore(EditProfileSubScreen.NAME_EDITOR), accent = accent, action = onNameClick)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Setting("Picture", "", Icons.Default.Mood, Modifier.weight(1f).restore(EditProfileSubScreen.ICON_PICKER), accent = accent, action = onIconClick)
                Setting("Language", "", Icons.Default.Translate, Modifier.weight(1f).restore(EditProfileSubScreen.LANGUAGE_PICKER), accent = accent, action = onLanguageClick)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Setting("Kids", if (isKid) "On" else "Off", Icons.Default.ChildCare, Modifier.weight(1f), isKid, accent, onKidsToggle)
                Setting("PIN", if (pin.isBlank()) "Off" else "On", Icons.Default.Lock, Modifier.weight(1f).restore(EditProfileSubScreen.PIN_EDITOR),
                    pin.isNotBlank(), accent, onPinClick)
            }
            Setting("Game handle", gameHandle.ifBlank { "Add" }, Icons.Default.SportsEsports, Modifier.restore(EditProfileSubScreen.GAME_HANDLE_EDITOR), accent = accent, action = onGameHandleClick)
            if (togglePreviews != null && toggleNext != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Setting("Previews", if (previews) "On" else "Off", Icons.Default.Theaters, Modifier.weight(1f),
                        previews, accent, togglePreviews)
                    Setting("Autoplay", if (autoplay) "On" else "Off", Icons.Default.SkipNext, Modifier.weight(1f),
                        autoplay, accent, toggleNext)
                }
            }
        }
        Box(Modifier.height(45.dp).padding(top = 7.dp)) {
            Label(errorMessage ?: if (isKid) "Only age-appropriate titles are shown." else
                "Change viewing restrictions on your phone.", 13, color = if (errorMessage == null) Mist else Coral,
                bold = false, lines = 2)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            ActionPill("Done", Modifier.width(132.dp), accent, onDoneClick)
            if (canDelete) ActionPill("Delete Profile", Modifier.restore(EditProfileSubScreen.DELETE_CONFIRM), color = Coral, action = onDeleteClick)
        }
    }
}

@Composable
fun UpdateProfileIconView(
    currentProfileName: String, currentAvatarUrl: String?, currentAvatarColor: Color,
    onSelectIcon: (String) -> Unit, onDone: () -> Unit
) {
    val groups = ProfileIcons.CATEGORIES
    val first = initialControl()
    var row by remember { mutableIntStateOf(groups.indexOfFirst { currentAvatarUrl in it.icons }.coerceAtLeast(0)) }
    val positions = remember { groups.map { mutableIntStateOf(it.icons.indexOf(currentAvatarUrl).coerceAtLeast(0)) } }
    val index = positions[row].intValue
    val group = groups[row]
    val entry = group.icons[index]
    val pacer = remember { TvKeyPacer() }
    var focused by remember { mutableStateOf(false) }
    ReelStage {
        NightSky(Lilac, .5f, .30f, false)
        Box(Modifier.offset(44.dp, 31.dp)) { Wordmark() }
        Column(Modifier.offset(y = 40.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Kicker(currentProfileName, Lilac, Modifier.widthIn(max = 360.dp))
            Spacer(Modifier.height(10.dp))
            Heading("Choose a picture", 30)
            Spacer(Modifier.height(18.dp))
            Portrait(currentProfileName, entry, currentAvatarColor, 122,
                Modifier.border(2.dp, Lilac, CircleShape))
        }
        Row(Modifier.offset(62.dp, 263.dp).width(835.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.UnfoldMore, "Change collection", Modifier.size(22.dp), Lilac)
            Label(group.title, 18, Modifier.padding(start = 8.dp).weight(1f))
            Label("${row + 1} / ${groups.size}", 14, color = Mist)
        }
        Box(Modifier.offset(62.dp, 302.dp).size(838.dp, 96.dp).focusRequester(first)
            .onFocusChanged { focused = it.isFocused }.onPreviewKeyEvent {
                val e = it.nativeKeyEvent
                val k = e.keyCode
                if (k !in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_RIGHT) return@onPreviewKeyEvent false
                if (k == KeyEvent.KEYCODE_DPAD_DOWN && row == groups.lastIndex ||
                    k == KeyEvent.KEYCODE_DPAD_UP && row == 0) return@onPreviewKeyEvent false
                if (e.action == KeyEvent.ACTION_DOWN && pacer.accept(k, repeatCount = e.repeatCount)) {
                    when (k) {
                        KeyEvent.KEYCODE_DPAD_UP -> row--
                        KeyEvent.KEYCODE_DPAD_DOWN -> row++
                        KeyEvent.KEYCODE_DPAD_RIGHT -> positions[row].intValue = minOf(index + 1, group.icons.lastIndex)
                        KeyEvent.KEYCODE_DPAD_LEFT -> positions[row].intValue = maxOf(index - 1, 0)
                    }
                }
                true
            }.tvAction("${group.title}, picture ${index + 1} of ${group.icons.size}", focused) {
                onSelectIcon(entry); onDone()
            }) {
            SlidingShelf(row to 0, Modifier.fillMaxSize().clipToBounds()) { (page, _) ->
                val icons = groups[page].icons
                SlidingStrip(icons.size, positions[page].intValue, 8, 96, 10, 96, if (focused) Color.White else Frost) { i ->
                    val context = androidx.compose.ui.platform.LocalContext.current
                    val url = icons[i]
                    Box(Modifier.fillMaxSize().padding(4.dp).clip(RoundedCornerShape(7.dp))
                        .background(Frost).selectableTile("Picture ${i + 1}", url == currentAvatarUrl) {
                            onSelectIcon(url); onDone()
                        }) {
                        AsyncImage(remember(url, context) { com.example.ui.components.profileAvatarRequest(context, url) },
                            null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        if (url == currentAvatarUrl) Icon(Icons.Default.Check, "Selected",
                            Modifier.align(Alignment.TopEnd).padding(5.dp).background(Ice, CircleShape).size(20.dp), Night)
                    }
                }
            }
        }
        Row(Modifier.offset(62.dp, 439.dp).width(835.dp), verticalAlignment = Alignment.CenterVertically) {
            Label("Up or down changes collection. Press OK to choose.", 14, Modifier.weight(1f), Mist, false)
            ActionPill("Cancel", action = onDone)
        }
    }
}

@Composable
fun UpdateProfileLanguageView(selectedLanguage: String, onSelectLanguage: (String) -> Unit, onDone: () -> Unit) {
    val languages = remember { LANGUAGE_COLUMNS.flatten() }
    val current = languages.indexOfFirst { it.equals(selectedLanguage, true) }.coerceAtLeast(0)
    ReelStage {
        NightSky(Lilac, .78f, .32f, false)
        val first = initialControl()
        Column(Modifier.offset(60.dp, 26.dp).width(840.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Wordmark()
                Kicker("Language", Lilac, Modifier.padding(start = 25.dp))
            }
            Spacer(Modifier.height(19.dp))
            Heading("Choose a language", 30)
            Spacer(Modifier.height(18.dp))
            languages.chunked(4).forEachIndexed { row, items ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items.forEachIndexed { col, language ->
                        val selected = row * 4 + col == current
                        var focused by remember { mutableStateOf(false) }
                        val ink = if (focused) Night else if (selected) Lilac else Color.White
                        Box(Modifier.weight(1f).height(35.dp)
                            .background(if (focused) Color.White else if (selected) Lilac.copy(.18f) else Frost,
                                RoundedCornerShape(10.dp))
                            .then(if (selected) Modifier.focusRequester(first) else Modifier)
                            .onFocusChanged { focused = it.isFocused }
                            .tvAction(language, selected) { onSelectLanguage(language); onDone() },
                            contentAlignment = Alignment.Center) {
                            Label(if (selected) "✓  $language" else language, 14, color = ink)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
            ActionPill("Cancel", Modifier.align(Alignment.End), Mist, onDone)
        }
    }
}

@Composable
fun ProfileTextEditorScreen(
    title: String,
    currentText: String,
    label: String,
    quickSuggestions: List<String>,
    allowEmpty: Boolean = false,
    maxLength: Int = 25,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var editedText by remember(title, currentText) { mutableStateOf(currentText) }

    val input = initialControl()
    val suggestionsStart = remember { FocusRequester() }
    val save = remember { FocusRequester() }
    val keyboard = remember { FocusRequester() }
    fun write(value: String) { editedText = (editedText + value).take(maxLength) }
    fun erase() { editedText = editedText.dropLast(1) }
    ReelStage(Modifier.hardwareText(::write, ::erase)) {
        NightSky(Lilac, .75f, .41f, false)
        Column(Modifier.offset(54.dp, 50.dp).width(416.dp)) {
            Wordmark()
            Spacer(Modifier.height(33.dp))
            Heading(title, 34)
            Spacer(Modifier.height(26.dp))
            EntryField(label, "Enter $label", editedText, Icons.Default.Person, true, input, keyboard,
                below = if (quickSuggestions.isEmpty()) save else suggestionsStart) {}
            Label("${editedText.length} / $maxLength", 12, Modifier.padding(top = 6.dp).align(Alignment.End), Mist)
            Spacer(Modifier.height(12.dp))
            if (quickSuggestions.isNotEmpty()) Kicker("Suggestions", Lilac)
            val rows = quickSuggestions.chunked(3)
            rows.forEachIndexed { row, suggestions ->
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    suggestions.forEachIndexed { column, suggestion ->
                        var active by remember { mutableStateOf(false) }
                        Box(Modifier.size(131.dp, 33.dp)
                            .then(if (row == 0 && column == 0) Modifier.focusRequester(suggestionsStart) else Modifier)
                            .focusProperties {
                                if (row == rows.lastIndex) down = save
                                if (row == 0) up = input
                            }
                            .background(if (active) Color.White else Frost, CircleShape)
                            .onFocusChanged { active = it.isFocused }.tvAction(suggestion, false) {
                                editedText = suggestion.take(maxLength)
                            }, contentAlignment = Alignment.Center) {
                            Label(suggestion, 13, color = if (active) Night else Color.White)
                        }
                    }
                }
            }
        }
        Row(Modifier.offset(54.dp, 442.dp), horizontalArrangement = Arrangement.spacedBy(15.dp)) {
            val canSave = allowEmpty || editedText.isNotBlank()
            ActionPill("Save Changes", Modifier.focusRequester(save), color = if (canSave) Ice else Mist) { if (canSave) onSave(editedText.trim()) }
            ActionPill("Cancel", color = Mist, action = onDismiss)
        }
        ReelKeyboard(keyboard, input, label, false, ::write, ::erase) { editedText = "" }
    }
}

@Composable
fun DeleteProfileConfirmScreen(profileName: String, onDismiss: () -> Unit, onConfirmDelete: () -> Boolean) {
    val first = initialControl()
    var failed by remember { mutableStateOf(false) }
    ReelStage {
        NightSky(Coral, .5f, .55f, false)
        Column(Modifier.align(Alignment.Center).width(510.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(19.dp)) {
            Icon(Icons.Default.DeleteOutline, null, Modifier.size(45.dp), Coral)
            Heading("Delete profile?", 34)
            Text("Deleting $profileName permanently removes this profile’s viewing history and ratings.",
                color = Color.White, fontSize = 16.sp, textAlign = TextAlign.Center)
            if (failed) Label("Could not delete this profile. Try again.", 14, color = Coral)
            Row(horizontalArrangement = Arrangement.spacedBy(15.dp)) {
                ActionPill("Cancel", Modifier.focusRequester(first), Mist, onDismiss)
                ActionPill("Delete", color = Coral) { failed = !onConfirmDelete() }
            }
        }
    }
}

@Composable
fun ProfilePinEditorScreen(
    profileName: String,
    currentPin: String,
    onDismiss: () -> Unit,
    onSavePin: (String?) -> Unit
) {
    var existingPinVerified by remember(profileName) { mutableStateOf(currentPin.isBlank()) }
    var candidatePin by remember(profileName) { mutableStateOf<String?>(null) }
    var confirming by remember(profileName) { mutableStateOf(false) }
    var error by remember(profileName) { mutableStateOf<String?>(null) }
    var clearToken by remember(profileName) { mutableIntStateOf(0) }

    if (!existingPinVerified) {
        ProfilePinVerificationScreen(
            profileKey = "edit_$profileName",
            profileName = profileName,
            subtitle = "Enter your current PIN to change or turn off profile lock.",
            confirmLabel = "Continue",
            verifyPin = { NetflixViewModel.matchesProfilePin(currentPin, it) },
            onVerified = { existingPinVerified = true },
            onBack = onDismiss
        )
        return
    }

    ProfilePinEntryScreen(
        profileName = profileName,
        title = if (confirming) "Confirm your PIN" else if (currentPin.isBlank()) "Create a PIN" else "Choose a new PIN",
        subtitle = if (confirming) "Re-enter the 4 digits. Choose Done on the profile screen to save."
            else "Choose 4 digits to protect this profile.",
        confirmLabel = if (confirming) "Confirm PIN" else "Continue",
        entryKey = if (confirming) "confirm_$profileName" else "new_$profileName",
        clearEntryToken = clearToken,
        errorMessage = error,
        onInputChanged = { error = null },
        onBack = {
            if (confirming) { confirming = false; candidatePin = null; error = null }
            else onDismiss()
        },
        onRemovePin = if (currentPin.isNotBlank() && !confirming) ({ onSavePin(null) }) else null,
        onSubmit = { entered ->
            if (!confirming) {
                candidatePin = entered
                error = null
                confirming = true
            } else if (entered == candidatePin) {
                onSavePin(entered)
            } else {
                error = "The PINs do not match. Try again."
                clearToken++
            }
        }
    )
}
