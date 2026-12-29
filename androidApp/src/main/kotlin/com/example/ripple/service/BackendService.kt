package com.example.ripple.service

import android.content.Context

class EnrollmentChallenge(val id: String, val challenge: ByteArray, val serverPublicKey: ByteArray)

class IssuedCertificate(val bytes: ByteArray, val userId: String, val expiresAt: Long)

class BackendException(val reason: Reason) : Exception("Backend error: $reason") {
    enum class Reason { OFFLINE, REJECTED, UNAVAILABLE }
}

/** All calls may throw [BackendException]. */
interface BackendService {
    suspend fun startEnrollment(idToken: String, keys: PublicKeys): EnrollmentChallenge

    /** For an identity that is already enrolled, so no new Google sign-in is needed. */
    suspend fun startRenewal(keys: PublicKeys): EnrollmentChallenge
    suspend fun finishEnrollment(challengeId: String, proof: ByteArray): IssuedCertificate
}

sealed interface SignInResult {
    data class Success(val idToken: String, val suggestedName: String?) : SignInResult
    data object Cancelled : SignInResult
    data object Unavailable : SignInResult
    data object Failed : SignInResult
}

interface SignInService {
    /** Pass the current Activity, because Google sign-in shows a system sheet. */
    suspend fun signIn(activity: Context): SignInResult
    suspend fun signOut()
}
