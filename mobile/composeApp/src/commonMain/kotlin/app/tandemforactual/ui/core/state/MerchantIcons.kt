@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.state
import androidx.compose.foundation.layout.size
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import app.tandemforactual.ui.core.search.ActivitySearchRecord
import app.tandemforactual.ui.core.search.ActivitySortOrder
import app.tandemforactual.ui.design.icons.MerchantAliasMatcher
import app.tandemforactual.ui.design.icons.accountIssuerSlugs
import app.tandemforactual.ui.design.icons.supplementaryAccountIssuerAliases
import app.tandemforactual.ui.design.icons.supplementaryMerchantAliases
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.allDrawableResources
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.compose.resources.DrawableResource

internal data class MerchantIconNotice(
    val slug: String,
    val title: String,
    val aliases: List<String>,
    val categories: List<String>,
    val license: String,
    val registryUrl: String,
    val brandUrl: String,
    val resourceName: String,
    val resource: DrawableResource,
)

internal data class MerchantIconMatcherPack(
    private val matcher: MerchantAliasMatcher<DrawableResource>,
    private val accountMatcher: MerchantAliasMatcher<DrawableResource>,
    private val resourcesBySlug: Map<String, DrawableResource> = emptyMap(),
) {
    /** A bundled mark by its icon pack slug, such as a card network's. */
    fun iconForSlug(slug: String): DrawableResource? = resourcesBySlug[slug]

    fun iconFor(payee: String): DrawableResource? = matcher.findPayeeIcon(payee)

    fun accountIconFor(accountName: String): DrawableResource? = accountMatcher.findAccountIcon(accountName)
}

internal data class ActivitySearchResultCache(
    val budgetId: String,
    val query: String,
    val filters: List<ActivitySearchFilter>,
    val sourceRecords: List<ActivitySearchRecord>,
    val indices: List<Int>,
    val suggestions: List<ActivitySearchFilter>,
    val sortedIndices: Pair<ActivitySortOrder, List<Int>>? = null,
)

internal data class MerchantIconCatalog(
    val notices: List<MerchantIconNotice>,
)

internal suspend fun loadMerchantIconMatcherPack(): MerchantIconMatcherPack {
    val index = Res.readBytes("files/merchant-icon-matcher.tsv").decodeToString()
    val resources = Res.allDrawableResources
    val matcher = MerchantAliasMatcher<DrawableResource>()
    val resourcesBySlug = mutableMapOf<String, DrawableResource>()
    val prioritiesBySlug = mutableMapOf<String, Int>()
    val accountMatcher = MerchantAliasMatcher<DrawableResource>()

    for (entry in index.lineSequence().mapNotNull { matcherIndexEntry(it, resources) }) {
        resourcesBySlug[entry.slug] = entry.resource
        prioritiesBySlug[entry.slug] = entry.licensePriority
        matcher.add(entry.label, entry.resource, entry.licensePriority, entry.isTitle)
        if (entry.slug in accountIssuerSlugs) accountMatcher.add(entry.label, entry.resource, entry.licensePriority, entry.isTitle)
    }
    matcher.addSupplementaryAliases(supplementaryMerchantAliases, resourcesBySlug, prioritiesBySlug)
    accountMatcher.addSupplementaryAliases(supplementaryAccountIssuerAliases, resourcesBySlug, prioritiesBySlug)

    return MerchantIconMatcherPack(matcher, accountMatcher, resourcesBySlug)
}

private class MatcherIndexEntry(
    val slug: String,
    val resource: DrawableResource,
    val licensePriority: Int,
    val isTitle: Boolean,
    val label: String,
)

private fun matcherIndexEntry(
    line: String,
    resources: Map<String, DrawableResource>,
): MatcherIndexEntry? {
    val fields =
        line.split('\t', limit = MATCHER_INDEX_FIELDS).takeIf { line.isNotBlank() && it.size == MATCHER_INDEX_FIELDS } ?: return null
    val (slug, resourceName, priorityText, titleFlag, label) = fields
    val licensePriority = priorityText.toIntOrNull()
    val resource = resources[resourceName]
    return if (licensePriority != null && resource != null) {
        MatcherIndexEntry(slug, resource, licensePriority, titleFlag == "1", label)
    } else {
        null
    }
}

private fun MerchantAliasMatcher<DrawableResource>.addSupplementaryAliases(
    aliasesBySlug: Map<String, List<String>>,
    resourcesBySlug: Map<String, DrawableResource>,
    prioritiesBySlug: Map<String, Int>,
) {
    for ((slug, aliases) in aliasesBySlug) {
        val resource = resourcesBySlug[slug]
        val licensePriority = prioritiesBySlug[slug]
        if (resource != null && licensePriority != null) {
            aliases.forEach { alias -> add(alias, resource, licensePriority, isTitle = false) }
        }
    }
}

private const val MATCHER_INDEX_FIELDS = 5

internal suspend fun loadMerchantIconCatalog(): MerchantIconCatalog {
    val catalog = Json.parseToJsonElement(Res.readBytes("files/merchant-icon-catalog.json").decodeToString()).jsonObject
    val resources = Res.allDrawableResources
    val notices =
        catalog["icons"]
            ?.jsonArray
            .orEmpty()
            .mapNotNull { element ->
                val icon = element.jsonObject
                val resourceName = icon["resourceName"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val resource = resources[resourceName] ?: return@mapNotNull null
                val slug = icon["slug"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val title = icon["title"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val license = icon["license"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val aliases = icon["aliases"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
                val categories = icon["categories"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
                val registryUrl =
                    icon["registryUrl"]?.jsonPrimitive?.contentOrNull
                        ?: "https://thesvg.org/icon/$slug"
                val brandUrl = icon["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                MerchantIconNotice(slug, title, aliases, categories, license, registryUrl, brandUrl, resourceName, resource)
            }.sortedBy { it.title.lowercase() }

    return MerchantIconCatalog(notices)
}
