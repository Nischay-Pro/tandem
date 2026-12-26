@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.api.client.MigrationCommitResult
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.importMigrationFileAsNewBudget
import app.tandemforactual.api.client.importMigrationFileToBudget
import app.tandemforactual.data.actual.ActualEditException
import app.tandemforactual.data.migration.MigrationSource
import app.tandemforactual.data.planning.BackupArchive
import app.tandemforactual.data.planning.BackupIntake
import app.tandemforactual.data.planning.PickedBackup
import app.tandemforactual.ui.core.platform.CopyingBackup
import app.tandemforactual.ui.core.platform.rememberBackupFilePicker
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_too_large
import app.tandemforactual.ui.generated.resources.migration_error_generic
import app.tandemforactual.ui.generated.resources.migration_error_name
import app.tandemforactual.ui.generated.resources.migration_error_not_supported
import app.tandemforactual.ui.generated.resources.migration_error_password
import app.tandemforactual.ui.generated.resources.migration_progress
import app.tandemforactual.ui.generated.resources.migration_result_summary
import app.tandemforactual.ui.generated.resources.migration_result_summary_with_budgets
import app.tandemforactual.ui.generated.resources.migration_step_label
import app.tandemforactual.ui.generated.resources.migration_title
import app.tandemforactual.ui.generated.resources.read_only_change_not_saved
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

internal enum class WizardStep {
    SOURCE,
    FILE,
    REVIEW,
    DONE,
    ;

    val number: Int get() = ordinal + 1
}

/**
 * 4-step guided migration wizard for YNAB, Mint, Monarch, Simplifi, and Firefly III exports.
 * Reuses the on-device streaming CSV reader and SQLite staging store (`MigrationStagingStore`).
 */
@Composable
internal fun MigrationWizardSheet(
    visible: Boolean,
    state: AppState,
    mobileSession: TandemMobileSession,
    onDismiss: () -> Unit,
    onOpenBudget: (BudgetCatalogItem) -> Unit = {},
) {
    val wizard = rememberMigrationWizardState(state, mobileSession)
    val finishWizard: () -> Unit = {
        val pendingOpen = wizard.createdBudget
        wizard.createdBudget = null
        onDismiss()
        if (pendingOpen != null) onOpenBudget(pendingOpen)
    }
    TandemTaskSheet(
        visible = visible,
        onDismissRequest = { if (!wizard.busy) finishWizard() },
        onDismissed = wizard::reset,
    ) {
        MigrationWizardSheetCard(wizard, state, mobileSession, finishWizard)
    }
}

@Composable
private fun rememberMigrationWizardState(
    state: AppState,
    mobileSession: TandemMobileSession,
): MigrationWizardState {
    val scope = rememberCoroutineScope()
    val readOnlyText = stringResource(Res.string.read_only_change_not_saved)
    val unlockErrorText = stringResource(Res.string.migration_error_password)
    val readErrorText = stringResource(Res.string.migration_error_generic)
    val wizard = remember(state.selectedBudgetId) { MigrationWizardState(scope, readOnlyText, unlockErrorText) }
    DisposableEffect(wizard) { onDispose { wizard.cleanup() } }
    val scratch = { mobileSession.apiClient.budgetFiles?.scratchDirectory ?: BackupIntake.temporaryDirectory }
    wizard.pickFile =
        rememberBackupFilePicker(scratch, onCopying = { wizard.copying = it }) { picked ->
            wizard.copying = null
            handlePickedMigrationFile(picked, wizard.pickedPath, readErrorText) { name, path, err ->
                wizard.pickedFile = name
                wizard.pickedPath = path
                wizard.error = err
            }
        }
    return wizard
}

private class MigrationWizardState(
    val scope: kotlinx.coroutines.CoroutineScope,
    val readOnlyText: String,
    val unlockErrorText: String,
) {
    var stepName by mutableStateOf(WizardStep.SOURCE.name)
    var sourceName by mutableStateOf(MigrationSource.YNAB.name)
    var intoNewBudget by mutableStateOf(true)
    var runRules by mutableStateOf(false)
    var markUnreviewed by mutableStateOf(false)
    var pickedFile by mutableStateOf<String?>(null)
    var pickedPath by mutableStateOf<String?>(null)
    var copying by mutableStateOf<CopyingBackup?>(null)
    var createdBudget by mutableStateOf<BudgetCatalogItem?>(null)
    var busy by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var progressCount by mutableStateOf(0)
    var resultSummary by mutableStateOf<String?>(null)
    var pickFile: () -> Unit = {}

    val currentStep: WizardStep
        get() {
            val raw = WizardStep.entries.firstOrNull { it.name == stepName } ?: WizardStep.SOURCE
            return if (raw == WizardStep.REVIEW && pickedPath == null) WizardStep.FILE else raw
        }

    val currentSource: MigrationSource
        get() = MigrationSource.entries.firstOrNull { it.name == sourceName } ?: MigrationSource.YNAB

    fun cleanup() {
        copying?.cancelled = true
        copying = null
        BackupArchive.discard(pickedPath)
        pickedPath = null
    }

    fun reset() {
        cleanup()
        stepName = WizardStep.SOURCE.name
        sourceName = MigrationSource.YNAB.name
        intoNewBudget = true
        runRules = false
        markUnreviewed = false
        pickedFile = null
        createdBudget = null
        busy = false
        error = null
        progressCount = 0
        resultSummary = null
    }
}

