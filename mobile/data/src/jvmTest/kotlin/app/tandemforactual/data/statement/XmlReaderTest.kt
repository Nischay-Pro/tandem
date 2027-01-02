package app.tandemforactual.data.statement

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class XmlReaderTest {
    private fun read(xml: String): XmlNode {
        val reader = XmlReader(xml)
        assertEquals(XmlReader.Event.START, reader.next())
        val node = XmlNode.read(reader)
        assertEquals(XmlReader.Event.DONE, reader.next())
        return node
    }

    @Test
    fun readsElementsTextEntitiesAndCData() {
        val root =
            read(
                "\uFEFF" + """<?xml version="1.0"?><!-- note --><x:a xmlns:x="urn:x" id='1'>""" +
                    "<b>A &amp; B &lt;&gt;&quot;&apos; &#65;&#x42; &#x1F600;</b>" +
                    "<c><![CDATA[<raw & text>]]></c><d/><e>   </e><b>two\r\nlines\r</b></x:a>\n",
            )
        assertEquals("a", root.name)
        assertEquals("1", root.attributes["id"])
        assertEquals(listOf("A & B <>\"' AB \uD83D\uDE00", "two\nlines\n"), root.all("b").map { it.text })
        assertEquals("<raw & text>", root.first("c")?.text)
        assertEquals("", root.first("d")?.text)
        assertEquals("", root.first("e")?.text)
        assertEquals("", root.text)
    }

    @Test
    fun findsDescendantsInTheOrderTheFileHasThem() {
        val root = read("<a><b><n>first</n></b><n>second</n></a>")
        assertEquals(listOf("first", "second"), root.descendants("n").map { it.text }.toList())
    }

    @Test
    fun aPlainIdGivesWayToTheNamespacedRelationshipId() {
        assertEquals("rId2", read("""<s r:id="rId2" id="5"/>""").attributes["id"])
        assertEquals("rId2", read("""<s id="5" r:id="rId2"/>""").attributes["id"])
        assertEquals("1", read("""<s name="1" x:name="2"/>""").attributes["name"])
    }

    @Test
    fun followsAPathBelowTheRoot() {
        val found = mutableListOf<String>()
        val right =
            forEachXmlElement("<r><l><i>1</i></l><i>no</i><o><i>no</i></o><l><i>2</i></l></r>", "r", "l", "i") { found += it.text }
        assertTrue(right)
        assertEquals(listOf("1", "2"), found)
        assertEquals(false, forEachXmlElement("<other><l><i>1</i></l></other>", "r", "l", "i") { found += it.text })
        assertEquals(2, found.size)
    }

    @Test
    fun refusesDocumentTypesSoNothingExternalIsRead() {
        val xml = """<!DOCTYPE a [<!ENTITY x SYSTEM "file:///etc/passwd">]><a>&x;</a>"""
        assertFailsWith<XmlFormatException> { read(xml) }
        assertFailsWith<XmlFormatException> { read("<a>&x;</a>") }
    }

    @Test
    fun refusesBrokenDocuments() {
        val broken =
            listOf(
                "",
                "text",
                "<a>",
                "<a></b>",
                "<a></a><b></b>",
                "<a/>text",
                "<![CDATA[x]]>",
                "<!-- open",
                "<?pi",
                "<a><![CDATA[x</a>",
                "<a",
                "<a ",
                "<a /x>",
                "<a></a",
                "< >",
                "<a b></a>",
                "<a b=c></a>",
                "<a b=\"c></a>",
                "<a>&amp</a>",
                "<a>&#0;</a>",
                "<a>&#xFFFFFF;</a>",
                "<a>&#z;</a>",
                "<a>".repeat(101),
                "<a " + (0..100).joinToString(" ") { "k$it=''" } + "/>",
                "<a>" + "<b/>".repeat(100_000) + "</a>",
            )
        broken.forEach { xml -> assertFailsWith<XmlFormatException>(xml.take(40)) { read(xml) } }
    }
}
