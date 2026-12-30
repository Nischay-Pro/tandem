@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.planning.notesWithForeignAmountHidden
import app.tandemforactual.ui.core.HIDDEN_AMOUNT
import app.tandemforactual.ui.core.MASKED_NAME
import app.tandemforactual.ui.core.TRANSFER_ACCT_COLUMN
import app.tandemforactual.ui.core.format.displayTransactionDate
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LoadedSplit
import app.tandemforactual.ui.core.state.MerchantIconMatcherPack
import app.tandemforactual.ui.core.state.TransactionSplitDraft
import app.tandemforactual.ui.core.state.budgetTransferName
import app.tandemforactual.ui.core.state.categoryIconChoice
import app.tandemforactual.ui.core.state.categoryIconFor
import app.tandemforactual.ui.core.state.findSplit
import app.tandemforactual.ui.core.state.loadSplitForEdit
import app.tandemforactual.ui.core.state.loadsAsSpending
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.selectedTransactionScheduleSeed
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.core.state.transactionTakesCategory
import app.tandemforactual.ui.core.state.transactionWithParent
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.core.ui.ReimbursementCard
import app.tandemforactual.ui.core.ui.SelectedIcon
import app.tandemforactual.ui.core.ui.TaggedNoteText
import app.tandemforactual.ui.core.ui.TransactionSyncNotice
import app.tandemforactual.ui.core.ui.categoryLeading
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.core.ui.recordSyncOperation
import app.tandemforactual.ui.core.ui.transactionCategoryLabel
import app.tandemforactual.ui.core.ui.transactionSyncOperations
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.sheets.ReconciledEditConfirmationDialog
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.feature.transactions.receipt.TransactionReceiptCard
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.route_edit_transaction
import app.tandemforactual.ui.generated.resources.sync_field_account
import app.tandemforactual.ui.generated.resources.sync_field_category
import app.tandemforactual.ui.generated.resources.sync_field_date
import app.tandemforactual.ui.generated.resources.sync_field_notes
import app.tandemforactual.ui.generated.resources.sync_value_no_notes
import app.tandemforactual.ui.generated.resources.sync_value_uncategorized
import app.tandemforactual.ui.generated.resources.transactions_add_again
import app.tandemforactual.ui.generated.resources.transactions_edit_split
import app.tandemforactual.ui.generated.resources.transactions_make_schedule
import app.tandemforactual.ui.generated.resources.transactions_not_synced_to_actual
import app.tandemforactual.ui.generated.resources.transactions_split
import app.tandemforactual.ui.generated.resources.transactions_split_categories
import app.tandemforactual.ui.generated.resources.transactions_split_left_to_split
import app.tandemforactual.ui.generated.resources.transactions_synced_to_actual
import app.tandemforactual.ui.generated.resources.transactions_type_transfer
import com.composables.icons.lucide.ArrowLeftRight
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.CloudCheck
import com.composables.icons.lucide.CloudOff
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.NotepadText
import com.composables.icons.lucide.Scale
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun TransactionDetailScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    merchantIconMatcher: MerchantIconMatcherPack?,
    showPayee: Boolean = false,
) {
    val isLive = state.selectedTransactionIsLive
    val amount = state.selectedTransactionAmountMinor
    // Kept above what the delete itself takes off the page, so the way back isn't lost with it.
    var deleted by remember(state.selectedTransactionRecordId) { mutableStateOf(false) }
    LaunchedEffect(deleted) { if (deleted) navigation.back() }
    if (!isLive || amount == null || state.selectedTransactionRecordId.isBlank()) {
        TransactionUnavailable(state, navigation)
        return
    }
    if (TransactionGone(state, mobileSession, navigation)) return
    val merchantIcon = remember(merchantIconMatcher, state.transactionPayee) { merchantIconMatcher?.iconFor(state.transactionPayee) }
    val categoryIcon =
        remember(state.categoryIconOverrides, state.transactionCategory, state.newTransactionCategoryId) {
            state.categoryIconFor(state.newTransactionCategoryId, state.transactionCategory)
        }
    val categoryIconChoice =
        remember(state.categoryIconOverrides, state.newTransactionCategoryId) {
            state.categoryIconChoice(state.newTransactionCategoryId)
        }
    val saved = rememberSavedTransactionRecords(state, mobileSession)
    val records = remember(saved, mobileSession.transactionRecords) { saved.orEmpty() + mobileSession.transactionRecords }
    val syncOperation = selectedSyncOperation(state, mobileSession, records)
    val hasUnsentTransactionChange = syncOperation != null
    val isSyncedToActual = isLive && state.selectedTransactionRecordId.isNotBlank() && !hasUnsentTransactionChange
    val syncDescription =
        when {
            isSyncedToActual -> stringResource(Res.string.transactions_synced_to_actual)
            else -> stringResource(Res.string.transactions_not_synced_to_actual)
        }
    PageColumn(verticalSpacing = 12.dp) {
        TransactionDetailHeader(
            state,
            amount,
            merchantIcon.takeUnless { LocalMaskNames.current },
            categoryIconChoice,
            categoryIcon,
            showPayee,
            isSyncedToActual,
            syncDescription,
        )
        AnimatedVisibility(syncOperation != null) {
            syncOperation?.let { TransactionSyncNotice(it, state, navigation) }
        }
        val split = rememberTransactionSplit(state, mobileSession, records)
        WholeSplitEffect(state, mobileSession, split)
        TransactionDetailFields(state, mobileSession, isSplitParent = split?.parent?.recordId == state.selectedTransactionRecordId)
        OriginalPayeeText(state, mobileSession)
        val wholeTransactionId = split?.parent?.recordId ?: state.selectedTransactionRecordId
        split?.let { TransactionSplitParts(state, it) }
        ReimbursementCard(state, mobileSession, navigation, split?.lines.orEmpty().mapNotNull { it.id })
        TransactionReceiptCard(state, mobileSession, wholeTransactionId)
        val reconciled = transactionIsReconciled(records, state.selectedTransactionRecordId)
        EditTransactionButton(state, mobileSession, navigation, split, reconciled, loaded = saved != null)
        TransactionFollowUpActions(state, mobileSession, navigation, split)
        DeleteTransactionButton(state, mobileSession, wholeTransactionId, transactionIsReconciled(records, wholeTransactionId)) {
            deleted = true
        }
    }
}

