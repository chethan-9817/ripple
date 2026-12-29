package com.example.ripple.ui.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.ripple.model.MessageLimits
import com.example.ripple.ui.components.AppButton
import com.example.ripple.ui.components.Gap
import com.example.ripple.ui.components.NameField
import com.example.ripple.ui.components.T
import com.example.ripple.ui.components.box
import com.example.ripple.ui.theme.LocalRipple

@Composable
private fun Card(title: String, content: @Composable () -> Unit) {
    val r = LocalRipple.current
    Column(Modifier.fillMaxWidth().box(r.base, 25, r.line).verticalScroll(rememberScrollState()).padding(18.dp)) {
        T(title, 20, weight = FontWeight.Bold, maxLines = 3)
        Gap(12)
        content()
    }
}

/** Asks before something that cannot be undone. */
@Composable
internal fun Confirm(title: String, text: String, button: String, onClose: () -> Unit, onConfirm: () -> Unit) = Dialog(onClose) {
    Card(title) {
        T(text, 14, LocalRipple.current.muted, FontWeight.Normal, maxLines = 8)
        Gap(22)
        AppButton(button) {
            // Closing may cancel the question, so the answer goes first.
            onConfirm()
            onClose()
        }
        Gap(10)
        AppButton("Cancel", primary = false, onClick = onClose)
    }
}

@Composable
internal fun EditName(title: String, initial: String, onClose: () -> Unit, onSave: (String) -> Unit) = Dialog(onClose) {
    EditNameCard(title, initial, onClose, onSave)
}

@Composable
internal fun EditNameCard(title: String, initial: String, onClose: () -> Unit, onSave: (String) -> Unit) = Card(title) {
    var name by rememberSaveable { mutableStateOf(initial) }
    NameField(title, name, 16, 57) { name = it.take(MessageLimits.MAX_NAME_LENGTH) }
    Gap(22)
    AppButton("Save", enabled = name.isNotBlank()) {
        onSave(name.trim())
        onClose()
    }
    Gap(10)
    AppButton("Cancel", primary = false, onClick = onClose)
}
