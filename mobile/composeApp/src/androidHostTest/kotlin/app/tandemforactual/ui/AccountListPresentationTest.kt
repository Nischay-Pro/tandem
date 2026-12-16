package app.tandemforactual.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.accounts.AccountGroupHeader
import app.tandemforactual.ui.feature.accounts.AccountListGroupUi
import app.tandemforactual.ui.feature.accounts.AccountListItemUi
import app.tandemforactual.ui.feature.accounts.AccountSummaryCard
import app.tandemforactual.ui.feature.accounts.reorderAccountsWithinSlots
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AccountListPresentationTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun accountCardKeepsLongNameAccessibleAndOpensAccountOnTap() {
        val longName = "Household Checking for Everyday Bills and Monthly Payments"
        var opened = false
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                AccountSummaryCard(
                    account =
                        AccountListItemUi(
                            id = "checking",
                            name = longName,
                            kind = AccountKind.BANK,
                            status = "Last synced today",
                            balance = "-\$3,200.00",
                            offBudget = false,
                            balanceMinor = -320000,
                        ),
                    merchantArtwork = null,
                    onClick = { opened = true },
                )
            }
        }

        composeTestRule.onNode(hasClickAction()).assertHeightIsAtLeast(TandemLayout.listRowMinHeight)
        composeTestRule.onNodeWithText(longName).assertExists().performClick()
        composeTestRule.onNodeWithContentDescription("Negative balance, -\$3,200.00").assertExists()
        assertTrue(opened)
    }

    @Test
    fun closedAccountCardShowsItsClosedStateAndSignedAmount() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                AccountSummaryCard(
                    account =
                        AccountListItemUi(
                            id = "closed",
                            name = "Closed Rewards Card",
                            kind = AccountKind.CREDIT_CARD,
                            status = "Closed",
                            balance = "-\$4.00",
                            offBudget = false,
                            closed = true,
                            balanceMinor = -400,
                        ),
                    merchantArtwork = null,
                    onClick = {},
                )
            }
        }

        composeTestRule.onNodeWithText("Credit card · Closed").assertExists()
        composeTestRule.onNodeWithContentDescription("Negative balance, -\$4.00").assertExists()
    }

    @Test
    fun accountReorderKeepsOtherGroupsInTheirExistingSlots() {
        assertEquals(
            listOf("savings-2", "checking-1", "savings-1", "checking-2"),
            reorderAccountsWithinSlots(
                accountIds = listOf("savings-1", "checking-1", "savings-2", "checking-2"),
                movableIds = listOf("savings-1", "savings-2"),
                reorderedMovableIds = listOf("savings-2", "savings-1"),
            ),
        )
    }

    @Test
    fun accountReorderModeShowsEditAndAccessibleDragHandle() {
        var edited = false
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                AccountSummaryCard(
                    account =
                        AccountListItemUi(
                            id = "checking",
                            name = "Checking",
                            kind = AccountKind.BANK,
                            status = "Last synced today",
                            balance = "\$10.00",
                            offBudget = false,
                            balanceMinor = 1000,
                        ),
                    merchantArtwork = null,
                    isReordering = true,
                    canMoveDown = true,
                    onClick = {},
                    onEdit = { edited = true },
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("Edit Checking").assertExists().performClick()
        composeTestRule
            .onNodeWithContentDescription("Reorder Checking. Use the up or down arrow key, or drag to move it.")
            .assertExists()
        composeTestRule.onNodeWithContentDescription("Balance, \$10.00").assertDoesNotExist()
        assertTrue(edited)
    }

    @Test
    fun accountCardGivesLongNamesRoomAtDoubleTextSizeInANarrowLayout() {
        val longName = "Household Checking for Everyday Bills and Monthly Payments"
        val balance = "-€123,456,789.00"
        composeTestRule.setContent {
            val density = LocalDensity.current
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                    Box(Modifier.width(260.dp)) {
                        AccountSummaryCard(
                            account =
                                AccountListItemUi(
                                    id = "checking",
                                    name = longName,
                                    kind = AccountKind.BANK,
                                    status = "Off budget · Last synced today",
                                    balance = balance,
                                    offBudget = true,
                                    balanceMinor = -123_456_789_00L,
                                ),
                            merchantArtwork = null,
                            onClick = {},
                        )
                    }
                }
            }
        }

        composeTestRule.onNodeWithText(longName).assertExists().assertWidthIsAtLeast(150.dp)
        composeTestRule.onNodeWithContentDescription("Negative balance, $balance").assertExists()
    }

    @Test
    fun groupHeaderLinesUpWithTheRowsBelowIt() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column(Modifier.width(360.dp)) {
                    AccountGroupHeader(AccountListGroupUi(AccountKind.BANK, "Bank accounts", "\$12.00", emptyList()), AppState())
                    AccountSummaryCard(
                        account =
                            AccountListItemUi(
                                id = "everyday",
                                name = "Everyday",
                                kind = AccountKind.BANK,
                                status = "",
                                balance = "\$12.00",
                                offBudget = false,
                                balanceMinor = 1200,
                            ),
                        merchantArtwork = null,
                        onClick = {},
                    )
                }
            }
        }

        val title = composeTestRule.onNodeWithText("Bank accounts").getUnclippedBoundsInRoot()
        val total = composeTestRule.onAllNodesWithText("\$12.00", useUnmergedTree = true).onFirst().getUnclippedBoundsInRoot()
        val balance = composeTestRule.onNodeWithContentDescription("Balance, \$12.00", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(TandemLayout.listRowHorizontalInset.value, title.left.value, 0.5f)
        assertEquals(balance.right.value, total.right.value, 1f)
    }
}