@Composable
private fun TransactionFollowUpActions(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    split: LoadedSplit?,
) {
    val payee = { id: String -> mobileSession.payeeRecords.firstOrNull { it.recordId == id } }
    val transferPayee = { id: String -> !payee(id)?.recordBody()?.stringValue(TRANSFER_ACCT_COLUMN).isNullOrBlank() }
    state.addAgainDraft(split, { payee(it)?.recordName() }, transferPayee)?.let { draft ->
        TandemActionButton(
            stringResource(Res.string.transactions_add_again),
            TandemActionButtonTone.NEUTRAL,
            Modifier.fillMaxWidth(),
            enabled = !state.readOnlyMode,
        ) {
            navigation.newTransaction(draft.accountId)
            state.applyAddAgain(draft)
        }
    }
    state.selectedTransactionScheduleSeed(isSplit = split != null)?.let { seed ->
        TandemActionButton(
            stringResource(Res.string.transactions_make_schedule),
            TandemActionButtonTone.NEUTRAL,
            Modifier.fillMaxWidth(),
            enabled = !state.readOnlyMode,
        ) {
            state.pendingScheduleSeed = seed
            navigation.open(AppRoute.SCHEDULES)
        }
    }
}

/** The merchant or category icon, optional payee, amount and sync state at the top of a transaction. */
@Composable
private fun TransactionDetailHeader(
    state: AppState,
    amount: Long,
    merchantIcon: DrawableResource?,
    categoryIconChoice: String?,
    categoryIcon: ImageVector,
    showPayee: Boolean,
    isSyncedToActual: Boolean,
    syncDescription: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        if (showPayee) {
            Text(
                maskedName(state.selectedTransactionPayeeName.ifBlank { state.transactionPayee }),
                modifier = Modifier.fillMaxWidth(),
                color = tandemPalette.text,
                fontSize = TandemTypography.sectionTitle,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TransactionDetailIcon(merchantIcon, categoryIconChoice, categoryIcon)
            Text(
                state.maskedCurrency(amount),
                modifier = Modifier.weight(1f),
                color = tandemPalette.text,
                fontSize = TandemTypography.amount,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                style = tabularTextStyle,
            )
            Box(Modifier.size(HEADER_ICON_SIZE), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isSyncedToActual) Lucide.CloudCheck else Lucide.CloudOff,
                    contentDescription = syncDescription,
                    modifier = Modifier.size(28.dp),
                    tint = if (isSyncedToActual) tandemPalette.positive else tandemPalette.muted,
                )
            }
        }
    }
}

