package com.example.ripple

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform
