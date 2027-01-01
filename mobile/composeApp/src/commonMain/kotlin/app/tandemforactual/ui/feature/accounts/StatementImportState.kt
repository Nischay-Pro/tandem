@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.StatementLedgerTransaction
import app.tandemforactual.ui.core.CSV_EXTENSION
import app.tandemforactual.ui.core.QIF_EXTENSION
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.importing.StatementCsvColumnMapping
import app.tandemforactual.ui.core.importing.StatementCsvLayout
import app.tandemforactual.ui.core.importing.StatementCsvMappingPreference
import app.tandemforactual.ui.core.importing.StatementDateOrder
import app.tandemforactual.ui.core.importing.StatementFormat
import app.tandemforactual.ui.core.importing.StatementImportParseException
import app.tandemforactual.ui.core.importing.StatementParseResult
import app.tandemforactual.ui.core.importing.StatementReview
import app.tandemforactual.ui.core.importing.StatementRowAction
import app.tandemforactual.ui.core.importing.applyItems
import app.tandemforactual.ui.core.importing.choose
import app.tandemforactual.ui.core.importing.defaultActions
import app.tandemforactual.ui.core.importing.detectStatementFormat
import app.tandemforactual.ui.core.importing.inspectStatementCsv
import app.tandemforactual.ui.core.importing.parseStatementImport
import app.tandemforactual.ui.core.importing.reviewStatement
import app.tandemforactual.ui.core.importing.statementCsvMappingPreferenceFor
import app.tandemforactual.ui.core.importing.updateStatementCsvMappingPreference
import app.tandemforactual.ui.core.importing.withFlippedSigns
import app.tandemforactual.ui.core.platform.PickedStatementFile
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.importStatementTransactions
import app.tandemforactual.ui.core.session.budget.saveFileImportFlip
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.rememberAcrossPanes
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_csv_unreadable
import app.tandemforactual.ui.generated.resources.accounts_import_file_unreadable
import app.tandemforactual.ui.generated.resources.accounts_import_sync_currency_first
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Picked statement file, parse result, CSV mapping, the account's matching transactions and the user's choices per row. */
internal class StatementImportState(
    pickedFile: MutableState<PickedStatementFile?>,
    parseResult: MutableState<StatementParseResult?>,
    parseError: MutableState<UiText?>,
    dateOrderName: MutableState<String>,
    csvLayout: MutableState<StatementCsvLayout?>,
    csvMapping: MutableState<StatementCsvColumnMapping>,
    showCsvMapping: MutableState<Boolean>,
    ledger: MutableState<List<StatementLedgerTransaction>?>,
    ledgerError: MutableState<UiText?>,
    ledgerLoading: MutableState<Boolean>,
    ledgerRetry: MutableState<Int>,
    showDialog: MutableState<Boolean>,
    isQif: MutableState<Boolean>,
    flipSigns: MutableState<Boolean>,
    savedFlip: MutableState<Boolean?>,
    actions: MutableState<Map<Int, StatementRowAction>>,
) {
    var pickedFile by pickedFile
    var parseResult by parseResult
    var parseError by parseError
    var dateOrderName by dateOrderName
    var csvLayout by csvLayout
    var csvMapping by csvMapping
    var showCsvMapping by showCsvMapping
    var ledger by ledger
    var ledgerError by ledgerError
    var ledgerLoading by ledgerLoading
    var ledgerRetry by ledgerRetry
    var showDialog by showDialog
    var isQif by isQif
    var flipSigns by flipSigns

    /** Actual's saved `flip-amount` setting for this file's type, once read; null for types that keep none. */
    var savedFlip by savedFlip
    var actions by actions

    /** What each step last ran for, so moving to another pane doesn't run it again over the person's choices. */
    val done = mutableMapOf<String, List<Any?>>()

    val dateOrder: StatementDateOrder
        get() = StatementDateOrder.entries.firstOrNull { it.name == dateOrderName } ?: StatementDateOrder.MONTH_DAY_YEAR

    /** The parsed rows as the review uses them, signs reversed when the user asked. */
    val statement: StatementParseResult?
        get() = parseResult?.let { if (flipSigns) it.withFlippedSigns() else it }

    fun review(): StatementReview? {
        val rows = statement ?: return null
        return reviewStatement(rows.transactions, ledger ?: return null)
    }

    fun onFilePicked(
        file: PickedStatementFile,
        state: AppState,
        liveAccount: LiveAccountSummary?,
    ) {
        pickedFile = file
        parseResult = null
        ledger = null
        ledgerError = null
        flipSigns = false
        savedFlip = null
        actions = emptyMap()
        csvLayout = null
        csvMapping = StatementCsvColumnMapping()
        parseError =
            file.errorMessage ?: if (file.contents == null) uiText(Res.string.accounts_import_file_unreadable) else null
        val format = file.contents?.let { runCatching { detectStatementFormat(it, spreadsheet = file.spreadsheet) }.getOrNull() }
        isQif = format == StatementFormat.QIF
        if (format == StatementFormat.DELIMITED) {
            runCatching { inspectStatementCsv(file.contents, file.spreadsheet) }
                .onSuccess { layout -> applyCsvLayout(layout, state, liveAccount) }
                .onFailure { error ->
                    parseError = (error as? StatementImportParseException)?.text ?: uiText(Res.string.accounts_import_csv_unreadable)
                    showCsvMapping = true
                }
        }
        showDialog = true
    }

    private fun applyCsvLayout(
        layout: StatementCsvLayout,
        state: AppState,
        liveAccount: LiveAccountSummary?,
    ) {
        csvLayout = layout
        val savedPreference =
            statementCsvMappingPreferenceFor(
                state.statementCsvMappingsJson,
                state.serverUrl,
                state.selectedBudgetId,
                liveAccount?.id.orEmpty(),
                layout.columns.map { it.name },
            )
        csvMapping = savedPreference?.columns ?: layout.suggestedMapping
        if (savedPreference != null) dateOrderName = savedPreference.dateOrder.name
        showCsvMapping = !(savedPreference?.columns ?: layout.suggestedMapping).isValidFor(layout.columns.size)
    }
}

