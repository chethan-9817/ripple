package com.example.ripple.domain

import com.example.ripple.model.PermissionItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

fun interface PermissionSource {
    /** The permissions this Android version needs, and whether each is granted. */
    fun read(): List<PermissionItem>
}

/** Android does not announce permission changes, so refresh() is called when one may have happened. */
class PermissionMonitor(private val source: PermissionSource) {
    private val current = MutableStateFlow(source.read())
    val items: StateFlow<List<PermissionItem>> = current.asStateFlow()

    fun refresh() {
        current.value = source.read()
    }
}

fun List<PermissionItem>.meshAllowed(): Boolean = all { it.granted || !it.permission.neededByMesh }
