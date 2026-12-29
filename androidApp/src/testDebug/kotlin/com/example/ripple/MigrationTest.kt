package com.example.ripple

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.example.ripple.data.db.RippleDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MigrationTest {
    @Test
    fun versionOneDataSurvives() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        // The two tables that changed, as they were in version 1.
        driver.execute(
            null,
            "CREATE TABLE profile (id INTEGER NOT NULL PRIMARY KEY, peerId TEXT NOT NULL, " +
                "userId TEXT NOT NULL, displayName TEXT NOT NULL)",
            0,
        )
        driver.execute(
            null,
            "CREATE TABLE contact (peerId TEXT NOT NULL PRIMARY KEY, userId TEXT, profileName TEXT, " +
                "nickname TEXT, verified INTEGER NOT NULL DEFAULT 0, blocked INTEGER NOT NULL DEFAULT 0, " +
                "lastSeen INTEGER, requestState TEXT NOT NULL DEFAULT 'NONE')",
            0,
        )
        driver.execute(null, "INSERT INTO profile VALUES (1, '${ME.value}', 'me', 'Me')", 0)
        driver.execute(null, "INSERT INTO contact(peerId, nickname) VALUES ('${ALICE.value}', 'Ally')", 0)

        RippleDatabase.Schema.migrate(driver, 1, RippleDatabase.Schema.version)

        val database = RippleDatabase(driver)
        val profile = database.profileQueries.selectCurrent().executeAsOne()
        assertEquals("Me", profile.displayName)
        assertEquals(0L, profile.certificateExpiresAt)
        val contact = database.contactQueries.byId(ALICE.value).executeAsOne()
        assertEquals("Ally", contact.nickname)
        assertNull(contact.previousPeerId)
        assertEquals(2L, RippleDatabase.Schema.version)
    }
}
