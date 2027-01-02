package app.tandemforactual.data.statement

/** One element read whole: a row, a shared string or a statement entry, never a whole file. */
class XmlNode(
    val name: String,
    val attributes: Map<String, String> = emptyMap(),
) {
    var text = ""
        private set

    var children: List<XmlNode> = emptyList()
        private set

    fun all(tag: String): List<XmlNode> = children.filter { it.name == tag }

    fun first(tag: String): XmlNode? = children.firstOrNull { it.name == tag }

    /** Every element named [tag] below this one, in the order the file has them. */
    fun descendants(tag: String): Sequence<XmlNode> =
        children.asSequence().flatMap { child ->
            (if (child.name == tag) sequenceOf(child) else emptySequence()) + child.descendants(tag)
        }

    internal fun fill(
        text: String,
        children: List<XmlNode>,
    ) {
        this.text = text
        this.children = children
    }

    companion object {
        private const val MAX_NODES = 100_000

        /** Reads the element [reader] has just started, through its end. Text that is only space counts as none. */
        fun read(reader: XmlReader): XmlNode {
            var budget = MAX_NODES

            fun element(): XmlNode {
                if (--budget < 0) throw XmlFormatException("element too large")
                val node = XmlNode(reader.name, reader.attributes)
                val text = StringBuilder()
                var children: MutableList<XmlNode>? = null
                while (true) {
                    when (reader.next()) {
                        XmlReader.Event.START -> {
                            val list = children ?: mutableListOf<XmlNode>().also { children = it }
                            list += element()
                        }

                        XmlReader.Event.TEXT -> {
                            text.append(reader.text)
                        }

                        else -> {
                            break
                        }
                    }
                }
                node.fill(if (text.isBlank()) "" else text.toString(), children.orEmpty())
                return node
            }
            return element()
        }
    }
}

/**
 * Reads [xml], whose root must be [root], and hands [action] each element reached by [path] below it, one at a time.
 * Returns the root's name.
 */
fun forEachXmlElement(
    xml: String,
    root: String,
    vararg path: String,
    action: (XmlNode) -> Unit,
): Boolean {
    val reader = XmlReader(xml)
    val open = mutableListOf<String>()
    var rightRoot = false
    while (true) {
        when (reader.next()) {
            XmlReader.Event.START -> {
                if (open.isEmpty()) rightRoot = reader.name == root
                val wanted =
                    rightRoot && open.size == path.size && reader.name == path.last() &&
                        (1 until open.size).all { open[it] == path[it - 1] }
                if (wanted) action(XmlNode.read(reader)) else open += reader.name
            }

            XmlReader.Event.END -> {
                open.removeAt(open.lastIndex)
            }

            XmlReader.Event.TEXT -> {}

            XmlReader.Event.DONE -> {
                return rightRoot
            }
        }
    }
}
