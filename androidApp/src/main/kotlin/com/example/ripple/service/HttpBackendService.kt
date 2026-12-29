package com.example.ripple.service

import com.example.ripple.model.hexToBytes
import com.example.ripple.model.toHex
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put

/** Talks to the server in androidApp/backend. Bytes travel as hex. */
class HttpBackendService(baseUrl: String) : BackendService {
    private val baseUrl = baseUrl.trim().trimEnd('/')

    override suspend fun startEnrollment(idToken: String, keys: PublicKeys): EnrollmentChallenge {
        val body = buildJsonObject {
            put("idToken", idToken)
            put("ed25519", keys.ed25519.toHex())
            put("x25519", keys.x25519.toHex())
        }
        return post("/v1/enrollments", body) { it.toChallenge() }
    }

    override suspend fun startRenewal(keys: PublicKeys): EnrollmentChallenge {
        val body = buildJsonObject {
            put("ed25519", keys.ed25519.toHex())
            put("x25519", keys.x25519.toHex())
        }
        return post("/v1/renewals", body) { it.toChallenge() }
    }

    override suspend fun finishEnrollment(challengeId: String, proof: ByteArray): IssuedCertificate {
        val body = buildJsonObject { put("proof", proof.toHex()) }
        return post("/v1/challenges/$challengeId", body) {
            IssuedCertificate(
                bytes = it.text("certificate").hexToBytes(),
                userId = it.text("userId"),
                expiresAt = it.getValue("expiresAt").jsonPrimitive.long,
            )
        }
    }

    private suspend fun <T> post(path: String, body: JsonObject, read: (JsonObject) -> T): T {
        if (baseUrl.isEmpty()) throw BackendException(BackendException.Reason.UNAVAILABLE)
        val answer = try {
            withContext(Dispatchers.IO) { exchange(path, body.toString()) }
        } catch (_: IOException) {
            throw BackendException(BackendException.Reason.OFFLINE)
        }
        return try {
            read(Json.parseToJsonElement(answer).jsonObject)
        } catch (_: SerializationException) {
            throw BackendException(BackendException.Reason.UNAVAILABLE)
        } catch (_: IllegalArgumentException) {
            throw BackendException(BackendException.Reason.UNAVAILABLE)
        } catch (_: NoSuchElementException) {
            throw BackendException(BackendException.Reason.UNAVAILABLE)
        }
    }

    private fun exchange(path: String, body: String): String {
        val connection = URL(baseUrl + path).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = TIMEOUT_MILLIS
            connection.readTimeout = TIMEOUT_MILLIS
            connection.instanceFollowRedirects = false
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(body.encodeToByteArray()) }
            when (connection.responseCode) {
                200 -> return connection.inputStream.use { it.readBytes().decodeToString() }
                // The server understood us and said no.
                400, 401, 403, 410 -> throw BackendException(BackendException.Reason.REJECTED)
                else -> throw BackendException(BackendException.Reason.UNAVAILABLE)
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun JsonObject.toChallenge() = EnrollmentChallenge(
        id = text("id"),
        challenge = text("challenge").hexToBytes(),
        serverPublicKey = text("serverPublicKey").hexToBytes(),
    )

    private fun JsonObject.text(name: String): String = getValue(name).jsonPrimitive.content

    private companion object {
        const val TIMEOUT_MILLIS = 15_000
    }
}
