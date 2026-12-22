package app.tandemforactual.data.json

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int as libraryInt
import kotlinx.serialization.json.intOrNull as libraryIntOrNull
import kotlinx.serialization.json.long as libraryLong
import kotlinx.serialization.json.longOrNull as libraryLongOrNull

/** The library reads past the end of text such as `"8`, a quote that never closes, instead of refusing it. */
private val JsonPrimitive.hasUnclosedQuote: Boolean
    get() = content.count { it == '"' } == 1

val JsonPrimitive.longOrNull: Long? get() = if (hasUnclosedQuote) null else libraryLongOrNull

val JsonPrimitive.intOrNull: Int? get() = if (hasUnclosedQuote) null else libraryIntOrNull

val JsonPrimitive.long: Long get() = closedNumber().libraryLong

val JsonPrimitive.int: Int get() = closedNumber().libraryInt

private fun JsonPrimitive.closedNumber(): JsonPrimitive =
    if (hasUnclosedQuote) throw NumberFormatException("$content is not a number") else this