@Composable
private fun MigrationWizardSheetCard(
    wizard: MigrationWizardState,
    state: AppState,
    mobileSession: TandemMobileSession,
    finishWizard: () -> Unit,
) {
    val step = wizard.currentStep
    val source = wizard.currentSource
    val reduceMotion = tandemReduceMotion
    SheetCard(
        header = { TandemModalHeader(stringResource(Res.string.migration_title), enabled = !wizard.busy, onClose = finishWizard) },
        actions = {
            WizardActions(
                step = step,
                busy = wizard.busy || wizard.copying != null,
                onBack = { if (!wizard.busy && wizard.copying == null) wizard.stepName = previousStep(step).name },
                onNext = { advanceWizard(wizard, step, source, state, mobileSession, finishWizard) },
                onDone = finishWizard,
            )
        },
    ) {
        WizardBodyContent(
            step = step,
            source = source,
            intoNewBudget = wizard.intoNewBudget,
            budgetName = state.selectedBudget,
            pickedFile = wizard.pickedFile,
            busy = wizard.busy || wizard.copying != null,
            runRules = wizard.runRules,
            markUnreviewed = wizard.markUnreviewed,
            resultSummary = wizard.resultSummary,
            progressCount = wizard.progressCount,
            error = wizard.error,
            reduceMotion = reduceMotion,
            onSelectSource = { wizard.sourceName = it.name },
            onSelectTarget = { wizard.intoNewBudget = it },
            onPickFile = wizard.pickFile,
            onRunRulesChange = { wizard.runRules = it },
            onMarkUnreviewedChange = { wizard.markUnreviewed = it },
        )
    }
}

private fun previousStep(step: WizardStep): WizardStep =
    when (step) {
        WizardStep.SOURCE, WizardStep.FILE -> WizardStep.SOURCE
        WizardStep.REVIEW -> WizardStep.FILE
        WizardStep.DONE -> WizardStep.REVIEW
    }

private fun advanceWizard(
    wizard: MigrationWizardState,
    step: WizardStep,
    source: MigrationSource,
    state: AppState,
    mobileSession: TandemMobileSession,
    finishWizard: () -> Unit,
) {
    when (step) {
        WizardStep.SOURCE -> {
            wizard.stepName = WizardStep.FILE.name
        }

        WizardStep.FILE -> {
            if (wizard.pickedPath != null) wizard.stepName = WizardStep.REVIEW.name else wizard.pickFile()
        }

        WizardStep.REVIEW -> {
            startWizardImport(wizard, source, state, mobileSession)
        }

        WizardStep.DONE -> {
            finishWizard()
        }
    }
}

private fun startWizardImport(
    wizard: MigrationWizardState,
    source: MigrationSource,
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val path = wizard.pickedPath ?: return
    if (wizard.busy) return
    if (state.readOnlyMode) {
        wizard.error = wizard.readOnlyText
        return
    }
    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
    if (!wizard.intoNewBudget && state.selectedBudgetEncrypted && password == null) {
        wizard.error = wizard.unlockErrorText
        return
    }
    wizard.busy = true
    wizard.error = null
    wizard.progressCount = 0
    wizard.scope.launch {
        val outcome =
            executeMigration(
                mobileSession = mobileSession,
                intoNewBudget = wizard.intoNewBudget,
                budgetId = state.selectedBudgetId,
                budgetName = state.selectedBudget,
                password = password,
                source = source,
                filePath = path,
                runRules = wizard.runRules,
                markUnreviewed = wizard.markUnreviewed,
                onProgress = { wizard.progressCount = it },
            )
        wizard.busy = false
        outcome.fold(
            onSuccess = { (summary, created) ->
                wizard.resultSummary = summary
                wizard.createdBudget = created
                wizard.stepName = WizardStep.DONE.name
            },
            onFailure = { wizard.error = it.message },
        )
    }
}

