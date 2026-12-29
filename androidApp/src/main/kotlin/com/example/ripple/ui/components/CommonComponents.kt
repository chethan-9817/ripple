package com.example.ripple.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ripple.R
import com.example.ripple.ui.theme.Inter
import com.example.ripple.ui.theme.LocalRipple
import com.example.ripple.ui.theme.RippleIcon
import com.example.ripple.ui.theme.RippleSymbols
import kotlin.math.roundToInt

/** Line heights in the design are 1.25 times the font size, in whole units. */
private fun lineHeight(size: Int) = if (size == 61) 60f else (size * 1.25f + 0.24f).roundToInt().toFloat()

fun rippleText(size: Int, color: Color, weight: FontWeight, spacing: Float = 0f, align: TextAlign = TextAlign.Start) =
    TextStyle(
        color = color, fontFamily = Inter, fontSize = size.sp, fontWeight = weight,
        letterSpacing = spacing.sp, lineHeight = lineHeight(size).sp, textAlign = align,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )

@Composable
fun T(
    text: String, size: Int, color: Color = LocalRipple.current.ink, weight: FontWeight = FontWeight.Medium,
    modifier: Modifier = Modifier, spacing: Float = 0f, align: TextAlign = TextAlign.Start, maxLines: Int = 1,
) = Text(text, modifier, style = rippleText(size, color, weight, spacing, align), maxLines = maxLines, overflow = TextOverflow.Ellipsis)

/** Small spaced capitals above a section. */
@Composable
fun Eyebrow(text: String, modifier: Modifier = Modifier, color: Color = LocalRipple.current.accent) =
    T(text, 10, color, FontWeight.Bold, modifier, spacing = 1.7f)

@Composable
fun Gap(height: Int) = Spacer(Modifier.height(height.dp))

/** One symbol, in the same place a letter of this size would be. */
@Composable
fun Symbol(char: Char, size: Int, color: Color, modifier: Modifier = Modifier) {
    val symbol = RippleSymbols[char] ?: return T(char.toString(), size, color, FontWeight.SemiBold, modifier)
    val density = LocalDensity.current
    val line = lineHeight(size)
    val (w, h) = with(density) { (size * symbol.advance / 1000).sp.toDp() to line.sp.toDp() }
    Canvas(modifier.size(w, h)) {
        val unit = size.sp.toPx() / 1000
        // Where Inter puts the baseline inside a line of this height.
        val baseline = this.size.height / 2 + size.sp.toPx() * 0.3638f
        withTransform({ translate(0f, baseline); scale(unit, unit, Offset.Zero) }) {
            drawPath(symbol.path, color)
        }
    }
}

/** Text that may start with a symbol Inter does not have, such as "✦  Demo assistant". */
@Composable
fun SymbolText(text: String, size: Int, color: Color, weight: FontWeight, modifier: Modifier = Modifier, spacing: Float = 0f) {
    val first = text.firstOrNull()
    if (first == null || first !in RippleSymbols) T(text, size, color, weight, modifier, spacing)
    else Row(modifier) {
        Symbol(first, size, color)
        if (spacing != 0f) Spacer(Modifier.width(spacing.dp))
        T(text.drop(1), size, color, weight, spacing = spacing)
    }
}

@Composable
fun RippleIconImage(icon: RippleIcon, color: Color, modifier: Modifier = Modifier) = Canvas(modifier.size(icon.box.dp)) {
    translate(icon.dx.dp.toPx(), icon.dy.dp.toPx()) {
        scale(density, density, Offset.Zero) { drawPath(icon.path, color) }
    }
}

fun Modifier.box(fill: Color, radius: Int, border: Color? = null, onClick: (() -> Unit)? = null): Modifier {
    val shape = RoundedCornerShape(radius.dp)
    return clip(shape).background(fill)
        .then(if (border != null) Modifier.border(1.dp, border, shape) else Modifier)
        .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
}

@Composable
fun Modifier.panel(radius: Int, onClick: (() -> Unit)? = null): Modifier =
    box(LocalRipple.current.panel, radius, LocalRipple.current.line, onClick)

