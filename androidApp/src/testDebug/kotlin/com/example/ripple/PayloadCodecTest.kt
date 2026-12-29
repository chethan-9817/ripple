package com.example.ripple

import com.example.ripple.domain.Payload
import com.example.ripple.domain.PayloadCodec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PayloadCodecTest {
    @Test
    fun everyPayloadSurvivesEncoding() {
        val payloads = listOf(
            Payload.Text("m1", null, 4, "héllo \"quoted\" 👋"),
            Payload.Text("m1", "g1", 4, "to the group"),
            Payload.Read(listOf("m1", "m2")),
            Payload.Profile("Alice"),
            Payload.GroupUpdate("g1", "Team", ALICE, listOf(ALICE, BOB), 7),
            Payload.GroupLeave("g1"),
        )
        payloads.forEach { assertEquals(it, PayloadCodec.decode(PayloadCodec.encode(it).encodeToByteArray())) }
    }

    @Test
    fun payloadCarriesItsVersion() {
        assertTrue(PayloadCodec.encode(Payload.Profile("A")).contains("\"v\":1"))
    }

    @Test
    fun badPayloadsAreRefused() {
        listOf(
            "not json",
            "[]",
            """{"v":1,"type":"SOMETHING_NEW"}""",
            """{"v":2,"type":"PROFILE","displayName":"A"}""",
            """{"v":1,"type":"TEXT","body":"no id","sortKey":1}""",
            """{"v":1,"type":"TEXT","chatMessageId":"m","body":"x","sortKey":0}""",
            """{"v":1,"type":"GROUP_UPDATE","groupId":"g","name":"n","adminId":"bad","members":[],"version":1}""",
        ).forEach { assertNull(PayloadCodec.decode(it.encodeToByteArray()), it) }
    }
}
