package com.example.ripple

import com.example.ripple.service.BackendException
import com.example.ripple.service.BackendException.Reason
import com.example.ripple.service.HttpBackendService
import com.example.ripple.service.PublicKeys
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class HttpBackendServiceTest {
    private val keys = PublicKeys(ME, ByteArray(32) { 1 }, ByteArray(32) { 2 })

    /** Answers one request, and returns what was asked. */
    private fun answering(status: Int, json: String, block: suspend (HttpBackendService) -> Unit): String {
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
            server.soTimeout = 5_000
            var request = ""
            val worker = thread {
                server.accept().use { socket ->
                    val reader = socket.getInputStream().bufferedReader()
                    val head = generateSequence { reader.readLine()?.takeIf { it.isNotEmpty() } }.toList()
                    val length = head.first { it.startsWith("Content-Length:", ignoreCase = true) }
                        .substringAfter(':').trim().toInt()
                    val body = CharArray(length)
                    var read = 0
                    while (read < length) read += reader.read(body, read, length - read)
                    request = head.first() + "\n" + String(body)
                    val answer = "HTTP/1.1 $status X\r\nContent-Length: ${json.length}\r\nConnection: close\r\n\r\n$json"
                    socket.getOutputStream().write(answer.encodeToByteArray())
                }
            }
            runBlocking { block(HttpBackendService("http://127.0.0.1:${server.localPort}/")) }
            worker.join(5_000)
            return request
        }
    }

    private suspend fun reasonOf(block: suspend () -> Unit): Reason? = try {
        block()
        null
    } catch (error: BackendException) {
        error.reason
    }

    @Test
    fun enrollmentSendsTheTokenAndKeys() {
        val request = answering(200, """{"id":"c1","challenge":"0a0b","serverPublicKey":"0c"}""") {
            val challenge = it.startEnrollment("token", keys)
            assertEquals("c1", challenge.id)
            assertContentEquals(byteArrayOf(10, 11), challenge.challenge)
            assertContentEquals(byteArrayOf(12), challenge.serverPublicKey)
        }
        assertTrue(request.startsWith("POST /v1/enrollments "))
        assertTrue(request.contains("\"idToken\":\"token\""))
        assertTrue(request.contains("\"x25519\":\"${"02".repeat(32)}\""))
    }

    @Test
    fun proofReturnsTheCertificate() {
        val request = answering(200, """{"certificate":"0102","userId":"u1","expiresAt":1900000000000}""") {
            val certificate = it.finishEnrollment("c1", byteArrayOf(5))
            assertContentEquals(byteArrayOf(1, 2), certificate.bytes)
            assertEquals("u1", certificate.userId)
            assertEquals(1_900_000_000_000, certificate.expiresAt)
        }
        assertTrue(request.startsWith("POST /v1/challenges/c1 "))
        assertTrue(request.endsWith("""{"proof":"05"}"""))
    }

    @Test
    fun refusalsAndFaultsAreToldApart() {
        answering(403, """{"error":"not_enrolled"}""") {
            assertEquals(Reason.REJECTED, reasonOf { it.startRenewal(keys) })
        }
        answering(503, """{"error":"busy"}""") {
            assertEquals(Reason.UNAVAILABLE, reasonOf { it.startRenewal(keys) })
        }
        answering(200, "<html>") {
            assertEquals(Reason.UNAVAILABLE, reasonOf { it.startRenewal(keys) })
        }
    }

    @Test
    fun noServerMeansOfflineAndNoUrlMeansUnavailable() = runBlocking {
        val closedPort = ServerSocket(0).use { it.localPort }
        assertEquals(Reason.OFFLINE, reasonOf { HttpBackendService("http://127.0.0.1:$closedPort").startRenewal(keys) })
        assertEquals(Reason.UNAVAILABLE, reasonOf { HttpBackendService("").startRenewal(keys) })
    }
}
