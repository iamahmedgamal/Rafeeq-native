package eg.rafeeq.app.qr

/**
 * A QR encoder in Kotlin, byte mode, error correction level M, versions 1 to 12.
 *
 * Why it exists: the emergency card draws a QR (legacy builds it with @zxing/browser at level M), and this
 * project has no zxing dependency and no network to add one. Everything here is behind [QrEncoder.encode], so a
 * future zxing-core can replace the body without touching a call site.
 *
 * How it is proven: QrEncoderTest compares every module against reference matrices produced by a separate
 * implementation (the QRCode.js encoder vendored in npm's qrcode-terminal), for ascii, mixed and the real Arabic
 * medical-card payloads. Two independent encoders agreeing module for module is the strongest check available
 * without a device; a scan on a real phone is still the last proof and is not claimed here.
 */
object QrEncoder {

    /** Error correction level M: 15% recovery, what the legacy card uses. */
    private const val EC_M = 0

    /** One version's block structure at level M: groups of (block count, total codewords, data codewords). */
    private data class BlockSpec(val groups: List<Triple<Int, Int, Int>>) {
        val dataCodewords: Int get() = groups.sumOf { it.first * it.third }
        val totalCodewords: Int get() = groups.sumOf { it.first * it.second }
    }

    private val BLOCKS_M = listOf(
        BlockSpec(listOf(Triple(1, 26, 16))),        // 1
        BlockSpec(listOf(Triple(1, 44, 28))),        // 2
        BlockSpec(listOf(Triple(1, 70, 44))),        // 3
        BlockSpec(listOf(Triple(2, 50, 32))),        // 4
        BlockSpec(listOf(Triple(2, 67, 43))),        // 5
        BlockSpec(listOf(Triple(4, 43, 27))),        // 6
        BlockSpec(listOf(Triple(4, 49, 31))),        // 7
        BlockSpec(listOf(Triple(2, 60, 38), Triple(2, 61, 39))),   // 8
        BlockSpec(listOf(Triple(3, 58, 36), Triple(2, 59, 37))),   // 9
        BlockSpec(listOf(Triple(4, 69, 43), Triple(1, 70, 44))),   // 10
        BlockSpec(listOf(Triple(1, 80, 50), Triple(4, 81, 51))),   // 11
        BlockSpec(listOf(Triple(6, 58, 36), Triple(2, 59, 37)))    // 12
    )

    /** Alignment pattern centres per version, from the standard's table. */
    private val ALIGN = listOf(
        emptyList(), listOf(6, 18), listOf(6, 22), listOf(6, 26), listOf(6, 30), listOf(6, 34),
        listOf(6, 22, 38), listOf(6, 24, 42), listOf(6, 26, 46), listOf(6, 28, 50), listOf(6, 30, 54),
        listOf(6, 32, 58)
    )

    /** The encoded symbol: [size] modules square, [modules] true where the module is dark. */
    class Matrix(val size: Int, val mask: Int, private val modules: Array<BooleanArray>) {
        fun dark(row: Int, col: Int): Boolean = modules[row][col]
        fun rows(): List<String> = modules.map { row -> row.joinToString("") { if (it) "1" else "0" } }
    }

    /**
     * Encodes [text] as a byte-mode symbol. Returns null when the text does not fit in the largest version
     * this encoder builds, so a caller shows its own line instead of drawing a truncated code.
     */
    fun encode(text: String): Matrix? {
        val bytes = text.toByteArray(Charsets.UTF_8)
        val version = (1..BLOCKS_M.size).firstOrNull { fits(bytes.size, it) } ?: return null
        return build(bytes, version, forcedMask = null)
    }

    /** Test hook: builds with a chosen mask instead of the penalty-chosen one. */
    internal fun encodeWithMask(text: String, mask: Int): Matrix? {
        val bytes = text.toByteArray(Charsets.UTF_8)
        val version = (1..BLOCKS_M.size).firstOrNull { fits(bytes.size, it) } ?: return null
        return build(bytes, version, forcedMask = mask)
    }

    /** Byte mode: 4 bits of mode, then 8 or 16 bits of length, then the bytes. */
    private fun fits(byteCount: Int, version: Int): Boolean {
        val lengthBits = if (version <= 9) 8 else 16
        val need = 4 + lengthBits + byteCount * 8
        return need <= BLOCKS_M[version - 1].dataCodewords * 8
    }

