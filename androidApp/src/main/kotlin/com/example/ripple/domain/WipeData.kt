package com.example.ripple.domain

import com.example.ripple.data.ContactRepository
import com.example.ripple.data.LocalDataRepository
import com.example.ripple.data.SettingsRepository
import com.example.ripple.service.IdentityException
import com.example.ripple.service.IdentityService
import com.example.ripple.service.MeshService
import com.example.ripple.service.SignInService
import kotlinx.coroutines.flow.first

/** Returns the app to how it was when first installed. */
class WipeData(
    private val mesh: MeshService,
    private val identity: IdentityService,
    private val sessions: SessionManager,
    private val outbox: Outbox,
    private val contacts: ContactRepository,
    private val localData: LocalDataRepository,
    private val settings: SettingsRepository,
    private val signIn: SignInService,
    private val enrollment: Enrollment,
    private val poster: NotificationPoster,
) {
    suspend fun wipe() {
        mesh.stop()
        sessions.reset()
        // Paused, so nothing is encrypted or sent while its data disappears.
        outbox.whilePaused {
            contacts.known.first().forEach { contact ->
                ignoringIdentityErrors { identity.clearSession(contact.peerId) }
            }
            localData.wipe()
            settings.clear()
            ignoringIdentityErrors { identity.deleteStoredIdentity() }
        }
        enrollment.forgetSuggestedName()
        poster.cancelAll()
        signIn.signOut()
    }

    /** A broken identity must not stop the rest from being deleted. */
    private suspend fun ignoringIdentityErrors(block: suspend () -> Unit) {
        try {
            block()
        } catch (_: IdentityException) {
            // The local data is still deleted.
        }
    }
}
