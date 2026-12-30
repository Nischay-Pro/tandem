package app.tandemforactual.ui.feature.insights

internal fun yearReviewPurchaseArt(
    category: String,
    multipleCategories: Boolean,
): YearReviewArt {
    if (multipleCategories) return YearReviewArt.SHOPPING_BAG
    val words = yearReviewCategoryWords(category)
    val matches =
        ART_WORDS.filter { (_, artWords) -> words.any { it in artWords } }.map { it.first }
    return matches.singleOrNull() ?: YearReviewArt.SHOPPING_BAG
}

private val ART_WORDS =
    listOf(
        YearReviewArt.CUP to setOf("coffee", "cafe", "café", "espresso"),
        YearReviewArt.TEA_CUP to setOf("tea", "chai", "matcha"),
        YearReviewArt.BAG to setOf("grocery", "groceries", "supermarket", "produce"),
        YearReviewArt.BOWL to setOf("dining", "restaurant", "restaurants", "takeout"),
        YearReviewArt.HOUSE to setOf("home", "household", "housing", "rent", "lease", "mortgage"),
    )

internal fun yearReviewCategoryWords(category: String): Set<String> =
    category
        .lowercase()
        .split(Regex("[^\\p{L}\\p{N}]+"))
        .filter(String::isNotEmpty)
        .toSet()
