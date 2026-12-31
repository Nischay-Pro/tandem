package app.tandemforactual.data.actual

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

enum class RuleSeverity { PROBLEM, WARNING, SUGGESTION }

enum class RuleFindingKind {
    MISSING_REFERENCE,
    CONTRADICTORY,
    NO_CONDITIONS,
    NO_ACTIONS,
    NO_OP_ACTIONS,
    SHADOWED,
    DUPLICATE,
    NEAR_DUPLICATE,
    BROAD,
}

/**
 * Something about [ruleId] that likely doesn't do what was meant. [related] are the other rules involved, [fields] the
 * fields at fault, [matched] of [checked] recent transactions what a broad rule caught, and [merged] the rule that
 * replaces a group of near duplicates.
 */
data class RuleFinding(
    val kind: RuleFindingKind,
    val severity: RuleSeverity,
    val ruleId: String,
    val related: List<String> = emptyList(),
    val fields: List<String> = emptyList(),
    val matched: Int = 0,
    val checked: Int = 0,
    val merged: JsonObject? = null,
) {
    val key get() = "RULE_${kind.name}:" + (listOf(ruleId) + related).joinToString(",")
}

/** Read-only checks of a budget's rules with Actual's stage, ranking and condition semantics. Same rules, same findings. */
class ActualRuleDiagnostics(
    private val db: ActualDatabase,
) {
    fun check(): List<RuleFinding> {
        val engine = ActualRuleEngine(db) { error("Diagnostics never create payees") }
        val order = engine.rankedIds()
        val loaded = BudgetRuleSource(db).loadedRules().associateBy { it.value("id") as String }
        val scheduled = db.query("SELECT rule FROM schedules WHERE tombstone = 0").mapNotNull { it["rule"] as String? }.toSet()
        val rules = order.map { DiagnosedRule.parse(loaded.getValue(it), it in scheduled) }
        val known =
            mapOf(
                "payee" to ids("payees"),
                "category" to ids("categories"),
                "account" to ids("accounts"),
                "category_group" to ids("category_groups"),
                ACCOUNT_GROUP_FIELD to ids("account_groups"),
            )
        val (checked, counts) = engine.matchCounts(SAMPLE)
        val findings =
            rules.flatMap { it.missing(known) + it.contradictions() + it.empties() } + shadows(rules) + duplicates(rules) +
                broad(rules, checked, counts)
        val rank = order.withIndex().associate { it.value to it.index }
        return findings.sortedWith(compareBy({ it.severity }, { it.kind }, { rank.getValue(it.ruleId) }, { it.key }))
    }

    private fun ids(table: String) = db.query("SELECT id FROM $table WHERE tombstone = 0").map { it["id"] as String }.toSet()

    private fun shadows(rules: List<DiagnosedRule>): List<RuleFinding> =
        rules.withIndex().mapNotNull { (i, rule) ->
            val candidate =
                !rule.scheduled &&
                    rule.conditions.isNotEmpty() &&
                    rule.actions.isNotEmpty() &&
                    rule.actions.all(::isPlainSet) &&
                    !rule.neverMatches
            if (!candidate) return@mapNotNull null
            var changed = rule.sets.toSet()
            val later =
                rules.drop(i + 1).takeWhile { it.stage == rule.stage }.firstOrNull { other ->
                    val shadows =
                        !other.scheduled &&
                            other.signature != rule.signature &&
                            other.sets.containsAll(rule.sets) &&
                            other.conditions.none { it.field in changed } &&
                            rule.implies(other)
                    changed = changed + other.sets
                    shadows
                }
            later?.let {
                RuleFinding(
                    RuleFindingKind.SHADOWED,
                    RuleSeverity.WARNING,
                    rule.id,
                    listOf(it.id),
                    rule.sets.distinct().sorted(),
                )
            }
        }

    private fun duplicates(rules: List<DiagnosedRule>): List<RuleFinding> {
        val live = rules.filter { !it.scheduled && it.conditions.isNotEmpty() }
        val exact =
            live.groupBy { it.signature }.values.filter { it.size > 1 }.map { group ->
                RuleFinding(RuleFindingKind.DUPLICATE, RuleSeverity.WARNING, group.first().id, group.drop(1).map { it.id })
            }
        val seen = mutableSetOf<Set<String>>()
        val near =
            live
                .flatMap { rule ->
                    rule.conditions
                        .withIndex()
                        .filter { (_, c) ->
                            c.op in MERGEABLE &&
                                c.type in setOf("id", "string") &&
                                c.field != "notes" &&
                                c.value !is JsonNull
                        }.map { (k, c) ->
                            val rest =
                                rule.conditions
                                    .filterIndexed { index, _ -> index != k }
                                    .map { it.canonical }
                                    .sorted()
                            listOf(rule.stage, rule.or, rule.actionKeys, rest, c.field, c.options).toString() to (rule to k)
                        }
                }.groupBy({ it.first }, { it.second })
                .values
                .filter { group -> group.map { it.first.signature }.distinct().size > 1 }
                .mapNotNull { group ->
                    val members = group.distinctBy { it.first.id }
                    if (!seen.add(members.map { it.first.id }.toSet())) return@mapNotNull null
                    val (keep, k) = members.first()
                    RuleFinding(
                        RuleFindingKind.NEAR_DUPLICATE,
                        RuleSeverity.SUGGESTION,
                        keep.id,
                        members.drop(1).map { it.first.id },
                        listOf(keep.conditions[k].field),
                        merged = merge(keep, k, members.flatMap { (rule, index) -> values(rule.conditions[index]) }),
                    )
                }
        return exact + near
    }

    private fun values(condition: DiagnosedCondition): List<JsonElement> = (condition.value as? JsonArray) ?: listOf(condition.value)

    private fun merge(
        keep: DiagnosedRule,
        index: Int,
        values: List<JsonElement>,
    ): JsonObject {
        val target = keep.conditions[index]
        val distinct = values.distinctBy { (it as JsonPrimitive).content.lowercaseIf(target.type == "string") }
        val conditions =
            keep.json
                .getValue("conditions")
                .jsonArray
                .toMutableList()
        conditions[index] = JsonObject(conditions[index].jsonObject + mapOf("op" to JsonPrimitive("oneOf"), "value" to JsonArray(distinct)))
        return JsonObject(keep.json + ("conditions" to JsonArray(conditions)))
    }

    private fun broad(
        rules: List<DiagnosedRule>,
        checked: Int,
        counts: Map<String, Int>,
    ): List<RuleFinding> {
        if (checked < MIN_SAMPLE) return emptyList()
        return rules
            .filter { !it.scheduled && it.actions.isNotEmpty() && counts.getValue(it.id) * PERCENT >= checked * BROAD_PERCENT }
            .map { RuleFinding(RuleFindingKind.BROAD, RuleSeverity.SUGGESTION, it.id, matched = counts.getValue(it.id), checked = checked) }
    }
}

private const val SAMPLE = 2000
private const val MIN_SAMPLE = 20
private const val BROAD_PERCENT = 40
private const val PERCENT = 100
private val MERGEABLE = setOf("is", "oneOf")
