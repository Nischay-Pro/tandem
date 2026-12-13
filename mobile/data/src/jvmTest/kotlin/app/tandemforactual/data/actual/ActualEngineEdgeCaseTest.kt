package app.tandemforactual.data.actual

import java.io.ByteArrayOutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Edge cases of the file formats and database layer under the sync engine. */
class ActualEngineEdgeCaseTest {
    private fun zip(
        entries: Map<String, ByteArray>,
        method: Int = ZipEntry.DEFLATED,
        level: Int = Deflater.DEFAULT_COMPRESSION,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.setLevel(level)
            entries.forEach { (name, data) ->
                val entry = ZipEntry(name)
                entry.method = method
                if (method == ZipEntry.STORED) {
                    entry.size = data.size.toLong()
                    entry.crc =
                        java.util.zip
                            .CRC32()
                            .apply { update(data) }
                            .value
                }
                zip.putNextEntry(entry)
                zip.write(data)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    @Test
    fun zipReaderHandlesEveryDeflateBlockType() {
        val text = (1..4000).joinToString(",") { (it * 7919 % 1000).toString() }.encodeToByteArray()
        val random = ByteArray(70_000).also { kotlin.random.Random(7).nextBytes(it) }
        for (level in listOf(Deflater.NO_COMPRESSION, Deflater.BEST_SPEED, Deflater.BEST_COMPRESSION)) {
            val entries =
                ZipArchive.read(
                    zip(
                        mapOf(
                            "dir/" to ByteArray(0),
                            "db.sqlite" to text,
                            "random" to random,
                            "tiny" to "ab".encodeToByteArray(),
                        ),
                        level = level,
                    ),
                )
            assertContentEquals(text, entries["db.sqlite"])
            assertContentEquals(random, entries["random"])
            assertEquals("ab", entries.getValue("tiny").decodeToString())
            assertFalse("dir/" in entries)
        }
        assertContentEquals(text, ZipArchive.read(zip(mapOf("a" to text), method = ZipEntry.STORED)).getValue("a"))
    }

    @Test
    fun zipReaderRejectsDamagedFiles() {
        val good = zip(mapOf("a" to "hello hello hello".encodeToByteArray()))
        val centralOffset = good.size - 22 - (good.size - 22 - indexOfCentral(good))

        fun damaged(block: (ByteArray) -> Unit) = good.copyOf().also(block)
        listOf(
            ByteArray(10),
            ByteArray(30),
            damaged { it[centralOffset] = 0 },
            damaged { it[0] = 0 },
            damaged { it[centralOffset + 10] = 99 },
            damaged { it[centralOffset + 24] = (it[centralOffset + 24] + 1).toByte() },
            damaged { it[centralOffset + 20] = 0x7f },
            damaged { it[38] = 0xff.toByte() },
        ).forEachIndexed { i, bytes -> assertFailsWith<ZipFormatException>("case $i") { ZipArchive.read(bytes) } }
        assertFailsWith<ZipFormatException> { ZipArchive.read(good, maxTotalBytes = 2) }
        assertFailsWith<ZipFormatException>("inflate 1") { Inflater.inflate(byteArrayOf(0x07), 1) }
        assertFailsWith<ZipFormatException>("inflate 2") { Inflater.inflate(byteArrayOf(0x01, 0x05, 0x00, 0x00, 0x00), 5) }
        assertFailsWith<ZipFormatException>(
            "inflate 3",
        ) { Inflater.inflate(byteArrayOf(0x01, 0x05, 0x00, 0xfa.toByte(), 0xff.toByte(), 1), 5) }
        assertFailsWith<ZipFormatException>("inflate 4") { Inflater.inflate(byteArrayOf(0x01), 5) }
        assertFailsWith<ZipFormatException>("inflate 5") { Inflater.inflate(ByteArray(7).also { it[0] = 0x05 }, 5) }
        assertFailsWith<ZipFormatException> {
            Inflater.inflate(
                byteArrayOf(
                    0x05,
                    0xe0.toByte(),
                    0x81.toByte(),
                    0x91.toByte(),
                    0x24,
                    0xcb.toByte(),
                    0xb2.toByte(),
                    0x2c,
                    0x49,
                    0xe2.toByte(),
                    0x0f,
                    0x2e,
                    0x8b.toByte(),
                    0x9a.toByte(),
                    0x47,
                    0x56,
                    0x9f.toByte(),
                    0xfb.toByte(),
                    0xfe.toByte(),
                    0xec.toByte(),
                    0xd2.toByte(),
                    0xfe.toByte(),
                    0x32,
                ),
                5,
            )
        }
        val builder = ByteArrayBuilder(1)
        builder.append('a'.code.toByte())
        assertFailsWith<ZipFormatException> { builder.copyBack(2, 1) }
    }

    private fun indexOfCentral(bytes: ByteArray): Int {
        val signature = byteArrayOf(0x50, 0x4b, 1, 2)
        return bytes.indices.firstOrNull { i -> signature.indices.all { bytes[i + it] == signature[it] } } ?: error("no central directory")
    }

    @Test
    fun sha256MatchesPublishedVectors() {
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", Sha256.hex(""))
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", Sha256.hex("abc"))
        assertEquals(
            "248d6a61d20638b8e5c026930c3e6039a33ce45964ff2167f6ecedd419db06c1",
            Sha256.hex("abcdbcdecdefdefgefghfghighijhijkijkljklmklmnlmnomnopnopq"),
        )
    }

    @Test
    fun valuesRoundTripLikeActual() {
        assertEquals(CrdtValue.Null, CrdtValue.of(null))
        assertEquals("N:1", CrdtValue.of(true).serialize())
        assertEquals("N:0", CrdtValue.of(false).serialize())
        assertEquals("N:-5000", CrdtValue.of(-5000).serialize())
        assertEquals("N:1.5", CrdtValue.of(1.5).serialize())
        assertEquals("S:hi", CrdtValue.of("hi").serialize())
        assertFailsWith<IllegalArgumentException> { CrdtValue.of(listOf(1)) }
        assertEquals(CrdtValue.Null, CrdtValue.deserialize("0:"))
        assertEquals(CrdtValue.Number(0.5), CrdtValue.deserialize("N:.5"))
        assertEquals(CrdtValue.Number(1000.0), CrdtValue.deserialize("N:1e3x"))
        assertEquals(CrdtValue.Number(Double.NEGATIVE_INFINITY), CrdtValue.deserialize("N:-Infinity"))
        assertEquals(CrdtValue.Number(Double.POSITIVE_INFINITY), CrdtValue.deserialize("N:Infinity"))
        assertEquals(CrdtValue.Unknown("N:abc"), CrdtValue.deserialize("N:abc"))
        assertEquals(CrdtValue.Unknown("X:1"), CrdtValue.deserialize("X:1"))
        assertEquals(CrdtValue.Unknown("?"), CrdtValue.deserialize("?"))
        assertEquals("X:1", CrdtValue.Unknown("X:1").serialize())
        assertEquals("1e+21", formatNumber(1e21).replace("E", "e+").replace("1.0", "1"))
        assertEquals("100000000000000000000", formatNumber(1e20))
        assertEquals("N:-9300000000000000000", CrdtValue.deserialize("N:-9300000000000000000").serialize())
    }

    @Test
    fun jsonHelpersMatchJavaScript() {
        assertEquals(JsonNull, jsonNumber(null))
        assertEquals(JsonPrimitive(3L), jsonNumber(3.0))
        assertEquals(JsonPrimitive(2.5), jsonNumber(2.5))
        assertEquals(JsonPrimitive("x"), jsonNumber("x"))
        assertTrue(truthy(1.5))
        assertFalse(truthy(0.0))
        assertTrue(truthy("a"))
        assertFalse(truthy(""))
        assertTrue(truthy(listOf<Int>()))
        val nested =
            JsonObject(
                mapOf(
                    "b" to JsonArray(listOf(JsonObject(mapOf("d" to JsonPrimitive(1), "c" to JsonNull)))),
                    "a" to JsonPrimitive(true),
                ),
            )
        assertEquals("""{"a":true,"b":[{"c":null,"d":1}]}""", canonicalJson(nested))
        assertEquals("""{"b":[{"d":1,"c":null}],"a":true}""", stringifyJson(nested))
        assertEquals("[1.5,2]", stringifyJson(JsonArray(listOf(JsonPrimitive(1.5), JsonPrimitive(2.0)))))
        assertEquals(""""q\"\\\b\f\n\r\t\u0001\udc00😀\ud800x"""", quoteJson("""q"\""" + "\b\u000C\n\r\t\u0001\uDC00😀\uD800x"))
    }

    @Test
    fun databaseBindsEveryTypeAndRollsBack() {
        val db = memoryDb()
        db.execute("CREATE TABLE t (id TEXT PRIMARY KEY, v)")
        db.execute("INSERT INTO t VALUES (?, ?)", "bool", true)
        db.execute("INSERT INTO t VALUES (?, ?)", "int", 7)
        db.execute("INSERT INTO t VALUES (?, ?)", "blob", byteArrayOf(1, 2))
        assertEquals(1L, db.first("SELECT v FROM t WHERE id = 'bool'")?.get("v"))
        assertEquals(7L, db.first("SELECT v FROM t WHERE id = 'int'")?.get("v"))
        assertContentEquals(byteArrayOf(1, 2), db.first("SELECT v FROM t WHERE id = 'blob'")?.get("v") as ByteArray)
        assertFailsWith<IllegalArgumentException> { db.execute("INSERT INTO t VALUES (?, ?)", "x", listOf(1)) }
        assertFailsWith<IllegalStateException> {
            db.transaction {
                db.transaction { db.execute("INSERT INTO t VALUES ('nested', 1)") }
                error("boom")
            }
        }
        assertNull(db.first("SELECT v FROM t WHERE id = 'nested'"))
        val ended =
            assertFailsWith<IllegalStateException> {
                db.transaction {
                    db.execute("ROLLBACK")
                    error("already rolled back")
                }
            }
        assertEquals("already rolled back", ended.message)
        db.close()
    }
}
