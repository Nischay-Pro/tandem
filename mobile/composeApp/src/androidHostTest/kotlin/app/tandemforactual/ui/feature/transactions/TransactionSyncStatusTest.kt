package app.tandemforactual.ui.feature.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.ui.SyncNoticeCard
import app.tandemforactual.ui.core.ui.TransactionRow
import app.tandemforactual.ui.core.ui.transactionSyncNeedsReview
import app.tandemforactual.ui.core.ui.transactionSyncOperation
import app.tandemforactual.ui.core.ui.transactionSyncOperations
import app.tandemforactual.ui.core.ui.transactionSyncShortLabel
import app.tandemforactual.ui.core.ui.transactionToOpen
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.transaction_sync_unconfirmed
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Lucide
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TransactionSyncStatusTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun theMostUrgentUnsyncedWritePerTransactionWins() {
        val operations =
            transactionSyncOperations(
                listOf(
                    operation("a", "t1", "queued"),
                    operation("b", "t1", "conflict"),
                    operation("c", "t2", "sending"),
                    operation("d", "t3", "committed"),
                    operation("e", "t4", "queued", recordType = "category"),
                ),
            )

        assertEquals(mapOf("t1" to "b", "t2" to "c"), operations.mapValues { it.value.operationId })
        assertTrue(transactionSyncNeedsReview("conflict"))
        assertTrue(transactionSyncNeedsReview("uncertain"))
        assertFalse(transactionSyncNeedsReview("queued"))
        assertEquals(Res.string.transaction_sync_unconfirmed, transactionSyncShortLabel("uncertain"))
    }

    @Test
    fun aBillPostedWhileOfflineIsAWaitingChangeShownOnTheRowsItCreates() {
        val operations =
            transactionSyncOperations(
                listOf(
                    operation("post-1", "s1", "queued", recordType = "schedule-action", action = "post"),
                    operation("post-2", "s2", "conflict", recordType = "schedule-action", action = "post"),
                    operation("post-3", "s3", "committed", recordType = "schedule-action", action = "post"),
                    operation("skip-1", "s4", "queued", recordType = "schedule-action", action = "skip"),
                    operation("edit-1", "t1", "queued"),
                ),
            )

        assertEquals(setOf("post-1", "post-2", "t1"), operations.keys)
        val line = TransactionItem("Rent", "Bills", "Nov 25", -90_000L, "R", recordId = "bill-1:split:0", postedByOperationId = "post-1")
        assertEquals("post-1", transactionSyncOperation(operations, line)?.operationId)
        assertNull(transactionSyncOperation(operations, line.copy(postedByOperationId = "post-3")))
        assertEquals(2, operations.values.count { it.recordType == "schedule-action" })
    }

    @Test
    fun rowsShowTheirSyncStateNextToTheAmount() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column(
                    Modifier.fillMaxSize().background(tandemPalette.background).padding(TandemSpacing.screen),
                    verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
                ) {
                    SyncNoticeCard(
                        Lucide.Clock,
                        tandemPalette.accent,
                        "2 changes waiting to sync",
                        "Saved on this device. Sent on the next sync.",
                        onClick = {},
                    )
                    listOf("queued", "conflict", "rejected", null).forEachIndexed { index, status ->
                        TransactionRow(
                            TransactionItem("NumberBarn", "Phone", "Nov 19", -2L - index, "N", recordId = "t$index"),
                            privacyModeEnabled = false,
                            activityStyle = true,
                            showDateHeader = index == 0,
                            showDivider = true,
                            syncStatus = status,
                        ) {}
                    }
                }
            }
        }

        composeTestRule.onNodeWithText("Waiting", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithText("Needs review", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithText("Rejected", useUnmergedTree = true).assertExists()

        val output = File("build/reports/transaction-sync-status.png")
        output.parentFile?.mkdirs()
        output.outputStream().use {
            composeTestRule
                .onRoot()
                .captureToImage()
                .asAndroidBitmap()
                .compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun theOtherSideOfAWaitingTransferShowsTheSameLabelAndOpensTheTransferThatWaits() {
        val operations = transactionSyncOperations(listOf(operation("a", "t1", "queued")))
        val owner = TransactionItem("Savings", "", "Nov 19", -20_000L, "S", recordId = "t1")
        val side = TransactionItem("Checking", "", "Nov 19", 20_000L, "C", recordId = "t1-transfer", transferOwnerId = "t1")
        val own = side.copy(recordId = "t9", transferOwnerId = "t8")
        val unrelated = side.copy(recordId = "t3", transferOwnerId = "t2")

        assertEquals("queued", transactionSyncOperation(operations, side)?.status)
        assertEquals("queued", transactionSyncOperation(operations, owner)?.status)
        assertNull(transactionSyncOperation(operations, own))
        assertNull(transactionSyncOperation(operations, unrelated))
        assertNull(transactionSyncOperation(operations, side.copy(recordId = null)))
        assertEquals(owner, transactionToOpen(operations, listOf(side, owner), side))
        assertEquals(side, transactionToOpen(operations, listOf(side), side))
        assertEquals(own, transactionToOpen(operations, listOf(own, owner), own))
        assertEquals(owner, transactionToOpen(operations, listOf(owner), owner))
        assertEquals(setOf("t1"), operations.keys)

        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TransactionRow(
                    side,
                    privacyModeEnabled = false,
                    activityStyle = true,
                    syncStatus = transactionSyncOperation(operations, side)?.status,
                ) {}
            }
        }
        composeTestRule.onNodeWithText("Waiting", useUnmergedTree = true).assertExists()
    }

    private fun operation(
        operationId: String,
        recordId: String,
        status: String,
        recordType: String = "transaction",
        action: String = "UPDATE",
    ) = OutboxOperationEntity(
        operationId = operationId,
        idempotencyKey = "key-$operationId",
        budgetId = "budget-1",
        recordType = recordType,
        recordId = recordId,
        action = action,
        baseRevision = "revision-1",
        baseSnapshotJson = "{}",
        patchJson = "{}",
        optimisticJson = "{}",
        optimisticRecordDate = null,
        optimisticAccountId = null,
        optimisticCategoryId = null,
        optimisticPayeeId = null,
        optimisticAmountMinor = null,
        optimisticBudgetMonth = null,
        status = status,
        attemptCount = 0,
        serverOperationId = null,
        lastErrorCode = null,
        createdAtEpochMs = 0,
        updatedAtEpochMs = 0,
    )
}
