package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.NetflixViewModel
import com.example.ui.reel.*

@Composable
fun TvAuthScreen(viewModel: NetflixViewModel, onAuthenticated: (String) -> Unit, onSkipToGuest: () -> Unit) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var editingEmail by remember { mutableStateOf(true) }
    var reveal by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val emailField = initialControl()
    val passField = remember { FocusRequester() }
    val keyboard = remember { FocusRequester() }
    fun update(value: String) {
        if (busy) return
        failure = null
        if (editingEmail) email = value else password = value
    }
    fun activeText() = if (editingEmail) email else password
    fun signIn() {
        if (busy) return
        val address = email.trim()
        when {
            !isPlausibleEmail(address) -> failure = "Please enter a valid email address."
            password.length < 6 -> failure = "Password must be at least 6 characters."
            else -> {
                failure = null
                busy = true
                viewModel.signInWithEmail(address, password, onSuccess = {
                    busy = false
                    password = ""
                    onAuthenticated(it)
                }, onError = { busy = false; failure = it })
            }
        }
    }
    ReelStage(Modifier.testTag("tv_auth_screen_surface").hardwareText({ update(activeText() + it) }, { update(activeText().dropLast(1)) })) {
        NightSky(Ice, .74f, .4f, false)
        Column(Modifier.offset(54.dp, 46.dp).width(412.dp)) {
            Wordmark()
            Spacer(Modifier.height(26.dp))
            Heading("Sign in to your TV")
            Spacer(Modifier.height(10.dp))
            Label("Use your remote or a connected keyboard.", 15, color = Mist, bold = false)
            Spacer(Modifier.height(25.dp))
            EntryField("Email address", "name@example.com", email, Icons.Default.Email,
                editingEmail, emailField, keyboard) { editingEmail = true }
            Spacer(Modifier.height(15.dp))
            EntryField("Password", "Enter your password", if (reveal) password else "•".repeat(password.length),
                Icons.Default.Lock, !editingEmail, passField, keyboard) { editingEmail = false }
            Spacer(Modifier.height(10.dp))
            ActionPill(if (reveal) "Hide password" else "Show password",
                Modifier.focusProperties { right = keyboard }, Mist) { reveal = !reveal }
            Box(Modifier.height(53.dp).padding(top = 9.dp)) {
                failure?.let { Label(it, 13, color = Coral, lines = 2) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ActionPill(if (busy) "Signing in…" else "Sign In on TV", action = ::signIn)
                ActionPill("Browse as Guest", color = Mist) {
                    if (!busy) {
                        viewModel.setGuestMode()
                        onSkipToGuest()
                    }
                }
            }
        }
        ReelKeyboard(keyboard, if (editingEmail) emailField else passField,
            if (editingEmail) "Email address" else "Password", editingEmail,
            { update(activeText() + it) }, { update(activeText().dropLast(1)) }, { update("") })
    }
}

private fun isPlausibleEmail(input: String): Boolean {
    if (input.isBlank()) return false
    val at = input.indexOf('@')
    if (at <= 0 || at == input.length - 1) return false
    val local = input.substring(0, at)
    val domain = input.substring(at + 1)
    if (local.isBlank() || local.any { it.isWhitespace() }) return false
    if (domain.isBlank() || domain.any { it.isWhitespace() }) return false
    val lastDot = domain.lastIndexOf('.')
    if (lastDot <= 0 || lastDot == domain.length - 1) return false
    val tld = domain.substring(lastDot + 1)
    if (tld.length < 2) return false
    return true
}
