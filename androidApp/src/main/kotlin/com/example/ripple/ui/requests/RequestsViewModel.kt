package com.example.ripple.ui.requests

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ripple.data.ContactRepository
import com.example.ripple.domain.ContactActions
import com.example.ripple.ui.stateFor
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class RequestsViewModel(
    contacts: ContactRepository,
    private val actions: ContactActions,
) : ViewModel() {
    val state: StateFlow<RequestsUiState> =
        contacts.requests.map { RequestsUiState(it) }.stateFor(this, RequestsUiState())

    fun onAction(action: RequestsAction) {
        viewModelScope.launch {
            when (action) {
                is RequestsAction.Accept -> actions.add(action.peerId)
                is RequestsAction.Block -> actions.setBlocked(action.peerId, true)
            }
        }
    }
}
