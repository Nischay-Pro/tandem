package app.tandemforactual.ui.core.automation

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.PreferenceWriteLock
import app.tandemforactual.ui.core.BIOMETRIC_LOCK_ENABLED_KEY
import app.tandemforactual.ui.core.PRIVACY_MODE_ENABLED_KEY
import app.tandemforactual.ui.core.SELECTED_BUDGET_ENCRYPTED_KEY
import app.tandemforactual.ui.core.SELECTED_BUDGET_ID_KEY
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.platform.IosEncryptedBudgetVault
import app.tandemforactual.ui.core.platform.IosInboxFile
import app.tandemforactual.ui.core.platform.iosCountingPlan
import app.tandemforactual.ui.core.platform.iosReadablePassword
import app.tandemforactual.ui.core.platform.iosTandemDatabase
import app.tandemforactual.ui.core.platform.postIosReadOnlyRefusal
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.automation_approve_open
import app.tandemforactual.ui.generated.resources.automation_approved
import app.tandemforactual.ui.generated.resources.automation_cleared_already
import app.tandemforactual.ui.generated.resources.automation_cleared_done
import app.tandemforactual.ui.generated.resources.automation_ios_locked
import app.tandemforactual.ui.generated.resources.automation_ios_unexpected
import app.tandemforactual.ui.generated.resources.automation_undo_changed
import app.tandemforactual.ui.generated.resources.automation_undo_deleting
import app.tandemforactual.ui.generated.resources.automation_undo_removed
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString

/** A transaction Shortcuts or Siri added; [repeated] when its external ID was already used, so nothing new was added. */
data class IosAutomationAdded(
    val budgetId: String,
    val transactionId: String,
    val summary: String,
    val repeated: Boolean,
    val sealed: Boolean,
    val held: Boolean,
)

data class IosAutomationFailure(
    val code: Int,
    val message: String,
)

/** What undoing an automated transaction did; [syncNeeded] when its deletion still has to reach Actual. */
data class IosAutomationUndone(
    val message: String,
    val syncNeeded: Boolean,
)

/**
 * Shortcuts and Siri reach the open budget only through here, under the same Settings → Automation rules as Tasker.
 * Every call answers exactly once through its callback and never throws into Swift.
 */
object IosAutomation {
    const val SOURCE = "Shortcuts"

    /** Adds a transaction through the outbox; [amount] is signed plain decimal text, such as "-12.4". */
    fun add(
        amount: String,
        payee: String?,
        category: String?,
        account: String?,
        date: String?,
        notes: String?,
        cleared: Boolean,
        externalId: String?,
        budget: String?,
        completion: (IosAutomationAdded?, IosAutomationFailure?) -> Unit,
    ) = save(
        AutomationTransactionInput(
            amount = amount,
            payee = payee,
            category = category,
            account = account,
            date = date,
            notes = notes,
            cleared = cleared.toString(),
            externalId = externalId,
            amountFormat = AutomationAmountFormat.PLAIN,
        ),
        budget,
        completion,
    )

    /** Moves money from [fromAccount] to [toAccount] through the outbox; [amount] is plain decimal text, such as "250". */
    fun transfer(
        amount: String,
        fromAccount: String,
        toAccount: String,
        date: String?,
        notes: String?,
        externalId: String?,
        budget: String?,
        completion: (IosAutomationAdded?, IosAutomationFailure?) -> Unit,
    ) = save(
        AutomationTransactionInput(
            amount = amount,
            account = fromAccount,
            date = date,
            notes = notes,
            externalId = externalId,
            amountFormat = AutomationAmountFormat.PLAIN,
            transferTo = toAccount,
        ),
        budget,
        completion,
    )

    /**
     * Logs a Wallet tap-to-pay purchase in the account linked to [card] under Settings → Automation → Tap to pay;
     * [amount] is the text Wallet gave, such as "$4.50".
     */
    fun logCardPayment(
        amount: String,
        merchant: String?,
        card: String?,
        completion: (IosAutomationAdded?, IosAutomationFailure?) -> Unit,
    ) = save(completion, budget = null) { preferences, target -> cardPaymentInput(preferences, target.budgetId, amount, merchant, card) }

