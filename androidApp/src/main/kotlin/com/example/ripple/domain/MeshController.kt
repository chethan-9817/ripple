package com.example.ripple.domain

import com.example.ripple.data.ProfileRepository
import com.example.ripple.model.RadioBanner
import com.example.ripple.service.MeshService
import com.example.ripple.service.RadioState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** Starts Mesh once the user is set up, the permissions are there and the app is open. */
class MeshController(
    private val mesh: MeshService,
    private val outbox: Outbox,
    private val permissions: PermissionMonitor,
    private val profile: ProfileRepository,
    private val visibility: AppVisibility,
    private val scope: CoroutineScope,
) {
    val banner: Flow<RadioBanner> = combine(mesh.radioState, permissions.items) { radio, items ->
        when {
            !items.meshAllowed() || radio == RadioState.PermissionRequired -> RadioBanner.PERMISSION_REQUIRED
            radio == RadioState.RadioOff -> RadioBanner.RADIO_OFF
            radio == RadioState.Unsupported -> RadioBanner.UNSUPPORTED
            else -> RadioBanner.NONE
        }
    }.distinctUntilChanged()

    fun start() {
        scope.launch {
            combine(profile.user, permissions.items, visibility.foreground) { user, items, visible ->
                visible && !user?.displayName.isNullOrBlank() && items.meshAllowed()
            }.distinctUntilChanged().collect { ready ->
                // Never stopped here: Mesh keeps running while the app is in the background.
                if (ready) {
                    mesh.start()
                    outbox.flushAll()
                }
            }
        }
    }
}
