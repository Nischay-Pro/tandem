@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.rules
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.DEFAULT_CATEGORY_ACTION
import app.tandemforactual.ui.core.DELETE_ACTION
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.manageBudgetPayee
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.MerchantIconMatcherPack
import app.tandemforactual.ui.core.state.defaultCategoryRulesByPayee
import app.tandemforactual.ui.core.state.payeesInRules
import app.tandemforactual.ui.core.ui.ActivitySearchInput
import app.tandemforactual.ui.core.ui.ScheduleChoiceField
import app.tandemforactual.ui.core.ui.payeeLeading
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.templates.PageLazyColumn
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.common_back
import app.tandemforactual.ui.generated.resources.header_category
import app.tandemforactual.ui.generated.resources.rules_find_payee
import app.tandemforactual.ui.generated.resources.rules_multiple_rules
import app.tandemforactual.ui.generated.resources.rules_no_default
import app.tandemforactual.ui.generated.resources.rules_save
import app.tandemforactual.ui.generated.resources.rules_saving
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ManagePayeesScreen(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    payeeRecords: List<BudgetRecordEntity>,
    categoryRecords: List<BudgetRecordEntity>,
    ruleRecords: List<BudgetRecordEntity>,
    merchantIconMatcher: MerchantIconMatcherPack?,
) {
    val payee = rememberManagePayeeState(state.selectedBudgetId)
    var searchQuery by rememberSaveable(state.selectedBudgetId) { mutableStateOf("") }
    var showAddPayee by rememberSaveable(state.selectedBudgetId) { mutableStateOf(false) }
    var showCleanup by rememberSaveable(state.selectedBudgetId) { mutableStateOf(false) }
    var newPayeeName by rememberSaveable(state.selectedBudgetId) { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val payees = rememberManagedPayees(payeeRecords)
    val defaultCategories = remember(ruleRecords) { defaultCategoryRulesByPayee(ruleRecords) }
    val inRules = remember(ruleRecords) { payeesInRules(ruleRecords) }
    val categoryOptions = rememberPayeeCategoryOptions(categoryRecords)
    val selectedPayee = payees.firstOrNull { it.first == payee.selectedPayeeId }
    val visiblePayees = remember(payees, searchQuery) { payees.filter { it.second.contains(searchQuery.trim(), ignoreCase = true) } }
    val selectedDefaultCategories = payee.selectedPayeeId?.let(defaultCategories::get).orEmpty()
    val selectedDefaultCategoryId = selectedDefaultCategories.singleOrNull()
    val selectedDefaultCategoryLabel = defaultCategoryLabel(selectedDefaultCategories, categoryOptions)
    val findPayee = stringResource(Res.string.rules_find_payee)
    PageLazyColumn {
        item(key = "manage-payees-search") {
            ActivitySearchInput(searchQuery, onValueChange = { searchQuery = it }, placeholder = findPayee)
        }
        item(key = "manage-payees-summary") {
            PayeeListSummary(
                payeeCountSummary(visiblePayees.size, payees.size, searchQuery.isNotBlank()).resolve(),
                addEnabled = !state.readOnlyMode,
                onCleanUp = { showCleanup = true }.takeIf { payees.size > 1 },
            ) {
                newPayeeName = ""
                mobileSession.feedback.clearBudgetActionMessage()
                showAddPayee = true
            }
        }
        when {
            payees.isEmpty() -> noPayeesItem()
            visiblePayees.isEmpty() -> noMatchingPayeesItem()
            else -> payeeItems(visiblePayees, payee, defaultCategories, mobileSession, merchantIconMatcher)
        }
    }

    AddPayeeSheet(showAddPayee, newPayeeName, { newPayeeName = it }, { showAddPayee = false }, payees, state, mobileSession, scope)
    PayeeCleanupSheet(showCleanup, payees, inRules, state, mobileSession, scope) { showCleanup = false }
    ManagePayeeSheet(
        payee,
        selectedPayee,
        payees,
        selectedDefaultCategoryId,
        selectedDefaultCategoryLabel,
        state,
        navigation,
        mobileSession,
        scope,
    ) {
        if (selectedPayee != null) {
            DefaultCategorySection(payee, selectedPayee, categoryOptions, selectedDefaultCategories, state, mobileSession, scope)
        }
    }
    PayeeConfirmDialogs(payee, selectedPayee, payees, state, mobileSession, scope)
}

/** The alert confirming a merge or delete chosen in the manage-payee sheet. */
@Composable
private fun PayeeConfirmDialogs(
    payee: ManagePayeeState,
    selectedPayee: Pair<String, String>?,
    payees: List<Pair<String, String>>,
    state: AppState,
    mobileSession: TandemMobileSession,
    scope: CoroutineScope,
) {
    if (!payee.sheetVisible || selectedPayee == null) return
    when (payee.mode) {
        "confirm-merge" -> {
            MergePayeesDialog(payee, selectedPayee, payees.firstOrNull { it.first == payee.mergeTargetId }, state, mobileSession, scope)
        }

        DELETE_ACTION -> {
            DeletePayeeDialog(payee, selectedPayee, state, mobileSession, scope)
        }
    }
}

@Composable
private fun defaultCategoryLabel(
    defaults: List<String>,
    categoryOptions: List<Pair<String, String>>,
): String =
    when {
        defaults.size > 1 -> stringResource(Res.string.rules_multiple_rules)
        else -> categoryOptions.firstOrNull { it.first == defaults.singleOrNull() }?.second ?: stringResource(Res.string.rules_no_default)
    }

/** Payee rows that open the manage sheet, where the payee's transactions and rules are a tap away. */
private fun LazyListScope.payeeItems(
    visiblePayees: List<Pair<String, String>>,
    payee: ManagePayeeState,
    defaultCategories: Map<String, List<String>>,
    mobileSession: TandemMobileSession,
    merchantIconMatcher: MerchantIconMatcherPack?,
) {
    items(visiblePayees.size, key = { index -> visiblePayees[index].first }) { index ->
        val (payeeId, name) = visiblePayees[index]
        SurfaceCard {
            ListRow(
                name,
                leading = payeeLeading(name, merchantIconMatcher?.iconFor(name)),
                onClick = {
                    payee.selectedPayeeId = payeeId
                    payee.sheetVisible = true
                    payee.nameDraft = name
                    payee.mergeTargetId = null
                    payee.defaultCategoryDraft = defaultCategories[payeeId]?.singleOrNull().orEmpty()
                    payee.mode = "menu"
                    mobileSession.feedback.clearBudgetActionMessage()
                },
            )
        }
    }
}

/** Category picker and save button for the payee's default category rule. */
@Composable
private fun DefaultCategorySection(
    payee: ManagePayeeState,
    selectedPayee: Pair<String, String>,
    categoryOptions: List<Pair<String, String>>,
    selectedDefaultCategories: List<String>,
    state: AppState,
    mobileSession: TandemMobileSession,
    scope: CoroutineScope,
) {
    val selectedDefaultCategoryId = selectedDefaultCategories.singleOrNull()
    ScheduleChoiceField(
        stringResource(Res.string.header_category),
        categoryOptions.firstOrNull { it.first == payee.defaultCategoryDraft }?.second ?: stringResource(Res.string.rules_no_default),
        categoryOptions,
    ) { payee.defaultCategoryDraft = it }
    budgetActionFeedbackMessage(mobileSession)
    TandemActionButton(
        if (mobileSession.isPerformingBudgetAction) stringResource(Res.string.rules_saving) else stringResource(Res.string.rules_save),
        TandemActionButtonTone.PRIMARY,
        modifier = Modifier.fillMaxWidth(),
        icon = Lucide.Check,
        enabled =
            !state.readOnlyMode &&
                !mobileSession.isPerformingBudgetAction &&
                selectedDefaultCategories.size <= 1 &&
                payee.defaultCategoryDraft != selectedDefaultCategoryId.orEmpty(),
        loading = mobileSession.isPerformingBudgetAction,
    ) {
        scope.launch {
            val saved =
                mobileSession.budgetEdits.manageBudgetPayee(
                    state.selectedBudgetId,
                    selectedPayee.first,
                    DEFAULT_CATEGORY_ACTION,
                    null,
                    null,
                    state.encryptedPassword.takeIf { it.isNotBlank() },
                    payee.defaultCategoryDraft.ifBlank { null },
                )
            if (saved) payee.sheetVisible = false
        }
    }
    TandemActionButton(
        stringResource(Res.string.common_back),
        TandemActionButtonTone.NEUTRAL,
        modifier = Modifier.fillMaxWidth(),
        enabled = !mobileSession.isPerformingBudgetAction,
    ) { payee.mode = "menu" }
}
