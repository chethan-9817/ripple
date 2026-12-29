package com.example.ripple.domain

import com.example.ripple.model.toHex
import java.security.SecureRandom

fun interface AppClock {
    fun now(): Long
}

fun interface IdGenerator {
    /** A new random 16-byte ID as hex. */
    fun newId(): String
}

class RandomIdGenerator : IdGenerator {
    private val random = SecureRandom()

    override fun newId(): String = ByteArray(16).also(random::nextBytes).toHex()
}
