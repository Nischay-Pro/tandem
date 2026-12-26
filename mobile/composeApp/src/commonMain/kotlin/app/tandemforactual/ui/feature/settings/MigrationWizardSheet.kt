@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.api.client.MigrationCommitResult
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.importMigrationAsNewBudget
import app.tandemforactual.api.client.importMigrationToBudget
import app.tandemforactual.data.migration.MigrationSource
import app.tandemforactual.data.planning.BackupArchive
import app.tandemforactual.data.planning.BackupIntake
import app.tandemforactual.data.planning.PickedBackup
import app.tandemforactual.ui.core.platform.CopyingBackup
import app.tandemforactual.ui.core.platform.rememberBackupFilePicker
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_too_large
import app.tandemforactual.ui.generated.resources.migration_back
import app.tandemforactual.ui.generated.resources.migration_change_file
import app.tandemforactual.ui.generated.resources.migration_choose_file
import app.tandemforactual.ui.generated.resources.migration_continue
import app.tandemforactual.ui.generated.resources.migration_destination_current
import app.tandemforactual.ui.generated.resources.migration_destination_new
import app.tandemforactual.ui.generated.resources.migration_done_button
import app.tandemforactual.ui.generated.resources.migration_done_message
import app.tandemforactual.ui.generated.resources.migration_error_generic
import app.tandemforactual.ui.generated.resources.migration_error_name
import app.tandemforactual.ui.generated.resources.migration_error_not_supported
import app.tandemforactual.ui.generated.resources.migration_error_password
import app.tandemforactual.ui.generated.resources.migration_guide_firefly
import app.tandemforactual.ui.generated.resources.migration_guide_mint
import app.tandemforactual.ui.generated.resources.migration_guide_monarch
import app.tandemforactual.ui.generated.resources.migration_guide_simplifi
import app.tandemforactual.ui.generated.resources.migration_guide_ynab
import app.tandemforactual.ui.generated.resources.migration_guide_ynab4
import app.tandemforactual.ui.generated.resources.migration_option_run_rules
import app.tandemforactual.ui.generated.resources.migration_option_run_rules_detail
import app.tandemforactual.ui.generated.resources.migration_option_unreviewed
import app.tandemforactual.ui.generated.resources.migration_progress
import app.tandemforactual.ui.generated.resources.migration_result_summary
import app.tandemforactual.ui.generated.resources.migration_result_summary_with_budgets
import app.tandemforactual.ui.generated.resources.migration_review_note
import app.tandemforactual.ui.generated.resources.migration_source_firefly
import app.tandemforactual.ui.generated.resources.migration_source_firefly_detail
import app.tandemforactual.ui.generated.resources.migration_source_mint
import app.tandemforactual.ui.generated.resources.migration_source_mint_detail
import app.tandemforactual.ui.generated.resources.migration_source_monarch
import app.tandemforactual.ui.generated.resources.migration_source_monarch_detail
import app.tandemforactual.ui.generated.resources.migration_source_simplifi
import app.tandemforactual.ui.generated.resources.migration_source_simplifi_detail
import app.tandemforactual.ui.generated.resources.migration_source_ynab
import app.tandemforactual.ui.generated.resources.migration_source_ynab4
import app.tandemforactual.ui.generated.resources.migration_source_ynab4_detail
import app.tandemforactual.ui.generated.resources.migration_source_ynab_detail
import app.tandemforactual.ui.generated.resources.migration_step_instructions
import app.tandemforactual.ui.generated.resources.migration_step_label
import app.tandemforactual.ui.generated.resources.migration_step_source
import app.tandemforactual.ui.generated.resources.migration_target_current
import app.tandemforactual.ui.generated.resources.migration_target_new
import app.tandemforactual.ui.generated.resources.migration_target_title
import app.tandemforactual.ui.generated.resources.migration_title
import app.tandemforactual.ui.generated.resources.read_only_change_not_saved
import com.composables.icons.lucide.ArrowRightLeft
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.FileSpreadsheet
import com.composables.icons.lucide.Lucide
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

