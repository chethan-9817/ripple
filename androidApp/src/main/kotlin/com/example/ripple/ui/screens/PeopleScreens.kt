package com.example.ripple.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ripple.ui.components.*
import com.example.ripple.ui.model.Person
import com.example.ripple.ui.theme.LocalRipple

/** [label] is the line above the results. */
@Composable
fun SearchScreen(title: String, hint: String, query: String, onQuery: (String) -> Unit, label: String, onBack: () -> Unit, results: @Composable ColumnScope.() -> Unit) =
    RippleScreen({ BackHeader(title, onBack) }) {
        Gap(5)
        SearchBar(query, onQuery, hint)
        Gap(30)
        Eyebrow(label)
        Gap(13)
        Column(verticalArrangement = Arrangement.spacedBy(9.dp), content = results)
    }

@Composable
private fun PersonCard(person: Person, status: String, good: Boolean, size: Int, height: Int, radius: Int) =
    Column(Modifier.fillMaxWidth().heightIn(min = height.dp).panel(radius), horizontalAlignment = Alignment.CenterHorizontally) {
        Gap(if (size == 29) 17 else 19)
        Portrait(person.name, person.avatar, 88.dp, 26)
        Gap(if (size == 29) 11 else 13)
        T(person.name, size, weight = FontWeight.Bold)
        Gap(if (size == 29) 10 else 8)
        T(status, 13, if (good) LocalRipple.current.mint else LocalRipple.current.muted, FontWeight.SemiBold)
    }

@Composable
fun NearbyPersonScreen(
    person: Person, status: String, connection: String, onBack: () -> Unit, onMessage: () -> Unit, good: Boolean = true,
    banner: (@Composable () -> Unit)? = null, more: @Composable ColumnScope.() -> Unit = {},
) = RippleScreen({ BackHeader("Nearby profile", onBack) }) {
    if (banner != null) {
        banner()
        Gap(6)
    }
    Gap(8)
    PersonCard(person, "●  $status", good, 29, 204, 27)
    Gap(19)
    AppButton("Message ${person.name}", onClick = onMessage)
    Gap(43)
    Eyebrow("DISCOVERY DETAILS", Modifier.padding(start = 1.dp))
    Gap(11)
    SymbolRow("⌁", "Connection", connection)
    more()
}

/** Also used for message requests, with other texts. */
@Composable
fun ContactsScreen(
    people: List<Person>, onBack: () -> Unit, onOpen: (Person) -> Unit, onScan: (() -> Unit)?,
    title: String = "Contacts", eyebrow: String = "SAVED PEOPLE", sub: String = "Find people you’ve connected with on Ripple.",
    empty: String = "No contacts yet. Scan a code, or add someone from Nearby.",
) = RippleScreen({ BackHeader(title, onBack) }) {
    Gap(5)
    PageTitle(eyebrow, title, sub)
    Gap(18)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        people.forEach { PersonRow(it.name, it.avatar, it.preview, arrow = true) { onOpen(it) } }
        if (people.isEmpty()) EmptyNote(empty)
    }
    if (onScan != null) {
        Gap(26)
        AppButton("Scan a QR code", primary = false, onClick = onScan)
    }
}

/** [code] is the QR code, one text per row with # for a dark square. */
@Composable
fun MyQrScreen(name: String, handle: String, note: String, code: List<String>, onBack: () -> Unit, onScan: () -> Unit) = RippleScreen({ BackHeader("My QR code", onBack) }) {
    val r = LocalRipple.current
    Gap(5)
    PageTitle("SHARE CONTACT", "My QR code", "Let someone scan your code to add you on Ripple.")
    Gap(31)
    Column(Modifier.fillMaxWidth().heightIn(min = 339.dp).panel(28), horizontalAlignment = Alignment.CenterHorizontally) {
        Gap(22)
        QrCode(code, 203, 28)
        Gap(23)
        T(name, 24, weight = FontWeight.Bold)
        Gap(6)
        T(handle, 13, r.muted)
        Gap(8)
        T(note, 11, r.accent, FontWeight.SemiBold)
    }
    Gap(23)
    AppButton("Open QR scanner", primary = false, onClick = onScan)
}

