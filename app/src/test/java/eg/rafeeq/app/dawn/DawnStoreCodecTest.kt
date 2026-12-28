package eg.rafeeq.app.dawn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * The stored places are the only thing standing between a person and being asked to photograph a room that
 * rafeeq no longer recognises. These tests hold the three rules the alarm depends on: an exact round-trip, a
 * recipe change that drops old registrations instead of reinterpreting them, and a corrupt string that is an
 * empty history rather than an exception thrown inside a ringing alarm.
 */
class DawnStoreCodecTest {

    private fun descriptor(seed: Float = 0.5f, version: Int = DawnDescriptor.VERSION): DawnDescriptor {
        val cells = DawnDescriptor.CELLS
        val hue = DawnDescriptor.HUE_BINS
        val sat = DawnDescriptor.SAT_BINS
        return DawnDescriptor(
            cells = cells,
            hueBins = hue,
            satBins = sat,
            histograms = FloatArray(cells * cells * hue * sat) { seed + it * 1e-4f },
            edgeDensity = FloatArray(cells * cells) { seed * it },
            dHash = 0x5A5A_1234_ABCD_0001L,
            gridLuma = FloatArray(DawnDescriptor.GRID * DawnDescriptor.GRID) { (it % 7) * seed },
            version = version,
        )
    }

    @Test
    fun roundTripKeepsEveryNumberExactly() {
        val original = listOf(
            DawnRegistration(descriptor(0.25f), 1_000L),
            DawnRegistration(descriptor(0.75f), 2_000L),
        )
        val back = DawnCodec.decode(DawnCodec.encode(original))

        assertEquals(2, back.size)
        // Newest first, whatever order it was written in.
        assertEquals(2_000L, back[0].takenAtMs)
        for (i in original.indices) {
            val a = original[original.size - 1 - i].descriptor
            val b = back[i].descriptor
            assertEquals(a.cells, b.cells)
            assertEquals(a.hueBins, b.hueBins)
            assertEquals(a.satBins, b.satBins)
            assertEquals(a.dHash, b.dHash)
            assertEquals(a.version, b.version)
            assertEquals(a.histograms.size, b.histograms.size)
            for (k in a.histograms.indices) assertTrue(abs(a.histograms[k] - b.histograms[k]) == 0f)
            for (k in a.edgeDensity.indices) assertTrue(abs(a.edgeDensity[k] - b.edgeDensity[k]) == 0f)
            for (k in a.gridLuma.indices) assertTrue(abs(a.gridLuma[k] - b.gridLuma[k]) == 0f)
        }
    }

    @Test
    fun anEntryFromAnotherRecipeIsDroppedNotReinterpreted() {
        val raw = DawnCodec.encode(
            listOf(
                DawnRegistration(descriptor(0.4f), 1_000L),
                DawnRegistration(descriptor(0.6f, version = DawnDescriptor.VERSION + 1), 2_000L),
            ),
        )
        val back = DawnCodec.decode(raw)
        assertEquals(1, back.size)
        assertEquals(1_000L, back[0].takenAtMs)
    }

    @Test
    fun aCorruptStringIsAnEmptyHistoryAndNeverThrows() {
        assertEquals(0, DawnCodec.decode("").size)
        assertEquals(0, DawnCodec.decode(null).size)
        assertEquals(0, DawnCodec.decode("not json at all").size)
        assertEquals(0, DawnCodec.decode("""[{"v":1}]""").size)
        // One damaged entry must not cost the intact ones.
        val good = DawnCodec.encode(listOf(DawnRegistration(descriptor(), 5_000L)))
        val mixed = good.dropLast(1) + ""","broken"]"""
        assertEquals(1, DawnCodec.decode(mixed).size)
    }

    @Test
    fun onlyTheNewestThreeMorningsAreKept() {
        var history = emptyList<DawnRegistration>()
        for (day in 1..5) {
            history = DawnCodec.withRegistration(history, descriptor(0.1f * day), day * 1_000L)
        }
        val decoded = DawnCodec.decode(DawnCodec.encode(history))
        assertEquals(DawnCodec.MAX_REFERENCES, decoded.size)
        assertEquals(5_000L, decoded[0].takenAtMs)
        assertEquals(3_000L, decoded[2].takenAtMs)
        assertNotEquals(2_000L, decoded[2].takenAtMs)
    }

    @Test
    fun aNewRecipeReplacesTheHistoryInsteadOfJoiningIt() {
        val old = DawnCodec.encode(listOf(DawnRegistration(descriptor(), 1_000L)))
        val history = DawnCodec.decode(old)
        val next = DawnCodec.withRegistration(
            history,
            descriptor(0.9f, version = DawnDescriptor.VERSION + 1),
            2_000L,
        )
        assertEquals(1, next.size)
        assertEquals(DawnDescriptor.VERSION + 1, next[0].descriptor.version)
    }
}
