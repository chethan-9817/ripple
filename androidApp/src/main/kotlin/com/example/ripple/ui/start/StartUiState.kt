package com.example.ripple.ui.start

/** Which part of the app to show first. */
enum class StartStep { LOADING, SIGN_IN, NAME, PERMISSIONS, HOME }

data class StartUiState(
    val step: StartStep = StartStep.LOADING,
)
