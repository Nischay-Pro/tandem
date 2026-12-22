package app.tandemforactual.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.APP_LINK_PREFIX
import app.tandemforactual.ui.core.MOVE_MONEY_SHORTCUT
import app.tandemforactual.ui.core.NEW_TRANSACTION_SHORTCUT
import app.tandemforactual.ui.core.SCAN_RECEIPT_SHORTCUT
import app.tandemforactual.ui.core.platform.PickedStatementFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Features that launcher shortcuts, assistants and automation apps can open directly. */
enum class QuickAction(
    val slug: String,
) {
    ADD_TRANSACTION("add-transaction"),
    SCAN_RECEIPT(SCAN_RECEIPT_SHORTCUT),
    BUDGET_CHECKUP("budget-checkup"),
    ACCOUNTS("accounts"),
    REVIEW_TRANSACTIONS("review-transactions"),
    MOVE_MONEY(MOVE_MONEY_SHORTCUT),
    BILL("bill"),
    SUBSCRIPTIONS("subscriptions"),
    READ_ONLY("read-only"),
    RECEIPT_PHOTOS("receipt-photos"),
    ;

    val link: String get() = "$APP_LINK_PREFIX$slug"

    companion object {
        fun fromSlug(slug: String?): QuickAction? {
            val normalized =
                slug
                    ?.trim()
                    ?.lowercase()
                    ?.replace(' ', '-')
                    ?.replace('_', '-') ?: return null
            return entries.firstOrNull { it.slug == normalized } ?: FEATURE_ALIASES[normalized]
        }

        /** Reads links shaped like `app.tandemforactual://open/scan-receipt`. */
        fun fromLink(link: String?): QuickAction? {
            if (link == null || !link.startsWith(APP_LINK_PREFIX, ignoreCase = true)) return null
            val slug =
                link
                    .substring(APP_LINK_PREFIX.length)
                    .substringBefore('?')
                    .substringBefore('#')
                    .trimEnd('/')
            return fromSlug(slug)
        }
    }
}

private val FEATURE_ALIASES =
    mapOf(
        "transaction" to QuickAction.ADD_TRANSACTION,
        NEW_TRANSACTION_SHORTCUT to QuickAction.ADD_TRANSACTION,
        "receipt" to QuickAction.SCAN_RECEIPT,
        "checkup" to QuickAction.BUDGET_CHECKUP,
        "account" to QuickAction.ACCOUNTS,
    )

private fun linkParameter(
    link: String,
    name: String,
): String? =
    link
        .substringAfter('?', "")
        .substringBefore('#')
        .split('&')
        .firstOrNull { it.substringBefore('=') == name }
        ?.substringAfter('=', "")
        ?.takeIf(String::isNotEmpty)

/** Shortcuts ask for a feature here; the app opens it once a budget is ready, behind the app lock. */
object QuickActionEvents {
    private val mutableAddTransaction = MutableStateFlow(false)
    private val mutableDestination = MutableStateFlow<QuickAction?>(null)

    val addTransactionRequested: StateFlow<Boolean> = mutableAddTransaction

    internal val destinationRequested: StateFlow<QuickAction?> = mutableDestination

    internal val sharedText = Handoff<String>()
    internal val sharedReceiptPhoto = Handoff<String>()
    internal val sharedStatement = Handoff<PickedStatementFile>()

    /** A statement opened in Tandem is still being read; Accounts says so until it arrives or fails. */
    internal var readingStatement by mutableStateOf(false)
    internal val quickAddDraft = Handoff<QuickAddDraft>()
    internal val requestedAccountId = Handoff<String>()
    internal val moveMoneyDraft = Handoff<MoveMoneyDraft>()
    internal val billScheduleId = Handoff<String>()
    private var receiptScan = false

    /** Opens a new transaction, in [accountId] when that account is open in the budget. */
    fun requestAddTransaction(accountId: String? = null) {
        receiptScan = false
        quickAddDraft.put(null)
        requestedAccountId.put(accountId?.takeIf(String::isNotBlank))
        mutableAddTransaction.value = true
    }

    fun open(action: QuickAction) {
        when (action) {
            QuickAction.ADD_TRANSACTION -> {
                requestAddTransaction()
            }

            QuickAction.SCAN_RECEIPT -> {
                receiptScan = true
                quickAddDraft.put(null)
                requestedAccountId.put(null)
                mutableAddTransaction.value = true
            }

            QuickAction.BUDGET_CHECKUP, QuickAction.ACCOUNTS, QuickAction.REVIEW_TRANSACTIONS, QuickAction.MOVE_MONEY, QuickAction.BILL,
            QuickAction.SUBSCRIPTIONS, QuickAction.READ_ONLY, QuickAction.RECEIPT_PHOTOS,
            -> {
                mutableDestination.value = action
            }
        }
    }

    /** Opens the feature a deep link names, returning false for links that aren’t feature links. */
    fun openLink(link: String): Boolean {
        val action = QuickAction.fromLink(link) ?: return false
        when (action) {
            QuickAction.ADD_TRANSACTION -> {
                requestAddTransaction(linkParameter(link, "account"))
                quickAddDraft.put(QuickAddDraft.fromLink(link))
            }

            QuickAction.MOVE_MONEY -> {
                moveMoneyDraft.put(MoveMoneyDraft.fromLink(link))
                open(action)
            }

            QuickAction.BILL -> {
                billScheduleId.put(quickAddParameter(link, "id")?.substringBefore('@')?.takeIf(String::isNotBlank))
                open(action)
            }

            else -> {
                open(action)
            }
        }
        return true
    }

    /** Opens a new transaction prefilled from text shared into Tandem, such as a bank alert. */
    fun shareText(text: String) {
        sharedText.put(text)
        receiptScan = false
        quickAddDraft.put(null)
        requestedAccountId.put(null)
        mutableAddTransaction.value = true
    }

    /** Opens a new transaction and reads the receipt photo shared into Tandem. */
    fun shareReceiptPhoto(reference: String) {
        sharedReceiptPhoto.put(reference)
        receiptScan = false
        quickAddDraft.put(null)
        requestedAccountId.put(null)
        mutableAddTransaction.value = true
    }

    /** Opens Accounts so the person can choose where the shared statement goes. */
    internal fun shareStatement(file: PickedStatementFile) {
        sharedStatement.put(file)
        mutableDestination.value = QuickAction.ACCOUNTS
    }

    internal fun consumeReceiptScan(): Boolean = receiptScan.also { receiptScan = false }

    internal fun consumeAddTransaction(): Boolean {
        val requested = mutableAddTransaction.value
        mutableAddTransaction.value = false
        return requested
    }

    internal fun consumeDestination(): QuickAction? = mutableDestination.value.also { mutableDestination.value = null }
}
