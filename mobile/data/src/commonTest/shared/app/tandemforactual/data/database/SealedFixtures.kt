package app.tandemforactual.data.database

import app.tandemforactual.data.actual.ActualDatabase
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertTrue

/** One sealed budget per SQLCipher version, newest last; make-sealed-fixture.sh writes the next one. */
internal val SEALED_FIXTURES =
    mapOf(
        "4.20.0" to SealedFixtureV4x20x0.bytes,
        "4.22.0" to SealedFixtureV4x22x0.bytes,
    )

internal val SEALED_FIXTURE_KEY = ByteArray(32) { it.toByte() }

@OptIn(ExperimentalEncodingApi::class)
internal fun sealedFixtureBytes(version: String): ByteArray = Base64.decode(checkNotNull(SEALED_FIXTURES[version]))

/**
 * What every platform's real SQLCipher must do with each older version's sealed budget: open it under the raw key,
 * find the same rows, accept a write that survives reopening, and refuse another key. [open] returns a database
 * open on the file at the path under the raw key, and [write] stores the fixture's bytes at the path.
 */
internal fun checkSealedFixtures(
    directory: String,
    write: (path: String, bytes: ByteArray) -> Unit,
    open: (path: String, rawKey: String) -> ActualDatabase,
) {
    val rawKey = SealedBudgetSql.rawKey(SEALED_FIXTURE_KEY)
    val wrongKey = SealedBudgetSql.rawKey(ByteArray(32) { (it + 1).toByte() })
    var libraryVersion: String? = null
    SEALED_FIXTURES.keys.forEach { version ->
        val path = "$directory/sealed-fixture-$version.db"
        write(path, sealedFixtureBytes(version))
        val db = open(path, rawKey)
        libraryVersion = (db.first("PRAGMA cipher_version")?.values?.firstOrNull() as String).substringBefore(' ')
        assertEquals("ok", db.first("PRAGMA integrity_check")?.values?.firstOrNull(), version)
        assertTrue(db.query("PRAGMA cipher_integrity_check").isEmpty(), version)
        assertEquals(7L, db.first("PRAGMA user_version")?.values?.firstOrNull(), version)
        val names = db.query("SELECT name FROM payees ORDER BY id").map { it["name"] }
        assertEquals(listOf("Synthetic Cafe", "Synthetic Market"), names, version)
        assertEquals(348_750L, db.first("SELECT SUM(amount) AS total FROM transactions")?.get("total"), version)
        db.execute("INSERT INTO payees(id, name) VALUES ('p3', 'Written after opening')")
        db.close()

        val reopened = open(path, rawKey)
        assertEquals(3L, reopened.first("SELECT COUNT(*) AS n FROM payees")?.get("n"), version)
        reopened.close()
        assertFails {
            val locked = open(path, wrongKey)
            locked.use { it.first("SELECT COUNT(*) FROM payees") }
        }
    }
    val missing = "Run make-sealed-fixture.sh for SQLCipher $libraryVersion and register its fixture"
    assertTrue(SEALED_FIXTURES.containsKey(libraryVersion), missing)
}

private inline fun <T> ActualDatabase.use(block: (ActualDatabase) -> T): T =
    try {
        block(this)
    } finally {
        close()
    }
