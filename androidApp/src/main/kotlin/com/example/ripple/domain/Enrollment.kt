package com.example.ripple.domain

import com.example.ripple.data.ProfileRepository
import com.example.ripple.model.CertificateState
import com.example.ripple.model.User
import com.example.ripple.service.BackendException
import com.example.ripple.service.BackendService
import com.example.ripple.service.EnrollmentChallenge
import com.example.ripple.service.IdentityException
import com.example.ripple.service.IdentityService
import com.example.ripple.service.IssuedCertificate
import com.example.ripple.service.PublicKeys
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class EnrollmentResult { SUCCESS, OFFLINE, REJECTED, UNAVAILABLE }

/** Gets and renews the certificate that proves who we are. */
class Enrollment(
    private val identity: IdentityService,
    private val backend: BackendService,
    private val profile: ProfileRepository,
    private val clock: AppClock,
) {
    private val mutex = Mutex()
    private val checkedAt = MutableStateFlow(clock.now())

    /** The name from Google, offered on the name screen. */
    var suggestedName: String? = null
        private set

    val certificate: Flow<CertificateState> =
        combine(profile.user, checkedAt) { user, now -> stateOf(user, now) }.distinctUntilChanged()

    suspend fun enroll(idToken: String, suggestedName: String?): EnrollmentResult = mutex.withLock {
        attempt {
            val certificate = request { backend.startEnrollment(idToken, it) }
            val peerId = identity.enrollIdentity(certificate.bytes)
            this.suggestedName = suggestedName
            // The name stays empty until the user confirms it on the next screen.
            val name = profile.current()?.displayName.orEmpty()
            profile.save(User(peerId, certificate.userId, name, certificate.expiresAt))
        }
    }

    /** Renews quietly in the last 7 days, or after expiry. Failing just leaves it for next time. */
    suspend fun renewIfNeeded() {
        mutex.withLock {
            val now = clock.now()
            checkedAt.value = now
            val state = stateOf(profile.current(), now)
            if (state == CertificateState.RENEW_SOON || state == CertificateState.EXPIRED) {
                attempt {
                    val certificate = request { backend.startRenewal(it) }
                    identity.enrollIdentity(certificate.bytes)
                    profile.setCertificateExpiry(certificate.expiresAt)
                }
            }
        }
    }

    fun forgetSuggestedName() {
        suggestedName = null
    }

    private suspend fun request(start: suspend (PublicKeys) -> EnrollmentChallenge): IssuedCertificate {
        val challenge = start(identity.getPublicKeys())
        val proof = identity.createEnrollmentProof(challenge.challenge, challenge.serverPublicKey)
        return backend.finishEnrollment(challenge.id, proof)
    }

    private suspend fun attempt(block: suspend () -> Unit): EnrollmentResult = try {
        block()
        EnrollmentResult.SUCCESS
    } catch (error: BackendException) {
        when (error.reason) {
            BackendException.Reason.OFFLINE -> EnrollmentResult.OFFLINE
            BackendException.Reason.REJECTED -> EnrollmentResult.REJECTED
            BackendException.Reason.UNAVAILABLE -> EnrollmentResult.UNAVAILABLE
        }
    } catch (error: IdentityException) {
        if (error is IdentityException.Unavailable) EnrollmentResult.UNAVAILABLE else EnrollmentResult.REJECTED
    }

    private fun stateOf(user: User?, now: Long): CertificateState = when {
        user == null -> CertificateState.NONE
        user.certificateExpiresAt <= now -> CertificateState.EXPIRED
        user.certificateExpiresAt - now < RENEW_BEFORE_MILLIS -> CertificateState.RENEW_SOON
        else -> CertificateState.VALID
    }

    private companion object {
        const val RENEW_BEFORE_MILLIS = 7L * 24 * 60 * 60 * 1000
    }
}
