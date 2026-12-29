package com.example.ripple.data

import kotlinx.coroutines.flow.Flow

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class Settings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val readReceipts: Boolean = true,
    val hideNotificationText: Boolean = false,
    /** The user has been through the permission screen, even if they said no. */
    val permissionsAsked: Boolean = false,
)

interface SettingsRepository {
    val settings: Flow<Settings>
    suspend fun setTheme(theme: ThemeMode)
    suspend fun setReadReceipts(enabled: Boolean)
    suspend fun setHideNotificationText(hidden: Boolean)
    suspend fun setPermissionsAsked()
    suspend fun clear()
}
