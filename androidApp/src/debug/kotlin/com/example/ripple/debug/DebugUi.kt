package com.example.ripple.debug

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.ripple.model.Reachability

@Composable
internal fun Page(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        content()
    }
}

@Composable
internal fun Action(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled) { Text(label) }
}

@Composable
internal fun Line(title: String, detail: String = "", onClick: () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp)) {
        Text(title)
        if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodySmall)
    }
    HorizontalDivider()
}

@Composable
internal fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
internal fun Field(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(value, onChange, Modifier.fillMaxWidth(), label = { Text(label) })
}

/** A text field with a button that uses what was typed. */
@Composable
internal fun Submit(label: String, button: String, initial: String = "", onSubmit: (String) -> Unit) {
    var text by remember(initial) { mutableStateOf(initial) }
    Field(label, text) { text = it }
    Action(button, enabled = text.isNotBlank()) { onSubmit(text) }
}

internal fun describe(reachability: Reachability, hops: Int?, lastSeen: Long?): String = when (reachability) {
    Reachability.DIRECT -> "Nearby"
    Reachability.MULTI_HOP -> "${hops ?: "?"} hops away"
    Reachability.UNKNOWN ->
        if (lastSeen == null) "Not seen yet" else "Last seen ${(System.currentTimeMillis() - lastSeen) / 60_000} min ago"
}