@Composable
internal fun rememberStatementImportState(
    state: AppState,
    liveAccount: LiveAccountSummary?,
): StatementImportState {
    val budgetId = state.selectedBudgetId
    val accountId = liveAccount?.id
    return state.paneMemory.rememberAcrossPanes("statement-import", budgetId, accountId) {
        StatementImportState(
            pickedFile = mutableStateOf(null),
            parseResult = mutableStateOf(null),
            parseError = mutableStateOf(null),
            dateOrderName = mutableStateOf(StatementDateOrder.MONTH_DAY_YEAR.name),
            csvLayout = mutableStateOf(null),
            csvMapping = mutableStateOf(StatementCsvColumnMapping()),
            showCsvMapping = mutableStateOf(false),
            ledger = mutableStateOf(null),
            ledgerError = mutableStateOf(null),
            ledgerLoading = mutableStateOf(false),
            ledgerRetry = mutableStateOf(0),
            showDialog = mutableStateOf(false),
            isQif = mutableStateOf(false),
            flipSigns = mutableStateOf(false),
            savedFlip = mutableStateOf(null),
            actions = mutableStateOf(emptyMap()),
        )
    }
}

/** Actual's file type for its per-account `flip-amount` setting; only CSV and QIF imports keep one. */
internal fun statementFlipFileType(
    contents: String?,
    spreadsheet: Boolean = false,
): String? =
    when (contents?.let { runCatching { detectStatementFormat(it, spreadsheet = spreadsheet) }.getOrNull() }) {
        StatementFormat.DELIMITED -> CSV_EXTENSION
        StatementFormat.QIF -> QIF_EXTENSION
        else -> null
    }

internal suspend fun parseStatement(
    statementImport: StatementImportState,
    state: AppState,
    liveAccount: LiveAccountSummary?,
    currencyFractionDigits: Int?,
    numberFormat: String?,
) {
    val file = statementImport.pickedFile ?: return
    val contents = file.contents ?: return
    statementImport.parseResult = null
    statementImport.parseError = null
    if (currencyFractionDigits == null) {
        statementImport.parseError = uiText(Res.string.accounts_import_sync_currency_first)
        return
    }
    val statementDateOrder = statementImport.dateOrder
    val mapping = statementImport.csvMapping.takeIf { statementImport.csvLayout != null }
    try {
        statementImport.parseResult =
            withContext(Dispatchers.Default) {
                parseStatementImport(
                    file.name,
                    contents,
                    statementDateOrder,
                    currencyFractionDigits,
                    numberFormat,
                    mapping,
                    file.spreadsheet,
                )
            }
        val layout = statementImport.csvLayout
        if (layout != null && statementImport.csvMapping.isUsable && liveAccount != null) {
            state.statementCsvMappingsJson =
                updateStatementCsvMappingPreference(
                    state.statementCsvMappingsJson,
                    StatementCsvMappingPreference(
                        serverUrl = state.serverUrl,
                        budgetId = state.selectedBudgetId,
                        accountId = liveAccount.id,
                        headers = layout.columns.map { it.name },
                        dateOrder = statementDateOrder,
                        columns = statementImport.csvMapping,
                    ),
                )
        }
    } catch (error: StatementImportParseException) {
        statementImport.parseError = error.text
    }
}