/** [camera] fills the viewfinder. */
@Composable
fun ScannerScreen(
    caption: String, button: String, onBack: () -> Unit, onButton: () -> Unit,
    title: String = "Scan a QR code", sub: String = "Center another person’s Ripple code in the viewfinder.",
    camera: @Composable () -> Unit,
) = RippleScreen({ BackHeader("QR scanner", onBack) }) {
    val r = LocalRipple.current
    Gap(5)
    PageTitle("ADD A CONTACT", title, sub)
    Gap(14)
    Column(Modifier.fillMaxWidth().heightIn(min = 273.dp).panel(25), horizontalAlignment = Alignment.CenterHorizontally) {
        Gap(22)
        Box(Modifier.size(210.dp).box(r.base, 11)) {
            camera()
            Box(Modifier.offset(y = 105.dp).size(210.dp, 2.dp).background(r.mint.copy(alpha = 0.8f)))
            Box(Modifier.size(210.dp).border(2.dp, r.accent, RoundedCornerShape(11.dp)))
        }
        Gap(9)
        T(caption, 11, r.muted)
    }
    Gap(26)
    AppButton(button, onClick = onButton)
}

@Composable
fun ScanResultScreen(person: Person, status: String, onBack: () -> Unit, onOpen: () -> Unit, onContacts: () -> Unit) = RippleScreen({ BackHeader("Contact found", onBack) }) {
    Gap(16)
    PersonCard(person, "●  $status", true, 28, 208, 28)
    Gap(27)
    AppButton("Open conversation", onClick = onOpen)
    Gap(10)
    AppButton("View contacts", primary = false, onClick = onContacts)
}

@Composable
fun SettingsScreen(dark: Boolean, onDark: (Boolean) -> Unit, sub: String, onBack: () -> Unit, more: @Composable ColumnScope.() -> Unit) = RippleScreen({ BackHeader("Settings", onBack) }) {
    val r = LocalRipple.current
    Gap(4)
    PageTitle("PREFERENCES", "Make it yours", sub, 36)
    Gap(19)
    Column(Modifier.fillMaxWidth().heightIn(min = 133.dp).panel(21).padding(horizontal = 13.dp)) {
        Gap(14)
        T("Appearance", 17, weight = FontWeight.Bold, modifier = Modifier.padding(start = 2.dp))
        Gap(7)
        T("Choose a theme", 12, r.muted, modifier = Modifier.padding(start = 2.dp))
        Gap(15)
        Row(Modifier.fillMaxWidth().box(r.base, 14).padding(3.dp), Arrangement.spacedBy(2.dp)) {
            listOf("☾  Dark" to true, "☀  Light" to false).forEach { (label, mode) ->
                val on = mode == dark
                Box(
                    Modifier.weight(1f).heightIn(min = 39.dp).box(if (on) r.primary else Color.Transparent, 11) { onDark(mode) }.padding(bottom = 1.dp),
                    Alignment.Center,
                ) { SymbolText(label, 13, if (on) r.onPrimary else r.muted, if (on) FontWeight.Bold else FontWeight.SemiBold) }
            }
        }
        Gap(16)
    }
    Gap(31)
    more()
}

/** One large symbol with an explanation and up to two buttons. */
@Composable
fun StateScreen(header: String, symbol: Char, bad: Boolean, title: String, text: String, button: String, onButton: () -> Unit, back: String?, onBack: () -> Unit) =
    RippleScreen({ BackHeader(header, onBack) }) {
        Gap(74)
        StateBody(symbol, bad, title, text, button, onButton)
        if (back != null) {
            Gap(11)
            AppButton(back, primary = false, onClick = onBack)
        }
    }

@Composable
fun ColumnScope.StateBody(symbol: Char, bad: Boolean, title: String, text: String, button: String, onButton: () -> Unit) {
    val r = LocalRipple.current
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(100.dp).box(if (bad) r.badWash else r.wash, 31), Alignment.TopCenter) {
            Symbol(symbol, 46, if (bad) r.bad else r.accent, Modifier.padding(top = 19.dp))
        }
        Gap(26)
        T(title, 28, weight = FontWeight.Bold, align = TextAlign.Center, maxLines = 2)
        Gap(14)
        T(text, 14, r.muted, FontWeight.Normal, Modifier.width(306.dp), align = TextAlign.Center, maxLines = 4)
    }
    Gap(53)
    AppButton(button, onClick = onButton)
}
