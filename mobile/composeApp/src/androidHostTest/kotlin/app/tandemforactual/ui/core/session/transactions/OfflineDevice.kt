package app.tandemforactual.ui.core.session.transactions

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.closeBudgetAccount
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.EncryptedActualServer
import app.tandemforactual.ui.core.session.FIRST_PRINCIPAL
import app.tandemforactual.ui.core.session.FIRST_SERVER
import app.tandemforactual.ui.core.session.SEALED_COPY_PASSWORD
import app.tandemforactual.ui.core.session.SealedFilesOnDisk
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.firstOwner
import app.tandemforactual.ui.core.session.memoryCredentialStore
import app.tandemforactual.ui.core.session.newDatabase
import app.tandemforactual.ui.core.session.restoreStoredSession
import app.tandemforactual.ui.core.session.stopWork
import app.tandemforactual.ui.core.session.storedSession
import app.tandemforactual.ui.core.session.stringValue
import app.tandemforactual.ui.core.state.NewSplitPart
import app.tandemforactual.ui.core.state.recordBody
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

internal const val OFFLINE_BUDGET = "budget-1"
internal const val OFFLINE_WAIT_MILLIS = 10_000L

/** A phone on [server] with its own database, signed in and holding the encrypted budget. */
internal class OfflineDevice(
    private val server: EncryptedActualServer,
    val database: TandemDatabase = newDatabase(),
) {
    val api = TandemApiClient(http = server.http, budgetFiles = SealedFilesOnDisk())
    val session: TandemMobileSession

    init {
        runBlocking { AppPreferencesStore(database).putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, firstOwner) }
        session =
            TandemMobileSession(
                api,
                database,
                { 1_000L },
                memoryCredentialStore(storedSession(FIRST_SERVER, FIRST_PRINCIPAL)),
                currentDateIso = { platformTodayIsoDate() },
            )
    }

    suspend fun open() {
        session.restoreStoredSession()
        assertNotNull(session.synchronize(OFFLINE_BUDGET, SEALED_COPY_PASSWORD))
    }

    /** Fails, rather than hangs, when the save waits for the network. */
    suspend fun save(
        account: String,
        notes: String,
        payeeId: String? = null,
        isTransfer: Boolean = false,
        splitLines: List<NewSplitPart>? = null,
        replaces: String? = null,
        amount: String = "-12.50",
        operationId: String = Uuid.random().toString(),
    ): Boolean {
        val saving =
            session.sessionScope.async {
                session.transactions.createTransaction(
                    OFFLINE_BUDGET,
                    account,
                    payeeId,
                    null,
                    amount,
                    "2026-11-12",
                    notes,
                    SEALED_COPY_PASSWORD,
                    isTransfer = isTransfer,
                    splitLines = splitLines,
                    transactionId = operationId,
                    operationId = operationId,
                    replacesOperationId = replaces,
                )
            }
        return withTimeout(OFFLINE_WAIT_MILLIS) { saving.await() }
    }

    /** Saves into [account] after another device closed it, and waits for the refusal. */
    suspend fun rejected(
        account: String,
        splitLines: List<NewSplitPart>? = null,
        amount: String = "-12.50",
        alsoNotes: String? = null,
    ): OutboxOperationEntity {
        onOfflineDevice(server) { other -> other.api.closeBudgetAccount(OFFLINE_BUDGET, account, null, null, SEALED_COPY_PASSWORD) }
        assertTrue(save(account, "Groceries", splitLines = splitLines, amount = amount))
        alsoNotes?.let { assertTrue(save(account, it)) }
        val saves = if (alsoNotes == null) 1 else 2
        awaitUntil { turnedDown() != null && session.pendingWrites.count { it.status == "rejected" } == saves }
        session.synchronize(OFFLINE_BUDGET, SEALED_COPY_PASSWORD)
        session.loadLocalRecords(OFFLINE_BUDGET)
        assertEquals(saves, session.pendingWrites.size)
        return session.pendingWrites.single { "Groceries" in it.patchJson }
    }

    fun transferPayee(accountId: String): String =
        session.payeeRecords.first { it.recordBody()?.stringValue("transfer_acct") == accountId }.recordId

    suspend fun awaitUntil(done: suspend () -> Boolean) = withTimeout(OFFLINE_WAIT_MILLIS) { while (!done()) delay(10) }

    suspend fun awaitSent() = awaitUntil { session.pendingWrites.all { it.status == "discarded" } && !session.isSyncing }

    fun turnedDown() = session.transactions.turnedDownNotice(OFFLINE_BUDGET, session.pendingWrites)

    fun notices() = session.transactions.undoNotices.map { it.message }
}

/** Runs [work] on a fresh phone and closes it again. */
internal suspend fun <T> onOfflineDevice(
    server: EncryptedActualServer,
    work: suspend (OfflineDevice) -> T,
): T {
    val device = OfflineDevice(server)
    return try {
        device.open()
        work(device)
    } finally {
        device.session.stopWork()
        device.database.close()
    }
}
