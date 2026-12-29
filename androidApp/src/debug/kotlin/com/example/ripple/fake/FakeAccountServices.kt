package com.example.ripple.fake

import android.content.Context
import com.example.ripple.service.BackendException
import com.example.ripple.service.BackendService
import com.example.ripple.service.EnrollmentChallenge
import com.example.ripple.service.IssuedCertificate
import com.example.ripple.service.PublicKeys
import com.example.ripple.service.SignInResult
import com.example.ripple.service.SignInService

class FakeBackendService(private val now: () -> Long = System::currentTimeMillis) : BackendService {
    /** When set, every call fails with this. */
    var failure: BackendException.Reason? = null
    var renewals = 0
        private set

    override suspend fun startEnrollment(idToken: String, keys: PublicKeys): EnrollmentChallenge = challenge()

    override suspend fun startRenewal(keys: PublicKeys): EnrollmentChallenge {
        val challenge = challenge()
        renewals++
        return challenge
    }

    override suspend fun finishEnrollment(challengeId: String, proof: ByteArray): IssuedCertificate {
        failIfAsked()
        return IssuedCertificate(ByteArray(16) { 7 }, "demo-user", now() + CERTIFICATE_LIFE_MILLIS)
    }

    private fun challenge(): EnrollmentChallenge {
        failIfAsked()
        return EnrollmentChallenge("challenge", ByteArray(32) { it.toByte() }, ByteArray(32) { 3 })
    }

    private fun failIfAsked() {
        failure?.let { throw BackendException(it) }
    }

    private companion object {
        const val CERTIFICATE_LIFE_MILLIS = 30L * 24 * 60 * 60 * 1000
    }
}

class FakeSignInService : SignInService {
    var result: SignInResult = SignInResult.Success("fake-id-token", "Demo User")

    override suspend fun signIn(activity: Context): SignInResult = result
    override suspend fun signOut() = Unit
}
