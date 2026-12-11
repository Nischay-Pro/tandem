package app.tandemforactual.data.planning

private val runs = Regex("\\d+|\\D+")

/** Orders names as people read them: case aside, and numbers by value, so "Provider 2" comes before "Provider 10". */
fun naturalCompare(
    a: String,
    b: String,
): Int {
    val x = runs.findAll(a.lowercase()).map { it.value }.toList()
    val y = runs.findAll(b.lowercase()).map { it.value }.toList()
    return x.zip(y).map { (p, q) -> compareRuns(p, q) }.firstOrNull { it != 0 } ?: (x.size - y.size)
}

private fun compareRuns(
    a: String,
    b: String,
): Int {
    if (a[0] !in '0'..'9' || b[0] !in '0'..'9') return a.compareTo(b)
    val x = a.trimStart('0')
    val y = b.trimStart('0')
    return if (x.length != y.length) x.length - y.length else x.compareTo(y)
}
