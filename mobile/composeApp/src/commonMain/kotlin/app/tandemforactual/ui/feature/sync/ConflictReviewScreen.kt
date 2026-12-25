@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync
import androidx.compose.runtime.Composable
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.parseLocalWriteConflictDetails
import app.tandemforactual.data.store.withoutTeachMark
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.formatDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.conflicts.conflictReviewRevision
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.MerchantIconMatcherPack
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.formatSignedCurrency
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.core.state.transactionConflicts
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_choose_budget_action
import app.tandemforactual.ui.generated.resources.sync_choose_budget_title
import app.tandemforactual.ui.generated.resources.sync_conflict_actual
import app.tandemforactual.ui.generated.resources.sync_conflict_choose_budget_detail
import app.tandemforactual.ui.generated.resources.sync_conflict_last_synced_actual
import app.tandemforactual.ui.generated.resources.sync_value_unavailable
import app.tandemforactual.ui.generated.resources.sync_value_uncategorized
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ConflictReviewScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    onResolveConflict: (String, Boolean, String) -> Unit,
    liveTransactions: List<TransactionItem>,
    merchantIconMatcher: MerchantIconMatcherPack?,
) {
    val isLiveBudget = state.selectedBudgetId.isNotBlank()
    if (!isLiveBudget) {
        PageColumn {
            EmptyStateCard(
                stringResource(Res.string.sync_choose_budget_title),
                stringResource(Res.string.sync_conflict_choose_budget_detail),
                actionLabel = stringResource(Res.string.sync_choose_budget_action),
                onAction = { navigation.open(AppRoute.BUDGET_CHOOSER) },
            )
        }
        return
    }
    val operation =
        mobileSession.pendingWrites.transactionConflicts().firstOrNull { it.operationId == state.selectedConflictOperationId }
    val review = rememberConflictReviewState(state, operation)
    val serverConfirmed = operation != null && mobileSession.conflicts.serverConfirmedConflictOperationId == operation.operationId
    val record =
        operation?.let { item ->
            mobileSession.conflictRecordsByRecordId[item.recordId]
                ?: mobileSession.transactionRecords.firstOrNull { it.recordId == item.recordId }
        }
    ConflictReviewEffects(review, operation, record, serverConfirmed, state, mobileSession)
    val openConflicts = mobileSession.pendingWrites.transactionConflicts()
    PageColumn {
        if (operation == null) {
            ConflictChoiceSaved(openConflicts, state, mobileSession, navigation, liveTransactions)
        } else {
            ConflictReviewContent(
                operation,
                record,
                serverConfirmed,
                review,
                openConflicts,
                state,
                mobileSession,
                liveTransactions,
                onResolveConflict,
            )
        }
    }
}

/** What Actual has for the record, or null when Actual deleted it or it can't be read. */
private fun actualConflictVersion(record: BudgetRecordEntity?): JsonObject? =
    if (record?.remoteDeleted != true) {
        record?.remoteJson?.let { runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull() }
    } else {
        null
    }

@Composable
private fun keptCategoryName(
    operation: OutboxOperationEntity,
    keptVersion: JsonObject?,
    deviceVersion: JsonObject?,
    names: ConflictFieldNameLookup,
    liveTransactions: List<TransactionItem>,
    mobileSession: TandemMobileSession,
): String =
    when {
        keptVersion != null && keptVersion !== deviceVersion -> conflictCategoryValue(keptVersion, names.categories)
        else -> conflictCategoryName(operation, deviceVersion, liveTransactions, mobileSession)
    }

