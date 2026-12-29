package com.example.ripple

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.ripple.domain.OpenChatRequests
import com.example.ripple.notification.EXTRA_CONVERSATION_ID
import org.koin.android.ext.android.inject

class MainActivity : ComponentActivity() {
    private val openChatRequests: OpenChatRequests by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            RippleRoot()
        }
        // After a rotation the same intent comes back, so only a fresh start counts.
        if (savedInstanceState == null) openChatFrom(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openChatFrom(intent)
    }

    private fun openChatFrom(intent: Intent?) {
        intent?.getStringExtra(EXTRA_CONVERSATION_ID)?.let(openChatRequests::request)
    }
}
