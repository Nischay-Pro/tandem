package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.global.retirement.MaritalStatus
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Whether the person is single or married, set once in retirement setup and used by every plan. Kept only in Tandem. */
object MaritalStatusRecord {
    const val TYPE = "planning.marital_status"
    const val ID = "marital_status"
    const val FIELD = "maritalStatus"

    fun toJson(status: MaritalStatus): JsonObject = jsonOf(FIELD to JsonPrimitive(status.name))

    fun fromJson(body: JsonObject): MaritalStatus? = body.text(FIELD)?.let { name -> MaritalStatus.entries.firstOrNull { it.name == name } }
}
