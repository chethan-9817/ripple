package com.example.ripple.di

import com.example.ripple.AppConfig
import com.example.ripple.fake.DemoPeers
import com.example.ripple.fake.FakeBackendService
import com.example.ripple.fake.FakeIdentityService
import com.example.ripple.fake.FakeMeshService
import com.example.ripple.fake.FakeSignInService
import com.example.ripple.service.BackendService
import com.example.ripple.service.GoogleSignInService
import com.example.ripple.service.IdentityService
import com.example.ripple.service.MeshService
import com.example.ripple.service.SignInService
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

/**
 * Set to true to test the real Google account picker. The SHA-1 must be in Google Cloud first.
 * Only the Google step becomes real: the certificate is still simulated.
 */
private const val USE_REAL_GOOGLE_SIGN_IN = false

/** Debug wiring. Everything here is simulated, unless the switch above is on. */
val serviceModule = module {
    single { AppConfig(aiPeerId = DemoPeers.AI_PC) }
    single {
        FakeMeshService(get()).also { mesh ->
            mesh.autoDeliver = true
            DemoPeers(mesh, get(), get()).start()
        }
    }
    single<MeshService> { get<FakeMeshService>() }
    single { FakeIdentityService() }
    single<IdentityService> { get<FakeIdentityService>() }
    single<BackendService> { FakeBackendService() }
    single<SignInService> {
        if (USE_REAL_GOOGLE_SIGN_IN) {
            GoogleSignInService(androidContext(), get<AppConfig>().googleServerClientId)
        } else {
            FakeSignInService()
        }
    }
}
