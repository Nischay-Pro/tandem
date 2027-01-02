package app.tandemforactual.data.statement

class XmlFormatException(
    message: String,
) : IllegalArgumentException(message)

/**
 * A small pull parser for the XML inside statement files, which nobody checked. It knows no document types, so no entity
 * is ever fetched or expanded beyond the five built-in ones and character numbers. Names lose their namespace prefix.
 */
class XmlReader(
    private val xml: String,
) {
    enum class Event { START, TEXT, END, DONE }

    /** The element's local name, after [Event.START] or [Event.END]. */
    var name = ""
        private set

    /** The text, after [Event.TEXT]. */
    var text = ""
        private set

    /** The element's attributes by local name, after [Event.START]. */
    var attributes: Map<String, String> = emptyMap()
        private set

    private var index = if (xml.startsWith('\uFEFF')) 1 else 0
    private val open = mutableListOf<String>()
    private var closing = false
    private var rootSeen = false

    fun next(): Event {
        if (closing) {
            closing = false
            return end()
        }
        while (index < xml.length) {
            val event = if (xml[index] == '<') markup() else characters()
            if (event != null) return event
        }
        xmlCheck(open.isEmpty() && rootSeen) { "unfinished document" }
        return Event.DONE
    }

    private fun characters(): Event? {
        val end = xml.indexOf('<', index).let { if (it < 0) xml.length else it }
        val raw = xml.substring(index, end)
        index = end
        if (open.isEmpty()) {
            xmlCheck(raw.isBlank()) { "text outside the document" }
            return null
        }
        text = decodeEntities(unixLineEnds(raw))
        return Event.TEXT
    }

    private fun markup(): Event? =
        when {
            xml.startsWith("<!--", index) -> {
                skipPast("-->")
                null
            }

            xml.startsWith("<![CDATA[", index) -> {
                cdata()
            }

            xml.startsWith("<!", index) -> {
                throw XmlFormatException("document types aren't read")
            }

            xml.startsWith("<?", index) -> {
                skipPast("?>")
                null
            }

            xml.startsWith("</", index) -> {
                closingTag()
            }

            else -> {
                openingTag()
            }
        }

    private fun skipPast(marker: String): Int {
        val end = xml.indexOf(marker, index + 2)
        xmlCheck(end >= 0) { "unfinished markup" }
        index = end + marker.length
        return end
    }

    private fun cdata(): Event {
        xmlCheck(open.isNotEmpty()) { "text outside the document" }
        val start = index + "<![CDATA[".length
        val end = skipPast("]]>")
        text = unixLineEnds(xml.substring(start, end))
        return Event.TEXT
    }

    private fun closingTag(): Event {
        val end = xml.indexOf('>', index)
        xmlCheck(end >= 0) { "unfinished tag" }
        val qualified = xml.substring(index + 2, end).trim()
        index = end + 1
        xmlCheck(open.lastOrNull() == qualified) { "tags don't match" }
        return end()
    }

    private fun end(): Event {
        name = open.removeAt(open.lastIndex).substringAfter(':')
        return Event.END
    }

    private fun openingTag(): Event {
        index++
        val qualified = readName()
        xmlCheck(open.isNotEmpty() || !rootSeen) { "two root elements" }
        xmlCheck(open.size < MAX_DEPTH) { "nested too deeply" }
        rootSeen = true
        attributes = readAttributes()
        open += qualified
        name = qualified.substringAfter(':')
        return Event.START
    }

    private fun readAttributes(): Map<String, String> {
        var found: MutableMap<String, String>? = null
        index = afterSpace(xml, index)
        while (xml.getOrNull(index) != '>' && !xml.startsWith("/>", index)) {
            xmlCheck(index < xml.length && xml[index] != '/') { "bad tag" }
            val all = found ?: LinkedHashMap<String, String>().also { found = it }
            xmlCheck(all.size < MAX_ATTRIBUTES) { "too many attributes" }
            val key = readName()
            val value = readValue()
            // A namespaced attribute never replaces the plain one of the same local name.
            val local = key.substringAfter(':')
            val preferred = if (local == "id") key != local else key == local
            if (preferred || local !in all) all[local] = value
            index = afterSpace(xml, index)
        }
        closing = xml[index] == '/'
        index += if (closing) 2 else 1
        return found ?: emptyMap()
    }

    private fun readValue(): String {
        index = afterSpace(xml, index)
        xmlCheck(xml.getOrNull(index) == '=') { "attribute without a value" }
        index++
        index = afterSpace(xml, index)
        val quote = xml.getOrNull(index)
        xmlCheck(quote == '"' || quote == '\'') { "unquoted attribute" }
        val end = xml.indexOf(quote!!, index + 1)
        xmlCheck(end >= 0) { "unfinished attribute" }
        val value = decodeEntities(xml.substring(index + 1, end))
        index = end + 1
        return value
    }

    private fun readName(): String {
        val start = index
        while (index < xml.length && !xml[index].isWhitespace() && xml[index] !in NAME_ENDS) index++
        xmlCheck(index > start) { "missing name" }
        return xml.substring(start, index)
    }

    private companion object {
        const val MAX_DEPTH = 100
        const val MAX_ATTRIBUTES = 100
        const val NAME_ENDS = "=/><\"'"
    }
}
