package eg.rafeeq.app.storage.seal

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The one-time sweep that seals what was already on the device: it must convert every plain value, must
 * not touch anything already sealed, and must never leave a file it cannot read.
 */
class SealSweepTest {

    private val seal = LocalSeal(LocalSeal.randomKey())

    @Test fun sweepSealsPlainValuesAndSkipsBlankAndSealed() {
        val values = mutableMapOf(
            "rfq_expenses" to """{"rows":[]}""",
            "rfq_goals" to """{"goal":1000}""",
            "rfq_blank" to "",
            "rfq_already" to seal.sealText("""{"v":1}"""),
        )

        assertEquals(2, SealSweep.sweep(values, seal))

        assertTrue(values["rfq_expenses"]!!.startsWith(LocalSeal.TEXT_PREFIX))
        assertTrue(values["rfq_goals"]!!.startsWith(LocalSeal.TEXT_PREFIX))
        assertEquals("a blank value has nothing to hide", "", values["rfq_blank"])
        assertEquals("a sealed value is left exactly as it was", seal.sealText("""{"v":1}""").length, values["rfq_already"]!!.length)
        assertEquals("and it still opens", """{"v":1}""", (seal.openText(values["rfq_already"]) as LocalSeal.Opened.Value).text)

        assertEquals("a second pass does nothing", 0, SealSweep.sweep(values, seal))
    }

    @Test fun aPlainFileIsSealedInPlaceAndStillReadsBack() {
        val file = File.createTempFile("vault", ".json").also { it.delete() }
        val plain = """[{"id":"a","createdAt":1}]""".toByteArray(Charsets.UTF_8)
        file.writeBytes(plain)

        assertTrue(SealSweep.sealFile(file, seal))

        val onDisk = file.readBytes()
        assertFalse("the ids must not be readable in the file", String(onDisk, Charsets.UTF_8).contains("\"a\""))
        val opened = seal.openBytes(onDisk)
        assertTrue(opened is LocalSeal.Opened.Bytes)
        assertArrayEquals(plain, (opened as LocalSeal.Opened.Bytes).bytes)

        assertFalse("an already sealed file is not rewritten", SealSweep.sealFile(file, seal))
    }

    @Test fun theSweepAndTheLockedOutCheckCoverTheSameFiles() {
        // Two lists, one job: the sweep seals what is there, the presence check decides whether a device with
        // no key is locked out. A file in one and not the other means either plain values that never get
        // sealed, or a device that looks new while it holds sealed data.
        assertEquals(SealPresence.PREF_FILES.toSet(), SealMigration.PREF_FILES.toSet())
        assertTrue(SealMigration.PREF_FILES.contains("rafeeq_local"))
        assertTrue(SealMigration.PREF_FILES.contains("rafeeq_widget"))
        assertTrue(SealMigration.PREF_FILES.contains("rafeeq_widget_radio"))
        assertTrue(SealMigration.PREF_FILES.contains("transport_prices"))
    }

    @Test fun aFileThatCannotBeSealedIsLeftAlone() {
        val file = File.createTempFile("vault", ".json").also { it.delete() }
        assertFalse("a missing file is not an error", SealSweep.sealFile(file, seal))

        file.writeBytes(ByteArray(0))
        assertFalse(SealSweep.sealFile(file, seal))
        assertEquals("an empty file stays empty, it is not replaced with a sealed empty one", 0L, file.length())
    }
}
