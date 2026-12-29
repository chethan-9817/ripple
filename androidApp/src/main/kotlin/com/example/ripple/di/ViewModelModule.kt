package com.example.ripple.di

import com.example.ripple.model.PeerId
import com.example.ripple.ui.assistant.AssistantViewModel
import com.example.ripple.ui.chat.ChatViewModel
import com.example.ripple.ui.chats.ChatsViewModel
import com.example.ripple.ui.contacts.ContactsViewModel
import com.example.ripple.ui.groupcreate.CreateGroupViewModel
import com.example.ripple.ui.groupinfo.GroupInfoViewModel
import com.example.ripple.ui.groups.GroupsViewModel
import com.example.ripple.ui.home.HomeViewModel
import com.example.ripple.ui.messageinfo.MessageInfoViewModel
import com.example.ripple.ui.name.NameViewModel
import com.example.ripple.ui.nearby.NearbyViewModel
import com.example.ripple.ui.peer.PeerDetailsViewModel
import com.example.ripple.ui.permissions.PermissionsViewModel
import com.example.ripple.ui.profile.ProfileViewModel
import com.example.ripple.ui.requests.RequestsViewModel
import com.example.ripple.ui.scanner.ScannerViewModel
import com.example.ripple.ui.settings.SettingsViewModel
import com.example.ripple.ui.signin.SignInViewModel
import com.example.ripple.ui.start.StartViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Screens that need an ID take it as text: parametersOf(id). */
val viewModelModule = module {
    viewModel { StartViewModel(get(), get(), get()) }
    viewModel { SignInViewModel(get(), get()) }
    viewModel { NameViewModel(get(), get()) }
    viewModel { PermissionsViewModel(get(), get()) }
    viewModel { HomeViewModel(get(), get(), get(), get(), get(), get()) }
    viewModel { ChatsViewModel(get(), get(), get()) }
    viewModel { RequestsViewModel(get(), get()) }

    // parametersOf(conversationId)
    viewModel { params ->
        ChatViewModel(
            params.get<String>(), get(), get(), get(), get(), get(), get(), get(), get(), get(),
        )
    }
    // parametersOf(senderId, messageId)
    viewModel { params ->
        MessageInfoViewModel(PeerId(params.get<String>(0)), params.get<String>(1), get(), get())
    }

    viewModel { NearbyViewModel(get(), get()) }
    // parametersOf(peerId)
    viewModel { params -> PeerDetailsViewModel(PeerId(params.get<String>()), get(), get(), get(), get()) }
    // parametersOf(peerId), or parametersOf("") to add whoever is scanned
    viewModel { params -> ScannerViewModel(PeerId.parseOrNull(params.get<String>()), get(), get()) }
    viewModel { ContactsViewModel(get(), get()) }

    viewModel { GroupsViewModel(get(), get()) }
    viewModel { CreateGroupViewModel(get(), get()) }
    // parametersOf(groupId)
    viewModel { params -> GroupInfoViewModel(params.get<String>(), get(), get(), get(), get()) }

    viewModel { AssistantViewModel(get(), get(), get(), get(), get(), get(), get()) }
    viewModel { ProfileViewModel(get(), get(), get()) }
    viewModel { SettingsViewModel(get(), get(), get()) }
}
