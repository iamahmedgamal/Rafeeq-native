package eg.rafeeq.app.vault

import eg.rafeeq.app.storage.MemoryStore
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

/**
 * A failure in the vault writes nothing.
 *
 * Both of these were fixed on 23 December (`40c68b4e`) and shipped with no test: an unreadable row was handed to
 * the editor as a nameless document and saved over its own ciphertext, and a Drive copy that could not be read
 * was swallowed into null and then ran recovery on an empty vault. A fix nobody measured is a claim, not a
 * guarantee (main, 25 Dec), so these two tests measure the thing that matters:
 *
 * - the row the editor would have opened is marked unreadable and still carries its own ciphertext, field for
 *   field and byte for byte;
 * - a vault file that cannot be read comes back as its own outcome, and the file on disk is byte for byte what
 *   it was, with no lock written and no document replaced.
 */
class VaultFailureWritesNothingTest {

    private val uid = "uid-test-account"

    @Test
    fun `an unreadable row is marked and keeps its ciphertext`() {
        val (key, _) = VaultCrypto.createVaultMeta("1234")
        val (otherKey, _) = VaultCrypto.createVaultMeta("9999")
        val sealed = VaultCrypto.sealDoc(
            key,
            linkedMapOf("id" to "d1", "createdAt" to 1L, "cat" to "أوراق", "title" to "عقد", "body" to "سري"),
        )
        val enc = sealed["enc"]
        assertNotNull("the fixture really is a sealed row", enc)

        val row = VaultRows.forList(otherKey, listOf(sealed)).single()

        assertEquals("the row is marked, and that marker is what keeps the editor off it", true, row[VaultRows.UNREADABLE])
        assertEquals("the ciphertext is the one that was stored", enc, row["enc"])
        assertEquals("the id survives", sealed["id"], row["id"])
        assertEquals("the date survives", sealed["createdAt"], row["createdAt"])
        assertNotEquals(
            "the editor would have filled its form from this title, so it must not be the real one",
            "عقد",
            row["title"],
        )

        // The marker is not a blanket refusal: the same row opens with the key that sealed it, and carries no mark.
        val opened = VaultRows.forList(key, listOf(sealed)).single()
        assertNull("a row that opens is not marked", opened[VaultRows.UNREADABLE])
        assertEquals("عقد", opened["title"])
        // Unsealing hands back the plain fields and drops the box, so the row that proves the ciphertext is
        // untouched is the STORED one the list was given - not the unsealed copy of it.
        assertNull("the unsealed copy carries no box", opened["enc"])
        assertEquals("the stored row still carries its own ciphertext", enc, sealed["enc"])
    }

    @Test
    fun `recovery on a vault it cannot read refuses and leaves the file byte for byte`() {
        val file = File.createTempFile("vault-unreadable", ".json")
        file.writeText("not json")
        val before = file.readBytes()
        val docs = FileVaultDocuments(file)
        val store = MemoryStore()
        val (key, _) = VaultCrypto.createVaultMeta("1234")
        val salt = VaultRecoveryKey.newSaltB64()
        val wrap = VaultRecoveryKey.wrap(
            key,
            VaultRecoveryKey.kekForAccount(uid, salt),
            VaultRecoveryKey.SOURCE_ACCOUNT,
            salt,
        )

        val outcome = VaultRecoveryFlow.recover(store, docs, wrap, uid, "987654")

        assertEquals(
            "an unreadable vault is its own outcome, not a rewrite",
            VaultRecoveryFlow.Outcome.UnreadableDocuments,
            outcome,
        )
        assertArrayEquals("the file on disk is byte for byte what it was", before, file.readBytes())
        assertNull("no new lock was written", VaultLock(store).meta())
        assertNull("and no recovery wrap was replaced", VaultRecoveryFlow.readWrap(store))
    }

    @Test
    fun `a row whose box or payload will not open is unreadable, not a success`() {
        val (key, _) = VaultCrypto.createVaultMeta("1234")
        // Two shapes the old unsealDoc answered with the row itself: a box that is not a box, and a box that opens
        // to something that is not a JSON object. Both were drawn as documents and both could be edited over.
        val badBox = linkedMapOf<String, Any?>(
            "id" to "d2", "createdAt" to 2L,
            "enc" to linkedMapOf<String, Any?>("iv" to "!!!", "ct" to "!!!"),
        )
        val notJson = linkedMapOf<String, Any?>(
            "id" to "d3", "createdAt" to 3L,
            "enc" to VaultCrypto.encryptText(key, "not json").toMap(),
        )
        val encBefore = badBox["enc"]

        val shown = VaultRows.forList(key, listOf(badBox, notJson))

        assertEquals("a malformed box is marked, not drawn as a document", true, shown[0][VaultRows.UNREADABLE])
        assertEquals("a payload that is not a document is marked too", true, shown[1][VaultRows.UNREADABLE])
        assertEquals("and the malformed box is untouched", encBefore, shown[0]["enc"])

        // Recovery must refuse it instead of resealing it and reporting success.
        val docs = MemoryVaultDocuments()
        docs.put(badBox)
        val salt = VaultRecoveryKey.newSaltB64()
        val wrap = VaultRecoveryKey.wrap(
            key, VaultRecoveryKey.kekForAccount(uid, salt), VaultRecoveryKey.SOURCE_ACCOUNT, salt,
        )
        val outcome = VaultRecoveryFlow.recover(MemoryStore(), docs, wrap, uid, "987654")

        assertEquals("recovery refuses the row it cannot open", VaultRecoveryFlow.Outcome.UnreadableDoc("d2"), outcome)
        assertEquals("and the stored row is exactly what it was", listOf(badBox), docs.list())
    }
}
