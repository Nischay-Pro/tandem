package app.tandemforactual.ui.core.session

import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningKeys
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.coroutines.flow.StateFlow

private const val RECOVERY_KEY_HEX_DIGITS = 64
private const val RECOVERY_KEY_GROUP_DIGITS = 8

internal interface RecoveryKeys {
    /** The secret that wraps the planning key for a budget without Actual encryption; share it to add a device. */
    fun recoveryKey(budgetId: String): ByteArray

    /** The recovery key this device already holds, without making one. */
    fun storedRecoveryKey(budgetId: String): ByteArray?

    fun setRecoveryKey(
        budgetId: String,
        key: ByteArray,
    )

    /** Per budget, changes whenever any keyring in this process writes its recovery key or marks it saved. */
    val recoveryKeyVersions: StateFlow<Map<String, Int>>

    /** The recovery key in use before a key replacement, kept until the replacement reaches the server. */
    fun previousRecoveryKey(budgetId: String): ByteArray?

    fun setPreviousRecoveryKey(
        budgetId: String,
        key: ByteArray?,
    )

    /** Whether the person said they saved the budget's current recovery key; a new key needs saving again. */
    fun recoveryKeySaved(budgetId: String): Boolean

    fun markRecoveryKeySaved(budgetId: String)

    /** Takes the one chance to ask to save the budget's current recovery key: true the first time for each key, never after. */
    fun takeRecoveryKeyPrompt(budgetId: String): Boolean
}

private val recoveryKeyWrites = KeyringWrites()

@OptIn(ExperimentalEncodingApi::class)
internal class StoredRecoveryKeys(
    private val entries: KeyringEntries,
) : RecoveryKeys {
    val writes = recoveryKeyWrites

    fun entryName(budgetId: String) = "recovery:$budgetId"

    fun entryNames(budgetId: String) =
        setOf(entryName(budgetId), "previous-recovery:$budgetId", "recovery-saved:$budgetId", "recovery-prompted:$budgetId")

    override fun recoveryKey(budgetId: String): ByteArray =
        Base64.decode(entries.valueOrPut(entryName(budgetId)) { Base64.encode(PlanningCipher.newKey()) })

    override fun storedRecoveryKey(budgetId: String): ByteArray? = entries.value(entryName(budgetId))?.let(Base64::decode)

    override fun setRecoveryKey(
        budgetId: String,
        key: ByteArray,
    ) {
        entries.set(entryName(budgetId), Base64.encode(key))
        writes.written(budgetId)
    }

    override val recoveryKeyVersions = writes.versions

    override fun previousRecoveryKey(budgetId: String): ByteArray? = entries.value("previous-recovery:$budgetId")?.let(Base64::decode)

    override fun setPreviousRecoveryKey(
        budgetId: String,
        key: ByteArray?,
    ) = entries.set("previous-recovery:$budgetId", key?.let(Base64::encode))

    override fun recoveryKeySaved(budgetId: String): Boolean =
        entries.value("recovery-saved:$budgetId") == PlanningKeys.keyId(recoveryKey(budgetId))

    override fun markRecoveryKeySaved(budgetId: String) {
        entries.set("recovery-saved:$budgetId", PlanningKeys.keyId(recoveryKey(budgetId)))
        writes.written(budgetId)
    }

    override fun takeRecoveryKeyPrompt(budgetId: String): Boolean =
        entries.putIfChanged("recovery-prompted:$budgetId", PlanningKeys.keyId(recoveryKey(budgetId)))
}

/**
 * The recovery key to show as this budget's: after a sync, or one kept from before that no sync has refused. None is made
 * on a guess, since a new key would not open what is already shared.
 */
internal fun RecoveryKeys.fittingRecoveryKey(
    budgetId: String,
    status: PlanningSyncStatus,
): String? =
    when (status) {
        PlanningSyncStatus.NEEDS_RECOVERY_KEY -> null
        PlanningSyncStatus.SYNCED -> recoveryKey(budgetId)
        else -> storedRecoveryKey(budgetId)
    }?.let(::formatRecoveryKey)

/** Shows a recovery key as eight groups of eight hex digits, easy to read aloud or type. */
internal fun formatRecoveryKey(key: ByteArray): String = key.toHexString().chunked(RECOVERY_KEY_GROUP_DIGITS).joinToString(" ")

internal fun parseRecoveryKey(text: String): ByteArray? {
    val hex = text.filter { !it.isWhitespace() && it != '-' }.lowercase()
    if (hex.length != RECOVERY_KEY_HEX_DIGITS || hex.any { it !in "0123456789abcdef" }) return null
    return hex.hexToByteArray()
}
