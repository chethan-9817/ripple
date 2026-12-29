package com.example.ripple.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ripple.R
import com.example.ripple.ui.theme.LocalRipple
import com.example.ripple.ui.theme.RippleIcon
import com.example.ripple.ui.theme.RippleIcons

/** Space taken by the phone's own bars. Null means: ask the phone. */
val LocalPhoneBars = staticCompositionLocalOf<PaddingValues?> { null }

/**
 * The frame of every screen: soft background, header, scrolling body and controls at the bottom.
 * [headerGap] is the space between the header and the body.
 */
@Composable
fun RippleScreen(
    header: @Composable () -> Unit,
    headerGap: Int = 14,
    bottom: (@Composable () -> Unit)? = null,
    bottomGap: Int = 0,
    /** Chats open at the newest message and stay there. */
    fromBottom: Boolean = false,
    body: @Composable ColumnScope.() -> Unit,
) {
    val r = LocalRipple.current
    val bars = LocalPhoneBars.current ?: WindowInsets.safeDrawing.asPaddingValues()
    val bottomBar = maxOf(23.dp, bars.calculateBottomPadding())
    Box(Modifier.fillMaxSize().background(r.base)) {
        Image(painterResource(if (r.isDark) R.drawable.aurora_dark else R.drawable.aurora_light), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        Column(Modifier.fillMaxSize().padding(top = bars.calculateTopPadding()), horizontalAlignment = Alignment.CenterHorizontally) {
            header()
            Gap(headerGap)
            Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState(), reverseScrolling = fromBottom).padding(horizontal = 20.dp)) {
                    body()
                    Spacer(Modifier.height(if (bottom == null) bottomBar + 8.dp else 12.dp))
                }
            }
            if (bottom != null) {
                bottom()
                Spacer(Modifier.height(bottomBar + bottomGap.dp))
            }
        }
    }
}

/** A screen with one button fixed at the bottom. */
@Composable
fun RippleButtonScreen(
    header: @Composable () -> Unit, button: String, onButton: () -> Unit, primary: Boolean = true, enabled: Boolean = true,
    headerGap: Int = 14, body: @Composable ColumnScope.() -> Unit,
) = RippleScreen(header, headerGap, bottomGap = 19, body = body, bottom = {
    Box(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp)) { AppButton(button, primary, enabled, onClick = onButton) }
})

@Composable
fun HomeHeader(status: String = "Nearby on", bad: Boolean = false) {
    val r = LocalRipple.current
    Box(Modifier.padding(horizontal = 10.dp).fillMaxWidth().heightIn(min = 93.dp).panel(30)) {
        Box(Modifier.offset(13.dp, 12.dp).size(42.dp).box(r.primary, 14), Alignment.Center) { RippleIconImage(RippleIcons.Wave, r.onPrimary) }
        Column(Modifier.padding(start = 66.dp, top = 11.dp, bottom = 12.dp)) {
            T("Ripple", 30, weight = FontWeight.Bold, spacing = -1.6f)
            Gap(5)
            T("PROXIMITY MESSENGER", 9, r.muted, FontWeight.SemiBold, Modifier.padding(start = 1.dp), spacing = 1.4f)
        }
        Box(Modifier.align(Alignment.TopEnd).padding(top = 18.dp, end = 17.dp).box(if (bad) r.badWash else r.mintWash, 14).padding(start = 9.dp, end = 9.dp, top = 6.dp, bottom = 7.dp)) {
            T("●  $status", 11, if (bad) r.bad else r.mint, FontWeight.SemiBold)
        }
    }
}

@Composable
private fun HeaderButton(icon: RippleIcon, label: String, onClick: () -> Unit) = Box(
    Modifier.size(44.dp).box(LocalRipple.current.wash, 15, onClick = onClick).semantics { contentDescription = label }, Alignment.Center,
) { RippleIconImage(icon, LocalRipple.current.accent) }

@Composable
fun BackHeader(title: String, onBack: (() -> Unit)?) = NavHeader(onBack, null) { T(title, 22, weight = FontWeight.Bold) }

/** The header of a chat. A person has a [portrait], and groups and the assistant do not. */
@Composable
fun ChatHeader(title: String, status: String, avatar: Int?, onBack: () -> Unit, onInfo: (() -> Unit)? = null, good: Boolean = true, portrait: Boolean = avatar != null) =
    NavHeader(onBack, onInfo, if (portrait) title to avatar else null) {
        T(title, 20, weight = FontWeight.Bold)
        Gap(if (status.startsWith("●")) 4 else 2)
        SymbolText(status, 11, if (good) LocalRipple.current.mint else LocalRipple.current.muted, FontWeight.SemiBold, Modifier.padding(start = if (portrait) 0.dp else 1.dp))
        Gap(if (status.startsWith("●")) 5 else 7)
    }

@Composable
private fun NavHeader(onBack: (() -> Unit)?, onInfo: (() -> Unit)?, portrait: Pair<String, Int?>? = null, title: @Composable () -> Unit) =
    Row(Modifier.padding(horizontal = 14.dp).fillMaxWidth().heightIn(min = 68.dp).panel(24).padding(start = 10.dp, end = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) HeaderButton(RippleIcons.Back, "Back", onBack)
        if (portrait != null) Box(Modifier.padding(start = 11.dp, bottom = 1.dp)) { Portrait(portrait.first, portrait.second, 39.dp, 13, border = false) }
        Column(Modifier.weight(1f).padding(start = if (portrait != null) 9.dp else 11.dp)) { title() }
        if (onInfo != null) HeaderButton(RippleIcons.Info, "Info", onInfo)
    }

enum class Tab(val label: String, val icon: RippleIcon) {
    Ai("AI+", RippleIcons.Spark), Groups("Groups", RippleIcons.Groups), Chats("Chats", RippleIcons.Chat),
    Nearby("Nearby", RippleIcons.Near), Profile("Profile", RippleIcons.Person)
}

@Composable
fun TabBar(current: Tab, unread: Set<Tab> = emptySet(), onTab: (Tab) -> Unit) {
    val r = LocalRipple.current
    Box(Modifier.padding(start = 12.dp, end = 12.dp, top = 7.dp).fillMaxWidth()) {
        Box(Modifier.matchParentSize().panel(29))
        Row(Modifier.fillMaxWidth().padding(horizontal = 3.dp)) {
            Tab.entries.forEach { tab ->
                val selected = tab == current
                Box(
                    Modifier.weight(1f).height(72.dp).semantics { this.selected = selected }
                        .clickable(remember { MutableInteractionSource() }, null, role = Role.Tab) { onTab(tab) },
                    Alignment.TopCenter,
                ) {
                    if (tab == Tab.Chats) Box(
                        Modifier.offset(y = if (selected) (-12).dp else (-8).dp).size(52.dp, 47.dp).box(if (selected) r.primary else r.wash, 17),
                        Alignment.TopCenter,
                    ) { RippleIconImage(tab.icon, if (selected) r.onPrimary else r.accent, Modifier.padding(top = 12.dp)) }
                    else {
                        if (selected) Box(Modifier.offset(y = 7.dp).size(40.dp, 31.dp).box(r.wash, 12))
                        RippleIconImage(tab.icon, if (selected) r.accent else r.muted, Modifier.padding(top = 12.dp))
                    }
                    // A small dot marks a tab with unread messages.
                    if (tab in unread && !selected) Box(Modifier.offset(16.dp, 6.dp).size(8.dp).box(r.mint, 8))
                    T(tab.label, 10, if (selected) r.accent else r.muted, FontWeight.SemiBold, Modifier.padding(top = 45.dp))
                }
            }
        }
    }
}
