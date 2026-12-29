package com.example.ripple.di

import com.example.ripple.domain.AppClock
import com.example.ripple.domain.IdGenerator
import com.example.ripple.domain.RandomIdGenerator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.dsl.module

val appModule = module {
    /** Lives as long as the process. */
    single<CoroutineScope> { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
    single<AppClock> { AppClock { System.currentTimeMillis() } }
    single<IdGenerator> { RandomIdGenerator() }
}
