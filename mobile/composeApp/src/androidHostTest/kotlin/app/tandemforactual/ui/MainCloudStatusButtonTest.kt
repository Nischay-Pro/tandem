package app.tandemforactual.ui

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import app.tandemforactual.ui.app.MainCloudStatusButton
import app.tandemforactual.ui.app.cloudTint
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.MainCloudStatus
import app.tandemforactual.ui.core.state.mainCloudStatusAccessibilityDescription
import app.tandemforactual.ui.core.state.resolveMainCloudStatus
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.tandemPaletteFor
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_list_comma
import app.tandemforactual.ui.generated.resources.sync_cloud_attention
import app.tandemforactual.ui.generated.resources.sync_cloud_conflicts
import app.tandemforactual.ui.generated.resources.sync_cloud_off
import app.tandemforactual.ui.generated.resources.sync_cloud_reasons_three
import app.tandemforactual.ui.generated.resources.sync_cloud_rejected_edits
import app.tandemforactual.ui.generated.resources.sync_cloud_review
import app.tandemforactual.ui.generated.resources.sync_cloud_syncing
import app.tandemforactual.ui.generated.resources.sync_cloud_unknown_edits
import app.tandemforactual.ui.generated.resources.sync_cloud_waiting
import app.tandemforactual.ui.generated.resources.sync_saved_on_this_device
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MainCloudStatusButtonTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun cloudDescriptionCountsEachReviewReasonAndIgnoresOtherWriteStates() {
        assertEquals(
            pluralUiText(
                Res.plurals.sync_cloud_review,
                4,
                4,
                uiText(
                    Res.string.sync_cloud_reasons_three,
                    pluralUiText(Res.plurals.sync_cloud_conflicts, 2, 2),
                    pluralUiText(Res.plurals.sync_cloud_unknown_edits, 1, 1),
                    pluralUiText(Res.plurals.sync_cloud_rejected_edits, 1, 1),
                ),
            ),
            mainCloudStatusAccessibilityDescription(
                MainCloudStatus.ERROR,
                listOf("conflict", "conflict", "uncertain", "rejected", "queued", "sending"),
            ),
        )
        assertEquals(
            pluralUiText(
                Res.plurals.sync_cloud_review,
                4,
                4,
                uiText(
                    Res.string.session_list_comma,
                    pluralUiText(Res.plurals.sync_cloud_unknown_edits, 2, 2),
                    pluralUiText(Res.plurals.sync_cloud_rejected_edits, 2, 2),
                ),
            ),
            mainCloudStatusAccessibilityDescription(
                MainCloudStatus.ERROR,
                listOf("uncertain", "uncertain", "rejected", "rejected"),
            ),
        )
        val oneConflict = pluralUiText(Res.plurals.sync_cloud_review, 1, 1, pluralUiText(Res.plurals.sync_cloud_conflicts, 1, 1))
        assertEquals(oneConflict, mainCloudStatusAccessibilityDescription(MainCloudStatus.ERROR, listOf("conflict")))
        assertEquals(oneConflict, mainCloudStatusAccessibilityDescription(MainCloudStatus.OFF, listOf("conflict")))
    }

    @Test
    fun cloudDescriptionKeepsGenericSyncMessagesWhenNoReviewItemsExist() {
        assertEquals(
            uiText(Res.string.sync_cloud_attention),
            mainCloudStatusAccessibilityDescription(MainCloudStatus.ERROR, listOf("queued", "sending")),
        )
        assertEquals(uiText(Res.string.sync_cloud_syncing), mainCloudStatusAccessibilityDescription(MainCloudStatus.SYNCING, emptyList()))
        assertEquals(
            uiText(Res.string.sync_cloud_waiting),
            mainCloudStatusAccessibilityDescription(MainCloudStatus.WAITING, listOf("queued")),
        )
        assertEquals(uiText(Res.string.sync_cloud_off), mainCloudStatusAccessibilityDescription(MainCloudStatus.OFF, emptyList()))
        assertEquals(
            uiText(Res.string.sync_saved_on_this_device),
            mainCloudStatusAccessibilityDescription(MainCloudStatus.SAVED_HERE, emptyList()),
        )
    }

    @Test
    fun reviewWritesKeepTheCloudInAttentionStateEvenWhenSyncIsOffOrInProgress() {
        listOf("conflict", "uncertain", "rejected").forEach { status ->
            assertEquals(
                MainCloudStatus.ERROR,
                resolveMainCloudStatus(
                    syncEnabled = false,
                    isSyncing = false,
                    hasSyncError = false,
                    persistedSyncStatus = "READY",
                    pendingWriteStatuses = listOf(status),
                    hasSuccessfulSync = true,
                ),
                status,
            )
            assertEquals(
                MainCloudStatus.ERROR,
                resolveMainCloudStatus(
                    syncEnabled = true,
                    isSyncing = true,
                    hasSyncError = false,
                    persistedSyncStatus = "SYNCING",
                    pendingWriteStatuses = listOf(status),
                    hasSuccessfulSync = true,
                ),
                status,
            )
        }
    }

    @Test
    fun cloudButtonExposesTheCountAndReasonAsItsAccessibleDescription() {
        val description =
            "2 changes need review: 1 edit with unknown status, 1 rejected edit."
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                MainCloudStatusButton(
                    syncStatus = MainCloudStatus.ERROR,
                    pendingWriteStatuses = listOf("uncertain", "rejected"),
                    onClick = {},
                )
            }
        }

        composeTestRule.onNodeWithContentDescription(description).assertExists()
    }

    @Test
    fun idleCloudSettlesWithoutReduceMotion() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = false) {
                MainCloudStatusButton(
                    syncStatus = MainCloudStatus.SYNCED,
                    pendingWriteStatuses = emptyList(),
                    onClick = {},
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("Everything synced").assertExists()
    }

    @Test
    fun cloudTintFollowsTheSyncState() {
        val palette = tandemPaletteFor(ThemeMode.LIGHT, systemIsDark = false, accent = AccentChoice.ACTUAL_PURPLE)

        assertEquals(
            listOf(palette.muted, palette.muted, palette.muted, palette.positive, palette.syncing, palette.negative),
            listOf(
                MainCloudStatus.OFF,
                MainCloudStatus.OFFLINE,
                MainCloudStatus.WAITING,
                MainCloudStatus.SYNCED,
                MainCloudStatus.SYNCING,
                MainCloudStatus.ERROR,
            ).map(palette::cloudTint),
        )
    }
}
