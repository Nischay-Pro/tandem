package app.tandemforactual.ui.feature.accounts

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StatementReadinessTest {
    private val statement = CardStatement("2026-10-25", "2026-11-24", "2026-12-12", 50_000, 0, 50_000, 10_000)

    @Test
    fun theStatementSaysHowMuchMoreToSetAside() {
        assertEquals(StatementReadiness("2026-12-12", 15_000), statementReadiness(statement, 25_000, "2026-12-05") { it })
        assertEquals(StatementReadiness("2026-12-12", 0), statementReadiness(statement, 90_000, "2026-12-05") { it })
    }

    @Test
    fun paidPastDueUnconvertedOrUncoveredStatementsSayNothing() {
        assertNull(statementReadiness(statement.copy(paidSinceMinor = 50_000), 0, "2026-12-05") { it })
        assertNull(statementReadiness(statement, 0, "2026-12-13") { it })
        assertNull(statementReadiness(statement.copy(dueOn = null), 0, "2026-12-05") { it })
        assertNull(statementReadiness(statement, 0, "2026-12-05") { null })
        assertNull(statementReadiness(statement, null, "2026-12-05") { it })
        assertNull(statementReadiness(null, 0, "2026-12-05") { it })
    }
}