@Composable
fun AppButton(label: String, primary: Boolean = true, enabled: Boolean = true, modifier: Modifier = Modifier.fillMaxWidth(), onClick: () -> Unit) {
    val r = LocalRipple.current
    val fill = if (primary) r.primary else r.wash
    Box(
        modifier.heightIn(min = 52.dp).box(if (enabled) fill else fill.copy(alpha = 0.4f), 17, if (primary) null else r.line, if (enabled) onClick else null),
        Alignment.Center,
    ) { SymbolText(label, 15, if (primary) r.onPrimary else r.accent, FontWeight.Bold, Modifier.padding(horizontal = 12.dp).padding(bottom = 1.dp)) }
}

/** A person's picture, or their first letter when there is none. */
@Composable
fun Portrait(name: String, avatar: Int?, size: Dp, radius: Int, border: Boolean = true) {
    val r = LocalRipple.current
    Box(Modifier.size(size).box(r.wash, radius, null), Alignment.Center) {
        if (avatar != null) Image(painterResource(avatar), null, Modifier.size(size), contentScale = ContentScale.Crop)
        else T(name.take(1).uppercase(), (size.value * 0.4f).roundToInt(), r.accent, FontWeight.Bold)
        if (border) Box(Modifier.size(size).border(1.dp, r.line, RoundedCornerShape(radius.dp)))
    }
}

@Composable
fun SymbolTile(symbol: String) = Box(Modifier.size(40.dp).box(LocalRipple.current.wash, 13), Alignment.TopCenter) {
    val r = LocalRipple.current
    val picture = when (symbol) { "✳" -> R.drawable.symbol_star; "⚙" -> R.drawable.symbol_gear; else -> null }
    when {
        picture != null -> Image(painterResource(picture), null, Modifier.align(Alignment.Center).size(20.dp))
        symbol.length == 1 -> Symbol(symbol[0], 20, r.accent, Modifier.padding(top = 7.dp))
        else -> T(symbol, 20, r.accent, FontWeight.SemiBold, Modifier.padding(top = 7.dp))
    }
}

/** A card with a picture or symbol, a title, a line below it and an optional arrow. */
@Composable
fun ListRow(title: String, sub: String, arrow: Boolean = true, gap: Int = 12, onClick: (() -> Unit)? = null, leading: @Composable () -> Unit) {
    val r = LocalRipple.current
    Row(Modifier.fillMaxWidth().heightIn(min = 66.dp).panel(21, onClick).padding(start = 12.dp, end = 21.dp)) {
        Box(Modifier.padding(top = 12.dp)) { leading() }
        Column(Modifier.weight(1f).padding(start = gap.dp, top = 11.dp, bottom = 12.dp), Arrangement.spacedBy(4.dp)) {
            T(title, 15, weight = FontWeight.Bold)
            T(sub, 12, r.muted)
        }
        if (arrow) T("›", 20, r.accent, FontWeight.SemiBold, Modifier.padding(top = 18.dp))
    }
}

@Composable
fun SymbolRow(symbol: String, title: String, sub: String, onClick: (() -> Unit)? = null) =
    ListRow(title, sub, onClick != null, onClick = onClick) { Box(Modifier.padding(top = 1.dp)) { SymbolTile(symbol) } }

@Composable
fun PersonRow(name: String, avatar: Int?, sub: String, arrow: Boolean = false, onClick: (() -> Unit)? = null) =
    ListRow(name, sub, arrow, 10, onClick) { Portrait(name, avatar, 42.dp, 14) }

/** The line that says whether we are connected: green, or red when something is wrong. */
@Composable
fun StatusBanner(text: String, bad: Boolean = false, onDismiss: (() -> Unit)? = null) {
    val r = LocalRipple.current
    val color = if (bad) r.bad else r.mint
    Row(Modifier.fillMaxWidth().heightIn(min = 42.dp).box(if (bad) r.badWash else r.mintWash, 15).padding(start = 13.dp, end = 1.dp), verticalAlignment = Alignment.CenterVertically) {
        T("●  $text", 12, color, FontWeight.SemiBold, Modifier.weight(1f).padding(top = 7.dp, bottom = 10.dp), maxLines = 3)
        if (onDismiss != null) Box(
            Modifier.size(44.dp, 40.dp).clip(RoundedCornerShape(15.dp)).clickable(role = Role.Button, onClick = onDismiss)
                .semantics { contentDescription = "Dismiss" }, Alignment.Center,
        ) { T("×", 19, color, modifier = Modifier.padding(bottom = 2.dp)) }
    }
}

