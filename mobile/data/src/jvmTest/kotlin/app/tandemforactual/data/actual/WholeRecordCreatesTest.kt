package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

class WholeRecordCreatesTest {
    private fun json(text: String) = Json.parseToJsonElement(text).jsonObject

    private fun wholeRecord(
        payee: String = "null",
        importedPayee: String = "null",
        subtransactions: String = "[]",
    ) = json(
        """{"id":"tandem:1","account":"checking","amount":-1000,"date":"2026-11-12","payee":$payee,"category":null,""" +
            """"notes":"lunch","cleared":true,"reconciled":null,"importedId":null,"importedPayee":$importedPayee,""" +
            """"startingBalance":null,"schedule":null,"transferId":null,"isParent":false,"isChild":false,"parentId":null,""" +
            """"subtransactions":$subtransactions}""",
    )

    @Test
    fun aCreateIsSentAsItIsAndUnknownFieldsAreStillRefused() {
        val create = json("""{"account":"checking","typo":1}""")
        assertSame(create, createInput(create))
        assertFailsWith<InvalidTransactionRequestException> { parseCreate(createInput(create)) }
        assertFailsWith<InvalidTransactionRequestException> { parseCreate(wholeRecord()) }
    }

    @Test
    fun aWholeRecordKeepsWhatACreateTakes() {
        val sent = createInput(wholeRecord())
        assertEquals(setOf("account", "amount", "date", "payee", "category", "notes", "cleared"), sent.keys)
        val fields = parseCreate(sent)
        assertEquals("lunch", fields["notes"])
        assertEquals(true, fields["cleared"])
        assertNull(parseSplit(sent, -1_000L))
    }

    @Test
    fun aWholeRecordKeepsItsPartsAndPayeeText() {
        val parts = """[{"amount":-600,"category":"food","notes":"milk","payee":"shop"},{"amount":-400,"category":"home"}]"""
        val split = createInput(wholeRecord(importedPayee = "\"Harbour Bakery\"", subtransactions = parts))
        parseCreate(split)
        assertEquals(listOf("milk", null), parseSplit(split, -1_000L)?.map { it["notes"] })
        assertEquals(JsonPrimitive("Harbour Bakery"), split["payee_name"])
        assertEquals(JsonPrimitive("Harbour Bakery"), split["imported_payee"])

        val matched = createInput(wholeRecord(payee = "\"shop\"", importedPayee = "\"SQ *Shop\""))
        assertEquals(JsonPrimitive("shop"), matched["payee"])
        assertNull(matched["payee_name"])
        assertEquals(JsonPrimitive("SQ *Shop"), matched["imported_payee"])
        assertEquals(6, createInput(JsonObject(wholeRecord() - "subtransactions" - "cleared")).size)
    }
}