    private fun build(bytes: ByteArray, version: Int, forcedMask: Int?): Matrix {
        val spec = BLOCKS_M[version - 1]
        val data = dataCodewords(bytes, version, spec.dataCodewords)
        val all = addErrorCorrection(data, spec)
        val size = version * 4 + 17
        val modules = Array(size) { BooleanArray(size) }
        val reserved = Array(size) { BooleanArray(size) }

        placeFinder(modules, reserved, 0, 0)
        placeFinder(modules, reserved, size - 7, 0)
        placeFinder(modules, reserved, 0, size - 7)
        placeTiming(modules, reserved)
        placeAlignment(modules, reserved, version)
        if (version >= 7) placeVersion(modules, reserved, version)
        // The dark module, always set, at (4 * version + 9, 8).
        modules[4 * version + 9][8] = true
        reserved[4 * version + 9][8] = true

        // The format information is written last, but its positions must be reserved before the data is
        // placed, or the data stream writes into them and the symbol is corrupt.
        reserveFormat(modules, reserved)

        placeData(modules, reserved, all)

        if (forcedMask != null) {
            applyMask(modules, reserved, forcedMask)
            placeFormat(modules, forcedMask)
            return Matrix(size, forcedMask, modules)
        }
        var bestMask = 0
        var bestPenalty = Double.MAX_VALUE
        var best: Array<BooleanArray>? = null
        for (mask in 0 until 8) {
            val candidate = modules.map { it.copyOf() }.toTypedArray()
            applyMask(candidate, reserved, mask)
            // The reference encoder scores a candidate with its format modules still blank, and only writes the
            // real format bits into the winner. Scoring with them filled picks a different mask, which produces a
            // different symbol from the same data, so the blank-format rule is part of matching it.
            val penalty = penalty(candidate)
            if (penalty < bestPenalty) {
                bestPenalty = penalty
                bestMask = mask
                best = candidate
            }
        }
        placeFormat(best!!, bestMask)
        return Matrix(size, bestMask, best)
    }

    private fun dataCodewords(bytes: ByteArray, version: Int, capacity: Int): IntArray {
        val bits = StringBuilder()
        bits.append("0100")                                    // byte mode
        val lengthBits = if (version <= 9) 8 else 16
        bits.append(bitsOf(bytes.size, lengthBits))
        for (b in bytes) bits.append(bitsOf(b.toInt() and 0xFF, 8))
        val capacityBits = capacity * 8
        val terminator = minOf(4, capacityBits - bits.length)
        repeat(terminator) { bits.append('0') }
        while (bits.length % 8 != 0) bits.append('0')
        val out = ArrayList<Int>()
        var i = 0
        while (i < bits.length) {
            out += bits.substring(i, i + 8).toInt(2)
            i += 8
        }
        // Pad codewords alternate, starting with 0xEC, until the capacity is full.
        var pad = 0xEC
        while (out.size < capacity) {
            out += pad
            pad = if (pad == 0xEC) 0x11 else 0xEC
        }
        return out.toIntArray()
    }

    private fun bitsOf(value: Int, length: Int): String =
        Integer.toBinaryString(value).padStart(length, '0').takeLast(length)

    /** Reed-Solomon over GF(256) with the standard 0x11D primitive polynomial, then interleaving. */
    private fun addErrorCorrection(data: IntArray, spec: BlockSpec): IntArray {
        val blocks = ArrayList<Pair<IntArray, IntArray>>()
        var offset = 0
        for ((count, total, dataCount) in spec.groups) {
            repeat(count) {
                val block = data.copyOfRange(offset, offset + dataCount)
                offset += dataCount
                blocks += block to rsRemainder(block, total - dataCount)
            }
        }
        val maxData = blocks.maxOf { it.first.size }
        val maxEc = blocks.maxOf { it.second.size }
        val out = ArrayList<Int>()
        for (i in 0 until maxData) for ((d, _) in blocks) if (i < d.size) out += d[i]
        for (i in 0 until maxEc) for ((_, e) in blocks) if (i < e.size) out += e[i]
        return out.toIntArray()
    }

    private fun rsRemainder(data: IntArray, ecCount: Int): IntArray {
        val divisor = generator(ecCount)
        val result = IntArray(ecCount)
        for (b in data) {
            val factor = (b xor result[0]) and 0xFF
            System.arraycopy(result, 1, result, 0, ecCount - 1)
            result[ecCount - 1] = 0
            for (i in 0 until ecCount) {
                result[i] = result[i] xor gfMul(divisor[i], factor)
            }
        }
        return result
    }

