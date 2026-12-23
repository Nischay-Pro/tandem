package app.tandemforactual.data.actual

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.tandemforactual.data.store.parseTransactionSearchMetadata
import java.io.File
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TransferPartRecordTest {
    private fun writer(): ActualWriter {
        val resource = checkNotNull(javaClass.getResource("/actual/import-parity/budget.zip")).readBytes()
        val file = File.createTempFile("transfer-part", ".sqlite").apply { writeBytes(ZipArchive.read(resource).getValue("db.sqlite")) }
        file.deleteOnExit()
        val store = ActualMessageStore(ActualDatabase(BundledSQLiteDriver().open(file.path)))
        return ActualWriter(store, store.loadClock(), { 1_800_000_000_000L }) { UUID.randomUUID().toString() }
    }

    @Test
    fun aSplitPartPaidToATransferPayeeIsATransferEvenWithoutALinkedPartner() {
        val writer = writer()
        val checking = writer.db.first("SELECT id FROM accounts WHERE tombstone = 0")!!["id"] as String
        val ids =
            writer.batch {
                val savings = writer.insert("accounts", mapOf("name" to "High-yield savings", "offbudget" to 0L))
                val transferPayee = writer.insert("payees", mapOf("name" to "", "transfer_acct" to savings))
                writer.insert("payee_mapping", mapOf("id" to transferPayee, "targetId" to transferPayee))
                val parent =
                    writer.insert(
                        "transactions",
                        mapOf(
                            "acct" to checking,
                            "amount" to -6_000L,
                            "date" to 20261221L,
                            "isParent" to 1L,
                        ),
                    )

                fun part(
                    amount: Long,
                    payee: String?,
                ) = writer.insert(
                    "transactions",
                    mapOf(
                        "acct" to checking,
                        "amount" to amount,
                        "date" to 20261221L,
                        "isChild" to 1L,
                        "parent_id" to parent,
                        "description" to payee,
                    ),
                )
                listOf(parent, part(-2_500L, transferPayee), part(-3_500L, null), transferPayee)
            }
        val records = ActualTransactionRecords(writer.db).all().associateBy { it.id }
        val transfer = records.getValue(ids[1]).body
        assertEquals(ids[3], transfer.stringField("payee"))
        assertEquals(true, parseTransactionSearchMetadata(transfer.toString())?.transfer)
        assertNull(records.getValue(ids[2]).body["isTransfer"])
        assertEquals(false, parseTransactionSearchMetadata(records.getValue(ids[2]).body.toString())?.transfer)
        assertTrue(records.getValue(ids[0]).body.stringField("id") == ids[0])
    }
}
