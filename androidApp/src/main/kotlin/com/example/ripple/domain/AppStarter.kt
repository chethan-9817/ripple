package com.example.ripple.domain

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Connects the parts that run for the whole life of the process. */
class AppStarter(
    private val engine: MessagingEngine,
    private val meshController: MeshController,
    private val permissions: PermissionMonitor,
    private val enrollment: Enrollment,
    private val visibility: AppVisibility,
    private val scope: CoroutineScope,
) {
    /** Call from Application.onCreate, so messages arrive while no screen is open. */
    fun onProcessStart() {
        engine.start()
        meshController.start()
    }

    fun onForeground() {
        permissions.refresh()
        visibility.setForeground(true)
        scope.launch { enrollment.renewIfNeeded() }
    }

    fun onBackground() {
        visibility.setForeground(false)
    }
}
