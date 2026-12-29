package com.example.ripple

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.tooling.preview.Preview
import com.example.ripple.debug.DebugApp
import com.example.ripple.preview.DesignPreview

private enum class Show {
    APP,
    /** The Figma prototype with its sample people. */
    DESIGN,
    /** Plain screens with a button for every action. */
    LOGIC,
}

/** What the debug app opens. The release app always opens the real app. */
private val show = Show.APP

@Composable
fun RippleRoot() = when (show) {
    Show.APP -> RippleHost()
    Show.DESIGN -> DesignPreviewWithSwitch()
    Show.LOGIC -> DebugApp()
}

@Preview
@Composable
private fun DesignPreviewWithSwitch() {
    var dark by rememberSaveable { mutableStateOf(true) }
    DesignPreview(dark, { dark = it }, backHandler = { enabled, onBack -> BackHandler(enabled, onBack) })
}