    private fun save(
        input: AutomationTransactionInput,
        budget: String?,
        completion: (IosAutomationAdded?, IosAutomationFailure?) -> Unit,
    ) = save(completion, budget) { _, _ -> input }

    private fun save(
        completion: (IosAutomationAdded?, IosAutomationFailure?) -> Unit,
        budget: String?,
        prepare: (Map<String, String>, AutomationTarget) -> AutomationTransactionInput,
    ) = answer(completion) {
        val preferences = AppPreferencesStore(iosTandemDatabase).read()
        val target = automationTarget(preferences, AutomationKind.WRITE, budget)
        val input = prepare(preferences, target)
        val now = Clock.System.now().toEpochMilliseconds()
        val added =
            if (target.encrypted) {
                val inbox = IosInboxFile.forBudget(target.budgetId)
                sealAutomatedTransaction(iosTandemDatabase, inbox, target.budgetId, input, SOURCE, platformTodayIsoDate(), now)
            } else {
                addAutomatedTransaction(
                    iosTandemDatabase,
                    target.budgetId,
                    input,
                    SOURCE,
                    platformTodayIsoDate(),
                    now,
                    reviewFirst = AutomationAccess.reviewFirst(preferences),
                )
            }
        IosAutomationAdded(
            target.budgetId,
            added.transactionId,
            added.notificationSummary(
                hideAmounts = preferences[PRIVACY_MODE_ENABLED_KEY]?.toBooleanStrictOrNull() == true,
                hideNames = preferences.hidesNames(),
            ),
            added.repeated,
            added.sealed,
            added.held,
        )
    }

    /** Marks [transactionId] cleared, answering with what to say; an encrypted budget's are left for Tandem. */
    fun markCleared(
        transactionId: String,
        budget: String?,
        completion: (String?, IosAutomationFailure?) -> Unit,
    ) = answer(completion) {
        val target = automationTarget(AppPreferencesStore(iosTandemDatabase).read(), AutomationKind.WRITE, budget)
        if (target.encrypted) throw lockedBudget()
        val now = Clock.System.now().toEpochMilliseconds()
        if (markAutomatedTransactionCleared(iosTandemDatabase, target.budgetId, transactionId, now)) {
            getString(Res.string.automation_cleared_done)
        } else {
            getString(Res.string.automation_cleared_already)
        }
    }

    /** Approves a transaction held for review from its notification, answering with what to say. */
    fun approve(
        budgetId: String,
        transactionId: String,
        completion: (String) -> Unit,
    ) {
        automationScope.launch {
            val approved =
                runCatching {
                    withReadableBudget(budgetTarget(budgetId)) { database ->
                        val now = Clock.System.now().toEpochMilliseconds()
                        approveHeldTransaction(database, budgetId, transactionId, now, PreferenceWriteLock(iosTandemDatabase))
                    }
                }.getOrDefault(false)
            completion(getString(if (approved) Res.string.automation_approved else Res.string.automation_approve_open))
        }
    }

    fun undo(
        budgetId: String,
        transactionId: String,
        completion: (IosAutomationUndone) -> Unit,
    ) {
        automationScope.launch {
            val result =
                runCatching {
                    val now = Clock.System.now().toEpochMilliseconds()
                    if (withdrawSealedTransaction(IosInboxFile.forBudget(budgetId), budgetId, transactionId)) {
                        AutomationUndo.REMOVED
                    } else {
                        val writeLock = PreferenceWriteLock(iosTandemDatabase)
                        withReadableBudget(budgetTarget(budgetId)) { database ->
                            undoAutomatedTransaction(database, budgetId, transactionId, now, writeLock)
                        }
                    }
                }.onFailure { if ((it as? AutomationException)?.code == AutomationErrorCode.READ_ONLY) postIosReadOnlyRefusal() }
                    .getOrNull()
            completion(
                when (result) {
                    AutomationUndo.REMOVED -> {
                        IosAutomationUndone(getString(Res.string.automation_undo_removed), syncNeeded = false)
                    }

                    AutomationUndo.DELETING -> {
                        IosAutomationUndone(getString(Res.string.automation_undo_deleting), syncNeeded = true)
                    }

                    else -> {
                        IosAutomationUndone(getString(Res.string.automation_undo_changed), syncNeeded = false)
                    }
                },
            )
        }
    }

