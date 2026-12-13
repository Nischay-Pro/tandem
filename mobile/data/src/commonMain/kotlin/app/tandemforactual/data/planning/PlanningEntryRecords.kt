package app.tandemforactual.data.planning

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

fun PlanningStore.transactionTemplates(): Flow<List<TransactionTemplate>> =
    observe(TransactionTemplate.TYPE).map { list ->
        list.mapNotNull { (id, body) -> TransactionTemplate.fromJson(id, body) }.sortedBy { it.payeeName.lowercase() }
    }

suspend fun PlanningStore.save(template: TransactionTemplate) = put(template.id, TransactionTemplate.TYPE, template.toJson())

suspend fun PlanningStore.deleteTransactionTemplate(id: String) = delete(id, TransactionTemplate.TYPE)

fun PlanningStore.paymentFormats(): Flow<List<CustomPaymentFormat>> =
    observe(CustomPaymentFormat.TYPE).map { list ->
        list.map { (id, body) -> CustomPaymentFormat.fromJson(id, body) }.sortedBy { it.name.lowercase() }
    }

suspend fun PlanningStore.save(format: CustomPaymentFormat) = put(format.id, CustomPaymentFormat.TYPE, format.toJson())

suspend fun PlanningStore.deletePaymentFormat(id: String) = delete(id, CustomPaymentFormat.TYPE)