@Composable
private fun TransactionDetailIcon(
    merchantIcon: DrawableResource?,
    categoryIconChoice: String?,
    categoryIcon: ImageVector,
) {
    Box(
        Modifier
            .size(HEADER_ICON_SIZE)
            .clip(RoundedCornerShape(TandemShapes.medium))
            .background(tandemPalette.raised),
        contentAlignment = Alignment.Center,
    ) {
        if (merchantIcon != null) {
            Image(
                painter = painterResource(merchantIcon),
                contentDescription = null,
                modifier = Modifier.size(38.dp).padding(TandemSpacing.extraSmall),
                contentScale = ContentScale.Fit,
            )
        } else {
            SelectedIcon(
                categoryIconChoice,
                categoryIcon,
                Modifier.size(30.dp),
                tandemPalette.accent,
                tandemPalette.raised,
            )
        }
    }
}

private val HEADER_ICON_SIZE = 46.dp

/** The account, category, date and notes of a transaction; a split's own category row reads "Split", as in Actual. */
@Composable
private fun TransactionDetailFields(
    state: AppState,
    mobileSession: TandemMobileSession,
    isSplitParent: Boolean,
) {
    val accountId = state.selectedTransactionAccountId
    val payeeId = state.selectedTransactionPayeeId
    val takesCategory =
        remember(accountId, payeeId, mobileSession.accountRecords, mobileSession.payeeRecords) {
            transactionTakesCategory(accountId, payeeId, mobileSession.accountRecords, mobileSession.payeeRecords)
        }
    SectionCard(title = "") {
        ListRow(
            stringResource(Res.string.sync_field_account),
            leading = RowLeading.Account(state.transactionAccount),
            trailing = maskedName(state.transactionAccount),
        )
        DividerLine()
        ListRow(
            stringResource(Res.string.sync_field_category),
            leading = RowLeading.Icon(ConceptIcons.category),
            trailing =
                if (isSplitParent) {
                    stringResource(Res.string.transactions_split)
                } else {
                    transactionCategoryLabel(
                        state.transactionCategory.let { if (it.isBlank()) it else maskedName(it) },
                        state.newTransactionCategoryId,
                        state.selectedTransactionIsTransfer && !takesCategory,
                        stringResource(Res.string.transactions_type_transfer),
                    )
                },
        )
        DividerLine()
        ListRow(
            stringResource(Res.string.sync_field_date),
            leading = RowLeading.Icon(Lucide.CalendarDays),
            trailing = displayTransactionDate(state.transactionDate),
        )
        DividerLine()
        val notes = state.transactionNotes
        ListRow(
            stringResource(Res.string.sync_field_notes),
            leading = RowLeading.Icon(Lucide.NotepadText),
            trailing = stringResource(Res.string.sync_value_no_notes).takeIf { notes.isBlank() },
            subtitleContent =
                if (notes.isBlank()) {
                    null
                } else {
                    {
                        TaggedNoteText(
                            when {
                                LocalMaskNames.current -> MASKED_NAME
                                state.privacyModeEnabled -> notesWithForeignAmountHidden(notes, HIDDEN_AMOUNT)
                                else -> notes
                            },
                            mobileSession,
                            state.selectedBudgetId,
                        )
                    }
                },
        )
    }
}

/** Whether the saved transaction [id] is reconciled. */
internal fun transactionIsReconciled(
    records: List<BudgetRecordEntity>,
    id: String,
): Boolean = records.firstOrNull { it.recordId == id }?.reconciled == true

