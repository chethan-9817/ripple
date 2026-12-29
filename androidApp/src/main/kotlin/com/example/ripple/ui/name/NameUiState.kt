package com.example.ripple.ui.name

data class NameUiState(
    val name: String = "",
    val saving: Boolean = false,
) {
    val canContinue: Boolean get() = name.isNotBlank() && !saving
}

sealed interface NameAction {
    data class NameChanged(val name: String) : NameAction
    data object Save : NameAction
}
