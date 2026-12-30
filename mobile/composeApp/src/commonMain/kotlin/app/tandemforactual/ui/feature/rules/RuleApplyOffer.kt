@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.rules

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.actual.RULE_PREVIEW_WINDOW
import app.tandemforactual.data.actual.RuleWire
import app.tandemforactual.data.store.BulkTransactionEdit
import app.tandemforactual.data.store.countVisibleRecords
import app.tandemforactual.ui.core.ACCOUNT_FIELD
import app.tandemforactual.ui.core.ACTIONS_FIELD
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.CLEARED_FIELD
import app.tandemforactual.ui.core.LINK_SCHEDULE_ACTION
import app.tandemforactual.ui.core.OP_FIELD
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.RULE_FIELD_KEY
import app.tandemforactual.ui.core.SET_OPERATOR
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.VALUE_FIELD
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.session.transactions.applyBulkEdits
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.design.buttons.ActionButtonRow
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.rules_applied
import app.tandemforactual.ui.generated.resources.rules_apply_matches
import app.tandemforactual.ui.generated.resources.rules_apply_matches_message
import app.tandemforactual.ui.generated.resources.rules_apply_matches_title
import app.tandemforactual.ui.generated.resources.rules_apply_newest_only
import app.tandemforactual.ui.generated.resources.rules_apply_not_now
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The changes a saved rule's actions make, as the batch edits that make them, or null when an action has no batch
 * edit (such as changing notes), so the rule can't be applied from here. Reads the editor's form and Actual's alike.
 */
internal fun JsonObject.ruleBulkEdits(): List<BulkTransactionEdit>? =
    (RuleWire.toActual(this)[ACTIONS_FIELD] as? JsonArray)
        ?.map { (it as? JsonObject)?.bulkEdit() ?: return null }
        ?.takeIf { it.isNotEmpty() }

private fun JsonObject.bulkEdit(): BulkTransactionEdit? {
    val value = stringValue(VALUE_FIELD)
    if (stringValue(OP_FIELD) == LINK_SCHEDULE_ACTION) return BulkTransactionEdit.LinkSchedule(value)
    if (stringValue(OP_FIELD) != SET_OPERATOR) return null
    return when (stringValue(RULE_FIELD_KEY)) {
        CATEGORY_FIELD -> BulkTransactionEdit.SetCategory(value)
        PAYEE_FIELD -> BulkTransactionEdit.SetPayee(value)
        ACCOUNT_FIELD -> value?.let(BulkTransactionEdit::MoveToAccount)
        CLEARED_FIELD -> BulkTransactionEdit.SetCleared(value == true.toString())
        else -> null
    }
}

/** What a saved rule could still change: the transactions its conditions match, and the edits its actions make. */
internal class RuleApplyRequest(
    val ids: List<String>,
    val edits: List<BulkTransactionEdit>,
    val onDone: () -> Unit,
    val searchedAll: Boolean = true,
)

/** After a rule is saved, offers to apply it to the transactions it matches, as Actual does. */
internal class ApplyRuleOffer(
    private val searchesAll: suspend () -> Boolean = { true },
    private val find: suspend (JsonObject) -> List<String>,
) {
    var request by mutableStateOf<RuleApplyRequest?>(null)
        private set

    /** Looks up what the saved rule [body] matches, then asks, or runs [onDone] straight away when nothing would change. */
    suspend fun offer(
        body: JsonObject,
        onDone: () -> Unit,
    ) {
        val edits = body.ruleBulkEdits()
        val ids = if (edits == null) emptyList() else find(body)
        if (edits == null || ids.isEmpty()) onDone() else request = RuleApplyRequest(ids, edits, onDone, searchesAll())
    }

    fun finish() {
        val done = request?.onDone
        request = null
        done?.invoke()
    }
}

@Composable
internal fun rememberApplyRuleOffer(
    state: AppState,
    mobileSession: TandemMobileSession,
): ApplyRuleOffer {
    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
    val offer =
        remember(state.selectedBudgetId) {
            ApplyRuleOffer({ transactionCount(mobileSession, state.selectedBudgetId) <= RULE_PREVIEW_WINDOW }) { body ->
                mobileSession.insights
                    .previewRule(state.selectedBudgetId, body, password, Int.MAX_VALUE)
                    .orEmpty()
                    .map { it.id }
            }
        }
    ApplyRuleOfferDialog(offer, state, mobileSession)
    return offer
}

/** Asks whether to apply a saved rule to what it matches, once [offer] found something. */
@Composable
internal fun ApplyRuleOfferDialog(
    offer: ApplyRuleOffer,
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val scope = rememberCoroutineScope()
    val request = offer.request ?: return
    val verb = uiText(Res.string.rules_applied)
    ApplyRuleDialog(request.ids.size, request.searchedAll, onDismiss = offer::finish) {
        val budgetId = state.selectedBudgetId
        scope.launch {
            mobileSession.finishing(budgetId, failed = { false }) { budget ->
                val applied = mobileSession.transactions.applyBulkEdits(budget, request.ids, request.edits, verb)
                if (!applied) {
                    mobileSession.transactionWriteMessage?.let {
                        mobileSession.transactions.showNotice(
                            it,
                            budget,
                            InlineMessageKind.ERROR,
                        )
                    }
                }
                applied
            }
            offer.finish()
        }
    }
}

private suspend fun transactionCount(
    mobileSession: TandemMobileSession,
    budgetId: String,
): Long = mobileSession.repository?.countVisibleRecords(budgetId, TRANSACTION_RECORD) ?: 0L

@Composable
private fun ApplyRuleDialog(
    count: Int,
    searchedAll: Boolean,
    onDismiss: () -> Unit,
    onApply: () -> Unit,
) {
    TandemChoiceDialog(true, onDismiss) {
        SheetCard(
            spacing = TandemSpacing.small,
            header = {
                TandemModalHeader(
                    title = stringResource(Res.string.rules_apply_matches_title),
                    onClose = onDismiss,
                )
            },
            actions = {
                ActionButtonRow {
                    TandemActionButton(
                        stringResource(Res.string.rules_apply_not_now),
                        TandemActionButtonTone.NEUTRAL,
                        Modifier.fillMaxWidth(),
                        onClick = onDismiss,
                    )
                    TandemActionButton(
                        pluralStringResource(Res.plurals.rules_apply_matches, count, formatInteger(count)),
                        TandemActionButtonTone.PRIMARY,
                        onClick = onApply,
                    )
                }
            },
        ) {
            BodyText(stringResource(Res.string.rules_apply_matches_message))
            if (!searchedAll) {
                InlineMessage(
                    stringResource(Res.string.rules_apply_newest_only, formatInteger(RULE_PREVIEW_WINDOW)),
                    InlineMessageKind.INFO,
                )
            }
        }
    }
}
