package app.tandemforactual.ui.core.session

import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.database.ActualBudgetFiles
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

internal const val SEALED_COPY_PASSWORD = "budget-secret"

/** An encrypted copy whose key was made with Node's crypto from [SEALED_COPY_PASSWORD]. */
internal object SealedCopy : ActualBudgetFiles {
    override val canSeal = true

    override fun sealedKeyInfo(budgetId: String): String {
        val test =
            buildJsonObject {
                put("value", "kqk5F9rPn/XdOTg4p9mtIq2eDg==")
                putJsonObject("meta") {
                    put("iv", "AAECAwQFBgcICQoL")
                    put("authTag", "enrpLX31X8XrJ/bPJQxKkA==")
                }
            }
        return buildJsonObject {
            put("id", "key-1")
            put("salt", "c2FsdC1mb3ItdGFuZGVt")
            put("test", test.toString())
        }.toString()
    }

    override fun open(budgetId: String): ActualDatabase? = null

    override fun install(
        budgetId: String,
        bytes: ByteArray,
    ): ActualDatabase = error("Nothing is downloaded")

    override fun remove(budgetId: String) = Unit

    override fun snapshot(
        budgetId: String,
        write: (path: String) -> Unit,
    ): ByteArray = ByteArray(0)

    override fun retire(
        budgetId: String,
        label: String,
    ) = Unit
}
