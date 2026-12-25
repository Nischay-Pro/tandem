@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.json.longOrNull
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.DEVICE_HISTORY_LIMIT
import app.tandemforactual.ui.core.EMPTY_JSON_OBJECT
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.format.MomentFormatTemplates
import app.tandemforactual.ui.core.format.formatMomentAtEpochMilliseconds
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.syncMomentFormatTemplates
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.deviceWriteHistory
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.deviceWriteActionLabel
import app.tandemforactual.ui.core.state.deviceWriteStatusLabel
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_history_a_transaction
import app.tandemforactual.ui.generated.resources.sync_history_detail
import app.tandemforactual.ui.generated.resources.sync_history_show_all
import app.tandemforactual.ui.generated.resources.sync_history_show_fewer
import app.tandemforactual.ui.generated.resources.sync_history_show_older
import app.tandemforactual.ui.generated.resources.sync_history_title
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import org.jetbrains.compose.resources.stringResource

private const val DEVICE_HISTORY_PREVIEW = 8

/** Transaction changes sent from this device in the last 90 days, collapsed to a short preview. */
@Composable
internal fun DeviceWriteHistory(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val budgetId = state.selectedBudgetId
    var limit by rememberSaveable(budgetId) { mutableIntStateOf(DEVICE_HISTORY_LIMIT) }
    val history by produceState(
        emptyList<OutboxOperationEntity>(),
        budgetId,
        limit,
        mobileSession.pendingWrites,
        mobileSession.localSyncState,
    ) {
        value = mobileSession.budgetEdits.deviceWriteHistory(budgetId, limit)
    }
    var showAll by rememberSaveable(budgetId) { mutableStateOf(false) }
    if (history.isEmpty()) return
    val momentTemplates = syncMomentFormatTemplates()
    val payees = mobileSession.storedPayeeRecords
    val payeeNames = remember(payees) { payees.associate { it.recordId to it.recordName() } }
    val now = mobileSession.nowEpochMillis()
    SectionCard(stringResource(Res.string.sync_history_title), stringResource(Res.string.sync_history_detail)) {
        val shown = if (showAll) history else history.take(DEVICE_HISTORY_PREVIEW)
        shown.forEachIndexed { index, write ->
            if (index > 0) DividerLine()
            DeviceWriteRow(write, payeeNames, state, now, momentTemplates)
        }
        if (showAll && history.size >= limit) {
            DividerLine()
            ListRow(
                stringResource(Res.string.sync_history_show_older),
                leading = RowLeading.None,
                options = ListRowOptions(dense = true),
                onClick = { limit += DEVICE_HISTORY_LIMIT },
            )
        }
        if (history.size > DEVICE_HISTORY_PREVIEW) {
            DividerLine()
            ListRow(
                if (showAll) {
                    stringResource(
                        Res.string.sync_history_show_fewer,
                    )
                } else {
                    stringResource(Res.string.sync_history_show_all, history.size)
                },
                leading = RowLeading.None,
                options = ListRowOptions(dense = true),
                onClick = { showAll = !showAll },
            )
        }
    }
}

@Composable
private fun DeviceWriteRow(
    write: OutboxOperationEntity,
    payeeNames: Map<String, String?>,
    state: AppState,
    now: Long,
    momentTemplates: MomentFormatTemplates,
) {
    val body =
        runCatching {
            Json
                .parseToJsonElement(
                    write.optimisticJson ?: write.baseSnapshotJson ?: EMPTY_JSON_OBJECT,
                ).jsonObject
        }.getOrNull()
    val payee = (body?.get(PAYEE_FIELD) as? JsonPrimitive)?.contentOrNull?.let { payeeNames[it] }?.let { maskedName(it) }
    val amount = (body?.get(AMOUNT_FIELD) as? JsonPrimitive)?.longOrNull
    ListRow(
        deviceWriteActionLabel(write.action, payee ?: stringResource(Res.string.sync_history_a_transaction)).resolve(),
        "${deviceWriteStatusLabel(write.status, write.lastErrorCode).resolve()} · " +
            formatMomentAtEpochMilliseconds(write.updatedAtEpochMs, now, momentTemplates),
        amount?.let { state.maskedCurrency(it) },
        leading = RowLeading.None,
        options = ListRowOptions(dense = true, trailingColor = tandemPalette.muted),
    )
}
