package com.example.ripple.ui.profile

import com.example.ripple.model.CertificateState
import com.example.ripple.model.PeerId

/** Used by the Profile tab and the My QR screen. */
data class ProfileUiState(
    val peerId: PeerId? = null,
    val displayName: String = "",
    /** Draw this text as the QR code. */
    val qrText: String = "",
    val certificate: CertificateState = CertificateState.NONE,
)

sealed interface ProfileAction {
    data class SaveName(val name: String) : ProfileAction
}
