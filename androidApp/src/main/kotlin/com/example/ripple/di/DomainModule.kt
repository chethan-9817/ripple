package com.example.ripple.di

import com.example.ripple.data.GroupStore
import com.example.ripple.data.IncomingStore
import com.example.ripple.data.OutgoingStore
import com.example.ripple.domain.AppStarter
import com.example.ripple.domain.AppVisibility
import com.example.ripple.domain.AssistantActions
import com.example.ripple.domain.ChatActions
import com.example.ripple.domain.ChatNotifier
import com.example.ripple.domain.ContactActions
import com.example.ripple.domain.Enrollment
import com.example.ripple.domain.GroupActions
import com.example.ripple.domain.MeshController
import com.example.ripple.domain.MessageNotifier
import com.example.ripple.domain.MessagingEngine
import com.example.ripple.domain.NotificationPoster
import com.example.ripple.domain.OpenChatRequests
import com.example.ripple.domain.Outbox
import com.example.ripple.domain.PeerDirectory
import com.example.ripple.domain.PermissionMonitor
import com.example.ripple.domain.PermissionSource
import com.example.ripple.domain.Receiver
import com.example.ripple.domain.SessionManager
import com.example.ripple.domain.WipeData
import com.example.ripple.notification.AndroidNotificationPoster
import com.example.ripple.service.AndroidPermissionSource
import com.example.ripple.service.DeliverySink
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val domainModule = module {
    single { OutgoingStore(get(), get(), get()) }
    single { IncomingStore(get(), get()) }
    single { GroupStore(get(), get(), get()) }
    single { SessionManager(get(), get(), get(), get(), get()) }
    single { Outbox(get(), get(), get(), get(), get()) }
    single<NotificationPoster> { AndroidNotificationPoster(androidContext()) }
    single<MessageNotifier> { ChatNotifier(get(), get(), get()) }
    single { OpenChatRequests() }
    single<DeliverySink> { Receiver(get(), get(), get(), get(), get(), get(), get(), get()) }
    single { MessagingEngine(get(), get(), get(), get(), get(), get(), get(), get(), get()) }
    single { ChatActions(get(), get(), get(), get()) }
    single { GroupActions(get(), get()) }

    single { Enrollment(get(), get(), get(), get()) }
    single<PermissionSource> { AndroidPermissionSource(androidContext()) }
    single { PermissionMonitor(get()) }
    single { AppVisibility() }
    single { MeshController(get(), get(), get(), get(), get(), get()) }
    single { PeerDirectory(get(), get(), get()) }
    single { ContactActions(get(), get(), get(), get(), get(), get(), get()) }

    single { AssistantActions(get(), get(), get()) }
    single { WipeData(get(), get(), get(), get(), get(), get(), get(), get(), get(), get()) }
    single { AppStarter(get(), get(), get(), get(), get(), get()) }
}
