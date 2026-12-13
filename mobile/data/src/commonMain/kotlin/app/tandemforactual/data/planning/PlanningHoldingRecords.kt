package app.tandemforactual.data.planning

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

fun PlanningStore.holdings(): Flow<List<Holding>> =
    observe(Holding.TYPE).map { list -> list.map { (id, body) -> Holding.fromJson(id, body) }.sortedBy { it.name.lowercase() } }

suspend fun PlanningStore.save(holding: Holding) = put(holding.id, Holding.TYPE, holding.toJson())

suspend fun PlanningStore.deleteHolding(id: String) = delete(id, Holding.TYPE)

fun PlanningStore.exchangeRates(): Flow<List<ExchangeRate>> =
    observe(ExchangeRate.TYPE).map { list -> list.map { (_, body) -> ExchangeRate.fromJson(body) } }

suspend fun PlanningStore.save(rate: ExchangeRate) = put(rate.id, ExchangeRate.TYPE, rate.toJson())

suspend fun PlanningStore.deleteExchangeRate(rate: ExchangeRate) = delete(rate.id, ExchangeRate.TYPE)
