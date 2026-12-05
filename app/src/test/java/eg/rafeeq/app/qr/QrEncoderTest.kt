package eg.rafeeq.app.qr

import eg.rafeeq.app.family.MedicalCard
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/**
 * Proof for the encoder, in two parts.
 *
 * 1. Module-for-module against a separate implementation (the QRCode.js encoder vendored in npm's qrcode-terminal)
 *    for ascii payloads, at level M. That covers the block table, Reed-Solomon, placement, format information and
 *    mask choice, because a difference in any of them changes modules.
 *
 * 2. A round-trip read for the real Arabic medical-card payload. The available reference encoder writes each
 *    character as a single byte (QR8bitByte writes charCodeAt & 0xFF), so it mangles anything outside ASCII and
 *    cannot serve as the authority for Arabic. Instead the Arabic symbol is read back out of the matrix and must
 *    return exactly the UTF-8 bytes that went in.
 *
 * A phone scanning the printed card is still the final proof and is not claimed here.
 */
class QrEncoderTest {

    private val reference: JSONArray by lazy {
        val text = javaClass.classLoader!!.getResourceAsStream("qr/reference.json")!!.bufferedReader().readText()
        JSONArray(text)
    }

    private fun cases() = (0 until reference.length()).map { reference.getJSONObject(it) }

    @Test
    fun asciiPayloadsMatchTheReferenceImplementationModuleForModule() {
        val ascii = cases().filter { it.getString("name").startsWith("ascii") }
        assertTrue("reference needs at least one ascii case", ascii.isNotEmpty())
        for (case in ascii) {
            val name = case.getString("name")
            val matrix = QrEncoder.encode(case.getString("text"))!!
            assertEquals("$name size", case.getInt("size"), matrix.size)
            val expected = case.getJSONArray("rows")
            val rows = matrix.rows()
            for (r in rows.indices) {
                assertEquals("$name differs at row $r", expected.getString(r), rows[r])
            }
        }
    }

    @Test
    fun theArabicMedicalCardPayloadRoundTrips() {
        for (case in cases().filter { !it.getString("name").startsWith("ascii") }) {
            val text = case.getString("text")
            val matrix = QrEncoder.encode(text)
            assertNotNull("${case.getString("name")} did not encode", matrix)
            assertEquals("${case.getString("name")} round trip", text, readByteMode(matrix!!))
        }
    }

    @Test
    fun aPayloadTooLongForTheLargestVersionReturnsNull() {
        val huge = "ا".repeat(4000)
        assertEquals(null, QrEncoder.encode(huge))
    }

    @Test
    fun theMedicalCardPayloadLandsOnAVersionThatFitsItsUtf8Bytes() {
        val payload = listOf(
            "بطاقة طوارئ طبية - رفيق",
            "الاسم: يوسف",
            "فصيلة الدم: O+",
            "الحساسية: لا يوجد",
            "صالحة حتى: 2026-12-05 18:30"
        ).joinToString("\n")
        val matrix = QrEncoder.encode(payload)!!
        assertTrue("a UTF-8 Arabic payload needs a real version", matrix.size >= 29)
        assertEquals(payload, readByteMode(matrix))
    }

    /**
     * Every field filled to its limit: the largest payload the card can build, in Arabic. This is the case that
     * the encoder could not draw when it stopped at version 12, and it is the one a real filled card produces,
     * so it must encode and read back exactly.
     */
    @Test
    fun aFullyFilledArabicCardEncodesAndRoundTrips() {
        val card = mapOf(
            "bloodType" to "AB+",
            "allergies" to "بنسلين، فول سوداني، أسبرين، مكسرات، أجبان".repeat(8).take(200),
            "conditions" to "ربو، سكري، ضغط، حساسية صدر".repeat(10).take(200),
            "medicines" to "فنتولين، ميتفورمين 500 مجم، إنسولين".repeat(10).take(200),
            "contactName" to "منى عبد الرحمن محمد السيد",
            "contactPhone" to "01000000000"
        )
        val payload = MedicalCard.buildQr("أحمد جمال", card, 168, 1_796_000_000_000L, ZoneId.of("Africa/Cairo"))!!
        val matrix = QrEncoder.encode(payload.text)
        assertNotNull("a full card must encode", matrix)
        assertEquals("a full card round trip", payload.text, readByteMode(matrix!!))
        assertTrue("a full Arabic card needs a large version, got ${matrix.size}", matrix.size >= 97)
    }

