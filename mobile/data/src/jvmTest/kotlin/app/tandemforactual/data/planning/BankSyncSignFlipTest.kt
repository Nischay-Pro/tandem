package app.tandemforactual.data.planning

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class BankSyncSignFlipTest {
    @Test
    fun roundTripsAndIgnoresRecordsWithoutAnAccount() {
        val flip = BankSyncSignFlip("checking")
        assertEquals("bankSyncFlip:checking", flip.id)
        assertEquals(flip, BankSyncSignFlip.fromJson(flip.toJson()))
        assertNull(BankSyncSignFlip.fromJson(JsonObject(emptyMap())))
        assertNull(BankSyncSignFlip.fromJson(JsonObject(mapOf("accountId" to JsonPrimitive(" ")))))
    }
}
