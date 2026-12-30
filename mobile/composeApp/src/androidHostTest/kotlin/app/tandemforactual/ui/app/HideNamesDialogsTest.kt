package app.tandemforactual.ui.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.actual.HealthRow
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.CategoryForecast
import app.tandemforactual.data.planning.ForecastBasis
import app.tandemforactual.data.planning.ForecastStatus
import app.tandemforactual.data.planning.SpendingForecast
import app.tandemforactual.data.store.RecordUsage
import app.tandemforactual.ui.app.shell.AppShellState
import app.tandemforactual.ui.app.shell.BudgetScopedShellState
import app.tandemforactual.ui.app.shell.DiscardTransactionDialog
import app.tandemforactual.ui.app.shell.ShellContext
import app.tandemforactual.ui.app.shell.ShellNavigator
import app.tandemforactual.ui.app.shell.testShellEnvironment
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.MASKED_NAME
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.pendingTransactionWrite
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.RecordNameFallbacks
import app.tandemforactual.ui.core.state.RecordNames
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.core.usage.UsageLinks
import app.tandemforactual.ui.core.usage.UsageState
import app.tandemforactual.ui.core.usage.UsageSubject
import app.tandemforactual.ui.core.usage.WhereUsedBody
import app.tandemforactual.ui.design.feedback.TandemHaptics
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.accounts.CloseAccountDialog
import app.tandemforactual.ui.feature.budget.components.DeleteCategoryDialog
import app.tandemforactual.ui.feature.budget.components.DeleteCategoryFlow
import app.tandemforactual.ui.feature.budget.components.HideConfirmationDialog
import app.tandemforactual.ui.feature.budget.components.rememberCategoryDetailSheetState
import app.tandemforactual.ui.feature.insights.ForecastPage
import app.tandemforactual.ui.feature.rules.DeletePayeeDialog
import app.tandemforactual.ui.feature.rules.ManagePayeeSheet
import app.tandemforactual.ui.feature.rules.MergePayeesDialog
import app.tandemforactual.ui.feature.rules.RuleActionDraft
import app.tandemforactual.ui.feature.rules.RuleActionKind
import app.tandemforactual.ui.feature.rules.RuleChoices
import app.tandemforactual.ui.feature.rules.RulePreviewRows
import app.tandemforactual.ui.feature.rules.defaultCategoryLabel
import app.tandemforactual.ui.feature.rules.previewChangeLabels
import app.tandemforactual.ui.feature.rules.rememberManagePayeeState
import app.tandemforactual.ui.feature.sync.RejectedWriteScreen
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val PAYEE = "Corner Bakery"
private const val OTHER_PAYEE = "Harbour Pharmacy"
private const val CATEGORY = "Dining out"
private const val ACCOUNT = "Rainy day savings"

