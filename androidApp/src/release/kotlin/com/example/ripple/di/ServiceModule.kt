package com.example.ripple.di

import com.example.ripple.AppConfig
import com.example.ripple.service.BackendService
import com.example.ripple.service.GoogleSignInService
import com.example.ripple.service.HttpBackendService
import com.example.ripple.service.IdentityService
import com.example.ripple.service.MeshService
import com.example.ripple.service.SignInService
import com.example.ripple.service.UnavailableIdentityService
import com.example.ripple.service.UnavailableMeshService
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

/** Release wiring. Replace each Unavailable class with the real adapter when it exists. */
val serviceModule = module {
    single { AppConfig() }
    single<MeshService> { UnavailableMeshService() }
    single<IdentityService> { UnavailableIdentityService() }
    single<BackendService> { HttpBackendService(get<AppConfig>().backendUrl) }
    single<SignInService> { GoogleSignInService(androidContext(), get<AppConfig>().googleServerClientId) }
}
