package com.example.ripple.ui.signin

import android.content.Context

enum class SignInError { OFFLINE, REJECTED, UNAVAILABLE, FAILED }

data class SignInUiState(
    val loading: Boolean = false,
    val error: SignInError? = null,
)

sealed interface SignInAction {
    /** Pass the current Activity. */
    class SignIn(val activity: Context) : SignInAction
    data object DismissError : SignInAction
}
