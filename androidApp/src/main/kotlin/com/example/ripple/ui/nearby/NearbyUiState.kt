package com.example.ripple.ui.nearby

import com.example.ripple.model.Peer
import com.example.ripple.model.RadioBanner

data class NearbyUiState(
    val peers: List<Peer> = emptyList(),
    val refreshing: Boolean = false,
    val banner: RadioBanner = RadioBanner.NONE,
)

sealed interface NearbyAction {
    /** Send when the screen opens and on pull-to-refresh. */
    data object Refresh : NearbyAction
}
