package app.tandemforactual.ui.app.routes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.actual.ActualPickerSearch
import app.tandemforactual.ui.app.ScreenContext
import app.tandemforactual.ui.app.recentPayeeGroup
import app.tandemforactual.ui.core.INCOME
import app.tandemforactual.ui.core.TOMBSTONE_FIELD
import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.core.TRANSFER_ACCT_COLUMN
import app.tandemforactual.ui.core.session.budget.createBudgetPayee
import app.tandemforactual.ui.core.session.budget.enqueueBudgetCategoryCreate
import app.tandemforactual.ui.core.session.budget.suggestedCategoryForPayee
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.session.recentPayeeIds
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.SelectorGroup
import app.tandemforactual.ui.core.state.SelectorItem
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.categoriesInGroup
import app.tandemforactual.ui.core.state.nameClash
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.core.ui.categoryBalances
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.EmptyState
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.feature.reports.label
import app.tandemforactual.ui.feature.transactions.SelectorScreen
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.account_kind_other
import app.tandemforactual.ui.generated.resources.accounts_no_payee
import app.tandemforactual.ui.generated.resources.accounts_uncategorized
import app.tandemforactual.ui.generated.resources.budget_move_find_category
import app.tandemforactual.ui.generated.resources.budget_move_search_categories
import app.tandemforactual.ui.generated.resources.header_category_group
import app.tandemforactual.ui.generated.resources.header_search_accounts
import app.tandemforactual.ui.generated.resources.menu_payees
import app.tandemforactual.ui.generated.resources.rules_find_payee
import app.tandemforactual.ui.generated.resources.selector_add_expense_group_first
import app.tandemforactual.ui.generated.resources.selector_add_income_group_first
import app.tandemforactual.ui.generated.resources.selector_adding_payee
import app.tandemforactual.ui.generated.resources.selector_choose_group
import app.tandemforactual.ui.generated.resources.selector_create_category
import app.tandemforactual.ui.generated.resources.selector_create_named
import app.tandemforactual.ui.generated.resources.selector_no_destination_account
import app.tandemforactual.ui.generated.resources.selector_no_matches
import app.tandemforactual.ui.generated.resources.selector_recent
import app.tandemforactual.ui.generated.resources.selector_search_payees
import app.tandemforactual.ui.generated.resources.selector_to_account
import app.tandemforactual.ui.generated.resources.selector_type_category_name
import app.tandemforactual.ui.generated.resources.sync_schedule_title_create
import app.tandemforactual.ui.generated.resources.transactions_find_account
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Tags
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Screens for choosing a payee or category while editing a transaction. */
internal val selectorScreens: Map<AppRoute, @Composable (ScreenContext) -> Unit> =
    mapOf(
        AppRoute.CHOOSE_PAYEE to
            @Composable { ctx ->
                with(ctx) {
                    val scope = rememberCoroutineScope()
                    val isLiveBudget = state.selectedBudgetId.isNotBlank()
                    val selectingTransferDestination = isLiveBudget && state.transactionType == TRANSFER
                    val noPayee = stringResource(Res.string.accounts_no_payee)
                    val toAccount = stringResource(Res.string.selector_to_account)
                    val recentTitle = stringResource(Res.string.selector_recent)
                    val payeesTitle = stringResource(Res.string.menu_payees)
                    val activePayees =
                        remember(mobileSession.payeeRecords) {
                            mobileSession.payeeRecords.filterNot { record ->
                                val body = record.recordBody()
                                record.localDeleted || record.remoteDeleted || body?.booleanValue(TOMBSTONE_FIELD) == true
                            }
                        }
                    val values =
                        remember(isLiveBudget, selectingTransferDestination, state.newTransactionAccountId, activePayees, noPayee) {
                            if (!isLiveBudget) {
                                listOf("Corner Market", "Electric Company", "Acme Corp", "Riverside Cafe", "City Transit")
                                    .map { SelectorItem(it, it) }
                            } else if (selectingTransferDestination) {
                                activePayees
                                    .mapNotNull { record ->
                                        val destinationId = record.recordBody()?.stringValue(TRANSFER_ACCT_COLUMN)
                                        val name = record.recordName()
                                        if (destinationId.isNullOrBlank() ||
                                            destinationId == state.newTransactionAccountId ||
                                            name.isNullOrBlank()
                                        ) {
                                            null
                                        } else {
                                            val accountName = name.removePrefix("Transfer:").trim().ifBlank { name }
                                            SelectorItem(record.recordId, accountName)
                                        }
                                    }.distinctBy { it.id }
                            } else {
                                listOf(SelectorItem("", noPayee)) +
                                    activePayees
                                        .filter { it.recordBody()?.stringValue(TRANSFER_ACCT_COLUMN).isNullOrBlank() }
                                        .mapNotNull { record -> record.recordName()?.let { SelectorItem(record.recordId, it) } }
                                        .distinctBy { it.id }
                            }
                        }
                    var recentPayeeIds by remember(state.selectedBudgetId) { mutableStateOf(emptyList<String>()) }
                    LaunchedEffect(state.selectedBudgetId, isLiveBudget) {
                        if (isLiveBudget) recentPayeeIds = mobileSession.recentPayeeIds(state.selectedBudgetId)
                    }
                    val addPayee: (String) -> Unit = { newName ->
                        if (!mobileSession.isPerformingBudgetAction) {
                            scope.launch {
                                val payeeId =
                                    mobileSession.budgetEdits.createBudgetPayee(
                                        state.selectedBudgetId,
                                        newName,
                                        state.encryptedPassword.takeIf { it.isNotBlank() },
                                    )
                                if (payeeId != null) {
                                    state.transactionPayee = newName
                                    state.newTransactionPayeeId = payeeId
                                    navigation.back()
                                }
                            }
                        }
                    }
                    val payeeGroups =
                        remember(selectingTransferDestination, values, recentPayeeIds, toAccount, recentTitle, payeesTitle) {
                            when {
                                selectingTransferDestination && values.isNotEmpty() -> listOf(SelectorGroup(toAccount, values))
                                selectingTransferDestination -> emptyList()
                                else -> recentPayeeGroup(values, recentPayeeIds, recentTitle, payeesTitle)
                            }
                        }
                    SelectorScreen(
                        values,
                        if (isLiveBudget) state.newTransactionPayeeId else state.transactionPayee,
                        live = isLiveBudget,
                        groups = payeeGroups,
                        searchLabel =
                            stringResource(
                                if (selectingTransferDestination) Res.string.header_search_accounts else Res.string.selector_search_payees,
                            ),
                        searchPlaceholder =
                            stringResource(
                                if (selectingTransferDestination) Res.string.transactions_find_account else Res.string.rules_find_payee,
                            ),
                        noMatches =
                            if (isLiveBudget) {
                                { query ->
                                    val newName = query.trim()
                                    if (selectingTransferDestination) {
                                        EmptyState(
                                            stringResource(Res.string.selector_no_destination_account),
                                            modifier = Modifier.padding(TandemSpacing.large),
                                        )
                                    } else {
                                        Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
                                            if (newName.isNotEmpty()) {
                                                SurfaceCard {
                                                    ListRow(
                                                        if (mobileSession.isPerformingBudgetAction) {
                                                            stringResource(Res.string.selector_adding_payee)
                                                        } else {
                                                            stringResource(Res.string.sync_schedule_title_create, newName)
                                                        },
                                                        leading = RowLeading.Icon(Lucide.Plus),
                                                        onClick = { addPayee(newName) },
                                                    )
                                                }
                                            } else {
                                                EmptyState(
                                                    stringResource(Res.string.selector_no_matches),
                                                    modifier = Modifier.padding(TandemSpacing.large),
                                                )
                                            }
                                            budgetActionFeedbackMessage(mobileSession)
                                        }
                                    }
                                }
                            } else {
                                null
                            },
                        onCreate = addPayee.takeIf { isLiveBudget && !selectingTransferDestination },
                        onSelect = { item ->
                            state.transactionPayee = if (item.label == noPayee) "" else item.label
                            state.newTransactionPayeeId = if (isLiveBudget) item.id else ""
                            if (isLiveBudget && !selectingTransferDestination && state.newTransactionCategoryId.isBlank()) {
                                scope.launch {
                                    val categoryId = mobileSession.budgetEdits.suggestedCategoryForPayee(state.selectedBudgetId, item.id)
                                    val categoryName = mobileSession.categoryRecords.firstOrNull { it.recordId == categoryId }?.recordName()
                                    if (categoryId != null && categoryName != null && state.newTransactionCategoryId.isBlank()) {
                                        state.newTransactionCategoryId = categoryId
                                        state.transactionCategory = categoryName
                                    }
                                }
                            }
                            navigation.back()
                        },
                    )
                }
            },
        AppRoute.CHOOSE_CATEGORY to
            @Composable { ctx ->
                with(ctx) {
                    val isLiveBudget = state.selectedBudgetId.isNotBlank()
                    val income = (state.transactionType == INCOME).takeUnless { state.transactionType == TRANSFER }
                    val groupFirst =
                        if (income == true) Res.string.selector_add_income_group_first else Res.string.selector_add_expense_group_first
                    val chooseGroup = stringResource(Res.string.selector_choose_group)
                    val pickerLabels =
                        CategoryPickerLabels(
                            uncategorized = stringResource(Res.string.accounts_uncategorized),
                            recent = stringResource(Res.string.selector_recent),
                            other = stringResource(Res.string.account_kind_other),
                        )
                    val picker =
                        remember(
                            isLiveBudget,
                            income,
                            liveBudgetMonth,
                            mobileSession.categoryRecords,
                            mobileSession.categoryGroupRecords,
                            liveTransactions,
                            pickerLabels,
                        ) {
                            categoryPickerModel(
                                isLiveBudget,
                                income,
                                liveBudgetMonth,
                                mobileSession.categoryRecords,
                                mobileSession.categoryGroupRecords,
                                liveTransactions,
                                pickerLabels,
                            )
                        }
                    val visibleMonthGroups = picker.visibleMonthGroups
                    val values = picker.values
                    val categorySelectorGroups = picker.groups
                    val categoryGroups = picker.categoryGroups
                    var createGroupId by rememberSaveable(state.selectedBudgetId, state.transactionType) { mutableStateOf("") }
                    var createGroupMenuExpanded by rememberSaveable(state.selectedBudgetId, state.transactionType) { mutableStateOf(false) }
                    LaunchedEffect(categoryGroups) {
                        if (categoryGroups.none { it.id == createGroupId }) {
                            createGroupId = categoryGroups.firstOrNull()?.id.orEmpty()
                        }
                    }
                    val createCategory: (String) -> Unit = { newName ->
                        val siblings = categoriesInGroup(createGroupId, visibleMonthGroups, mobileSession.categoryRecords)
                        val existing = nameClash(newName, siblings)
                        if (existing != null) {
                            chooseTransactionCategory(state, existing.id, existing.name)
                            navigation.back()
                        } else if (!state.readOnlyMode && createGroupId.isNotBlank() && newName.length <= 100) {
                            mobileSession.feedback.clearBudgetActionMessage()
                            scope.launch {
                                val categoryId =
                                    mobileSession.budgetQueue.enqueueBudgetCategoryCreate(
                                        state.selectedBudgetId,
                                        createGroupId,
                                        newName,
                                        visibleMonthGroups
                                            .firstOrNull { it.id == createGroupId }
                                            ?.categories
                                            ?.map { it.id }
                                            .orEmpty(),
                                        state.encryptedPassword.takeIf { it.isNotBlank() },
                                    )
                                if (categoryId != null) {
                                    chooseTransactionCategory(state, categoryId, newName)
                                    navigation.back()
                                }
                            }
                        }
                    }
                    SelectorScreen(
                        values,
                        when {
                            state.selectedBudgetId.isBlank() -> {
                                state.transactionCategory
                            }

                            else -> {
                                state.transactionSplit
                                    ?.let { split -> split.lines.firstOrNull { it.key == split.pickingLineKey }?.categoryId }
                                    ?: state.newTransactionCategoryId
                            }
                        },
                        live = isLiveBudget,
                        groups = categorySelectorGroups,
                        searchLabel = stringResource(Res.string.budget_move_search_categories),
                        searchPlaceholder = stringResource(Res.string.budget_move_find_category),
                        balances = state.categoryBalances(),
                        search = ActualPickerSearch.CATEGORIES,
                        onCreate = createCategory.takeIf { isLiveBudget && categoryGroups.isNotEmpty() },
                        noMatches =
                            if (isLiveBudget) {
                                { query ->
                                    val newName = query.trim()
                                    if (newName.isBlank()) {
                                        EmptyState(
                                            stringResource(Res.string.selector_type_category_name),
                                            modifier = Modifier.padding(TandemSpacing.large),
                                        )
                                    } else {
                                        SurfaceCard {
                                            Column(
                                                Modifier.fillMaxWidth().padding(TandemSpacing.large),
                                                verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
                                            ) {
                                                Text(
                                                    stringResource(Res.string.selector_create_category),
                                                    color = tandemPalette.text,
                                                    fontSize = TandemTypography.cardTitle,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                                if (categoryGroups.isEmpty()) {
                                                    BodyText(stringResource(groupFirst))
                                                } else {
                                                    Box {
                                                        val selectedGroup = categoryGroups.firstOrNull { it.id == createGroupId }
                                                        ListRow(
                                                            stringResource(Res.string.header_category_group),
                                                            leading = RowLeading.Icon(ConceptIcons.category),
                                                            trailing = selectedGroup?.label ?: chooseGroup,
                                                            onClick = { createGroupMenuExpanded = true },
                                                        )
                                                        DropdownMenu(
                                                            expanded = createGroupMenuExpanded,
                                                            onDismissRequest = { createGroupMenuExpanded = false },
                                                        ) {
                                                            categoryGroups.forEach { group ->
                                                                DropdownMenuItem(
                                                                    onClick = {
                                                                        createGroupId = group.id
                                                                        createGroupMenuExpanded = false
                                                                    },
                                                                ) {
                                                                    Text(
                                                                        group.label,
                                                                        color = tandemPalette.text,
                                                                        fontSize = TandemTypography.compactBody,
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                    budgetActionFeedbackMessage(mobileSession)
                                                    TandemActionButton(
                                                        stringResource(Res.string.selector_create_named, newName),
                                                        TandemActionButtonTone.PRIMARY,
                                                        modifier = Modifier.fillMaxWidth(),
                                                        enabled =
                                                            !state.readOnlyMode &&
                                                                createGroupId.isNotBlank() &&
                                                                newName.length <= 100,
                                                    ) { createCategory(newName) }
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                null
                            },
                    ) { item ->
                        chooseTransactionCategory(
                            state,
                            if (!isLiveBudget) "" else item.id,
                            if (item.id.isEmpty()) "" else item.label,
                        )
                        navigation.back()
                    }
                }
            },
    )

/** Sets the form's category, or the split line the picker was opened for. */
private fun chooseTransactionCategory(
    state: AppState,
    id: String,
    name: String,
) {
    val split = state.transactionSplit
    if (split?.pickingLineKey != null) {
        state.transactionSplit = split.pickCategory(id, name)
    } else {
        state.transactionCategory = name
        state.newTransactionCategoryId = id
    }
}
