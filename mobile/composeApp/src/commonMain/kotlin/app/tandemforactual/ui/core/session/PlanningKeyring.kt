package app.tandemforactual.ui.core.session

import app.tandemforactual.data.planning.PlanningCipher
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * Each budget's random planning key, kept in the Keystore or Keychain-backed store. Without a store, keys last only as
 * long as the process, which is what tests want.
 */
@OptIn(ExperimentalEncodingApi::class)
internal class PlanningKeyring private constructor(
    private val entries: KeyringEntries,
    private val recovery: StoredRecoveryKeys,
    private val startOver: StoredStartOverMarks,
) : RecoveryKeys by recovery,
    StartOverMarks by startOver {
    constructor(store: DeviceCredentialStore?) : this(KeyringEntries(store))

    private constructor(entries: KeyringEntries) : this(entries, StoredRecoveryKeys(entries), StoredStartOverMarks(entries))

    /** The budget's planning key, created the first time it's needed. */
    fun key(budgetId: String): ByteArray = Base64.decode(entries.valueOrPut(budgetId) { Base64.encode(PlanningCipher.newKey()) })

    fun cipherFor(budgetId: String): PlanningCipher = PlanningCipher(key(budgetId))

    /** The budget's planning key when this device has one, without creating one. */
    fun existingKey(budgetId: String): ByteArray? = entries.value(budgetId)?.let(Base64::decode)

    /** Adopts the key another device shared, after the local records have been re-sealed with it. */
    fun replaceKey(
        budgetId: String,
        key: ByteArray,
    ) = entries.set(budgetId, Base64.encode(key))

    /** Gives [to] the keys of [from], the same Actual file before a sync reset, where it has none of its own. */
    fun carry(
        from: String,
        to: String,
    ) {
        for (name in listOf({ id: String -> id }, recovery::entryName)) {
            entries.value(name(from))?.let { old -> entries.valueOrPut(name(to)) { old } }
        }
        recovery.writes.written(to)
    }

    fun forget(budgetId: String) {
        entries.remove(setOf(budgetId) + recovery.entryNames(budgetId) + startOver.entryNames(budgetId))
        startOver.writes.written(budgetId)
        recovery.writes.written(budgetId)
    }

    fun forgetAll() {
        entries.clear()
        startOver.writes.allWritten()
        recovery.writes.allWritten()
    }
}
