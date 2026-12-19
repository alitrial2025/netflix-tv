package com.example.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.Movie
import com.example.model.Profile
import com.example.ui.NetflixViewModel
import com.example.ui.components.*
import com.example.ui.reel.*
import com.example.ui.util.*
import kotlin.math.*

fun getMoviesForProfile(profileId: String, categoryRows: List<Pair<String, List<Movie>>>): List<Movie> {
    if (categoryRows.isEmpty()) return emptyList()
    val index = when (profileId) {
        "1" -> 0 // Trending Now
        "2" -> 1 // Popular Movies
        "3" -> 2 // Popular TV Series
        "4" -> 3 // Top Rated Blockbusters
        "5" -> 4 // Top Rated TV Shows
        // For arbitrary profile IDs, hash to a stable index so the same profile
        // always picks the same row across recompositions / app restarts.
        else -> ((profileId.hashCode() and Int.MAX_VALUE) % categoryRows.size)
    }
    val row = categoryRows.getOrNull(index) ?: categoryRows.first()
    return row.second
}

enum class ProfileScreenMode {
    LIST,
    PIN_UNLOCK,
    LOADING
}

@Composable
fun ProfileScreen(
    viewModel: NetflixViewModel,
    onProfileSelected: (Profile) -> Unit,
    onEditProfile: (String) -> Unit,
    onReturnHome: (() -> Unit)? = null
) {
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val userSubscription by viewModel.userSubscription.collectAsStateWithLifecycle()
    val isProfilesLoading by viewModel.isProfilesLoading.collectAsStateWithLifecycle()
    val profilesLoadError by viewModel.profilesLoadError.collectAsStateWithLifecycle()

    if ((profiles.isEmpty() && isProfilesLoading) || profilesLoadError != null) {
        ProfileSelectionLoadScreen(
            errorMessage = profilesLoadError,
            onReturnHome = onReturnHome,
            onRetry = { viewModel.listenToFirestoreProfiles() }
        )
        return
    }

    // Guests keep their explicit local setup flow. Signed-in users remain on
    // the picker, including a confirmed empty account, until they choose Add.
    if (profiles.isEmpty() && !viewModel.isUserLoggedIn()) {
        ProfileSetupWalkthroughScreen(
            viewModel = viewModel,
            onComplete = onProfileSelected,
            onCancel = onReturnHome
        )
        return
    }

    var screenMode by remember { mutableStateOf(ProfileScreenMode.LIST) }
    var activePinProfile by remember { mutableStateOf<Profile?>(null) }
    var activeLoadingProfile by remember { mutableStateOf<Profile?>(null) }

    androidx.activity.compose.BackHandler {
        when (screenMode) {
            ProfileScreenMode.PIN_UNLOCK -> {
                screenMode = ProfileScreenMode.LIST
                activePinProfile = null
            }
            ProfileScreenMode.LOADING -> {
                // Don't allow back during the loading transition; let it finish.
            }
            // A startup picker is the root. A picker opened from the avatar can return.
            ProfileScreenMode.LIST -> onReturnHome?.invoke()
        }
    }

    var previouslyFocusedIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    var focusedIndex by remember { mutableIntStateOf(previouslyFocusedIndex ?: 0) }
    var isPencilFocused by remember { mutableStateOf(false) }
    var newlyAddedProfileId by remember { mutableStateOf<String?>(null) }
    var profileNotificationMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        // A fresh entry gets its own quiet window, including automatic navigation
        // from Splash. Optional catalog/artwork work waits behind the first input.
        HomeStartupGate.onInteraction()
    }

    val canAddProfile = !isProfilesLoading && profilesLoadError == null &&
        profiles.size < userSubscription.maxProfiles
    val totalItems = profiles.size + (if (canAddProfile) 1 else 0)

    val profileFocusRequesters = remember(totalItems) {
        List(totalItems) { FocusRequester() }
    }
    val pencilFocusRequesters = remember(profiles.size) {
        List(profiles.size) { FocusRequester() }
    }

    fun handleProfileClick(profile: Profile) {
        if (screenMode != ProfileScreenMode.LIST) return
        // Save which profile the user is interacting with so focus can be
        // restored when the PIN/loading flow completes (point #6).
        previouslyFocusedIndex = focusedIndex
        if (!profile.pin.isNullOrBlank()) {
            activePinProfile = profile
            screenMode = ProfileScreenMode.PIN_UNLOCK
        } else {
            activeLoadingProfile = profile
            screenMode = ProfileScreenMode.LOADING
        }
    }

    // A single focus handoff covers first entry, PIN dismissal, and a newly added
    // profile. Waiting for one frame attaches the requesters without a visible timer.
    LaunchedEffect(screenMode, totalItems, newlyAddedProfileId) {
        if (screenMode != ProfileScreenMode.LIST || totalItems == 0) return@LaunchedEffect
        val newIndex = newlyAddedProfileId?.let { id -> profiles.indexOfFirst { it.id == id } } ?: -1
        if (newlyAddedProfileId != null && newIndex < 0) return@LaunchedEffect
        val targetIndex = if (newIndex >= 0) newIndex else
            (previouslyFocusedIndex ?: focusedIndex).coerceIn(0, totalItems - 1)
        repeat(2) {
            withFrameNanos { }
            try {
                profileFocusRequesters[targetIndex].requestFocus()
                focusedIndex = targetIndex
                isPencilFocused = false
                previouslyFocusedIndex = null
                if (newIndex >= 0) newlyAddedProfileId = null
                return@LaunchedEffect
            } catch (_: IllegalStateException) {
                // A replacement AnimatedContent child may attach one frame later.
            }
        }
    }

    // Auto-dismiss notification pill
    LaunchedEffect(profileNotificationMessage) {
        if (profileNotificationMessage != null) {
            kotlinx.coroutines.delay(2800)
            profileNotificationMessage = null
        }
    }

    fun handleAddProfile() {
        if (!canAddProfile) {
            profileNotificationMessage = "Profile limit reached (${userSubscription.maxProfiles})"
            return
        }
        try {
            val existingAvatars = profiles.mapNotNull { it.avatarUrl }.toSet()
            val nextAvatar = ProfileIcons.ICONS.firstOrNull { it !in existingAvatars }
                ?: ProfileIcons.ICONS.getOrNull(profiles.size % ProfileIcons.ICONS.size)
            val palette = listOf(
                Color(0xFFE50914), // Netflix Red
                Color(0xFF0071EB), // Royal Blue
                Color(0xFF22B14C), // Emerald Green
                Color(0xFFFF9900), // Amber Orange
                Color(0xFF9B51E0), // Purple
                Color(0xFF00A8E8), // Cyan
                Color(0xFFE91E63)  // Magenta
            )
            val nextColor = palette.getOrElse(profiles.size % palette.size) { Color(0xFFE50914) }
            val nextName = "Profile ${profiles.size + 1}"

            val newProfile = viewModel.addProfile(
                name = nextName,
                avatarUrl = nextAvatar,
                avatarColor = nextColor,
                isKid = false
            )
            newlyAddedProfileId = newProfile.id
            profileNotificationMessage = "${newProfile.name} added"
        } catch (e: Exception) {
            android.util.Log.e("ProfileScreen", "Failed to add profile", e)
            profileNotificationMessage = "Unable to add profile"
        }
    }

    // The preview collects catalog updates in its own composition scope. Focus
    // movement never rebuilds the artwork, logo requests or genre metadata.
    val previewProfile = rememberUpdatedState(profiles.getOrNull(focusedIndex))

    AnimatedContent(
        targetState = if (screenMode == ProfileScreenMode.LOADING) ProfileScreenMode.LOADING else ProfileScreenMode.LIST,
        transitionSpec = {
            if (targetState == ProfileScreenMode.LOADING) {
                fadeIn(tween(350, easing = FastOutSlowInEasing)).togetherWith(fadeOut(tween(200)))
            } else {
                fadeIn(tween(250)).togetherWith(fadeOut(tween(200)))
            }
        },
        label = "ProfileScreenModeTransition"
    ) { mode ->
        when (mode) {
            ProfileScreenMode.LOADING -> {
                activeLoadingProfile?.let { loadProf ->
                    ProfileLoadingScreen(
                        profile = loadProf,
                        viewModel = viewModel,
                        onReadyToNavigate = {
                            onProfileSelected(loadProf)
                        }
                    )
                }
            }

            else -> {
                ReelStage {
                    val current = focusedIndex.coerceIn(0, (totalItems - 1).coerceAtLeast(0))
                    val position = reelPosition(current)
                    val selected = profiles.getOrNull(current)
                    val accent by animateColorAsState(selected?.let { lerp(it.avatarColor, Color.White, .52f) }
                        ?: Ice, tween(250), label = "Portrait light")
                    NightSky(accent, .79f, .47f)
                    ProfilePreview(viewModel, previewProfile, screenMode)
                    Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(
                        0f to Night, .26f to Night.copy(.97f), .53f to Night.copy(.77f), .86f to Color.Transparent)))
                    Canvas(Modifier.fillMaxSize()) {
                        val center = Offset((-254).dp.toPx(), 270.dp.toPx())
                        val radius = 441.dp.toPx()
                        drawCircle(accent.copy(.32f), radius, center, style = Stroke(1.dp.toPx()))
                        for (i in -39..39) {
                            val ray = Offset(cos(i * .016f), sin(i * .016f))
                            drawLine(accent.copy(.56f), center + ray * (radius + 8.dp.toPx()),
                                center + ray * (radius + (if (i % 5 == 0) 17 else 12).dp.toPx()), 1.dp.toPx())
                        }
                    }
                    Box(Modifier.offset(38.dp, 26.dp)) { Wordmark() }
                    Heading("Who's watching?", 34, Modifier.offset(282.dp, 64.dp))
                    if (totalItems > 0) {
                        Kicker("${current + 1}  /  $totalItems", accent, Modifier.offset(282.dp, 116.dp))
                        Box(Modifier.offset(123.dp, 206.dp).size(128.dp)
                            .background(Night, CircleShape).border(3.dp, if (isPencilFocused) accent else Color.White, CircleShape))
                    }
                    profiles.forEachIndexed { i, profile ->
                        key(profile.id) {
                            ProfileSelectionRow(profile, i, i == current, i == current && isPencilFocused,
                                profileFocusRequesters[i], pencilFocusRequesters[i],
                                profileFocusRequesters.getOrNull(i - 1), profileFocusRequesters.getOrNull(i + 1),
                                { focusedIndex = i; isPencilFocused = false },
                                { focusedIndex = i; isPencilFocused = true },
                                { focusedIndex = i; handleProfileClick(profile) },
                                { previouslyFocusedIndex = i; onEditProfile(profile.id) }, position)
                        }
                    }
                    if (canAddProfile) {
                        val index = profiles.size
                        Box(Modifier.portraitSlot(index, position).focusRequester(profileFocusRequesters[index])
                            .onFocusChanged { if (it.isFocused) { focusedIndex = index; isPencilFocused = false } }
                            .focusProperties {
                                up = profileFocusRequesters.getOrNull(index - 1) ?: FocusRequester.Cancel
                                down = FocusRequester.Cancel
                            }.tvAction("Add Profile", current == index, ::handleAddProfile)
                            .background(Color(0xFF283444), CircleShape), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Add, null, Modifier.size(54.dp), Color.White)
                        }
                        if (current == index) Heading("Add Profile", 30, Modifier.offset(282.dp, 251.dp))
                    }
                    if (totalItems == 0) Label("No profiles available", 17, Modifier.offset(282.dp, 255.dp))
                    profileNotificationMessage?.let {
                        Label(it, 14, Modifier.align(Alignment.TopEnd).padding(30.dp)
                            .background(Night, CircleShape).padding(18.dp, 10.dp))
                    }
                }
                // 5. PIN Unlock Modal Overlay
                androidx.compose.animation.AnimatedVisibility(
                    visible = screenMode == ProfileScreenMode.PIN_UNLOCK && activePinProfile != null,
                    enter = fadeIn(tween(TvMotion.duration(280))),
                    exit = fadeOut(tween(TvMotion.duration(220))),
                    modifier = Modifier.fillMaxSize().zIndex(30f)
                ) {
                    activePinProfile?.let { pinProf ->
                        ProfilePinUnlockScreen(
                            profile = pinProf,
                            onBack = {
                                screenMode = ProfileScreenMode.LIST
                                activePinProfile = null
                            },
                            onUnlockSuccess = {
                                activeLoadingProfile = pinProf
                                screenMode = ProfileScreenMode.LOADING
                            },
                            onVerifyPin = { entered -> viewModel.verifyPin(pinProf.id, entered) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileSelectionLoadScreen(errorMessage: String?, onReturnHome: (() -> Unit)?, onRetry: () -> Unit) {
    val retryRequester = remember { FocusRequester() }
    androidx.activity.compose.BackHandler { onReturnHome?.invoke() }
    LaunchedEffect(errorMessage) {
        if (errorMessage != null) {
            withFrameNanos { }
            runCatching { retryRequester.requestFocus() }
        }
    }
    ReelStage {
        NightSky(Lilac, .5f, .5f, false)
        Column(Modifier.align(Alignment.Center).width(540.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Wordmark()
            Heading("Who's watching?")
            if (errorMessage == null) {
                NetflixSpinner(size = 42.dp)
                Label("Loading profiles…", 16, color = Mist)
            } else {
                Text(errorMessage, color = Mist, fontSize = 16.sp, textAlign = TextAlign.Center)
                ActionPill("Retry", Modifier.focusRequester(retryRequester), action = onRetry)
            }
        }
    }
}

@Composable
fun ProfilePinUnlockScreen(
    profile: Profile,
    onBack: () -> Unit,
    onUnlockSuccess: () -> Unit,
    onVerifyPin: (String) -> Boolean
) {
    ProfilePinVerificationScreen(
        profileKey = profile.id,
        profileName = profile.name,
        avatarUrl = profile.avatarUrl,
        verifyPin = onVerifyPin,
        onVerified = onUnlockSuccess,
        onBack = onBack
    )
}

@Composable
fun ProfileLoadingScreen(
    profile: Profile,
    viewModel: NetflixViewModel,
    onReadyToNavigate: () -> Unit
) {
    LaunchedEffect(profile) {
        try {
            viewModel.selectProfile(profile)
        } catch (e: Exception) {
            android.util.Log.e("ProfileLoadingScreen", "selectProfile failed", e)
        }
        kotlinx.coroutines.delay(650)
        onReadyToNavigate()
    }

    ReelStage {
        NightSky(lerp(profile.avatarColor, Color.White, .46f), .5f, .5f, false)
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(19.dp)) {
            Portrait(profile.name, profile.avatarUrl, profile.avatarColor, 130)
            Heading(profile.name, 27)
            NetflixSpinner(size = 32.dp)
        }
    }
}

@Composable
private fun ProfilePreview(
    viewModel: NetflixViewModel,
    focusedProfile: State<Profile?>,
    screenMode: ProfileScreenMode
) {
    val context = LocalContext.current
    val lowMemory = remember(context) { TvImagePolicy.isLowMemoryDevice(context) }
    var debouncedFocusedProfile by remember { mutableStateOf(focusedProfile.value) }
    var artworkAllowed by remember { mutableStateOf(false) }

    LaunchedEffect(focusedProfile.value, screenMode) {
        if (screenMode != ProfileScreenMode.LIST) return@LaunchedEffect
        kotlinx.coroutines.delay(180L)
        // Avatars and the focus ring draw first. Rapid input keeps the current
        // backdrop intact instead of launching a new full-screen decode per key.
        HomeStartupGate.awaitBrowsingIdle()
        debouncedFocusedProfile = focusedProfile.value
        artworkAllowed = true
    }

    val categoryRows by viewModel.categoryRows.collectAsStateWithLifecycle()
    val profileMovies = remember(debouncedFocusedProfile?.id, categoryRows) {
        debouncedFocusedProfile?.let { profile ->
            val films = getMoviesForProfile(profile.id, categoryRows)
            if (profile.isKid) films.filter { com.example.model.isKidSafeMovie(it) } else films
        }.orEmpty()
    }
    var currentMovieIndex by remember(debouncedFocusedProfile?.id) { mutableIntStateOf(0) }
    val activeMovie = profileMovies.getOrNull(currentMovieIndex) ?: profileMovies.firstOrNull()
    LaunchedEffect(profileMovies, screenMode, artworkAllowed) {
        if (!artworkAllowed || profileMovies.isEmpty() || screenMode != ProfileScreenMode.LIST) return@LaunchedEffect
        while (true) {
            kotlinx.coroutines.delay(15_000)
            HomeStartupGate.awaitBrowsingIdle()
            currentMovieIndex = (currentMovieIndex + 1) % profileMovies.size
        }
    }
    if (!artworkAllowed || activeMovie == null || focusedProfile.value?.isKid != debouncedFocusedProfile?.isKid) return
    val pan = remember { Animatable(0f) }
    LaunchedEffect(screenMode, lowMemory) {
        if (!lowMemory && screenMode == ProfileScreenMode.LIST)
            pan.animateTo(1f, infiniteRepeatable(tween(24000, easing = LinearEasing), RepeatMode.Reverse))
    }
    Box(Modifier.fillMaxSize()) {
        ReadyArtwork(heroRequest(activeMovie), activeMovie.title,
            Modifier.align(Alignment.CenterEnd).size(766.dp, 540.dp).graphicsLayer {
                scaleX = 1.06f; scaleY = scaleX
                translationX = -size.width * .025f * pan.value
            }, animateReplacement = !lowMemory)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Night.copy(.42f),
            .37f to Color.Transparent, .6f to Night.copy(.15f), 1f to Night)))
        Column(Modifier.align(Alignment.BottomEnd).padding(end = 46.dp, bottom = 37.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            TitleArt(activeMovie, viewModel, Modifier.size(238.dp, 88.dp), 20, center = true)
            Label(listOf(activeMovie.year, activeMovie.type, activeMovie.duration)
                .filter { it.isNotBlank() }.joinToString("   ·   "), 13, color = Mist)
        }
    }
}

// Every avatar owns a real focus target. Only the layer transforms move during travel.
private fun Modifier.portraitSlot(index: Int, position: State<Float>) =
    offset(130.dp, 213.dp).size(114.dp).graphicsLayer {
        val d = index - position.value
        val angle = (d * .24f + d.coerceIn(-1f, 1f) * .048f).coerceIn(-1.4f, 1.4f)
        translationX = (441f * (cos(angle) - 1f)) * density
        translationY = 441f * sin(angle) * density
        scaleX = .62f + .38f * expansion(d)
        scaleY = scaleX
        alpha = (1f - abs(d) * .24f).coerceIn(0f, 1f)
    }

@Composable
internal fun ProfileSelectionRow(
    profile: Profile,
    index: Int,
    isCurrentFocused: Boolean,
    isCurrentPencilFocused: Boolean,
    cardFocusRequester: FocusRequester,
    pencilFocusRequester: FocusRequester,
    previousFocusRequester: FocusRequester?,
    nextFocusRequester: FocusRequester?,
    onAvatarFocused: () -> Unit,
    onPencilFocused: () -> Unit,
    onProfileClick: () -> Unit,
    onEditClick: () -> Unit,
    position: State<Float> = remember { mutableFloatStateOf(index.toFloat()) }
) {
    Box(Modifier.portraitSlot(index, position).focusRequester(cardFocusRequester)
        .focusProperties {
            up = previousFocusRequester ?: FocusRequester.Cancel
            down = nextFocusRequester ?: FocusRequester.Cancel
            right = if (isCurrentFocused) pencilFocusRequester else FocusRequester.Cancel
        }.onFocusChanged { if (it.isFocused) onAvatarFocused() }
        .tvAction(profile.name, isCurrentFocused && !isCurrentPencilFocused, onProfileClick)) {
        Portrait(profile.name, profile.avatarUrl, profile.avatarColor, 114)
        if (!profile.pin.isNullOrBlank()) {
            Box(Modifier.align(Alignment.BottomEnd).size(32.dp).background(Night, CircleShape),
                contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Lock, "Locked", Modifier.size(19.dp), Color.White)
            }
        }
    }
    if (isCurrentFocused) {
        Column(Modifier.offset(282.dp, 199.dp).width(315.dp)) {
            Kicker(if (profile.isKid) "Kids" else profile.language, Cream)
            Heading(profile.name, if (profile.name.length > 14) 26 else 38, Modifier.padding(vertical = 9.dp))
            Row(Modifier.focusRequester(pencilFocusRequester).focusProperties {
                left = cardFocusRequester
                up = previousFocusRequester ?: FocusRequester.Cancel
                down = nextFocusRequester ?: FocusRequester.Cancel
            }.onFocusChanged { if (it.isFocused) onPencilFocused() }
                .background(if (isCurrentPencilFocused) Color.White else Frost, CircleShape)
                .tvAction("Edit ${profile.name} profile", isCurrentPencilFocused, onEditClick)
                .padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                val ink = if (isCurrentPencilFocused) Night else Color.White
                Icon(Icons.Default.Edit, null, Modifier.size(16.dp), ink)
                Label("Edit profile", 14, Modifier.padding(start = 7.dp), ink)
            }
        }
    }
}
