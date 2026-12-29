package com.example.ripple

import com.example.ripple.data.Settings
import com.example.ripple.data.SqlLocalDataRepository
import com.example.ripple.data.ThemeMode
import com.example.ripple.domain.AppVisibility
import com.example.ripple.domain.ChatNotifier
import com.example.ripple.domain.IncomingMessage
import com.example.ripple.domain.NotificationPoster
import com.example.ripple.domain.WipeData
import com.example.ripple.fake.FakeSignInService
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class NotifyAndWipeTest {
    private class RecordingPoster : NotificationPoster {
        val shown = mutableListOf<Pair<String, String?>>()
        var clearedAll = false
        override fun show(conversationId: String, title: String, text: String?) {
            shown += title to text
        }
        override fun cancel(conversationId: String) = Unit
        override fun cancelAll() {
            clearedAll = true
        }
    }

    private val personal = IncomingMessage("c1", "Alice", "Alice", "hi")
    private val inGroup = IncomingMessage("c2", "Team", "Bob", "hello")

    @Test
    fun groupMessagesNameTheSender() = runTest {
        val poster = RecordingPoster()
        val notifier = ChatNotifier(poster, AppVisibility(), MemorySettings())
        notifier.onMessage(personal)
        notifier.onMessage(inGroup)
        assertEquals(listOf<Pair<String, String?>>("Alice" to "hi", "Team" to "Bob: hello"), poster.shown)
    }

    @Test
    fun hiddenTextIsNotPassedOn() = runTest {
        val poster = RecordingPoster()
        val settings = MemorySettings().also { it.setHideNotificationText(true) }
        ChatNotifier(poster, AppVisibility(), settings).onMessage(personal)
        assertNull(poster.shown.single().second)
    }

    @Test
    fun onlyTheChatOnScreenIsSkipped() = runTest {
        val poster = RecordingPoster()
        val visibility = AppVisibility()
        val notifier = ChatNotifier(poster, visibility, MemorySettings())
        visibility.setForeground(true)
        visibility.chatShown("c1")
        notifier.onMessage(personal)
        assertTrue(poster.shown.isEmpty())
        notifier.onMessage(inGroup)
        assertEquals(1, poster.shown.size)
        visibility.setForeground(false)
        notifier.onMessage(personal)
        assertEquals(2, poster.shown.size)
    }

    @Test
    fun wipeStopsMeshAndDeletesEverything() = runTest {
        val app = TestApp(this).also { it.start() }
        val poster = RecordingPoster()
        app.chatWith(ALICE)
        app.mesh.start()
        app.settings.setTheme(ThemeMode.DARK)
        WipeData(
            app.mesh, app.identity, app.sessions, app.outbox, app.contacts, SqlLocalDataRepository(app.db),
            app.settings, FakeSignInService(), app.enrollment, poster,
        ).wipe()
        assertFalse(app.mesh.started)
        assertTrue(ALICE in app.identity.cleared)
        assertTrue(app.identity.identityDeleted)
        assertNull(app.profile.current())
        assertTrue(app.contacts.known.first().isEmpty())
        assertEquals(Settings(), app.settings.settings.value)
        assertTrue(poster.clearedAll)
    }
}