@Composable
private fun WizardBodyContent(
    step: WizardStep,
    source: MigrationSource,
    intoNewBudget: Boolean,
    budgetName: String,
    pickedFile: String?,
    busy: Boolean,
    runRules: Boolean,
    markUnreviewed: Boolean,
    resultSummary: String?,
    progressCount: Int,
    error: String?,
    reduceMotion: Boolean,
    onSelectSource: (MigrationSource) -> Unit,
    onSelectTarget: (Boolean) -> Unit,
    onPickFile: () -> Unit,
    onRunRulesChange: (Boolean) -> Unit,
    onMarkUnreviewedChange: (Boolean) -> Unit,
) {
    Text(
        stringResource(Res.string.migration_step_label, step.number, WizardStep.entries.size),
        color = tandemPalette.muted,
        fontSize = TandemTypography.caption,
        fontWeight = FontWeight.Medium,
    )
    AnimatedContent(
        targetState = step,
        transitionSpec = {
            fadeIn(tandemMotionSpec(reduceMotion, TandemMotion.CONTROL_MILLIS)) togetherWith
                fadeOut(tandemMotionSpec(reduceMotion, TandemMotion.CONTROL_MILLIS))
        },
        label = "migration-wizard-step",
    ) { current ->
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
            when (current) {
                WizardStep.SOURCE -> {
                    SourceStepContent(source, intoNewBudget, budgetName, onSelectSource, onSelectTarget)
                }

                WizardStep.FILE -> {
                    FileStepContent(source, pickedFile, enabled = !busy, onPickFile = onPickFile)
                }

                WizardStep.REVIEW -> {
                    ReviewStepContent(source, intoNewBudget, busy, runRules, markUnreviewed, onRunRulesChange, onMarkUnreviewedChange)
                }

                WizardStep.DONE -> {
                    DoneStepContent(resultSummary, source, intoNewBudget)
                }
            }
            if (busy && progressCount > 0) {
                InlineMessage(stringResource(Res.string.migration_progress, progressCount), InlineMessageKind.INFO)
            }
            error?.let { InlineMessage(it, InlineMessageKind.ERROR) }
        }
    }
}

private fun handlePickedMigrationFile(
    picked: PickedBackup,
    previousPath: String?,
    readErrorText: String,
    onUpdate: (name: String?, path: String?, error: String?) -> Unit,
) {
    when (picked) {
        is PickedBackup.Copied -> {
            BackupArchive.discard(previousPath)
            val display =
                picked.displayName?.takeIf { it.isNotBlank() }
                    ?: picked.path.substringAfterLast('/').substringAfterLast('\\')
            onUpdate(display, picked.path, null)
        }

        PickedBackup.Cancelled -> {
            return
        }

        PickedBackup.TooLarge, PickedBackup.NotEnoughStorage, PickedBackup.Unreadable -> {
            BackupArchive.discard(previousPath)
            onUpdate(null, null, readErrorText)
        }
    }
}

private suspend fun executeMigration(
    mobileSession: TandemMobileSession,
    intoNewBudget: Boolean,
    budgetId: String,
    budgetName: String,
    password: String?,
    source: MigrationSource,
    filePath: String,
    runRules: Boolean,
    markUnreviewed: Boolean,
    onProgress: (Int) -> Unit,
): Result<Pair<String, BudgetCatalogItem?>> =
    try {
        val res: MigrationCommitResult =
            if (intoNewBudget) {
                val emptyBytes = Res.readBytes("files/empty-budget.sqlite")
                mobileSession.apiClient.importMigrationFileAsNewBudget(
                    emptyDatabase = emptyBytes,
                    newBudgetName = "$budgetName (${getString(sourceLabelRes(source))})",
                    source = source,
                    filePath = filePath,
                    runRules = runRules,
                    markUnreviewed = markUnreviewed,
                    onProgress = onProgress,
                )
            } else {
                mobileSession.apiClient.importMigrationFileToBudget(
                    budgetId = budgetId,
                    encryptionPassword = password,
                    source = source,
                    filePath = filePath,
                    runRules = runRules,
                    markUnreviewed = markUnreviewed,
                    onProgress = onProgress,
                )
            }
        val summary = formatMigrationSummary(res)
        val newId = res.budgetId
        val newName = res.budgetName
        val created =
            if (intoNewBudget && newId != null && newName != null) {
                BudgetCatalogItem(newId, newName, isEncrypted = false)
            } else {
                null
            }
        Result.success(summary to created)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (apiError: TandemApiException) {
        Result.failure(Exception(migrationErrorMessage(apiError.errorCode)))
    } catch (argError: IllegalArgumentException) {
        val message =
            if (argError.message?.contains("exceeds") == true) {
                getString(Res.string.accounts_import_too_large)
            } else {
                getString(Res.string.migration_error_generic)
            }
        Result.failure(Exception(message))
    } catch (_: kotlinx.io.IOException) {
        Result.failure(Exception(getString(Res.string.migration_error_generic)))
    } catch (_: ActualEditException) {
        Result.failure(Exception(getString(Res.string.migration_error_generic)))
    } catch (_: IllegalStateException) {
        Result.failure(Exception(getString(Res.string.migration_error_generic)))
    }

private suspend fun formatMigrationSummary(res: MigrationCommitResult): String =
    if (res.monthlyAllocationsImported > 0) {
        getString(
            Res.string.migration_result_summary_with_budgets,
            res.transactionsImported,
            res.accountsCreated,
            res.categoriesCreated,
            res.monthlyAllocationsImported,
            res.skippedCount,
        )
    } else {
        getString(
            Res.string.migration_result_summary,
            res.transactionsImported,
            res.accountsCreated,
            res.categoriesCreated,
            res.skippedCount,
        )
    }

private suspend fun migrationErrorMessage(errorCode: String): String =
    when (errorCode) {
        "budget_password_required", "budget_password_incorrect" -> getString(Res.string.migration_error_password)
        "invalid_budget_name" -> getString(Res.string.migration_error_name)
        "not_supported" -> getString(Res.string.migration_error_not_supported)
        else -> getString(Res.string.migration_error_generic)
    }