    /**
     * Reads a byte-mode symbol back out: undo the mask, walk the same zig-zag, de-interleave the blocks, then
     * parse the mode, the count and the bytes. Written from the reader's side rather than by calling the writer's
     * helpers, so a mistake in the writer's data path shows up here.
     */
    private fun readByteMode(matrix: QrEncoder.Matrix): String {
        val n = matrix.size
        val reserved = reservedMap(n)
        val bits = StringBuilder()
        var right = n - 1
        while (right >= 1) {
            if (right == 6) right = 5
            for (vert in 0 until n) {
                for (j in 0 until 2) {
                    val col = right - j
                    val upward = ((right + 1) and 2) == 0
                    val row = if (upward) n - 1 - vert else vert
                    if (reserved[row][col]) continue
                    val dark = matrix.dark(row, col) xor maskAt(matrix.mask, row, col)
                    bits.append(if (dark) '1' else '0')
                }
            }
            right -= 2
        }
        val version = (n - 17) / 4
        // The writer interleaves the blocks, so the stream has to be dealt back out before it is read.
        val groups = QrEncoder.blocksFor(version)
        val blockSizes = groups.flatMap { (count, _, data) -> List(count) { data } }
        val dataTotal = blockSizes.sum()
        val maxData = blockSizes.max()
        val codewords = IntArray(blockSizes.size * maxData)
        val stream = (0 until maxData).flatMap { i -> blockSizes.indices.map { b -> i to b } }
        var position = 0
        for ((i, b) in stream) {
            if (i >= blockSizes[b]) continue
            codewords[b * maxData + i] = bits.substring(position * 8, position * 8 + 8).toInt(2)
            position++
        }
        val data = ArrayList<Int>()
        for (b in blockSizes.indices) for (i in 0 until blockSizes[b]) data += codewords[b * maxData + i]
        assertEquals("data codewords read", dataTotal, data.size)
        val dataBits = data.joinToString("") { Integer.toBinaryString(it).padStart(8, '0').takeLast(8) }
        val lengthBits = if (version <= 9) 8 else 16
        val mode = dataBits.substring(0, 4).toInt(2)
        assertEquals("byte mode indicator", 4, mode)
        val length = dataBits.substring(4, 4 + lengthBits).toInt(2)
        val start = 4 + lengthBits
        val bytes = ByteArray(length) { i ->
            dataBits.substring(start + i * 8, start + i * 8 + 8).toInt(2).toByte()
        }
        return String(bytes, Charsets.UTF_8)
    }

    private fun maskAt(mask: Int, row: Int, col: Int): Boolean = when (mask) {
        0 -> (row + col) % 2 == 0
        1 -> row % 2 == 0
        2 -> col % 3 == 0
        3 -> (row + col) % 3 == 0
        4 -> (row / 2 + col / 3) % 2 == 0
        5 -> (row * col) % 2 + (row * col) % 3 == 0
        6 -> ((row * col) % 2 + (row * col) % 3) % 2 == 0
        else -> ((row + col) % 2 + (row * col) % 3) % 2 == 0
    }

    /**
     * Alignment centres per version. Data, not logic: copied from the reference library's own table, the same
     * source the encoder's table came from, because the reader has to skip exactly the modules the standard
     * reserves. If it skipped a different set, the read would fail and the round-trip test would say so.
     */
    private val ALIGN = listOf(
        emptyList(),
        listOf(6, 18),
        listOf(6, 22),
        listOf(6, 26),
        listOf(6, 30),
        listOf(6, 34),
        listOf(6, 22, 38),
        listOf(6, 24, 42),
        listOf(6, 26, 46),
        listOf(6, 28, 50),
        listOf(6, 30, 54),
        listOf(6, 32, 58),
        listOf(6, 34, 62),
        listOf(6, 26, 46, 66),
        listOf(6, 26, 48, 70),
        listOf(6, 26, 50, 74),
        listOf(6, 30, 54, 78),
        listOf(6, 30, 56, 82),
        listOf(6, 30, 58, 86),
        listOf(6, 34, 62, 90),
        listOf(6, 28, 50, 72, 94),
        listOf(6, 26, 50, 74, 98),
        listOf(6, 30, 54, 78, 102),
        listOf(6, 28, 54, 80, 106),
        listOf(6, 32, 58, 84, 110),
        listOf(6, 30, 58, 86, 114),
        listOf(6, 34, 62, 90, 118),
        listOf(6, 26, 50, 74, 98, 122),
        listOf(6, 30, 54, 78, 102, 126),
        listOf(6, 26, 52, 78, 104, 130),
        listOf(6, 30, 56, 82, 108, 134),
        listOf(6, 34, 60, 86, 112, 138),
        listOf(6, 30, 58, 86, 114, 142),
        listOf(6, 34, 62, 90, 118, 146),
        listOf(6, 30, 54, 78, 102, 126, 150),
        listOf(6, 24, 50, 76, 102, 128, 154),
        listOf(6, 28, 54, 80, 106, 132, 158),
        listOf(6, 32, 58, 84, 110, 136, 162),
        listOf(6, 26, 54, 82, 110, 138, 166),
        listOf(6, 30, 58, 86, 114, 142, 170)
    )

    /** Every module that is not data: finders and separators, timing, alignment, format, version, dark module. */
    private fun reservedMap(n: Int): Array<BooleanArray> {
        val r = Array(n) { BooleanArray(n) }
        fun finder(row: Int, col: Int) {
            for (dr in -1..7) for (dc in -1..7) {
                val rr = row + dr
                val cc = col + dc
                if (rr in 0 until n && cc in 0 until n) r[rr][cc] = true
            }
        }
        finder(0, 0); finder(n - 7, 0); finder(0, n - 7)
        for (i in 0 until n) { r[6][i] = true; r[i][6] = true }
        val version = (n - 17) / 4
        val centres = ALIGN[version - 1]
        for (row in centres) for (col in centres) {
            val nearFinder = (row == 6 && col == 6) || (row == 6 && col == n - 7) || (row == n - 7 && col == 6)
            if (nearFinder) continue
            for (dr in -2..2) for (dc in -2..2) r[row + dr][col + dc] = true
        }
        for (i in 0 until 9) if (i != 6) { r[8][i] = true; r[i][8] = true }
        for (i in 0 until 8) r[8][n - 1 - i] = true
        for (i in 0 until 7) r[n - 1 - i][8] = true
        r[n - 8][8] = true
        if (version >= 7) {
            for (i in 0 until 18) {
                val a = n - 11 + i % 3
                val b = i / 3
                r[b][a] = true
                r[a][b] = true
            }
        }
        return r
    }
}