/** With Hide names too on, no sheet, dialog or preview row shows or speaks a payee, account or category name. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h1600dp")
class HideNamesDialogsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val session = TandemMobileSession(TandemApiClient(), null, { 0L })

    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    private val state =
        AppState().apply {
            selectedBudgetId = "budget"
            privacyModeEnabled = true
            privacyMaskNames = true
        }

    @Test
    fun thePayeeSheetKeepsItsTitleHidden() {
        assertHidden {
            val payee = rememberManagePayeeState("budget")
            payee.selectedPayeeId = "bakery"
            payee.sheetVisible = true
            val selected = "bakery" to PAYEE
            ManagePayeeSheet(payee, selected, listOf(selected), "", "", state, navigation, session, rememberCoroutineScope()) {}
        }
    }

    @Test
    fun thePayeeDefaultCategoryStaysHidden() {
        assertHidden { BasicText(defaultCategoryLabel(listOf("dining"), listOf("dining" to CATEGORY))) }
    }

    @Test
    fun deletingAPayeeDoesNotNameIt() {
        assertHidden {
            DeletePayeeDialog(rememberManagePayeeState("budget"), "bakery" to PAYEE, state, session, rememberCoroutineScope())
        }
    }

    @Test
    fun mergingPayeesNamesNeither() {
        assertHidden {
            MergePayeesDialog(
                rememberManagePayeeState("budget"),
                "bakery" to PAYEE,
                "pharmacy" to OTHER_PAYEE,
                state,
                session,
                rememberCoroutineScope(),
            )
        }
    }

    @Test
    fun deletingACategoryDoesNotNameIt() {
        assertHidden {
            DeleteCategoryDialog(
                state,
                navigation,
                session,
                LiveCategorySummary("dining", CATEGORY, 0, 0, 0),
                DeleteCategoryFlow(UsageState.Ready(RecordUsage(transactions = 3)), needsTransfer = true, destinations = emptyList()),
                rememberCategoryDetailSheetState("budget", "dining", "2026-12", "essentials"),
                rememberCoroutineScope(),
            )
        }
    }

    @Test
    fun hidingACategoryDoesNotNameIt() {
        assertHidden { HideConfirmationDialog(true, CATEGORY, group = false, onDismissRequest = {}, onConfirm = {}) }
    }

    @Test
    fun closingAnAccountDoesNotNameIt() {
        val account = LiveAccountSummary("rainy", ACCOUNT, 0L, AccountKind.SAVINGS, false)
        assertHidden {
            CloseAccountDialog(account, listOf(account), "", {}, "", {}, {}, state, session, navigation, rememberCoroutineScope())
        }
    }

    @Test
    fun whereUsedDoesNotNameTheItem() {
        assertHidden { WhereUsedBody(PAYEE, UsageState.Checking, UsageSubject.PAYEE, links = UsageLinks()) }
    }

    @Test
    fun theDiscardPromptDoesNotNameThePayee() {
        state.transactionPayee = PAYEE
        assertHidden {
            val shell =
                remember {
                    AppShellState(
                        androidx.compose.runtime.mutableStateListOf(AppRouteEntry(AppRoute.HOME, 1)),
                        androidx.compose.runtime.mutableStateOf(0L),
                        androidx.compose.runtime.mutableStateOf(""),
                        androidx.compose.runtime.mutableStateOf(false),
                    )
                }
            DiscardTransactionDialog(
                ShellContext(
                    testShellEnvironment(),
                    state,
                    shell,
                    BudgetScopedShellState(),
                    session,
                    ShellNavigator(shell, state, rememberCoroutineScope(), true),
                    rememberSaveableStateHolder(),
                    LocalUriHandler.current,
                    TandemHaptics(LocalHapticFeedback.current, enabled = false),
                ),
            )
        }
    }

    @Test
    fun removingARejectedTransactionDoesNotNameThePayee() {
        session.pendingWrites = listOf(pendingTransactionWrite(action = "CREATE", status = "rejected"))
        val recordId = session.pendingWrites.single().recordId
        val transaction = TransactionItem(PAYEE, "", "Saturday 5 December", -4_200, "", recordId = recordId)
        show { RejectedWriteScreen(state, session, navigation, {}, {}, listOf(transaction)) }

        composeTestRule.onNodeWithText("Remove transaction").performScrollTo().performClick()

        assertNoneOf(listOf(PAYEE))
    }

    @Test
    fun theSpendingForecastKeepsCategoryNamesHidden() {
        val category =
            CategoryForecast("dining", 4_200, 9_800, 5_000, ForecastBasis.PACE, 0, ForecastStatus.AT_RISK, "2026-12-20")
        val forecast = SpendingForecast("2026-12", 12, 31, listOf(category), 4_200, 9_800, 5_000, 9_800)
        val names =
            RecordNames(
                mapOf("dining" to CATEGORY),
                emptyMap(),
                emptyMap(),
                RecordNameFallbacks("Uncategorized", "Deleted category", "No payee", "Deleted payee", "No account", "Deleted account"),
            )
        assertHidden { ForecastPage(state, forecast, emptyMap(), names, 19) }
    }

    @Test
    fun rulePreviewRowsKeepEveryNameHidden() {
        val choices =
            RuleChoices(
                mapOf(
                    CATEGORY_FIELD to listOf("dining" to CATEGORY, "health" to "Medicine"),
                    PAYEE_FIELD to listOf("pharmacy" to OTHER_PAYEE, "bakery" to PAYEE),
                ),
            )
        val changes =
            listOf(
                RuleActionDraft(RuleActionKind.SET_CATEGORY, id = "dining"),
                RuleActionDraft(RuleActionKind.SET_PAYEE, id = "bakery"),
            )
        val current = mapOf(CATEGORY_FIELD to mapOf<String, String?>("t1" to "health"), PAYEE_FIELD to mapOf("t1" to "pharmacy"))
        val rows = listOf(HealthRow("t1", OTHER_PAYEE, "2026-12-05", -4_200, ACCOUNT))

        assertHidden(listOf(PAYEE, OTHER_PAYEE, CATEGORY, "Medicine", ACCOUNT)) {
            Column { RulePreviewRows(state, rows, previewChangeLabels(changes, choices, current)) }
        }
    }

    private fun assertHidden(
        names: List<String> = listOf(PAYEE, OTHER_PAYEE, CATEGORY, ACCOUNT),
        content: @Composable () -> Unit,
    ) {
        show(content)
        assertNoneOf(names)
    }

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalMaskNames provides true, content = content)
            }
        }
    }

    private fun assertNoneOf(names: List<String>) {
        composeTestRule.waitForIdle()
        val read = composeTestRule.spokenTexts()
        assertTrue(read.any { MASKED_NAME in it }, "nothing masked was shown: $read")
        val leaks = read.filter { text -> names.any { it in text } }
        assertTrue(leaks.isEmpty(), "shown or spoken: $leaks")
    }
}

/** Everything the screen shows or a screen reader says, fields being typed in aside. */
internal fun ComposeContentTestRule.spokenTexts(): List<String> =
    onAllNodes(SemanticsMatcher("any node") { true })
        .fetchSemanticsNodes()
        .filter { SemanticsProperties.EditableText !in it.config }
        .flatMap { node ->
            node.config
                .getOrNull(SemanticsProperties.Text)
                .orEmpty()
                .map { it.text } +
                node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
                listOfNotNull(
                    node.config.getOrNull(SemanticsProperties.StateDescription),
                    node.config.getOrNull(SemanticsProperties.PaneTitle),
                    node.config.getOrNull(SemanticsActions.OnClick)?.label,
                )
        }