/** Opens the editor, asking first when the transaction is reconciled so a settled statement isn't changed by accident. */
@Composable
private fun EditTransactionButton(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    split: LoadedSplit?,
    reconciled: Boolean,
    loaded: Boolean,
) {
    var confirming by remember(state.selectedTransactionRecordId) { mutableStateOf(false) }

    fun edit() {
        split?.let {
            val payee = mobileSession.payeeRecords.firstOrNull { record -> record.recordId == it.parent.payeeId }?.recordName()
            loadSplitForEdit(state, it, payee.orEmpty()) { minor -> formatAmount(minor, state.budgetDisplaySettings) }
        }
        navigation.open(AppRoute.EDIT_TRANSACTION)
    }
    TandemActionButton(
        stringResource(if (split != null) Res.string.transactions_edit_split else Res.string.route_edit_transaction),
        TandemActionButtonTone.PRIMARY,
        Modifier.fillMaxWidth(),
        enabled = loaded && !state.readOnlyMode,
    ) {
        if (reconciled) confirming = true else edit()
    }
    ReconciledEditConfirmationDialog(confirming, onDismissRequest = { confirming = false }) {
        confirming = false
        edit()
    }
}

/** The shown transaction and its split parent, read by id so any age is found; null until they have been read. */
@Composable
private fun rememberSavedTransactionRecords(
    state: AppState,
    mobileSession: TandemMobileSession,
): List<BudgetRecordEntity>? {
    val budgetId = state.selectedBudgetId
    val recordId = state.selectedTransactionRecordId
    val saved by produceState<List<BudgetRecordEntity>?>(
        null,
        budgetId,
        recordId,
        mobileSession.transactionRecords,
        mobileSession.pendingWrites,
    ) {
        value = mobileSession.repository?.transactionWithParent(budgetId, recordId).orEmpty()
    }
    return saved
}

/** The whole split the shown transaction belongs to, if it belongs to one. */
@Composable
private fun rememberTransactionSplit(
    state: AppState,
    mobileSession: TandemMobileSession,
    records: List<BudgetRecordEntity>,
): LoadedSplit? =
    remember(
        state.selectedTransactionRecordId,
        records,
        mobileSession.categoryRecords,
        mobileSession.accountRecords,
        mobileSession.payeeRecords,
    ) {
        val categories = mobileSession.categoryRecords.associate { it.recordId to it.recordName() }
        findSplit(
            records,
            state.selectedTransactionRecordId,
            categoryName = { categories[it] },
            formatAmount = { formatAmount(it, state.budgetDisplaySettings) },
            budgetTransferName = { budgetTransferName(it, mobileSession.accountRecords, mobileSession.payeeRecords) },
        )
    }

/** Each part of the split with its category, or the account it moves money to, and amount, then any amount left to assign. */
@Composable
private fun TransactionSplitParts(
    state: AppState,
    split: LoadedSplit,
) {
    val spending = split.parent.loadsAsSpending

    fun signed(minor: Long) = if (spending) -minor else minor
    val categories = split.lines.splitCategoryCount()
    SectionCard(
        stringResource(Res.string.transactions_split),
        categories.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.transactions_split_categories, it, it) },
    ) {
        split.lines.forEachIndexed { index, line ->
            if (index > 0) DividerLine()
            val transfer = stringResource(Res.string.transactions_type_transfer)
            ListRow(
                line.categoryName.let { if (it.isBlank()) null else maskedName(it) }
                    ?: if (line.budgetTransfer) transfer else stringResource(Res.string.sync_value_uncategorized),
                subtitle = transfer.takeIf { line.budgetTransfer && line.categoryName.isNotBlank() },
                trailing = state.maskedCurrency(signed(state.parseAmountMinorUnits(line.amountText) ?: 0L)),
                leading =
                    if (line.budgetTransfer) {
                        RowLeading.Icon(Lucide.ArrowLeftRight)
                    } else {
                        state.categoryLeading(line.categoryId, line.categoryName)
                    },
            )
        }
        val total = kotlin.math.abs(split.parent.amountMinor ?: 0L)
        val left = TransactionSplitDraft(split.lines).remaining(total, state::parseAmountMinorUnits)
        if (left != 0L) {
            DividerLine()
            ListRow(
                stringResource(Res.string.transactions_split_left_to_split),
                trailing = state.maskedCurrency(signed(left)),
                leading = RowLeading.Icon(Lucide.Scale),
            )
        }
    }
}

private fun selectedSyncOperation(
    state: AppState,
    session: TandemMobileSession,
    records: List<BudgetRecordEntity>,
) = recordSyncOperation(
    transactionSyncOperations(session.pendingWrites),
    records.firstOrNull { it.recordId == state.selectedTransactionRecordId },
    records,
)
