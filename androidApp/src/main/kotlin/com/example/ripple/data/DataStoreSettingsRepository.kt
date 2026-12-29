package com.example.ripple.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class DataStoreSettingsRepository(private val store: DataStore<Preferences>) : SettingsRepository {
    override val settings: Flow<Settings> = store.data.map { saved ->
        Settings(
            theme = ThemeMode.entries.firstOrNull { it.name == saved[THEME] } ?: ThemeMode.SYSTEM,
            readReceipts = saved[READ_RECEIPTS] ?: true,
            hideNotificationText = saved[HIDE_TEXT] ?: false,
            permissionsAsked = saved[PERMISSIONS_ASKED] ?: false,
        )
    }.distinctUntilChanged()

    override suspend fun setTheme(theme: ThemeMode) {
        store.edit { it[THEME] = theme.name }
    }

    override suspend fun setReadReceipts(enabled: Boolean) {
        store.edit { it[READ_RECEIPTS] = enabled }
    }

    override suspend fun setHideNotificationText(hidden: Boolean) {
        store.edit { it[HIDE_TEXT] = hidden }
    }

    override suspend fun setPermissionsAsked() {
        store.edit { it[PERMISSIONS_ASKED] = true }
    }

    override suspend fun clear() {
        store.edit { it.clear() }
    }

    companion object {
        private val THEME = stringPreferencesKey("theme")
        private val READ_RECEIPTS = booleanPreferencesKey("read_receipts")
        private val HIDE_TEXT = booleanPreferencesKey("hide_notification_text")
        private val PERMISSIONS_ASKED = booleanPreferencesKey("permissions_asked")

        fun create(context: Context) = DataStoreSettingsRepository(
            PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("settings") },
        )
    }
}
