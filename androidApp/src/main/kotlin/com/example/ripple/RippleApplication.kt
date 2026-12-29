package com.example.ripple

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.example.ripple.di.appModule
import com.example.ripple.di.dataModule
import com.example.ripple.di.domainModule
import com.example.ripple.di.serviceModule
import com.example.ripple.di.viewModelModule
import com.example.ripple.domain.AppStarter
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class RippleApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val koin = startKoin {
            androidContext(this@RippleApplication)
            modules(appModule, dataModule, domainModule, viewModelModule, serviceModule)
        }.koin
        val starter = koin.get<AppStarter>()
        starter.onProcessStart()
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) = starter.onForeground()
            override fun onStop(owner: LifecycleOwner) = starter.onBackground()
        })
    }
}
