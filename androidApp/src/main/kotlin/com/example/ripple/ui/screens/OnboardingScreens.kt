package com.example.ripple.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ripple.ui.components.*
import com.example.ripple.ui.theme.LocalRipple

@Composable
fun LoginScreen(button: String, note: String, bad: Boolean = false, enabled: Boolean = true, onContinue: () -> Unit) = RippleButtonScreen({}, button, onContinue, enabled = enabled, headerGap = 22) {
    val r = LocalRipple.current
    Box(Modifier.fillMaxWidth().wrapContentWidth(unbounded = true).size(350.dp, 320.dp)) {
        Canvas(Modifier.size(350.dp, 320.dp)) {
            val center = Offset(175.dp.toPx(), 159.dp.toPx())
            listOf(68f, 89f, 110f, 131f).forEach { drawCircle(r.line, (it - 0.5f).dp.toPx(), center, style = Stroke(1.dp.toPx())) }
            drawCircle(r.wash, 47.dp.toPx(), center)
            drawCircle(r.accent, 46.5.dp.toPx(), center, style = Stroke(1.dp.toPx()))
            listOf(Triple(270.5f, 62.5f, 3.5f), Triple(68.5f, 213.5f, 4.5f), Triple(237f, 250f, 3f)).forEach { (x, y, radius) ->
                drawCircle(r.mint, radius.dp.toPx(), Offset(x.dp.toPx(), y.dp.toPx()))
            }
        }
        Box(Modifier.offset(143.dp, 127.dp).size(64.dp).box(r.primary, 23)) {
            Symbol('≋', 47, r.onPrimary, Modifier.offset(18.5.dp, 1.dp))
        }
    }
    Gap(25)
    Eyebrow("01 / LOCAL CONNECTION", Modifier.padding(start = 1.dp))
    Gap(12)
    BigTitle("Good things", "are close.")
    Gap(18)
    T("Meet and message nearby people, even when there’s no internet.", 16, r.muted, FontWeight.Normal, Modifier.padding(start = 2.dp).width(329.dp), maxLines = 4)
    Gap(46)
    Eyebrow(note, Modifier.padding(start = 1.dp), if (bad) r.bad else r.muted)
}

/** The largest title. It follows the screen width, not the font setting, so each line always fits. */
@Composable
private fun BigTitle(vararg lines: String) = BoxWithConstraints(Modifier.fillMaxWidth().offset(x = (-1).dp)) {
    val scale = minOf(1f, maxWidth / 350.dp)
    val style = with(LocalDensity.current) {
        rippleText(61, LocalRipple.current.ink, FontWeight.Bold)
            .copy(fontSize = (61.dp * scale).toSp(), letterSpacing = ((-3.4f).dp * scale).toSp(), lineHeight = (76.dp * scale).toSp())
    }
    Column {
        lines.forEach { line ->
            Box(Modifier.height(60.dp * scale).wrapContentHeight(unbounded = true)) { Text(line, style = style, maxLines = 1, softWrap = false) }
        }
    }
}

@Composable
private fun Steps(done: Int) {
    val r = LocalRipple.current
    Gap(2)
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        repeat(3) { Box(Modifier.size(24.dp, 4.dp).box(if (it < done) r.primary else r.line, 3)) }
    }
    Gap(12)
    Eyebrow("STEP $done OF 3")
}

@Composable
fun NameScreen(name: String, onName: (String) -> Unit, hint: String, enabled: Boolean, onBack: (() -> Unit)?, onContinue: () -> Unit) =
    RippleButtonScreen({ BackHeader("Your name", onBack) }, "Continue  →", onContinue, enabled = enabled) {
        Steps(2)
        Gap(25)
        PageTitle("THE INTRODUCTION", "What should we call you?", "This is the name people nearby will see.", 36)
        Gap(53)
        Eyebrow("DISPLAY NAME")
        Gap(10)
        NameField("Display name", name, 16, 57) { onName(it.take(50)) }
        Gap(13)
        T(hint, 12, LocalRipple.current.muted)
    }

@Composable
fun PermissionsScreen(items: List<Triple<String, String, String>>, onBack: (() -> Unit)?, onNotNow: () -> Unit, onAllow: () -> Unit) =
    RippleButtonScreen({ BackHeader("Permissions", onBack) }, "Allow and open Ripple  →", onAllow) {
        Steps(3)
        Gap(26)
        PageTitle("DISCOVERY", "Get connected", "Ripple uses these permissions to find and message devices near you.", 36)
        Gap(42)
        Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
            items.forEach { (symbol, title, text) -> SymbolRow(symbol, title, text) }
        }
        Gap(27)
        StatusBanner("Your exact location is not shared.")
        Gap(if (items.size > 2) 27 else 95)
        AppButton("Not now", primary = false, onClick = onNotNow)
    }
