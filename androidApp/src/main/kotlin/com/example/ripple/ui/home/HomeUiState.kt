package com.example.ripple.ui.home

import com.example.ripple.model.CertificateState
import com.example.ripple.model.RadioBanner

enum class NetworkHeader { AI_REACHABLE, MESH, NO_ONE_IN_RANGE }

data class HomeUiState(
    val header: NetworkHeader = NetworkHeader.NO_ONE_IN_RANGE,
    val banner: RadioBanner = RadioBanner.NONE,
    val certificate: CertificateState = CertificateState.VALID,
    val unreadChats: Int = 0,
    val unreadGroups: Int = 0,
    val unreadAi: Int = 0,
    val requestCount: Int = 0,
    /** A notification was tapped. Open this chat, then send ChatOpened. */
    val openConversationId: String? = null,
)

sealed interface HomeAction {
    data object ChatOpened : HomeAction
}
