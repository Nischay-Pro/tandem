package app.tandemforactual.ui.core.session.feedback

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.ui.core.ADDRESS_UNREACHABLE_ERROR_CODE
import app.tandemforactual.ui.core.IDENTITY_MISMATCH_ERROR_CODE
import app.tandemforactual.ui.core.NETWORK_ERROR_CODE
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.platform.DeviceConnectivity
import app.tandemforactual.ui.core.session.BudgetActionFeedbackState
import app.tandemforactual.ui.core.session.SessionHost
import app.tandemforactual.ui.core.session.expectedResult
import app.tandemforactual.ui.core.session.feedback.BudgetActionRunner
import app.tandemforactual.ui.core.session.notOwnerMessage
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.core.session.shouldKeepBudgetMutationQueued
import app.tandemforactual.ui.core.session.userFacingMessage
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_action_refresh
import app.tandemforactual.ui.generated.resources.session_api_server_unavailable
import app.tandemforactual.ui.generated.resources.session_budget_action_busy
import app.tandemforactual.ui.generated.resources.session_budget_action_refresh_failed
import app.tandemforactual.ui.generated.resources.session_budget_action_sign_in_first
import app.tandemforactual.ui.generated.resources.session_budget_action_wrong_account
import app.tandemforactual.ui.generated.resources.sync_try_again
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** How one budget action went, for callers that act on more than whether it succeeded. */
internal data class BudgetActionOutcome(
    val appliedButRefreshFailed: Boolean,
    val shouldRetry: Boolean,
    val httpStatus: Int?,
    val errorCode: String?,
)

private val NOT_SENT = BudgetActionOutcome(appliedButRefreshFailed = false, shouldRetry = true, httpStatus = null, errorCode = null)

/** Collects the outcome of the budget actions run inside [recordBudgetActionOutcome]. */
private class BudgetActionOutcomeRecorder : AbstractCoroutineContextElement(Key) {
    var outcome = BudgetActionOutcome(appliedButRefreshFailed = false, shouldRetry = false, httpStatus = null, errorCode = null)

    companion object Key : CoroutineContext.Key<BudgetActionOutcomeRecorder>
}

/** Runs [block] and returns the outcome of the last budget action it ran, unaffected by actions run elsewhere. */
internal suspend fun <T> recordBudgetActionOutcome(block: suspend () -> T): Pair<T, BudgetActionOutcome> {
    val recorder = BudgetActionOutcomeRecorder()
    val result = withContext(recorder) { block() }
    return result to recorder.outcome
}

/** Asked once a budget action has applied: true skips the refresh, because a change queued behind it will refresh instead. */
private class RefreshDeferral(
    val defer: () -> Boolean,
) : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<RefreshDeferral>
}

/** Runs [block], skipping the refresh after its budget action whenever [defer] says so once the action has applied. */
internal suspend fun <T> deferringRefreshWhen(
    defer: () -> Boolean,
    block: suspend () -> T,
): T = withContext(RefreshDeferral(defer)) { block() }

/**
 * Runs a budget change against Actual and reports how it went: the message for the screen that asked, a retry,
 * and whether the change landed but the refresh after it failed.
 */
