package app.tandemforactual.ui.feature.sync

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.MASKED_NAME
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.BudgetReorderQueueState
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.LocalMaskNames
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class QueuedPayeeNamesInSyncScreensTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val cafe =
        BudgetRecordEntity(
            budgetId = "budget-1",
            recordType = "payee",
            recordId = "payee-1",
            remoteJson = """{"id":"payee-1","name":"Cafe"}""",
            remoteRevision = "r1",
            localJson = null,
            localDeleted = false,
            remoteDeleted = false,
            syncGeneration = "g",
            recordDate = null,
            accountId = null,
            categoryId = null,
            payeeId = null,
            amountMinor = null,
            budgetMonth = null,
            displayName = "Cafe",
        )

    private fun move(
        kind: BudgetReorderKind,
        name: String? = null,
    ) = QueuedBudgetReorder("budget-1", "payees", kind, "payee-1", null, emptyList(), null, name = name)

    private fun sessionWith(vararg moves: QueuedBudgetReorder) =
        TandemMobileSession(TandemApiClient(), null, { 100L }).apply {
            payeeRecords = listOf(cafe)
            budgetQueue.budgetReorderQueueState = BudgetReorderQueueState(moves = moves.toList())
        }

    @Test
    fun aQueuedDeleteStillNamesItsPayeeInTheWaitingChanges() {
        val delete = move(BudgetReorderKind.DELETE_PAYEE)
        val session = sessionWith(delete)
        var shown = emptyList<String>()
        var listed = -1
        composeTestRule.setContent {
            listed = session.payeeRecords.size
            shown = listOf(budgetMutationItemName(delete, null, session))
        }
        composeTestRule.waitForIdle()

        assertEquals(0, listed)
        assertEquals(listOf("Cafe"), shown)
    }

    @Test
    fun aQueuedRenameIsComparedWithTheNameActualHas() {
        val rename = move(BudgetReorderKind.RENAME_PAYEE, "Cafe Nero")
        val session = sessionWith(rename)
        var compared = emptyList<ConflictFieldComparison>()
        var listedName: String? = null
        composeTestRule.setContent {
            listedName = session.payeeRecords.single().displayName
            compared = newerBudgetVersions(rename, AppState(), session)
        }
        composeTestRule.waitForIdle()

        assertEquals("Cafe Nero", listedName)
        assertEquals(listOf("Cafe Nero"), compared.map { it.editedValue })
        assertEquals(listOf("Cafe"), compared.map { it.actualValue })
    }

    @Test
    fun queuedPayeeChangesHideTheirNamesWhileNamesAreHidden() {
        val rename = move(BudgetReorderKind.RENAME_PAYEE, "Cafe Nero")
        val session = sessionWith(rename)
        var shown = emptyList<String>()
        composeTestRule.setContent {
            CompositionLocalProvider(LocalMaskNames provides true) {
                shown =
                    listOf(
                        budgetMutationItemName(rename, null, session),
                        budgetMutationChangeTitle(rename, "Cafe", AppState(), session),
                    )
            }
        }
        composeTestRule.waitForIdle()

        assertEquals(listOf(MASKED_NAME), shown.take(1))
        assertTrue(shown.none { "Cafe" in it }, "shown: $shown")
    }
}