    /** Background sync may have moved a sealed entry into the encrypted budget's own database, so undo looks there. */
    private suspend fun budgetTarget(budgetId: String): AutomationTarget {
        val preferences = AppPreferencesStore(iosTandemDatabase).read()
        val encrypted =
            if (budgetId == preferences[SELECTED_BUDGET_ID_KEY]) {
                preferences[SELECTED_BUDGET_ENCRYPTED_KEY]?.toBooleanStrictOrNull() == true
            } else {
                AutomationBudgets.decode(preferences).firstOrNull { it.id == budgetId }?.encrypted == true
            }
        return AutomationTarget(budgetId, encrypted)
    }
}

/** Budget numbers and names Shortcuts, Siri and Spotlight may read, under the same rules as [IosAutomation]. */
object IosAutomationReads {
    /** This month's left to spend from this device's copy, for [categoryId] or the whole budget. */
    fun leftToSpend(
        categoryId: String?,
        categoryName: String?,
        budget: String?,
        completion: (AutomationLeftToSpend?, IosAutomationFailure?) -> Unit,
    ) = answer(completion) {
        val preferences = AppPreferencesStore(iosTandemDatabase).read()
        val target = automationTarget(preferences, AutomationKind.READ, budget)
        withReadableBudget(target) { database ->
            val plan = iosCountingPlan(database, target.budgetId, preferences)
            readAutomationBudget(database, target.budgetId, AutomationReadInput(category = categoryId), platformTodayIsoDate(), plan)
                .leftToSpend(categoryName?.takeIf { categoryId != null })
        }
    }

    /** [accountId]'s balance from this device's copy, with edits not yet synced. */
    fun accountBalance(
        accountId: String,
        accountName: String,
        budget: String?,
        completion: (AutomationAccountBalance?, IosAutomationFailure?) -> Unit,
    ) = answer(completion) {
        val preferences = AppPreferencesStore(iosTandemDatabase).read()
        val target = automationTarget(preferences, AutomationKind.READ, budget)
        withReadableBudget(target) { database ->
            val plan = iosCountingPlan(database, target.budgetId, preferences)
            readAutomationBudget(database, target.budgetId, AutomationReadInput(account = accountId), platformTodayIsoDate(), plan)
                .accountBalance(accountName)
        }
    }

    /** Answers a question asked in someone's own words, once the on-device model shaped it, from this device's copy. */
    fun ask(
        ask: String,
        category: String?,
        account: String?,
        period: String?,
        averageMonths: String?,
        budget: String?,
        completion: (AutomationAnswer?, IosAutomationFailure?) -> Unit,
    ) = answer(completion) {
        val preferences = AppPreferencesStore(iosTandemDatabase).read()
        val target = automationTarget(preferences, AutomationKind.READ, budget)
        val question = AutomationQuestion(ask, category, account, period, averageMonths?.trim()?.toIntOrNull())
        withReadableBudget(target) { database ->
            val plan = iosCountingPlan(database, target.budgetId, preferences)
            answerAutomationQuestion(database, target.budgetId, question, platformTodayIsoDate(), plan)
        }
    }

    /** The names Ask Tandem may show the on-device model: only once reading budget numbers is allowed right now. */
    fun questionNames(
        budget: String?,
        completion: (AutomationRecords?, IosAutomationFailure?) -> Unit,
    ) = answer(completion) {
        val target = automationTarget(AppPreferencesStore(iosTandemDatabase).read(), AutomationKind.READ, budget)
        withReadableBudget(target) { database -> automationRecords(database, target.budgetId) }
    }

