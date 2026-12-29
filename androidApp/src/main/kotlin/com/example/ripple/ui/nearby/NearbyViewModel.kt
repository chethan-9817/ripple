package com.example.ripple.ui.nearby

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ripple.domain.MeshController
import com.example.ripple.domain.PeerDirectory
import com.example.ripple.ui.stateFor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class NearbyViewModel(
    private val directory: PeerDirectory,
    mesh: MeshController,
) : ViewModel() {
    private val refreshing = MutableStateFlow(false)

    val state: StateFlow<NearbyUiState> =
        combine(directory.nearby, refreshing, mesh.banner) { peers, busy, banner ->
            NearbyUiState(peers, busy, banner)
        }.stateFor(this, NearbyUiState())

    fun onAction(action: NearbyAction) {
        when (action) {
            NearbyAction.Refresh -> refresh()
        }
    }

    private fun refresh() {
        if (refreshing.value) return
        refreshing.value = true
        viewModelScope.launch {
            try {
                directory.refresh()
            } finally {
                refreshing.value = false
            }
        }
    }
}
