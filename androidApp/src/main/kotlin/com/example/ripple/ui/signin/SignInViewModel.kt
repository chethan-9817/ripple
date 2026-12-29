package com.example.ripple.ui.signin

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ripple.domain.Enrollment
import com.example.ripple.domain.EnrollmentResult
import com.example.ripple.service.SignInResult
import com.example.ripple.service.SignInService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SignInViewModel(
    private val signIn: SignInService,
    private val enrollment: Enrollment,
) : ViewModel() {
    private val current = MutableStateFlow(SignInUiState())
    val state: StateFlow<SignInUiState> = current.asStateFlow()

    fun onAction(action: SignInAction) {
        when (action) {
            is SignInAction.SignIn -> start(action.activity)
            SignInAction.DismissError -> current.update { it.copy(error = null) }
        }
    }

    private fun start(activity: Context) {
        if (current.value.loading) return
        current.value = SignInUiState(loading = true)
        viewModelScope.launch {
            val error = when (val result = signIn.signIn(activity)) {
                is SignInResult.Success -> errorFor(enrollment.enroll(result.idToken, result.suggestedName))
                SignInResult.Cancelled -> null
                SignInResult.Unavailable -> SignInError.UNAVAILABLE
                SignInResult.Failed -> SignInError.FAILED
            }
            current.value = SignInUiState(error = error)
        }
    }

    private fun errorFor(result: EnrollmentResult): SignInError? = when (result) {
        EnrollmentResult.SUCCESS -> null
        EnrollmentResult.OFFLINE -> SignInError.OFFLINE
        EnrollmentResult.REJECTED -> SignInError.REJECTED
        EnrollmentResult.UNAVAILABLE -> SignInError.UNAVAILABLE
    }
}
