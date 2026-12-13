package app.tandemforactual.ui.design.icons

private val storeNumberSuffix = Regex("(?:(?:store|location|branch) )?\\d+[a-z]?(?: (?:(?:store|location|branch) )?\\d+[a-z]?)*")

internal val supplementaryMerchantAliases =
    mapOf(
        // Costco fuel transactions are commonly labeled separately from the warehouse.
        "costco" to listOf("Costco Gas"),
    )

internal val accountIssuerSlugs =
    setOf(
        "aib",
        "american-express",
        "anb",
        "axis-bank",
        "bank-of-america",
        "barclays",
        "bbk",
        "bnp-paribas",
        "brex",
        "caixabank",
        "capital-one",
        "chase",
        "chime",
        "citibank",
        "commerzbank",
        "commonwealth-bank",
        "credit-suisse",
        "deutsche-bank",
        "discover",
        "hdfc-bank",
        "hsbc",
        "icici-bank",
        "mastercard",
        "maybank",
        "monzo",
        "n26",
        "nab",
        "nubank",
        "punjab-national-bank",
        "raiffeisen-bank-international",
        "revolut",
        "santander",
        "sberbank",
        "starling-bank",
        "visa",
        "wells-fargo",
        "wise",
    )

internal val supplementaryAccountIssuerAliases =
    mapOf(
        "american-express" to listOf("Amex"),
        "bank-of-america" to listOf("BofA", "BoA"),
        "hdfc-bank" to listOf("HDFC"),
        "icici-bank" to listOf("ICICI"),
        "mastercard" to listOf("Master Card"),
        "punjab-national-bank" to listOf("PNB"),
    )

internal class MerchantAliasMatcher<T> {
    private class Node<T> {
        val children = mutableMapOf<String, Node<T>>()
        var value: T? = null
        var titleMatch = false
        var licensePriority = Int.MAX_VALUE

        fun yieldsTo(
            licensePriority: Int,
            isTitle: Boolean,
        ): Boolean =
            value == null ||
                licensePriority < this.licensePriority ||
                (licensePriority == this.licensePriority && isTitle && !titleMatch)
    }

    private val root = Node<T>()
    private val payeeIcons = LabelMemo<T?>(1024)
    private val accountIcons = LabelMemo<T?>(256)

    fun add(
        label: String,
        value: T,
        licensePriority: Int,
        isTitle: Boolean,
    ) {
        val words = labelWords(label)
        if (words.isEmpty()) return

        var node = root
        for (word in words) node = node.children.getOrPut(word) { Node() }

        if (node.yieldsTo(licensePriority, isTitle)) {
            node.value = value
            node.titleMatch = isTitle
            node.licensePriority = licensePriority
        }
    }

    /** Matches only after every label is added, as results are remembered. */
    fun findPayeeIcon(payee: String): T? = payeeIcons.getOrPut(payee, ::matchPayee)

    fun findAccountIcon(accountName: String): T? = accountIcons.getOrPut(accountName, ::matchAccount)

    private fun matchPayee(payee: String): T? {
        val words = labelWords(payee)
        if (words.isEmpty()) return null

        var node = root
        var bestValue: T? = null
        for (index in words.indices) {
            node = node.children[words[index]] ?: break
            node.value?.let { value ->
                val suffix = words.drop(index + 1)
                if (suffix.isEmpty() || isStoreNumberSuffix(suffix)) bestValue = value
            }
        }
        return bestValue
    }

    private fun matchAccount(accountName: String): T? {
        val words = labelWords(accountName)
        if (words.isEmpty()) return null

        var bestValue: T? = null
        var bestLength = 0
        var bestPriority = Int.MAX_VALUE
        for (start in words.indices) {
            var node = root
            for (end in start until words.size) {
                node = node.children[words[end]] ?: break
                node.value?.let { value ->
                    val matchLength = end - start + 1
                    if (matchLength > bestLength || (matchLength == bestLength && node.licensePriority < bestPriority)) {
                        bestValue = value
                        bestLength = matchLength
                        bestPriority = node.licensePriority
                    }
                }
            }
        }
        return bestValue
    }
}

/**
 * Remembers recent results by label in a fixed number of slots. Safe to share between threads: a slot only ever holds a
 * whole entry, and a lost race just computes the result again.
 */
internal class LabelMemo<T>(
    slots: Int,
) {
    private class Entry(
        val label: String,
        val value: Any?,
    )

    private val entries = arrayOfNulls<Entry>(slots)

    @Suppress("UNCHECKED_CAST")
    fun getOrPut(
        label: String,
        compute: (String) -> T,
    ): T {
        val index = (label.hashCode() and Int.MAX_VALUE) % entries.size
        val entry = entries[index]
        if (entry != null && entry.label == label) return entry.value as T
        return compute(label).also { entries[index] = Entry(label, it) }
    }
}

internal fun labelWords(label: String): List<String> {
    val words = mutableListOf<String>()
    val word = StringBuilder()
    label.lowercase().forEach { character ->
        if (character.isLetterOrDigit()) {
            word.append(character)
        } else if (word.isNotEmpty()) {
            words += word.toString()
            word.clear()
        }
    }
    if (word.isNotEmpty()) words += word.toString()
    return words
}

private fun isStoreNumberSuffix(words: List<String>): Boolean = words.isNotEmpty() && storeNumberSuffix.matches(words.joinToString(" "))
