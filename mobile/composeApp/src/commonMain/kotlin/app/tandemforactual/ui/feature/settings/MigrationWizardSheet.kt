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
import androidx.compose.runtime.collectAsState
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
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.load
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.platform.CopyingBackup
import app.tandemforactual.ui.core.platform.rememberBackupFilePicker
import app.tandemforactual.ui.core.session.ApiFailureContext
import app.tandemforactual.ui.core.session.HttpStatus
import app.tandemforactual.ui.core.session.IMPORT_WORK
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.apiFailureMessage
import app.tandemforactual.ui.core.session.finishing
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
import app.tandemforactual.ui.generated.resources.migration_error_archive_too_large
import app.tandemforactual.ui.generated.resources.migration_error_generic
import app.tandemforactual.ui.generated.resources.migration_error_name
import app.tandemforactual.ui.generated.resources.migration_error_not_supported
import app.tandemforactual.ui.generated.resources.migration_error_password
import app.tandemforactual.ui.generated.resources.migration_progress
import app.tandemforactual.ui.generated.resources.migration_step_label
import app.tandemforactual.ui.generated.resources.migration_title
import app.tandemforactual.ui.generated.resources.read_only_change_not_saved
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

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
    DisposableEffect(wizard) { onDispose { wizard.close() } }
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
    var reviewOptions by mutableStateOf(MigrationReviewOptions())
    var pickedFile by mutableStateOf<String?>(null)
    var pickedPath by mutableStateOf<String?>(null)
    var copying by mutableStateOf<CopyingBackup?>(null)
    var createdBudget by mutableStateOf<BudgetCatalogItem?>(null)
    var busy by mutableStateOf(false)
    var closed = false
        private set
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
        if (!busy) BackupArchive.discard(pickedPath)
        pickedPath = null
    }

    fun close() {
        closed = true
        cleanup()
    }

    fun reset() {
        cleanup()
        stepName = WizardStep.SOURCE.name
        sourceName = MigrationSource.YNAB.name
        intoNewBudget = true
        reviewOptions = MigrationReviewOptions()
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
    val running by mobileSession.runningWork.keys.collectAsState()
    val importing = IMPORT_WORK in running
    SheetCard(
        header = { TandemModalHeader(stringResource(Res.string.migration_title), enabled = !wizard.busy, onClose = finishWizard) },
        actions = {
            WizardActions(
                step = step,
                busy = wizard.busy || wizard.copying != null || (step == WizardStep.REVIEW && importing),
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
            options = wizard.reviewOptions,
            resultSummary = wizard.resultSummary,
            progressCount = wizard.progressCount,
            error = wizard.error,
            reduceMotion = reduceMotion,
            onSelectSource = { wizard.sourceName = it.name },
            onSelectTarget = { wizard.intoNewBudget = it },
            onPickFile = wizard.pickFile,
            onOptionsChange = { wizard.reviewOptions = it },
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
    // An import goes on after its wizard is left; a second one would write the file twice.
    if (wizard.busy || IMPORT_WORK in mobileSession.runningWork.keys.value) return
    if (state.readOnlyMode) {
        wizard.error = wizard.readOnlyText
        return
    }
    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
    val budgetId = state.selectedBudgetId
    val budgetName = state.selectedBudget
    val intoNewBudget = wizard.intoNewBudget
    val options = wizard.reviewOptions
    if (!intoNewBudget && state.selectedBudgetEncrypted && password == null) {
        wizard.error = wizard.unlockErrorText
        return
    }
    wizard.busy = true
    wizard.error = null
    wizard.progressCount = 0
    wizard.scope.launch {
        val failure = { uiText(Res.string.migration_error_generic) }
        val outcome =
            mobileSession.finishing(
                budgetId,
                failed = { result: Result<Pair<String, BudgetCatalogItem?>>? -> result?.isFailure == true },
                notice = failure,
            ) { budget ->
                mobileSession.importOnce(path, wizardGone = { wizard.closed }) {
                    executeMigration(
                        mobileSession = mobileSession,
                        intoNewBudget = intoNewBudget,
                        budgetId = budget,
                        budgetName = budgetName,
                        password = password,
                        source = source,
                        filePath = path,
                        options = options,
                        onProgress = { wizard.progressCount = it },
                    )
                }
            }
        wizard.busy = false
        outcome?.fold(
            onSuccess = { (summary, created) ->
                wizard.resultSummary = summary
                wizard.createdBudget = created
                wizard.stepName = WizardStep.DONE.name
            },
            onFailure = { wizard.error = it.message },
        )
    }
}

/**
 * Runs [import] of the file at [path], or answers null when an import is already under way. One whose wizard is gone by
 * the end says its summary in a notice.
 */
internal suspend fun TandemMobileSession.importOnce(
    path: String,
    wizardGone: () -> Boolean,
    import: suspend () -> Result<Pair<String, BudgetCatalogItem?>>,
): Result<Pair<String, BudgetCatalogItem?>>? =
    runningWork.once(IMPORT_WORK) {
        try {
            import().onSuccess { (summary, _) ->
                if (wizardGone()) transactions.showNotice(summary.asUiText(), "", InlineMessageKind.SUCCESS)
            }
        } finally {
            // A wizard closed meanwhile left its file for the import that was still reading it.
            if (wizardGone()) BackupArchive.discard(path)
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
    options: MigrationReviewOptions,
    resultSummary: String?,
    progressCount: Int,
    error: String?,
    reduceMotion: Boolean,
    onSelectSource: (MigrationSource) -> Unit,
    onSelectTarget: (Boolean) -> Unit,
    onPickFile: () -> Unit,
    onOptionsChange: (MigrationReviewOptions) -> Unit,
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
                    ReviewStepContent(source, intoNewBudget, busy, options, onOptionsChange)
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
    options: MigrationReviewOptions,
    onProgress: (Int) -> Unit,
): Result<Pair<String, BudgetCatalogItem?>> =
    try {
        val res: MigrationCommitResult =
            if (intoNewBudget) {
                val emptyBytes = Res.readBytes("files/empty-budget.sqlite")
                mobileSession.apiClient.importMigrationFileAsNewBudget(
                    emptyDatabase = emptyBytes,
                    newBudgetName = importedBudgetName(source),
                    source = source,
                    filePath = filePath,
                    runRules = options.runRules,
                    markUnreviewed = options.markUnreviewed,
                    dateOrder = options.dateOrder,
                    onProgress = onProgress,
                )
            } else {
                mobileSession.apiClient.importMigrationFileToBudget(
                    budgetId = budgetId,
                    encryptionPassword = password,
                    source = source,
                    filePath = filePath,
                    runRules = options.runRules,
                    markUnreviewed = options.markUnreviewed,
                    dateOrder = options.dateOrder,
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
        Result.failure(Exception(migrationErrorMessage(apiError.errorCode, apiError.httpStatus)))
    } catch (_: IllegalArgumentException) {
        Result.failure(Exception(getString(Res.string.migration_error_generic)))
    } catch (_: kotlinx.io.IOException) {
        Result.failure(Exception(getString(Res.string.migration_error_generic)))
    } catch (_: ActualEditException) {
        Result.failure(Exception(getString(Res.string.migration_error_generic)))
    } catch (_: IllegalStateException) {
        Result.failure(Exception(getString(Res.string.migration_error_generic)))
    }

internal suspend fun migrationErrorMessage(
    errorCode: String,
    httpStatus: Int? = null,
): String =
    when (errorCode) {
        "budget_password_required", "budget_password_incorrect" -> {
            getString(Res.string.migration_error_password)
        }

        "invalid_budget_name" -> {
            getString(Res.string.migration_error_name)
        }

        "not_supported" -> {
            getString(Res.string.migration_error_not_supported)
        }

        "archive_too_large" -> {
            getString(Res.string.migration_error_archive_too_large)
        }

        "invalid_request" -> {
            getString(Res.string.migration_error_generic)
        }

        // Past the codes above, only a known code or a failed server says more than to check the file.
        else -> {
            val serverStatus = httpStatus?.takeIf { it in HttpStatus.SERVER_ERROR }
            val fileMessage = uiText(Res.string.migration_error_generic)
            apiFailureMessage(errorCode, serverStatus, ApiFailureContext.GENERAL, fileMessage).load(maskNames = false)
        }
    }
