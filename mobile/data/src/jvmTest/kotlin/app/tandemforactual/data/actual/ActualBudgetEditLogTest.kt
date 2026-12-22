package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class ActualBudgetEditLogTest {
    private fun BudgetEditsFixture.payees(name: String) = one("SELECT count(*) AS n FROM payees WHERE name = ?", name)?.get("n")

    @Test
    fun savesEachOperationWithItsEditAndNothingWhenTheEditFails() {
        val f = editsFixture()
        val log = ActualBudgetEditLog(f.edits.writer)
        val once = EditOnce("op-1", { id: String -> id }, { stored -> stored })
        assertNull(log.find("op-1"))

        val id = log.applyOnce(once) { f.edits.createPayee("Bakery") }
        assertEquals(id, log.find("op-1"))
        assertEquals(id, ActualBudgetEditLog(f.edits.writer).find("op-1"))
        log.applyOnce(null) { f.edits.createPayee("Corner shop") }
        assertEquals(1L, f.payees("Corner shop"))

        val refused = EditOnce("op-2", { _: Unit -> "" }, { })
        assertFailsWith<ActualEditException> {
            log.applyOnce(refused) {
                f.edits.createPayee("Rolled back")
                f.edits.fail("Refused")
            }
        }
        assertNull(log.find("op-2"))
        assertEquals(0L, f.payees("Rolled back"))
        assertEquals(1L, f.payees("Bakery"))
    }
}