private enum class WizardStep(
    val number: Int,
) {
    SOURCE(1),
    FILE(2),
    REVIEW(3),
    DONE(4),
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
    val budgetName = state.selectedBudget
    var stepName by rememberSaveable { mutableStateOf(WizardStep.SOURCE.name) }
    var sourceName by rememberSaveable { mutableStateOf(MigrationSource.YNAB.name) }
    var intoNewBudget by rememberSaveable { mutableStateOf(true) }
    var runRules by rememberSaveable { mutableStateOf(false) }
    var markUnreviewed by rememberSaveable { mutableStateOf(false) }
    var pickedFile by rememberSaveable { mutableStateOf<String?>(null) }
    var pickedPath by rememberSaveable { mutableStateOf<String?>(null) }
    var copying by remember { mutableStateOf<CopyingBackup?>(null) }
    var createdBudget by remember { mutableStateOf<BudgetCatalogItem?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var progressCount by remember { mutableStateOf(0) }
    var resultSummary by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val readOnlyText = stringResource(Res.string.read_only_change_not_saved)
    val unlockErrorText = stringResource(Res.string.migration_error_password)
    val readErrorText = stringResource(Res.string.migration_error_generic)
    val scratchDirectory = { mobileSession.apiClient.budgetFiles?.scratchDirectory ?: BackupIntake.temporaryDirectory }
    val pickFile =
        rememberBackupFilePicker(scratchDirectory, onCopying = { copying = it }) { picked ->
            copying = null
            handlePickedMigrationFile(picked, pickedPath, readErrorText) { name, path, err ->
                pickedFile = name
                pickedPath = path
                error = err
            }
        }
    val rawStep = WizardStep.entries.firstOrNull { it.name == stepName } ?: WizardStep.SOURCE
    val step = if (rawStep == WizardStep.REVIEW && pickedPath == null) WizardStep.FILE else rawStep
    val source = MigrationSource.entries.firstOrNull { it.name == sourceName } ?: MigrationSource.YNAB
    val reduceMotion = tandemReduceMotion

    val finishWizard: () -> Unit = {
        val pendingOpen = createdBudget
        createdBudget = null
        onDismiss()
        if (pendingOpen != null) onOpenBudget(pendingOpen)
    }

    TandemTaskSheet(
        visible = visible,
        onDismissRequest = { if (!busy) finishWizard() },
        onDismissed = {
            copying?.cancelled = true
            copying = null
            BackupArchive.discard(pickedPath)
            stepName = WizardStep.SOURCE.name
            sourceName = MigrationSource.YNAB.name
            intoNewBudget = true
            runRules = false
            markUnreviewed = false
            pickedFile = null
            pickedPath = null
            createdBudget = null
            busy = false
            error = null
            progressCount = 0
            resultSummary = null
        },
    ) {
        SheetCard(
            header = {
                TandemModalHeader(
                    stringResource(Res.string.migration_title),
                    enabled = !busy,
                    onClose = finishWizard,
                )
            },
            actions = {
                WizardActions(
                    step = step,
                    busy = busy || copying != null,
                    onBack = {
                        if (busy) return@WizardActions
                        stepName =
                            when (step) {
                                WizardStep.SOURCE -> WizardStep.SOURCE
                                WizardStep.FILE -> WizardStep.SOURCE
                                WizardStep.REVIEW -> WizardStep.FILE
                                WizardStep.DONE -> WizardStep.REVIEW
                            }.name
                    },
                    onNext = {
                        when (step) {
                            WizardStep.SOURCE -> {
                                stepName = WizardStep.FILE.name
                            }

                            WizardStep.FILE -> {
                                if (pickedPath != null) stepName = WizardStep.REVIEW.name else pickFile()
                            }

                            WizardStep.REVIEW -> {
                                val path = pickedPath ?: return@WizardActions
                                if (busy) return@WizardActions
                                if (state.readOnlyMode) {
                                    error = readOnlyText
                                    return@WizardActions
                                }
                                val budgetId = state.selectedBudgetId
                                val password = state.encryptedPassword.takeIf { it.isNotBlank() }
                                if (!intoNewBudget && state.selectedBudgetEncrypted && password == null) {
                                    error = unlockErrorText
                                    return@WizardActions
                                }
                                busy = true
                                error = null
                                progressCount = 0
                                scope.launch {
                                    val outcome =
                                        executeMigration(
                                            mobileSession = mobileSession,
                                            intoNewBudget = intoNewBudget,
                                            budgetId = budgetId,
                                            budgetName = budgetName,
                                            password = password,
                                            source = source,
                                            filePath = path,
                                            runRules = runRules,
                                            markUnreviewed = markUnreviewed,
                                            onProgress = { progressCount = it },
                                        )
                                    busy = false
                                    outcome.fold(
                                        onSuccess = { (summary, created) ->
                                            resultSummary = summary
                                            createdBudget = created
                                            stepName = WizardStep.DONE.name
                                        },
                                        onFailure = { error = it.message },
                                    )
                                }
                            }

                            WizardStep.DONE -> {
                                finishWizard()
                            }
                        }
                    },
                    onDone = finishWizard,
                )
            },
        ) {
            WizardBodyContent(
                step = step,
                source = source,
                intoNewBudget = intoNewBudget,
                budgetName = budgetName,
                pickedFile = pickedFile,
                busy = busy || copying != null,
                runRules = runRules,
                markUnreviewed = markUnreviewed,
                resultSummary = resultSummary,
                progressCount = progressCount,
                error = error,
                reduceMotion = reduceMotion,
                onSelectSource = { sourceName = it.name },
                onSelectTarget = { intoNewBudget = it },
                onPickFile = pickFile,
                onRunRulesChange = { runRules = it },
                onMarkUnreviewedChange = { markUnreviewed = it },
            )
        }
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
        val bytes =
            withContext(Dispatchers.IO) {
                val path = Path(filePath)
                val size = SystemFileSystem.metadataOrNull(path)?.size ?: error("missing_migration_file")
                if (size > MAX_MIGRATION_BYTES) throw MigrationTooLargeException()
                SystemFileSystem.source(path).buffered().use { it.readByteArray() }
            }
        val res: MigrationCommitResult =
            if (intoNewBudget) {
                val emptyBytes = Res.readBytes("files/empty-budget.sqlite")
                mobileSession.apiClient.importMigrationAsNewBudget(
                    emptyDatabase = emptyBytes,
                    newBudgetName = "$budgetName (${getString(sourceLabelRes(source))})",
                    source = source,
                    bytes = bytes,
                    runRules = runRules,
                    markUnreviewed = markUnreviewed,
                    onProgress = onProgress,
                )
            } else {
                mobileSession.apiClient.importMigrationToBudget(
                    budgetId = budgetId,
                    encryptionPassword = password,
                    source = source,
                    bytes = bytes,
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
    } catch (_: MigrationTooLargeException) {
        Result.failure(Exception(getString(Res.string.accounts_import_too_large)))
    } catch (apiError: TandemApiException) {
        Result.failure(Exception(migrationErrorMessage(apiError.errorCode)))
    } catch (_: Exception) {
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

@Composable
private fun SourceStepContent(
    selected: MigrationSource,
    intoNewBudget: Boolean,
    budgetName: String,
    onSelectSource: (MigrationSource) -> Unit,
    onSelectTarget: (Boolean) -> Unit,
) {
    BodyText(stringResource(Res.string.migration_step_source))
    SectionCard("") {
        val entries =
            listOf(
                Triple(MigrationSource.YNAB, Res.string.migration_source_ynab, Res.string.migration_source_ynab_detail),
                Triple(MigrationSource.YNAB4, Res.string.migration_source_ynab4, Res.string.migration_source_ynab4_detail),
                Triple(MigrationSource.MINT, Res.string.migration_source_mint, Res.string.migration_source_mint_detail),
                Triple(MigrationSource.MONARCH, Res.string.migration_source_monarch, Res.string.migration_source_monarch_detail),
                Triple(MigrationSource.SIMPLIFI, Res.string.migration_source_simplifi, Res.string.migration_source_simplifi_detail),
                Triple(MigrationSource.FIREFLY, Res.string.migration_source_firefly, Res.string.migration_source_firefly_detail),
            )
        entries.forEachIndexed { index, (item, titleRes, detailRes) ->
            if (index > 0) DividerLine()
            ListRow(
                title = stringResource(titleRes),
                subtitle = stringResource(detailRes),
                leading = RowLeading.Icon(if (item == selected) Lucide.Check else Lucide.FileSpreadsheet),
                onClick = { onSelectSource(item) },
            )
        }
    }
    SectionCard(stringResource(Res.string.migration_target_title)) {
        ListRow(
            title = stringResource(Res.string.migration_target_new, budgetName),
            leading = RowLeading.Icon(if (intoNewBudget) Lucide.Check else Lucide.ArrowRightLeft),
            onClick = { onSelectTarget(true) },
        )
        DividerLine()
        ListRow(
            title = stringResource(Res.string.migration_target_current, budgetName),
            leading = RowLeading.Icon(if (!intoNewBudget) Lucide.Check else Lucide.ArrowRightLeft),
            onClick = { onSelectTarget(false) },
        )
    }
}

@Composable
private fun FileStepContent(
    source: MigrationSource,
    pickedFile: String?,
    enabled: Boolean,
    onPickFile: () -> Unit,
) {
    BodyText(stringResource(Res.string.migration_step_instructions, stringResource(sourceLabelRes(source))))
    val guideRes =
        when (source) {
            MigrationSource.YNAB -> Res.string.migration_guide_ynab
            MigrationSource.YNAB4 -> Res.string.migration_guide_ynab4
            MigrationSource.MINT -> Res.string.migration_guide_mint
            MigrationSource.MONARCH -> Res.string.migration_guide_monarch
            MigrationSource.SIMPLIFI -> Res.string.migration_guide_simplifi
            MigrationSource.FIREFLY -> Res.string.migration_guide_firefly
        }
    InlineMessage(stringResource(guideRes), InlineMessageKind.INFO)
    val fileButtonLabel =
        pickedFile?.let { stringResource(Res.string.migration_change_file, it) }
            ?: stringResource(Res.string.migration_choose_file)
    TandemActionButton(
        label = fileButtonLabel,
        tone = TandemActionButtonTone.NEUTRAL,
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled,
        onClick = onPickFile,
    )
}

@Composable
private fun ReviewStepContent(
    source: MigrationSource,
    intoNewBudget: Boolean,
    busy: Boolean,
    runRules: Boolean,
    markUnreviewed: Boolean,
    onRunRulesChange: (Boolean) -> Unit,
    onMarkUnreviewedChange: (Boolean) -> Unit,
) {
    val destination = stringResource(if (intoNewBudget) Res.string.migration_destination_new else Res.string.migration_destination_current)
    BodyText(stringResource(Res.string.migration_review_note, stringResource(sourceLabelRes(source)), destination))
    SectionCard("") {
        ToggleRow(
            stringResource(Res.string.migration_option_run_rules),
            stringResource(Res.string.migration_option_run_rules_detail),
            checked = runRules,
            enabled = !busy,
            onChange = onRunRulesChange,
        )
        DividerLine()
        ToggleRow(
            stringResource(Res.string.migration_option_unreviewed),
            checked = markUnreviewed,
            enabled = !busy,
            onChange = onMarkUnreviewedChange,
        )
    }
}

@Composable
private fun DoneStepContent(
    summary: String?,
    source: MigrationSource,
    intoNewBudget: Boolean,
) {
    val target = stringResource(if (intoNewBudget) Res.string.migration_destination_new else Res.string.migration_destination_current)
    InlineMessage(
        summary ?: stringResource(Res.string.migration_done_message, stringResource(sourceLabelRes(source)), target),
        if (summary != null) InlineMessageKind.SUCCESS else InlineMessageKind.INFO,
    )
}

@Composable
private fun WizardActions(
    step: WizardStep,
    busy: Boolean,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onDone: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (step != WizardStep.SOURCE && step != WizardStep.DONE) {
            TandemActionButton(
                stringResource(Res.string.migration_back),
                TandemActionButtonTone.NEUTRAL,
                Modifier.weight(1f),
                enabled = !busy,
                onClick = onBack,
            )
        }
        TandemActionButton(
            stringResource(if (step == WizardStep.DONE) Res.string.migration_done_button else Res.string.migration_continue),
            TandemActionButtonTone.PRIMARY,
            Modifier.weight(1f),
            enabled = !busy,
            loading = busy,
            onClick = if (step == WizardStep.DONE) onDone else onNext,
        )
    }
}

private suspend fun migrationErrorMessage(errorCode: String): String =
    when (errorCode) {
        "budget_password_required", "budget_password_incorrect" -> getString(Res.string.migration_error_password)
        "invalid_budget_name" -> getString(Res.string.migration_error_name)
        "not_supported" -> getString(Res.string.migration_error_not_supported)
        else -> getString(Res.string.migration_error_generic)
    }

private fun sourceLabelRes(source: MigrationSource) =
    when (source) {
        MigrationSource.YNAB -> Res.string.migration_source_ynab
        MigrationSource.YNAB4 -> Res.string.migration_source_ynab4
        MigrationSource.MINT -> Res.string.migration_source_mint
        MigrationSource.MONARCH -> Res.string.migration_source_monarch
        MigrationSource.SIMPLIFI -> Res.string.migration_source_simplifi
        MigrationSource.FIREFLY -> Res.string.migration_source_firefly
    }

private const val MAX_MIGRATION_BYTES = 50L * 1024 * 1024

private class MigrationTooLargeException : Exception()
