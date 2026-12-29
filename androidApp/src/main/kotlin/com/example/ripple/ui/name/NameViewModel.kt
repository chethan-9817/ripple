package com.example.ripple.ui.name

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ripple.domain.ContactActions
import com.example.ripple.domain.Enrollment
import com.example.ripple.model.MessageLimits
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class NameViewModel(
    enrollment: Enrollment,
    private val actions: ContactActions,
) : ViewModel() {
    private val current = MutableStateFlow(NameUiState(name = enrollment.suggestedName.orEmpty()))
    val state: StateFlow<NameUiState> = current.asStateFlow()

    fun onAction(action: NameAction) {
        when (action) {
            is NameAction.NameChanged ->
                current.update { it.copy(name = action.name.take(MessageLimits.MAX_NAME_LENGTH)) }
            NameAction.Save -> save()
        }
    }

    private fun save() {
        if (!current.value.canContinue) return
        current.update { it.copy(saving = true) }
        viewModelScope.launch {
            actions.setOwnName(current.value.name)
            current.update { it.copy(saving = false) }
        }
    }
}