@Composable
fun PageTitle(eyebrow: String, title: String, sub: String, size: Int = 34) {
    T(eyebrow, 10, LocalRipple.current.accent, FontWeight.Bold, spacing = 1.7f)
    Gap(if (size == 36) 6 else 7)
    T(title, size, weight = FontWeight.Bold, spacing = if (size == 36) -1.6f else -1.4f, maxLines = 2)
    Gap(if (size == 36) 5 else 6)
    T(sub, 14, LocalRipple.current.muted, FontWeight.Normal, Modifier.padding(start = 1.dp).width(340.dp), maxLines = 3)
}

fun Modifier.ring(color: Color): Modifier = border(1.7.dp, color, RoundedCornerShape(50))

/** A card with an on/off switch. */
@Composable
fun SwitchRow(symbol: String, title: String, sub: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val r = LocalRipple.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 66.dp).panel(21)
            .toggleable(on, role = Role.Switch, onValueChange = onChange).padding(start = 12.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SymbolTile(symbol)
        Column(Modifier.weight(1f).padding(start = 12.dp, top = 11.dp, bottom = 12.dp, end = 8.dp), Arrangement.spacedBy(4.dp)) {
            T(title, 15, weight = FontWeight.Bold)
            T(sub, 12, r.muted, maxLines = 2)
        }
        Box(Modifier.size(44.dp, 26.dp).box(if (on) r.primary else r.line, 13).padding(3.dp), if (on) Alignment.CenterEnd else Alignment.CenterStart) {
            Box(Modifier.size(20.dp).box(if (on) r.onPrimary else r.muted, 10))
        }
    }
}

/** A small button for a choice above the message box. */
@Composable
fun Chip(label: String, on: Boolean = false, onClick: () -> Unit) {
    val r = LocalRipple.current
    Box(Modifier.heightIn(min = 38.dp).box(if (on) r.primary else r.wash, 12, onClick = onClick).padding(horizontal = 12.dp), Alignment.Center) {
        SymbolText(label, 12, if (on) r.onPrimary else r.accent, FontWeight.SemiBold, Modifier.padding(bottom = 1.dp))
    }
}

/** An answer from the assistant. */
@Composable
fun AiReply(text: String, note: String, minHeight: Int = 0, onClick: (() -> Unit)? = null) {
    val r = LocalRipple.current
    Column(Modifier.fillMaxWidth().heightIn(min = minHeight.dp).panel(22, onClick).padding(start = 15.dp, end = 13.dp, top = 14.dp, bottom = 22.dp)) {
        SymbolText("✦  RIPPLE AI", 10, r.accent, FontWeight.Bold, spacing = 1.7f)
        Gap(20)
        T(text, 16, maxLines = Int.MAX_VALUE)
        Gap(if (minHeight > 0) 55 else 18)
        T(note, 11, r.muted)
    }
}

/** [rows] has one text per row of the code, with # for a dark square. The white [inset] around it helps cameras. */
@Composable
fun QrCode(rows: List<String>, size: Int, inset: Int, modifier: Modifier = Modifier) =
    Box(modifier.size(size.dp).box(Color.White, 10).padding(inset.dp).semantics { contentDescription = "QR code" }) {
        if (rows.isNotEmpty()) Canvas(Modifier.fillMaxSize()) {
            val cell = this.size.width / rows.size
            rows.forEachIndexed { y, row ->
                row.forEachIndexed { x, c -> if (c == '#') drawRect(Color(0xFF151C36), Offset(x * cell, y * cell), Size(cell, cell)) }
            }
        }
    }

/** A quiet line for an empty list. */
@Composable
fun EmptyNote(text: String) = T(text, 14, LocalRipple.current.muted, FontWeight.Normal, Modifier.padding(start = 1.dp), maxLines = 3)
