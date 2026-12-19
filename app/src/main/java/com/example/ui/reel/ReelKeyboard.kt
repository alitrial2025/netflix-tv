package com.example.ui.reel

import android.view.KeyEvent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.unit.dp
import com.example.ui.util.TvKeyPacer

@Composable
internal fun EntryField(label: String, placeholder: String, value: String, icon: ImageVector,
                        active: Boolean, requester: FocusRequester, keyboard: FocusRequester,
                        below: FocusRequester = FocusRequester.Default, select: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    Column {
        Label(label, 14, color = if (active) Ice else Mist)
        Spacer(Modifier.height(7.dp))
        Row(Modifier.fillMaxWidth().height(51.dp).background(Frost, shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) Color.White else if (active) Ice else Frost, shape)
            .focusRequester(requester).focusProperties { right = keyboard; down = below }
            .onFocusChanged { focused = it.isFocused; if (focused) select() }
            .tvAction(label, active) { select(); keyboard.requestFocus() }.padding(horizontal = 15.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(21.dp), if (active) Ice else Mist)
            Label(value.takeLast(34).ifBlank { placeholder }, 15, Modifier.weight(1f).padding(horizontal = 12.dp),
                if (value.isEmpty()) Mist else Color.White, false)
            if (active) Box(Modifier.size(2.dp, 20.dp).background(Ice))
        }
    }
}

internal fun Modifier.hardwareText(write: (String) -> Unit, erase: () -> Unit) = onPreviewKeyEvent {
    val e = it.nativeKeyEvent
    when {
        e.action != KeyEvent.ACTION_DOWN -> false
        e.keyCode == KeyEvent.KEYCODE_DEL -> { erase(); true }
        e.unicodeChar in 32..65535 && e.unicodeChar != 127 -> { write(e.unicodeChar.toChar().toString()); true }
        else -> false
    }
}

@Composable
internal fun ReelKeyboard(requester: FocusRequester, field: FocusRequester, label: String,
                          email: Boolean, write: (String) -> Unit, erase: () -> Unit, clear: () -> Unit) {
    var upper by remember { mutableStateOf(false) }
    var symbols by remember { mutableStateOf(false) }
    var cursor by remember { mutableIntStateOf(0) }
    var focused by remember { mutableStateOf(false) }
    val pacer = remember { TvKeyPacer() }
    val chars = if (symbols) "!?#%&*()[]{}/+=:;@_-.,'~<>^|$£€¥0123456789"
        else (if (upper) "ABCDEFGHIJKLMNOPQRSTUVWXYZ" else "abcdefghijklmnopqrstuvwxyz") + "0123456789@._-!'"
    val keys = chars.map { it.toString() } + listOf(if (upper) "abc" else "ABC", if (symbols) "123" else "#+=",
        "Space", "Delete", "Clear") + if (email) listOf("@gmail.com", "@yahoo.com", ".com") else emptyList()
    val index = cursor.coerceIn(keys.indices)
    val rows = listOf(7, 7, 7, 7, 7, 7, 5) + if (email) listOf(3) else emptyList()
    fun activate(i: Int) {
        cursor = i
        when (i) {
            42 -> { upper = !upper; symbols = false }
            43 -> symbols = !symbols
            44 -> write(" ")
            45 -> erase()
            46 -> clear()
            else -> write(keys[i])
        }
    }
    Column(Modifier.offset(538.dp, 63.dp).width(373.dp).focusRequester(requester)
        .onFocusChanged { focused = it.isFocused }.onPreviewKeyEvent {
            val event = it.nativeKeyEvent
            val code = event.keyCode
            if (code !in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_RIGHT && !code.isOk())
                return@onPreviewKeyEvent false
            if (event.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent true
            if (code.isOk()) {
                if (event.repeatCount == 0) activate(index)
                return@onPreviewKeyEvent true
            }
            if (!pacer.accept(code, repeatCount = event.repeatCount)) return@onPreviewKeyEvent true
            val row = if (index < 42) index / 7 else if (index < 47) 6 else 7
            val start = rows.take(row).sum()
            val col = index - start
            when (code) {
                KeyEvent.KEYCODE_DPAD_LEFT -> if (col == 0) field.requestFocus() else cursor = index - 1
                KeyEvent.KEYCODE_DPAD_RIGHT -> if (col + 1 < rows[row]) cursor = index + 1
                else -> {
                    val target = row + if (code == KeyEvent.KEYCODE_DPAD_UP) -1 else 1
                    if (target in rows.indices) cursor = rows.take(target).sum() +
                        ((col + .5f) * rows[target] / rows[row]).toInt()
                }
            }
            true
        }.focusable(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Kicker(label, if (focused) Ice else Mist, Modifier.padding(bottom = 8.dp))
        rows.forEachIndexed { r, count ->
            val start = rows.take(r).sum()
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(count) { c ->
                    val i = start + c
                    val on = focused && index == i
                    Box(Modifier.weight(1f).height(42.dp).background(
                        if (on) Color.White else if (r < 6) Color.White.copy(.095f) else Ice.copy(.14f),
                        RoundedCornerShape(11.dp)).selectableTile(keys[i], on) { activate(i) },
                        contentAlignment = Alignment.Center) {
                        Label(keys[i], if (r < 6) 18 else 13, color = if (on) Night else Color.White)
                    }
                }
            }
        }
    }
}
