package com.example.ripple

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.core.view.WindowCompat
import com.example.ripple.data.SettingsRepository
import com.example.ripple.data.ThemeMode
import com.example.ripple.ui.app.AppRoot
import com.example.ripple.ui.theme.RippleTheme
import kotlinx.coroutines.launch
import org.koin.core.context.GlobalContext

/** Shows the screens in the saved mode, and saves the mode when the switch in Settings is used. */
@Composable
fun RippleHost() {
    val repository = remember { GlobalContext.get().get<SettingsRepository>() }
    // Null until the saved settings are read, so the wrong mode never flashes.
    val settings by repository.settings.collectAsState(null)
    val theme = settings?.theme ?: return
    val dark = when (theme) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val scope = rememberCoroutineScope()
    val window = LocalActivity.current?.window
    // Dark clock and icons on the light screens, and the other way round.
    if (window != null) SideEffect {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
    RippleTheme(dark) {
        AppRoot(dark) { scope.launch { repository.setTheme(if (it) ThemeMode.DARK else ThemeMode.LIGHT) } }
    }
}