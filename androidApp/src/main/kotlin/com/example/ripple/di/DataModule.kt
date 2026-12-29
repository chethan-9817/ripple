package com.example.ripple.di

import com.example.ripple.data.ContactRepository
import com.example.ripple.data.ConversationRepository
import com.example.ripple.data.DataStoreSettingsRepository
import com.example.ripple.data.GroupRepository
import com.example.ripple.data.LocalDataRepository
import com.example.ripple.data.LocalDb
import com.example.ripple.data.MessageRepository
import com.example.ripple.data.ProfileRepository
import com.example.ripple.data.SettingsRepository
import com.example.ripple.data.SqlContactRepository
import com.example.ripple.data.SqlConversationRepository
import com.example.ripple.data.SqlGroupRepository
import com.example.ripple.data.SqlLocalDataRepository
import com.example.ripple.data.SqlMessageRepository
import com.example.ripple.data.SqlProfileRepository
import com.example.ripple.data.db.RippleDatabase
import com.example.ripple.data.openEncryptedDatabase
import kotlinx.coroutines.Dispatchers
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val dataModule = module {
    single { LocalDb(RippleDatabase(openEncryptedDatabase(androidContext())), Dispatchers.IO) }
    single<ProfileRepository> { SqlProfileRepository(get()) }
    single<ContactRepository> { SqlContactRepository(get()) }
    single<GroupRepository> { SqlGroupRepository(get()) }
    single<ConversationRepository> { SqlConversationRepository(get(), get(), get()) }
    single<MessageRepository> { SqlMessageRepository(get(), get()) }
    single<LocalDataRepository> { SqlLocalDataRepository(get()) }
    single<SettingsRepository> { DataStoreSettingsRepository.create(androidContext()) }
}
