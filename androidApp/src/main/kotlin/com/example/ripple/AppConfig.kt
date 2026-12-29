package com.example.ripple

import com.example.ripple.model.PeerId

/** Values that differ between setups. None of them are secret. See NOTES.md. */
data class AppConfig(
    /** The web client ID from the Google Cloud console. Blank turns Google sign-in off. */
    val googleServerClientId: String =
        "381841778373-mok3lq44soi1gfmj9krvolh29i2lmu3f.apps.googleusercontent.com",
    /** Where androidApp/backend runs, starting with https://. Blank turns enrollment off. */
    val backendUrl: String = "",
    /** The AI PC's PeerID. Null hides the AI chat's send button. */
    val aiPeerId: PeerId? = null,
)
