package com.example.ripple

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.example.ripple.data.LocalDb
import com.example.ripple.data.db.RippleDatabase
import com.example.ripple.model.PeerId
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope

val ME = PeerId("00112233445566778899aabbccddeeff")
val ALICE = PeerId("a11ce000000000000000000000000001")
val BOB = PeerId("b0b00000000000000000000000000002")
val CAROL = PeerId("ca401000000000000000000000000003")

/** An unencrypted in-memory database on the test's own thread. */
fun TestScope.newTestDb(): LocalDb {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    RippleDatabase.Schema.create(driver)
    return LocalDb(RippleDatabase(driver), StandardTestDispatcher(testScheduler))
}

fun RippleDatabase.insertMessage(
    id: String,
    sender: PeerId = ALICE,
    conversationId: String = "p:${ALICE.value}",
    body: String = id,
    sortKey: Long = 1,
    outgoing: Boolean = false,
) {
    messageQueries.insertRow(
        id, conversationId, sender.value, if (outgoing) 1L else 0L, body, sortKey, 1_000L, "DELIVERED", 0L,
    )
}