    private fun generator(degree: Int): IntArray {
        var poly = intArrayOf(1)
        for (i in 0 until degree) {
            val next = IntArray(poly.size + 1)
            for (j in poly.indices) {
                next[j] = next[j] xor poly[j]
                next[j + 1] = next[j + 1] xor gfMul(poly[j], gfExp(i))
            }
            poly = next
        }
        return poly.copyOfRange(1, poly.size)
    }

    private fun gfMul(a: Int, b: Int): Int {
        var result = 0
        var x = a and 0xFF
        var y = b and 0xFF
        while (y != 0) {
            if (y and 1 != 0) result = result xor x
            x = x shl 1
            if (x and 0x100 != 0) x = x xor 0x11D
            y = y shr 1
        }
        return result and 0xFF
    }

    private fun gfExp(power: Int): Int {
        var v = 1
        repeat(power) {
            v = v shl 1
            if (v and 0x100 != 0) v = v xor 0x11D
        }
        return v and 0xFF
    }

    private fun placeFinder(m: Array<BooleanArray>, r: Array<BooleanArray>, row: Int, col: Int) {
        for (dr in -1..7) for (dc in -1..7) {
            val rr = row + dr
            val cc = col + dc
            if (rr < 0 || cc < 0 || rr >= m.size || cc >= m.size) continue
            val inRing = dr in 0..6 && dc in 0..6 &&
                (dr == 0 || dr == 6 || dc == 0 || dc == 6 || (dr in 2..4 && dc in 2..4))
            m[rr][cc] = inRing
            r[rr][cc] = true
        }
    }

    private fun placeTiming(m: Array<BooleanArray>, r: Array<BooleanArray>) {
        for (i in 8 until m.size - 8) {
            val dark = i % 2 == 0
            m[6][i] = dark; r[6][i] = true
            m[i][6] = dark; r[i][6] = true
        }
    }

    private fun placeAlignment(m: Array<BooleanArray>, r: Array<BooleanArray>, version: Int) {
        val centres = ALIGN[version - 1]
        for (row in centres) for (col in centres) {
            // The three finder corners already own their neighbourhood.
            val nearFinder = (row == 6 && col == 6) ||
                (row == 6 && col == m.size - 7) || (row == m.size - 7 && col == 6)
            if (nearFinder) continue
            for (dr in -2..2) for (dc in -2..2) {
                val dark = maxOf(Math.abs(dr), Math.abs(dc)) != 1
                m[row + dr][col + dc] = dark
                r[row + dr][col + dc] = true
            }
        }
    }

    private fun placeVersion(m: Array<BooleanArray>, r: Array<BooleanArray>, version: Int) {
        val bits = versionBits(version)
        for (i in 0 until 18) {
            val bit = (bits shr i) and 1 == 1
            val a = m.size - 11 + i % 3
            val b = i / 3
            m[b][a] = bit; r[b][a] = true
            m[a][b] = bit; r[a][b] = true
        }
    }

    private fun versionBits(version: Int): Int {
        var d = version shl 12
        for (i in 0 until 6) if ((d shr (12 - i)) and 1 == 1) d = d xor (0x1F25 shl (5 - i))
        return (version shl 12) or d
    }

    /** Zig-zag placement, two columns at a time from the right, skipping the vertical timing column. */
    private fun placeData(m: Array<BooleanArray>, r: Array<BooleanArray>, codewords: IntArray) {
        var bitIndex = 0
        var right = m.size - 1
        while (right >= 1) {
            if (right == 6) right = 5
            for (vert in 0 until m.size) {
                for (j in 0 until 2) {
                    val col = right - j
                    val upward = ((right + 1) and 2) == 0
                    val row = if (upward) m.size - 1 - vert else vert
                    if (r[row][col]) continue
                    val bit = if (bitIndex < codewords.size * 8) {
                        (codewords[bitIndex / 8] shr (7 - bitIndex % 8)) and 1 == 1
                    } else false
                    m[row][col] = bit
                    bitIndex++
                }
            }
            right -= 2
        }
    }

    private fun applyMask(m: Array<BooleanArray>, reserved: Array<BooleanArray>, mask: Int) {
        for (row in m.indices) for (col in m.indices) {
            if (reserved[row][col]) continue
            val flip = when (mask) {
                0 -> (row + col) % 2 == 0
                1 -> row % 2 == 0
                2 -> col % 3 == 0
                3 -> (row + col) % 3 == 0
                4 -> (row / 2 + col / 3) % 2 == 0
                5 -> (row * col) % 2 + (row * col) % 3 == 0
                6 -> ((row * col) % 2 + (row * col) % 3) % 2 == 0
                else -> ((row + col) % 2 + (row * col) % 3) % 2 == 0
            }
            if (flip) m[row][col] = !m[row][col]
        }
    }

