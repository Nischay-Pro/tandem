@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.importing.statementLedgerRange
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.fileImportFlip
import app.tandemforactual.ui.core.session.budget.statementLedger
import app.tandemforactual.ui.core.session.userFacingMessage
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_connection_required
import kotlinx.coroutines.CancellationException

/**
 * Starts a dropped or shared statement, or opens the file picker for an account picked after the menu's import. Re-parses
 * the statement when its options change, then reads the account to match it against.
 */
@Composable
internal fun StatementImportEffects(
    statementImport: StatementImportState,
    state: AppState,
    mobileSession: TandemMobileSession,
    liveAccount: LiveAccountSummary?,
    pickFile: () -> Unit,
) {
    LaunchedEffect(state.statementPickAccountId, liveAccount?.id) {
        val account = liveAccount ?: return@LaunchedEffect
        if (state.statementPickAccountId != account.id) return@LaunchedEffect
        state.statementPickAccountId = null
        if (!account.closed && !state.readOnlyMode && state.pendingStatementFile == null) {
            mobileSession.feedback.clearBudgetActionMessage()
            pickFile()
        }
    }
    val pendingStatement = state.pendingStatementFile
    LaunchedEffect(pendingStatement, liveAccount?.id) {
        val openAccount = liveAccount?.takeUnless { it.closed }
        if (pendingStatement != null && openAccount != null && !state.readOnlyMode) {
            state.pendingStatementFile = null
            mobileSession.feedback.clearBudgetActionMessage()
            statementImport.onFilePicked(pendingStatement, state, openAccount)
        }
    }
    val currencyFractionDigits = mobileSession.budgetDisplaySettings?.currencyFractionDigits
    val numberFormat = mobileSession.budgetDisplaySettings?.numberFormat
    ImportStep(
        statementImport,
        "parse",
        statementImport.pickedFile,
        statementImport.dateOrder,
        currencyFractionDigits,
        numberFormat,
        statementImport.csvLayout,
        statementImport.csvMapping,
    ) {
        parseStatement(statementImport, state, liveAccount, currencyFractionDigits, numberFormat)
    }
    ImportStep(statementImport, "flip", statementImport.pickedFile, liveAccount?.id) {
        loadSavedFlip(statementImport, state, mobileSession, liveAccount)
    }
    ImportStep(statementImport, "actions", statementImport.parseResult, statementImport.ledger) { statementImport.actions = emptyMap() }
    ImportStep(
        statementImport,
        "ledger",
        statementImport.parseResult,
        statementImport.ledgerRetry,
        state.serverUrl,
        state.selectedBudgetId,
        state.encryptedPassword,
        liveAccount?.id,
    ) {
        loadStatementLedger(statementImport, state, mobileSession, liveAccount)
    }
}

/** Does a [step]'s [work] once for these [keys]. */
@Composable
private fun ImportStep(
    statementImport: StatementImportState,
    step: String,
    vararg keys: Any?,
    work: suspend () -> Unit,
) {
    val wanted = keys.toList()
    LaunchedEffect(statementImport, wanted) {
        if (statementImport.done[step] == wanted) return@LaunchedEffect
        work()
        statementImport.done[step] = wanted
    }
}

/** Starts a CSV or QIF file with Actual's saved `flip-amount` setting for the account, so a reversed bank stays fixed. */
private suspend fun loadSavedFlip(
    statementImport: StatementImportState,
    state: AppState,
    mobileSession: TandemMobileSession,
    liveAccount: LiveAccountSummary?,
) {
    val type = statementFlipFileType(statementImport.pickedFile?.contents, statementImport.pickedFile?.spreadsheet == true) ?: return
    val account = liveAccount ?: return
    val password = state.encryptedPassword.takeIf(String::isNotBlank)
    val saved = mobileSession.budgetEdits.fileImportFlip(state.selectedBudgetId, account.id, type, password)
    statementImport.savedFlip = saved
    if (saved && !statementImport.flipSigns) {
        statementImport.flipSigns = true
        statementImport.actions = emptyMap()
    }
}

private suspend fun loadStatementLedger(
    statementImport: StatementImportState,
    state: AppState,
    mobileSession: TandemMobileSession,
    liveAccount: LiveAccountSummary?,
) {
    val range = statementImport.parseResult?.transactions?.let(::statementLedgerRange)
    statementImport.ledger = null
    statementImport.ledgerError = null
    if (range == null || liveAccount == null) {
        statementImport.ledgerLoading = false
        return
    }
    statementImport.ledgerLoading = true
    try {
        statementImport.ledger =
            mobileSession.budgetEdits.statementLedger(
                state.selectedBudgetId,
                liveAccount.id,
                range.first,
                range.second,
                state.encryptedPassword.takeIf(String::isNotBlank),
            )
    } catch (error: CancellationException) {
        throw error
    } catch (error: TandemApiException) {
        statementImport.ledgerError = error.userFacingMessage(uiText(Res.string.accounts_import_connection_required))
    } catch (_: Exception) {
        statementImport.ledgerError = uiText(Res.string.accounts_import_connection_required)
    } finally {
        statementImport.ledgerLoading = false
    }
}
