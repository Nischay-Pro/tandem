package app.tandemforactual.data.formula

import app.tandemforactual.data.counting.TRANSFER_ACCOUNT_KEYS
import kotlinx.serialization.json.JsonObject

internal fun transferAccountsByPayee(payees: List<JsonObject>): Map<String?, String?> =
    payees.associate { payee -> payee.field("id") to TRANSFER_ACCOUNT_KEYS.firstNotNullOfOrNull { payee.field(it) } }
