package com.example.ripple.ui.scanner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ripple.domain.ContactActions
import com.example.ripple.domain.PeerDirectory
import com.example.ripple.domain.ScanOutcome
import com.example.ripple.model.PeerId
import com.example.ripple.ui.stateFor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** [expected] is the person to verify, or null to add whoever is scanned. */
class ScannerViewModel(
    private val expected: PeerId?,
    directory: PeerDirectory,
    private val actions: ContactActions,
) : ViewModel() {
    private val outcome = MutableStateFlow<ScanOutcome?>(null)
    private var busy = false

    private val expectedName: Flow<String> =
        if (expected == null) flowOf("") else directory.observe(expected).map { it.name }

    val state: StateFlow<ScannerUiState> = combine(outcome, expectedName) { scanned, name ->
        ScannerUiState(expected, name, scanned?.result, scanned?.peerId)
    }.stateFor(this, ScannerUiState(expected))

    fun onAction(action: ScannerAction) {
        when (action) {
            is ScannerAction.CodeScanned -> scan(action.text)
            ScannerAction.ScanAgain -> outcome.value = null
        }
    }

    /** The camera reports the same code many times a second, so only the first counts. */
    private fun scan(text: String) {
        if (busy || outcome.value != null) return
        busy = true
        viewModelScope.launch {
            outcome.value = actions.scan(text, expected)
            busy = false
        }
    }
}
