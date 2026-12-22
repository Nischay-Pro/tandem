package app.tandemforactual.ui.core.session.planning

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.ServerBudgetEncryption
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.serverEncryption
import app.tandemforactual.data.planning.PlanningResetUnsupportedException
import app.tandemforactual.data.store.budgetErasures
import app.tandemforactual.data.store.stopIfErasedSince
import app.tandemforactual.ui.core.session.expectedResult
import app.tandemforactual.ui.core.session.recoverExpected
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Starting planning sync over for one budget, shared by every screen that offers it so two taps can't race. It runs in
 * the session rather than a screen, so leaving the screen can't cut it short.
 */
internal class PlanningStartOverState(
    private val scope: CoroutineScope,
    private val controller: PlanningStartOverController,
    private val budgetId: String,
) {
    var running by mutableStateOf(false)
        private set

    private var result by mutableStateOf<PlanningStartOver?>(null)

    /** How the last start over went, until the person dismisses it; another device's start over also goes once this device is no longer stuck. */
    val outcome: PlanningStartOver?
        get() = result.takeUnless { it == PlanningStartOver.CHANGED_ELSEWHERE && controller.stuckOn(budgetId) == null }
    var showingNewKey by mutableStateOf(false)

    /** True when the extension service is known to be too old to start over, so only an update notice shows. */
    val needsServerUpdate: Boolean get() = controller.needsServerUpdate

    /** True when this device couldn't unwrap the budget's shared key and no other device is known to have started over. */
    val canStart: Boolean get() = controller.canStart(budgetId)

    /** Whether to show the action: while it can start, or to say another device already started over. */
    val offered: Boolean get() = canStart || outcome.let { it != null && it != PlanningStartOver.DONE }

    fun start() {
        if (running) return
        running = true
        result = null
        scope.launch {
            val outcome = controller.start(budgetId)
            result = outcome
            running = false
            if (outcome == PlanningStartOver.DONE && controller.asksToSaveKey(budgetId)) showingNewKey = true
        }
    }

    fun dismiss() {
        result = null
    }
}

/** Starting planning sync over without the recovery key, for when no device left can unwrap the shared key. */
internal class PlanningStartOverController(
    private val apiClient: TandemApiClient,
    private val planning: PlanningController,
) {
    private val states = mutableMapOf<String, PlanningStartOverState>()
    private val locks = mutableMapOf<String, Mutex>()
    private val locksLock = Mutex()

    /** The one start-over state for [budgetId], whichever screen shows it. */
    fun state(
        budgetId: String,
        scope: CoroutineScope,
    ): PlanningStartOverState = states.getOrPut(budgetId) { PlanningStartOverState(scope, this, budgetId) }

    fun canStart(budgetId: String): Boolean = planning.keyStatus.canStartOver(budgetId, planning.keyring)

    fun stuckOn(budgetId: String): String? = planning.keyStatus.stuckOn(budgetId)

    /** Whether to ask to save the new recovery key: not while the budget is open with an Actual key, which the next sync moves it under. */
    fun asksToSaveKey(budgetId: String): Boolean = !planning.keyFollowsActual(budgetId)

    /** Whether the chosen extension service is known to be too old to start planning sync over. */
    val needsServerUpdate: Boolean
        get() = planning.route.access?.backend == PlanningSyncBackend.GATEWAY && apiClient.extensionKeyReset == false

    /**
     * Starts over, keeping this device's records, only for a budget whose shared key this device failed to unwrap, and
     * only once the Actual server, asked just now, says the budget is unencrypted or encrypted with the key this device
     * has it open with. Once the server has been asked, leaving the screen can't cut it short.
     */
    suspend fun start(budgetId: String): PlanningStartOver =
        locksLock.withLock { locks.getOrPut(budgetId) { Mutex() } }.withLock { startAlone(budgetId) }

    private suspend fun startAlone(budgetId: String): PlanningStartOver {
        val began = budgetErasures.value
        val stuckOn = planning.keyStatus.stuckOn(budgetId)
        if (stuckOn == null || !canStart(budgetId) || !planning.hasDatabase) return PlanningStartOver.FAILED
        if (planning.writableStore(budgetId) == null) return PlanningStartOver.FAILED
        val encryption = expectedResult { apiClient.serverEncryption(budgetId) }.getOrNull()
        startOverRefusal(encryption, planning.keyFollowsActual(budgetId))?.let { return it }
        val outcome =
            withContext(NonCancellable) {
                val replaced =
                    planningExchangeLock.withLock {
                        stopIfErasedSince(began)
                        replaceKeys(budgetId, stuckOn)
                    }
                if (replaced == PlanningStartOver.DONE) planning.keyring.takeRecoveryKeyPrompt(budgetId)
                replaced
            }
        if (outcome != PlanningStartOver.UPDATE_SERVER) planning.sync(budgetId, began)
        return outcome
    }

    private suspend fun replaceKeys(
        budgetId: String,
        stuckOn: String,
    ): PlanningStartOver =
        recoverExpected(
            {
                var outcome = PlanningStartOver.FAILED
                planning.route.run(budgetId) { transport ->
                    outcome =
                        withContext(Dispatchers.Default) {
                            replaceKeysToStartOver(planning.keyring, planning.planningSync(budgetId, transport), budgetId, stuckOn)
                        }
                }
                outcome
            },
        ) { error -> if (error is PlanningResetUnsupportedException) PlanningStartOver.UPDATE_SERVER else PlanningStartOver.FAILED }
}

/**
 * Why starting over can't go ahead given how the server encrypts the budget now, or null when it can: the budget is
 * unencrypted and not open here with an Actual key, or encrypted with the key this device has it open with. The new
 * planning key starts under a new recovery key either way, and the next sync moves it under that Actual key.
 */
internal fun startOverRefusal(
    encryption: ServerBudgetEncryption?,
    openWithBudgetKey: Boolean,
): PlanningStartOver? =
    when {
        encryption == null -> PlanningStartOver.NEEDS_SERVER
        encryption == ServerBudgetEncryption.THIS_KEY -> null
        encryption == ServerBudgetEncryption.OFF && !openWithBudgetKey -> null
        else -> PlanningStartOver.FAILED
    }