/** Review of one open conflict: summary, server status, the two versions to choose from, and the resolve action. */
@Composable
private fun ConflictReviewContent(
    operation: OutboxOperationEntity,
    record: BudgetRecordEntity?,
    serverConfirmed: Boolean,
    review: ConflictReviewState,
    openConflicts: List<OutboxOperationEntity>,
    state: AppState,
    mobileSession: TandemMobileSession,
    liveTransactions: List<TransactionItem>,
    onResolveConflict: (String, Boolean, String) -> Unit,
) {
    val latestRevision = record?.let(::conflictReviewRevision)
    val reviewRevisionChanged = conflictReviewRevisionChanged(review.reviewedRevision, latestRevision)
    val canResolveReviewedVersion = canResolveReviewedConflict(review.reviewedRevision, latestRevision)
    val deviceVersion = operation.optimisticJson?.let { runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull() }
    val patch = runCatching { Json.parseToJsonElement(operation.patchJson).jsonObject.withoutTeachMark() }.getOrNull()
    val userEditedFields = patch?.keys
    val actualDeleted = record?.remoteDeleted == true
    val actualVersion = actualConflictVersion(record)
    val names = conflictNameLookup(mobileSession)
    val comparisons = conflictReviewComparisons(state, names, deviceVersion, actualVersion, userEditedFields)
    val keptVersion = conflictKeptVersion(deviceVersion, actualVersion, patch)
    val actualChanges = actualChangesAgainstDelete(operation, actualVersion, names, state)
    val keptSplit = keptVersion.takeIf { operation.action != LocalWriteAction.DELETE.name }
    val splitLines = splitLineDifferences(keptSplit, actualVersion, names, state)
    val actualCategoryName = actualVersion?.let { conflictCategoryValue(it, names.categories) }
    ConflictReviewSummary(operation, deviceVersion, userEditedFields, actualDeleted, openConflicts, state, mobileSession)
    ConflictReviewStatus(
        serverConfirmed = serverConfirmed,
        hasActualVersion = actualVersion != null,
        showRevisionNote = review.redirectedToLatestConflict || reviewRevisionChanged,
        reviewRevisionChanged = reviewRevisionChanged,
        latestRevision = latestRevision,
        mobileSession = mobileSession,
        onCheckAgain = { review.serverCheckAttempt += 1 },
        onReviewLatest = { review.reviewedRevision = latestRevision },
    )
    val keepActualEnabled = canResolveReviewedVersion && !state.readOnlyMode && !mobileSession.isSavingTransaction
    val keepThisDeviceEnabled = keepActualEnabled && (operation.action == LocalWriteAction.DELETE.name || record?.remoteDeleted != true)
    val actualLabel = stringResource(if (serverConfirmed) Res.string.sync_conflict_actual else Res.string.sync_conflict_last_synced_actual)
    ConflictVersionChoice(
        operation = operation,
        record = record,
        review = review,
        keptVersion = keptVersion,
        actualVersion = actualVersion,
        actualDeleted = actualDeleted,
        actualChanges = actualChanges,
        splitLines = splitLines,
        userEditedFields = userEditedFields,
        keptCategoryName = keptCategoryName(operation, keptVersion, deviceVersion, names, liveTransactions, mobileSession),
        actualCategoryName = actualCategoryName ?: stringResource(Res.string.sync_value_unavailable),
        actualLabel = actualLabel,
        keepThisDeviceEnabled = keepThisDeviceEnabled,
        keepActualEnabled = keepActualEnabled,
        state = state,
    )
    conflictReviewReason(operation, serverConfirmed, actualDeleted)?.let { InlineMessage(it, InlineMessageKind.INFO) }
    if (comparisons.isNotEmpty()) {
        ConflictComparisonToggle(operation.operationId, comparisons, actualLabel)
    }
    ConflictResolveActions(operation, review, keepThisDeviceEnabled, keepActualEnabled, mobileSession, onResolveConflict)
}

/** What Actual changed since this device last synced, when this device deletes the transaction. */
@Composable
internal fun actualChangesAgainstDelete(
    operation: OutboxOperationEntity,
    actualVersion: JsonObject?,
    names: ConflictFieldNameLookup,
    state: AppState,
): List<ConflictFieldComparison> {
    val base = operation.baseSnapshotJson?.takeIf { operation.action == LocalWriteAction.DELETE.name }
    val synced = base?.let { runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull() }
    return if (synced != null && actualVersion != null) {
        conflictFieldComparisons(
            edited = synced,
            actual = actualVersion,
            names = names,
            formatAmount = { amount -> state.formatSignedCurrency(amount) },
            formatDate = ::formatLiveDate,
            privacy = state.conflictPrivacy,
        )
    } else {
        emptyList()
    }
}

@Composable
private fun conflictReviewReason(
    operation: OutboxOperationEntity,
    serverConfirmed: Boolean,
    actualDeleted: Boolean,
): String? {
    val conflictDetails = operation.lastErrorCode?.let(::parseLocalWriteConflictDetails)
    return if (serverConfirmed) {
        conflictReasonMessage(
            conflictType = conflictDetails?.conflictType,
            conflictingFields = conflictDetails?.conflictingFields.orEmpty(),
            action = operation.action,
            actualDeleted = actualDeleted,
        )
    } else {
        null
    }
}

@Composable
private fun conflictCategoryName(
    operation: OutboxOperationEntity,
    deviceVersion: JsonObject?,
    liveTransactions: List<TransactionItem>,
    mobileSession: TandemMobileSession,
): String {
    val transaction = liveTransactions.firstOrNull { it.recordId == operation.recordId }
    val categoryId = deviceVersion?.stringValue(CATEGORY_FIELD)
    return transaction?.category
        ?: categoryId?.let { id -> mobileSession.categoryRecords.firstOrNull { it.recordId == id }?.recordName() }
        ?: stringResource(
            if (deviceVersion != null && categoryId == null) Res.string.sync_value_uncategorized else Res.string.sync_value_unavailable,
        )
}

private fun conflictNameLookup(mobileSession: TandemMobileSession): ConflictFieldNameLookup =
    ConflictFieldNameLookup(
        payees = mobileSession.storedPayeeRecords.mapNotNull { record -> record.recordName()?.let { record.recordId to it } }.toMap(),
        accounts = mobileSession.accountRecords.mapNotNull { record -> record.recordName()?.let { record.recordId to it } }.toMap(),
        categories = mobileSession.categoryRecords.mapNotNull { record -> record.recordName()?.let { record.recordId to it } }.toMap(),
    )

@Composable
private fun conflictReviewComparisons(
    state: AppState,
    names: ConflictFieldNameLookup,
    deviceVersion: JsonObject?,
    actualVersion: JsonObject?,
    userEditedFields: Set<String>?,
): List<ConflictFieldComparison> =
    if (deviceVersion != null && actualVersion != null) {
        conflictFieldComparisons(
            edited = deviceVersion,
            actual = actualVersion,
            names = names,
            formatAmount = { amount -> state.formatSignedCurrency(amount) },
            formatDate = ::formatLiveDate,
            userEditedFields = userEditedFields,
            privacy = state.conflictPrivacy,
        )
    } else {
        emptyList()
    }