/** Statement import dialog for the account, wired to the import state and budget edits. */
@Composable
internal fun StatementImportFlow(
    statementImport: StatementImportState,
    state: AppState,
    mobileSession: TandemMobileSession,
    liveAccount: LiveAccountSummary,
    scope: CoroutineScope,
) {
    val review = remember(statementImport.statement, statementImport.ledger) { statementImport.review() }
    val actions = remember(review, statementImport.actions) { review?.defaultActions().orEmpty() + statementImport.actions }
    StatementImportDialog(
        visible = statementImport.showDialog,
        state = state,
        content = statementImport.content(liveAccount.name, review, actions),
        currencyDisplaySettings = mobileSession.budgetDisplaySettings,
        actionMessage = mobileSession.budgetActionMessage?.resolve(),
        actionMessageKind = mobileSession.feedback.budgetActionMessageKind,
        busy = mobileSession.isPerformingBudgetAction,
        callbacks =
            StatementImportCallbacks(
                onDateOrderChange = {
                    statementImport.dateOrderName = it.name
                    statementImport.showCsvMapping = true
                },
                onCsvMappingChange = {
                    statementImport.csvMapping = it
                    statementImport.showCsvMapping = true
                },
                onToggleCsvMapping = { statementImport.showCsvMapping = !statementImport.showCsvMapping },
                onRetryLedger = { statementImport.ledgerRetry++ },
                onFlipSigns = {
                    statementImport.flipSigns = !statementImport.flipSigns
                    statementImport.actions = emptyMap()
                },
                onAction = { index, action -> statementImport.actions = actions.choose(index, action) },
                onDismiss = {
                    if (!mobileSession.isPerformingBudgetAction) statementImport.showDialog = false
                },
                onDismissed = { statementImport.pickedFile = null },
                onApply = {
                    val items = review?.applyItems(actions).orEmpty()
                    val budgetId = state.selectedBudgetId
                    val password = state.encryptedPassword.takeIf(String::isNotBlank)
                    val choice = statementImport.flipChoice()
                    scope.launch {
                        mobileSession.finishing(budgetId) { budget ->
                            val queued =
                                mobileSession.budgetEdits.importStatementTransactions(budget, liveAccount.id, items, password)
                            if (queued) {
                                statementImport.showDialog = false
                                choice?.let { (type, flip) ->
                                    mobileSession.budgetEdits.saveFileImportFlip(budget, liveAccount.id, type, flip, password)
                                }
                            }
                            queued
                        }
                    }
                },
            ),
    )
}

/** The file type and sign choice to keep for the account's next file of this type, as Actual does; null when unchanged. */
private fun StatementImportState.flipChoice(): Pair<String, Boolean>? {
    val type = statementFlipFileType(pickedFile?.contents, pickedFile?.spreadsheet == true) ?: return null
    return (type to flipSigns).takeIf { savedFlip != null && savedFlip != flipSigns }
}

private fun StatementImportState.content(
    accountName: String,
    review: StatementReview?,
    rowActions: Map<Int, StatementRowAction>,
): StatementImportContent =
    StatementImportContent(
        accountName = accountName,
        filename = pickedFile?.name.orEmpty(),
        showDateOrder = isQif,
        parsed = parseResult != null,
        parseError = parseError,
        skippedRows = parseResult?.skippedRows ?: 0,
        firstSkippedReason = parseResult?.firstSkippedReason,
        review = review,
        actions = rowActions,
        flipSigns = flipSigns,
        ledgerLoading = ledgerLoading,
        ledgerError = ledgerError,
        dateOrder = parseResult?.dateOrder ?: dateOrder,
        csvLayout = csvLayout,
        csvMapping = csvMapping,
        showCsvMapping = showCsvMapping,
    )