    /** Marks every module the format information owns, so the data stream skips it. */
    private fun reserveFormat(m: Array<BooleanArray>, r: Array<BooleanArray>) {
        val n = m.size
        for (i in 0 until 9) {
            if (i != 6) { r[8][i] = true; r[i][8] = true }
        }
        for (i in 0 until 8) r[8][n - 1 - i] = true
        for (i in 0 until 7) r[n - 1 - i][8] = true
        r[n - 8][8] = true
    }

    private fun placeFormat(m: Array<BooleanArray>, mask: Int) {
        val data = (EC_M shl 3) or mask
        var rem = data
        for (i in 0 until 10) rem = (rem shl 1) xor (((rem shr 9) and 1) * 0x537)
        val bits = ((data shl 10) or rem) xor 0x5412
        for (i in 0 until 15) {
            val bit = (bits shr i) and 1 == 1
            // Around the top-left finder.
            when {
                i < 6 -> m[i][8] = bit
                i < 8 -> m[i + 1][8] = bit
                else -> m[m.size - 15 + i][8] = bit
            }
            // The split copy along the other two finders.
            when {
                i < 8 -> m[8][m.size - i - 1] = bit
                i < 9 -> m[8][15 - i - 1 + 1] = bit
                else -> m[8][15 - i - 1] = bit
            }
        }
        m[m.size - 8][8] = true
    }

    /**
     * The four penalty rules, summed; the lowest total picks the mask.
     *
     * Rule 1 here counts a module's same-colour neighbours in its eight-module neighbourhood rather than
     * counting runs in a line, and rule 3 looks for the 1:1:3:1:1 pattern alone without requiring four light
     * modules beside it. Both match the reference encoder this tree is verified against, which is what makes the
     * chosen mask come out the same; a matrix that differs only in its mask is a different symbol.
     */
    /** Test hook: the block groups (count, total codewords, data codewords) for a version, level M. */
    internal fun blocksFor(version: Int): List<Triple<Int, Int, Int>> = BLOCKS_M[version - 1].groups

    /** Test hook: the penalty of an already-built matrix. */
    internal fun debugPenalty(matrix: Matrix): Double {
        val modules = Array(matrix.size) { r -> BooleanArray(matrix.size) { c -> matrix.dark(r, c) } }
        return penalty(modules)
    }

    private fun penalty(m: Array<BooleanArray>): Double {
        val n = m.size
        var score = 0.0

        // Rule 1: a module with more than five same-colour neighbours in its 3x3 neighbourhood.
        for (row in 0 until n) for (col in 0 until n) {
            var same = 0
            val dark = m[row][col]
            for (r in -1..1) {
                if (row + r < 0 || row + r >= n) continue
                for (c in -1..1) {
                    if (col + c < 0 || col + c >= n) continue
                    if (r == 0 && c == 0) continue
                    if (dark == m[row + r][col + c]) same++
                }
            }
            if (same > 5) score += (3 + same - 5)
        }

        // Rule 2: every two by two block of one colour.
        for (row in 0 until n - 1) for (col in 0 until n - 1) {
            var count = 0
            if (m[row][col]) count++
            if (m[row + 1][col]) count++
            if (m[row][col + 1]) count++
            if (m[row + 1][col + 1]) count++
            if (count == 0 || count == 4) score += 3
        }

        // Rule 3: the finder-like 1:1:3:1:1 pattern, in rows and in columns.
        for (row in 0 until n) for (col in 0 until n - 6) {
            if (m[row][col] && !m[row][col + 1] && m[row][col + 2] && m[row][col + 3] &&
                m[row][col + 4] && !m[row][col + 5] && m[row][col + 6]
            ) score += 40
        }
        for (col in 0 until n) for (row in 0 until n - 6) {
            if (m[row][col] && !m[row + 1][col] && m[row + 2][col] && m[row + 3][col] &&
                m[row + 4][col] && !m[row + 5][col] && m[row + 6][col]
            ) score += 40
        }

        // Rule 4: how far the dark proportion is from half.
        var dark = 0
        for (row in 0 until n) for (col in 0 until n) if (m[row][col]) dark++
        val ratio = Math.abs(100.0 * dark / n / n - 50.0) / 5.0
        score += ratio * 10
        return score
    }

}
