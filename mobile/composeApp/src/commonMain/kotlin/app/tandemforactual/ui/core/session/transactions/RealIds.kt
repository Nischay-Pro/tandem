package app.tandemforactual.ui.core.session.transactions

import app.tandemforactual.ui.core.state.NewSplitPart

/** [id] as Actual knows it: the real id of a record made a moment ago, else [id] itself. */
internal fun Map<String, String>.real(id: String?): String? = id?.let { this[it] ?: it }

internal fun Map<String, String>.realAccount(id: String): String = this[id] ?: id

internal fun newTransactionIds(
    accountId: String,
    payeeId: String?,
    categoryId: String?,
    splitLines: List<NewSplitPart>?,
): List<String?> = listOf(accountId, payeeId, categoryId) + splitLines.orEmpty().flatMap { listOf(it.categoryId, it.payeeId) }

internal fun List<NewSplitPart>.withRealIds(created: Map<String, String>): List<NewSplitPart> =
    map { it.copy(categoryId = created.real(it.categoryId), payeeId = created.real(it.payeeId)) }
