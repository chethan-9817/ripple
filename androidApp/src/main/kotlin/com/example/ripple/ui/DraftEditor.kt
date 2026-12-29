package com.example.ripple.ui

import com.example.ripple.data.ConversationRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The text being typed in a chat. Saved shortly after typing stops, and on leaving. */
internal class DraftEditor(
    private val conversationId: String,
    private val conversations: ConversationRepository,
    private val scope: CoroutineScope,
) {
    private val current = MutableStateFlow("")
    private var edited = false
    val text: StateFlow<String> = current.asStateFlow()

    init {
        scope.launch {
            val saved = conversations.observe(conversationId).first()?.draft.orEmpty()
            // The user may already be typing.
            if (!edited) current.value = saved
            current.collectLatest {
                delay(SAVE_DELAY_MILLIS)
                if (edited) conversations.setDraft(conversationId, it)
            }
        }
    }

    fun change(text: String) {
        edited = true
        current.value = text
    }

    fun saveNow() {
        if (edited) scope.launch { conversations.setDraft(conversationId, current.value) }
    }

    /** Clears the text while [send] runs, and puts it back if nothing was sent. */
    fun send(send: suspend (String) -> Boolean) {
        val text = current.value
        change("")
        scope.launch {
            if (send(text)) {
                conversations.setDraft(conversationId, current.value)
            } else if (current.value.isEmpty()) {
                change(text)
            }
        }
    }

    private companion object {
        const val SAVE_DELAY_MILLIS = 300L
    }
}
