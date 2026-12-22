package eg.rafeeq.app.storage.seal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The envelope itself: what a sealed value looks like, and what happens when it is not what it claims. */
class LocalSealTest {

    private val seal = LocalSeal(LocalSeal.randomKey())

    @Test fun textRoundTrips() {
        val plain = """{"items":[{"label":"عيش","amount":12.5}],"note":"شغل البيت"}"""
        val sealed = seal.sealText(plain)

        assertTrue("a sealed value carries the version prefix", sealed.startsWith(LocalSeal.TEXT_PREFIX))
        assertFalse("the plain text must not survive inside the sealed value", sealed.contains("عيش"))

        val opened = seal.openText(sealed)
        assertTrue(opened is LocalSeal.Opened.Value)
        opened as LocalSeal.Opened.Value
        assertEquals(plain, opened.text)
        assertTrue("it says it was sealed, so a migration can skip it", opened.sealed)
    }

    @Test fun eachSealUsesItsOwnIv() {
        val a = seal.sealText("same")
        val b = seal.sealText("same")
        assertTrue("two seals of one value must not look alike", a != b)
    }

    @Test fun plainTextIsHandedBackUntouched() {
        val opened = seal.openText("{\"v\":1}")
        assertTrue(opened is LocalSeal.Opened.Value)
        opened as LocalSeal.Opened.Value
        assertEquals("{\"v\":1}", opened.text)
        assertFalse("a pre-seal value is not reported as sealed", opened.sealed)
    }

    @Test fun nothingIsMissingNotEmptyText() {
        assertTrue(seal.openText(null) is LocalSeal.Opened.Missing)
        assertTrue(seal.openText("") is LocalSeal.Opened.Missing)
        assertTrue(seal.openText("   ") is LocalSeal.Opened.Missing)
    }

    @Test fun anEditedValueDoesNotOpen() {
        val sealed = seal.sealText("expenses")
        val body = sealed.substring(LocalSeal.TEXT_PREFIX.length)
        val iv = body.substringBefore(':')
        val ct = body.substringAfter(':')
        val flipped = if (ct[0] == 'A') 'B' else 'A'
        val tampered = LocalSeal.TEXT_PREFIX + iv + ":" + flipped + ct.substring(1)

        val opened = seal.openText(tampered)
        assertTrue("a changed value must be unreadable, never a different value", opened is LocalSeal.Opened.Unreadable)
    }

    @Test fun anotherKeyDoesNotOpen() {
        val sealed = seal.sealText("expenses")
        val other = LocalSeal(LocalSeal.randomKey())
        assertTrue(other.openText(sealed) is LocalSeal.Opened.Unreadable)
    }

    @Test fun aBrokenEnvelopeIsUnreadableNotPlain() {
        assertTrue(seal.openText(LocalSeal.TEXT_PREFIX + "no-separator") is LocalSeal.Opened.Unreadable)
        assertTrue(seal.openText(LocalSeal.TEXT_PREFIX + "AAAA:") is LocalSeal.Opened.Unreadable)
    }

    @Test fun bytesRoundTripAndPlainBytesPassThrough() {
        val plain = byteArrayOf(0x5b, 0x7b, 0x7d, 0x5d) // [{}]
        val sealed = seal.sealBytes(plain)
        assertTrue("the file starts with its magic", seal.isSealedBytes(sealed))
        assertFalse("the magic is not in the plain bytes", seal.isSealedBytes(plain))

        val opened = seal.openBytes(sealed)
        assertTrue(opened is LocalSeal.Opened.Bytes)
        assertEquals(plain.toList(), (opened as LocalSeal.Opened.Bytes).bytes.toList())
        assertTrue(opened.sealed)

        val legacy = seal.openBytes(plain)
        assertTrue(legacy is LocalSeal.Opened.Bytes)
        assertEquals(plain.toList(), (legacy as LocalSeal.Opened.Bytes).bytes.toList())
        assertFalse(legacy.sealed)
    }

    @Test fun emptyBytesAreMissingAndAShortSealedFileIsUnreadable() {
        assertTrue(seal.openBytes(null) is LocalSeal.Opened.Missing)
        assertTrue(seal.openBytes(ByteArray(0)) is LocalSeal.Opened.Missing)
        // The magic alone is sealed data that stopped mid-write: it must be reported as sealed (so the provider does
        // not mint a fresh key over it) and as unreadable (so a caller never parses the remains as a plain file).
        assertTrue(seal.isSealedBytes(LocalSeal.MAGIC))
        assertTrue(seal.isSealedBytes(LocalSeal.MAGIC + ByteArray(5)))
        assertEquals("truncated", (seal.openBytes(LocalSeal.MAGIC + ByteArray(5)) as LocalSeal.Opened.Unreadable).detail)
        assertFalse(seal.isSealedBytes(null))
        assertFalse("bytes that do not start with the magic are plain", seal.isSealedBytes("plain text".toByteArray()))
    }

    @Test fun theDataKeyIsWhatItSaysItIs() {
        val key = LocalSeal.randomKey()
        assertNotNull(key)
        assertEquals(LocalSeal.KEY_BYTES, key.encoded.size)
        assertEquals("AES", key.algorithm)
    }
}
