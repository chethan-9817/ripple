package com.example.ripple.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.example.ripple.R

/** The colours of the Figma design. Every screen uses these names, so one screen works in both modes. */
@Immutable
data class RippleColors(
    val isDark: Boolean,
    /** Behind everything, and inside text fields. */
    val base: Color,
    /** Cards, headers and the tab bar. */
    val panel: Color,
    /** Icon tiles, second buttons and our own messages. */
    val wash: Color,
    val line: Color,
    val ink: Color,
    val muted: Color,
    val accent: Color,
    val primary: Color,
    val onPrimary: Color,
    /** Online and connected. */
    val mint: Color,
    val mintWash: Color,
    /** Failed and blocked. */
    val bad: Color,
    val badWash: Color,
)

val DarkRipple = RippleColors(
    isDark = true,
    base = Color(0xFF0D1124),
    panel = Color(0xFF171E36),
    wash = Color(0xFF202E52),
    line = Color(0xFF303A57),
    ink = Color(0xFFF4F6FF),
    muted = Color(0xFFACB9D7),
    accent = Color(0xFFA9C5FF),
    primary = Color(0xFFA7C5FF),
    onPrimary = Color(0xFF102052),
    mint = Color(0xFF83EACB),
    mintWash = Color(0xFF173631),
    bad = Color(0xFFFFAEBD),
    badWash = Color(0xFF492337),
)

val LightRipple = RippleColors(
    isDark = false,
    base = Color(0xFFEEF2FC),
    panel = Color(0xFFFFFFFF),
    wash = Color(0xFFE4ECFE),
    line = Color(0xFFD2DBF0),
    ink = Color(0xFF101A35),
    muted = Color(0xFF4D5D7D),
    accent = Color(0xFF254DB1),
    primary = Color(0xFF315AD0),
    onPrimary = Color(0xFFFFFFFF),
    mint = Color(0xFF116450),
    mintWash = Color(0xFFD8F5EB),
    bad = Color(0xFF9F2C48),
    badWash = Color(0xFFFDE7ED),
)

val LocalRipple = staticCompositionLocalOf { DarkRipple }

val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

@Composable
fun RippleTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    val r = if (darkTheme) DarkRipple else LightRipple
    val scheme = if (darkTheme) darkColorScheme() else lightColorScheme()
    CompositionLocalProvider(LocalRipple provides r) {
        MaterialTheme(
            colorScheme = scheme.copy(
                primary = r.primary, onPrimary = r.onPrimary,
                background = r.base, onBackground = r.ink,
                surface = r.panel, onSurface = r.ink,
                surfaceVariant = r.wash, onSurfaceVariant = r.muted,
                outline = r.line, error = r.bad,
            ),
            content = content,
        )
    }
}