    /**
     * The names Spotlight may index: only while reads are allowed and neither app lock nor Hide budget amounts is on, and
     * never an encrypted budget's.
     */
    fun spotlightRecords(completion: (AutomationRecords) -> Unit) {
        automationScope.launch {
            val records =
                runCatching {
                    val preferences = AppPreferencesStore(iosTandemDatabase).read()
                    val hidden =
                        preferences[BIOMETRIC_LOCK_ENABLED_KEY]?.toBooleanStrictOrNull() == true ||
                            preferences[PRIVACY_MODE_ENABLED_KEY]?.toBooleanStrictOrNull() == true
                    val target = automationNamesTarget(preferences).takeIf { AutomationAccess.readsAllowed(preferences) && !hidden }
                    target?.let { automationRecords(iosTandemDatabase, it.budgetId) }
                }.getOrNull()
            completion(records ?: AutomationRecords(emptyList(), emptyList(), emptyList()))
        }
    }

    /**
     * Accounts and categories to offer; empty while both opt-ins are off, app lock or Hide budget amounts is on, or an
     * encrypted budget may not be read locked.
     */
    fun records(
        budget: String?,
        completion: (AutomationRecords) -> Unit,
    ) {
        automationScope.launch {
            val records =
                runCatching {
                    val preferences = AppPreferencesStore(iosTandemDatabase).read()
                    val budgetId = budget?.let { AutomationBudgets.find(preferences, it).id } ?: preferences[SELECTED_BUDGET_ID_KEY]
                    val readable = budgetId?.let { iosReadablePassword(it) } != null
                    val target = automationNamesTarget(preferences, encryptedReadable = readable, budgetId = budgetId)
                    target?.let { withReadableBudget(it) { database -> automationRecords(database, it.budgetId) } }
                }.getOrNull()
            completion(records ?: AutomationRecords(emptyList(), emptyList(), emptyList()))
        }
    }

    /** The budgets Shortcuts may offer: none while both automation opt-ins are off. */
    fun budgets(completion: (List<AutomationBudget>) -> Unit) {
        automationScope.launch {
            val budgets =
                runCatching {
                    val preferences = AppPreferencesStore(iosTandemDatabase).read()
                    val allowed = AutomationAccess.writesAllowed(preferences) || AutomationAccess.readsAllowed(preferences)
                    if (allowed) AutomationBudgets.decode(preferences) else emptyList()
                }.getOrNull()
            completion(budgets.orEmpty())
        }
    }
}

private val automationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

/**
 * Runs [block] on [target]'s data. An encrypted budget opens only with the password the person allowed widgets,
 * Siri and Shortcuts to use while it's locked; otherwise the call asks them to open Tandem.
 */
private suspend fun <T> withReadableBudget(
    target: AutomationTarget,
    block: suspend (TandemDatabase) -> T,
): T {
    if (!target.encrypted) return block(iosTandemDatabase)
    val database =
        iosReadablePassword(target.budgetId)?.let { IosEncryptedBudgetVault().open(target.budgetId, it) }
            ?: throw lockedBudget()
    return try {
        block(database)
    } finally {
        database.close()
    }
}

private fun <T : Any> answer(
    completion: (T?, IosAutomationFailure?) -> Unit,
    block: suspend () -> T,
) {
    automationScope.launch {
        val outcome = runCatching { block() }
        if ((outcome.exceptionOrNull() as? AutomationException)?.code == AutomationErrorCode.READ_ONLY) postIosReadOnlyRefusal()
        val failure =
            outcome.exceptionOrNull()?.let { error ->
                (error as? AutomationException)?.let {
                    IosAutomationFailure(it.code, it.loadMessage(AppPreferencesStore(iosTandemDatabase).read().hidesNames()))
                }
                    ?: IosAutomationFailure(AutomationErrorCode.SAVE_FAILED, getString(Res.string.automation_ios_unexpected))
            }
        completion(outcome.getOrNull(), failure)
    }
}

private fun lockedBudget() = AutomationException(AutomationErrorCode.BUDGET_LOCKED, uiText(Res.string.automation_ios_locked))
