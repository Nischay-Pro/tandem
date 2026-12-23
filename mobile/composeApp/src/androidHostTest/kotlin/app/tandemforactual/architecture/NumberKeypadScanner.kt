package app.tandemforactual.architecture

/**
 * Finds functions that show a number field where no caller puts a number keypad above it. A field without one has nothing
 * to open and crashes, so every function that draws a field must provide a keypad itself or be called only from functions
 * that do, however deep.
 */
internal object NumberKeypadScanner {
    private val declaration = Regex("""(?m)^(?:(?:internal|private|public)\s+)?fun\s+(?:[A-Za-z_]\w*\.)?([A-Za-z_]\w*)\s*[(<]""")
    private val fieldCall = Regex("""(?<![\w.])(?:FormNumberField|AmountTextField|NumberField)\(""")
    private val providerCall = Regex("""(?<![\w.])(?:ProvideNumberKeypad|NumberKeypadPage|TransactionFormScaffold)\(""")
    private val call = Regex("""(?<![\w.])([A-Za-z_]\w*)\s*\(""")

    private class Function(
        val file: String,
        val name: String,
        val text: String,
    ) {
        val showsField = fieldCall.containsMatchIn(text)
        val provides = providerCall.containsMatchIn(text)
    }

    /** The functions in [sources], by path, that draw a number field with a path from some caller that has no keypad. */
    fun violations(sources: Map<String, String>): List<String> {
        val functions = sources.flatMap { (file, text) -> functionsOf(file, text) }
        val callersOf = HashMap<String, MutableList<Function>>()
        val names = functions.map { it.name }.toSet()
        functions.forEach { fn ->
            call
                .findAll(fn.text)
                .map { it.groupValues[1] }
                .filter { it in names && it != fn.name }
                .toSet()
                .forEach { callersOf.getOrPut(it) { mutableListOf() }.add(fn) }
        }
        val covered = functions.filter { it.provides }.toMutableSet()
        var changed = true
        while (changed) {
            changed = false
            functions.filter { it !in covered }.forEach { fn ->
                val callers = callersOf[fn.name].orEmpty().filter { it.name != fn.name }
                if (callers.isNotEmpty() && callers.all { it in covered }) {
                    covered += fn
                    changed = true
                }
            }
        }
        return functions.filter { it.showsField && it !in covered }.map { "${it.file}: ${it.name}" }
    }

    private fun functionsOf(
        file: String,
        text: String,
    ): List<Function> {
        val starts = declaration.findAll(text).toList()
        return starts.mapIndexed { index, match ->
            val end = starts.getOrNull(index + 1)?.range?.first ?: text.length
            Function(file, match.groupValues[1], text.substring(match.range.first, end))
        }
    }
}