internal class BudgetActionRunner(
    private val host: SessionHost,
) {
    private var budgetActionRetryInFlight = false

    internal val budgetActionFeedbackState = BudgetActionFeedbackState()

    internal var suppressBudgetActionFeedback = false

    internal val currentBudgetActionMessageOwner: AppRouteEntry?
        get() = if (suppressBudgetActionFeedback) null else budgetActionFeedbackState.currentRouteEntry

    var budgetActionMessage: UiText?
        get() = budgetActionFeedbackState.currentRouteEntry?.let { budgetActionFeedbackState.messageFor(it)?.text }
        set(value) {
            if (value == null) {
                budgetActionFeedbackState.clear(currentBudgetActionMessageOwner)
                budgetActionRetryAction = null
            } else {
                budgetActionRetryAction = null
                budgetActionFeedbackState.show(value, InlineMessageKind.ERROR, currentBudgetActionMessageOwner)
            }
        }

    val budgetActionMessageKind: InlineMessageKind
        get() {
            val routeEntry = budgetActionFeedbackState.currentRouteEntry
            return routeEntry?.let { budgetActionFeedbackState.messageFor(it)?.kind } ?: InlineMessageKind.ERROR
        }

    val budgetActionMessageActionLabel: UiText?
        get() {
            val routeEntry = budgetActionFeedbackState.currentRouteEntry
            return routeEntry?.let { budgetActionFeedbackState.messageFor(it)?.actionLabel }
        }

    fun retryBudgetAction() {
        if (isPerformingBudgetAction || budgetActionRetryInFlight) return
        val retry = budgetActionRetryAction ?: return
        budgetActionRetryInFlight = true
        host.sessionScope.launch {
            try {
                retry()
            } finally {
                budgetActionRetryInFlight = false
            }
        }
    }

    internal var budgetActionRetryAction: (suspend () -> Boolean)? = null

    var budgetActionWasAppliedButRefreshFailed by mutableStateOf(false)

    var isPerformingBudgetAction by mutableStateOf(false)

    fun clearBudgetActionMessage() {
        budgetActionFeedbackState.clear(budgetActionFeedbackState.currentRouteEntry)
        budgetActionRetryAction = null
    }

    fun setBudgetActionRoute(routeEntry: AppRouteEntry) {
        if (budgetActionFeedbackState.currentRouteEntry != routeEntry) budgetActionRetryAction = null
        budgetActionFeedbackState.changeRoute(routeEntry)
    }

    internal fun setBudgetActionMessage(
        text: UiText,
        kind: InlineMessageKind = InlineMessageKind.ERROR,
        ownerRoute: AppRouteEntry? = currentBudgetActionMessageOwner,
        actionLabel: UiText? = null,
        retryAction: (suspend () -> Boolean)? = null,
    ) {
        budgetActionRetryAction = retryAction
        budgetActionFeedbackState.show(text, kind, ownerRoute, actionLabel)
    }

    suspend fun <T> withoutBudgetActionFeedback(action: suspend () -> T): T {
        val wasSuppressed = suppressBudgetActionFeedback
        suppressBudgetActionFeedback = true
        return try {
            action()
        } finally {
            suppressBudgetActionFeedback = wasSuppressed
        }
    }

    internal suspend fun performBudgetAction(
        budgetId: String,
        encryptionPassword: String?,
        failureMessage: UiText,
        messageOwner: AppRouteEntry? = currentBudgetActionMessageOwner,
        offlineMessage: UiText? = null,
        action: suspend () -> Unit,
    ): Boolean {
        val recorder = currentCoroutineContext()[BudgetActionOutcomeRecorder]
        recorder?.outcome = NOT_SENT
        if (isPerformingBudgetAction && recorder == null) {
            setBudgetActionMessage(
                uiText(Res.string.session_budget_action_busy),
                InlineMessageKind.INFO,
                messageOwner ?: budgetActionFeedbackState.currentRouteEntry,
            )
        }
        return !isPerformingBudgetAction &&
            sendUnlessRefused(budgetId, encryptionPassword, failureMessage, messageOwner, offlineMessage, action) { recorder?.outcome = it }
    }

    private suspend fun sendUnlessRefused(
        budgetId: String,
        encryptionPassword: String?,
        failureMessage: UiText,
        messageOwner: AppRouteEntry?,
        offlineMessage: UiText?,
        action: suspend () -> Unit,
        record: (BudgetActionOutcome) -> Unit,
    ): Boolean {
        budgetActionMessage = null
        budgetActionWasAppliedButRefreshFailed = false
        if (refusedBeforeSending(budgetId, messageOwner)) return false
        isPerformingBudgetAction = true
        return try {
            Attempt(budgetId, encryptionPassword, failureMessage, messageOwner, offlineMessage, action, record).run()
        } finally {
            isPerformingBudgetAction = false
        }
    }

    /** Tells the screen why a change can't be sent yet; false when it can. */
    private suspend fun refusedBeforeSending(
        budgetId: String,
        messageOwner: AppRouteEntry?,
    ): Boolean {
        when {
            host.refuseWriteInReadOnlyMode() -> {
                host.transactionWriteMessage?.let { setBudgetActionMessage(it, ownerRoute = messageOwner) }
            }

            budgetId.isBlank() || !host.apiClient.isAuthenticated -> {
                setBudgetActionMessage(uiText(Res.string.session_budget_action_sign_in_first), ownerRoute = messageOwner)
            }

            !host.isCurrentIdentityCacheOwner() -> {
                val message = host.notOwnerMessage(uiText(Res.string.session_budget_action_wrong_account))
                setBudgetActionMessage(message, ownerRoute = messageOwner)
            }

            else -> {
                return false
            }
        }
        return true
    }

    internal suspend fun retryBudgetActionRefresh(
        budgetId: String,
        encryptionPassword: String?,
        messageOwner: AppRouteEntry?,
        failureMessage: UiText,
    ): Boolean {
        if (host.synchronize(budgetId, encryptionPassword) == null) {
            setBudgetActionMessage(
                failureMessage,
                InlineMessageKind.WARNING,
                messageOwner,
                actionLabel = uiText(Res.string.session_action_refresh),
                retryAction = { retryBudgetActionRefresh(budgetId, encryptionPassword, messageOwner, failureMessage) },
            )
            return false
        }
        budgetActionWasAppliedButRefreshFailed = false
        clearBudgetActionMessage()
        return true
    }

    /** The change reached Actual but the refresh after it failed: say so, and offer to refresh. */
    private fun reportAppliedButNotRefreshed(
        budgetId: String,
        encryptionPassword: String?,
        messageOwner: AppRouteEntry?,
        refreshMessage: UiText,
    ) {
        budgetActionWasAppliedButRefreshFailed = true
        setBudgetActionMessage(
            refreshMessage,
            InlineMessageKind.WARNING,
            messageOwner,
            actionLabel = uiText(Res.string.session_action_refresh),
            retryAction = { retryBudgetActionRefresh(budgetId, encryptionPassword, messageOwner, refreshMessage) },
        )
    }

    private class Failure(
        val message: UiText,
        val canRetry: Boolean,
        val showRejection: Boolean = true,
    )

    private inner class Attempt(
        val budgetId: String,
        val encryptionPassword: String?,
        val failureMessage: UiText,
        val messageOwner: AppRouteEntry?,
        val offlineMessage: UiText?,
        val action: suspend () -> Unit,
        val record: (BudgetActionOutcome) -> Unit,
    ) {
        private var actionApplied = false

        suspend fun run(): Boolean =
            expectedResult { applyAndRefresh() }.getOrElse { error ->
                if (error is TandemApiException) rejected(error) else notSent()
            }

        private suspend fun applyAndRefresh(): Boolean {
            host.sendForBudget(budgetId) {
                action()
                actionApplied = true
            }
            val deferred = currentCoroutineContext()[RefreshDeferral]?.defer?.invoke() == true
            if (!deferred && host.synchronize(budgetId, encryptionPassword, background = suppressBudgetActionFeedback) == null) {
                record(NOT_SENT.copy(appliedButRefreshFailed = true, shouldRetry = false))
                reportAppliedButNotRefreshed(
                    budgetId,
                    encryptionPassword,
                    messageOwner,
                    host.syncError ?: uiText(Res.string.session_budget_action_refresh_failed),
                )
                return false
            }
            record(NOT_SENT.copy(shouldRetry = false))
            budgetActionRetryAction = null
            return true
        }

        private fun rejected(error: TandemApiException): Boolean {
            val shouldRetry = shouldKeepBudgetMutationQueued(error.httpStatus)
            record(
                BudgetActionOutcome(
                    appliedButRefreshFailed = actionApplied,
                    shouldRetry = shouldRetry,
                    httpStatus = error.httpStatus,
                    errorCode = error.errorCode,
                ),
            )
            // A change held back because someone else is signed in never reached the server, so it says nothing about it.
            if (error.errorCode != IDENTITY_MISMATCH_ERROR_CODE) host.markServerReachable(error.httpStatus != null && !shouldRetry)
            val unreachable = error.errorCode == ADDRESS_UNREACHABLE_ERROR_CODE || error.errorCode == NETWORK_ERROR_CODE
            // Only a signed-in device gets this far, so the address has worked and isn't what to check.
            val notAnswering = uiText(Res.string.session_api_server_unavailable).takeIf { unreachable && !DeviceConnectivity.isOffline }
            val message = offlineMessage.takeIf { unreachable } ?: notAnswering ?: error.userFacingMessage(failureMessage)
            reportFailure(Failure(message, shouldRetry, showRejection = error.httpStatus != null))
            return false
        }

        private fun notSent(): Boolean {
            host.markServerReachable(false)
            record(NOT_SENT.copy(appliedButRefreshFailed = actionApplied, errorCode = NETWORK_ERROR_CODE))
            reportFailure(Failure(offlineMessage ?: failureMessage, canRetry = true))
            return false
        }

        /**
         * Network failures are retried by the persistent queue, so a transport error isn't shown as if Actual rejected the
         * change; only real rejections are.
         */
        private fun reportFailure(failure: Failure) {
            when {
                actionApplied -> {
                    reportAppliedButNotRefreshed(
                        budgetId,
                        encryptionPassword,
                        messageOwner,
                        uiText(Res.string.session_budget_action_refresh_failed),
                    )
                }

                failure.canRetry -> {
                    setBudgetActionMessage(
                        failure.message,
                        ownerRoute = messageOwner,
                        actionLabel = uiText(Res.string.sync_try_again),
                        retryAction = {
                            performBudgetAction(
                                budgetId,
                                encryptionPassword,
                                failureMessage,
                                messageOwner,
                                offlineMessage,
                                action,
                            )
                        },
                    )
                }

                failure.showRejection -> {
                    setBudgetActionMessage(failure.message, ownerRoute = messageOwner)
                }
            }
        }
    }
}
