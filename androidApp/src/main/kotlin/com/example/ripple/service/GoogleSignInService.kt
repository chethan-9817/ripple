package com.example.ripple.service

import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException

/** Google sign-in through Credential Manager. Needs the web client ID from AppConfig. */
class GoogleSignInService(
    private val appContext: Context,
    private val serverClientId: String,
) : SignInService {
    override suspend fun signIn(activity: Context): SignInResult {
        if (serverClientId.isBlank()) return SignInResult.Unavailable
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(GetSignInWithGoogleOption.Builder(serverClientId).build())
            .build()
        return try {
            val credential = CredentialManager.create(activity).getCredential(activity, request).credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val google = GoogleIdTokenCredential.createFrom(credential.data)
                SignInResult.Success(google.idToken, google.displayName)
            } else {
                SignInResult.Failed
            }
        } catch (_: GetCredentialCancellationException) {
            SignInResult.Cancelled
        } catch (error: GetCredentialException) {
            // Usually a wrong SHA-1 or package name in Google Cloud, or no Google account on the phone.
            Log.w(TAG, "Google sign-in failed: ${error.type}: ${error.message}")
            SignInResult.Failed
        } catch (_: GoogleIdTokenParsingException) {
            SignInResult.Failed
        }
    }

    override suspend fun signOut() {
        try {
            CredentialManager.create(appContext).clearCredentialState(ClearCredentialStateRequest())
        } catch (_: ClearCredentialException) {
            // Nothing was saved, or Google Play services is missing.
        }
    }

    private companion object {
        const val TAG = "RippleSignIn"
    }
}
