package eg.rafeeq.app.vault

import eg.rafeeq.app.expenses.Json
import eg.rafeeq.app.storage.MemoryStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * A sealed row nobody can open is still a document that exists. Answering it with a blank document loses it:
 * the editor saves under the same id, so the row is written over with a new ciphertext and the person's file
 * is gone with no message (review item 20).
 *
 * These tests hold the whole chain, not just one link:
 *
 * - [VaultCrypto.unsealDoc] fails instead of handing back the row or an empty document;
 * - [VaultRowView] marks that row unreadable and takes «تعديل» off it, while a sound row stays editable;
 * - [VaultRecoveryFlow] refuses the rekey with `UnreadableDoc` instead of sealing an unopened row into the new
 *   vault and reporting `Done`.
 */
class VaultUnreadableDocTest {

    private val uid = "uid-unreadable"

    private fun vault(pin: String): Pair<javax.crypto.SecretKey, VaultMeta> = VaultCrypto.createVaultMeta(pin)

    private fun plainDoc(id: String) = linkedMapOf<String, Any?>(
        "id" to id, "createdAt" to 1000L, "cat" to "أوراق", "title" to "passport", "expiry" to "2030-01-01"
    )

    /** An envelope whose `enc` is not a box at all: the shape a truncated or half-written row has. */
    private fun boxlessRow(id: String) = linkedMapOf<String, Any?>(
        "id" to id, "createdAt" to 1000L, "enc" to linkedMapOf<String, Any?>("iv" to "AAAAAAAAAAAAAAAA")
    )

    /** A real box, sealed under a key that is not this vault's: the wrong-PIN and re-keyed-vault case. */
    private fun foreignKeyRow(id: String): Map<String, Any?> {
        val (other, _) = vault("9999")
        return linkedMapOf("id" to id, "createdAt" to 1000L, "enc" to VaultCrypto.encryptText(other, Json.write(plainDoc(id))).toMap())
    }

    /** A box this key opens, whose plaintext is not a JSON object: a web-app write we cannot read. */
    private fun notAnObjectRow(id: String, key: javax.crypto.SecretKey): Map<String, Any?> =
        linkedMapOf("id" to id, "createdAt" to 1000L, "enc" to VaultCrypto.encryptText(key, "[1,2,3]").toMap())

    private fun mustFail(what: String, block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            return
        }
        fail("$what: the row came back as a document instead of failing, so the editor would write over it")
    }

    @Test
    fun `an enc that is not a box fails instead of returning the row`() {
        val (key, _) = vault("1234")
        mustFail("missing ct") { VaultCrypto.unsealDoc(key, boxlessRow("d1")) }
        mustFail("enc is a string") {
            VaultCrypto.unsealDoc(key, linkedMapOf("id" to "d1", "createdAt" to 1000L, "enc" to "sealed"))
        }
        mustFail("ct is not base64") {
            VaultCrypto.unsealDoc(key, linkedMapOf("id" to "d1", "createdAt" to 1000L, "enc" to linkedMapOf("iv" to "AAAA", "ct" to "!!")))
        }
    }

    @Test
    fun `a box sealed under another key fails`() {
        val (key, _) = vault("1234")
        mustFail("sealed under another key") { VaultCrypto.unsealDoc(key, foreignKeyRow("d2")) }
    }

    @Test
    fun `a box that opens to something other than a JSON object fails`() {
        val (key, _) = vault("1234")
        mustFail("plaintext is a list") { VaultCrypto.unsealDoc(key, notAnObjectRow("d3", key)) }
        mustFail("plaintext is empty") {
            VaultCrypto.unsealDoc(key, linkedMapOf("id" to "d3", "createdAt" to 1000L, "enc" to VaultCrypto.encryptText(key, "").toMap()))
        }
    }

    @Test
    fun `a sound row still opens and keeps its fields`() {
        val (key, _) = vault("1234")
        val sealed = VaultCrypto.sealDoc(key, plainDoc("d4"))
        val opened = VaultCrypto.unsealDoc(key, sealed)
        assertEquals("passport", opened["title"])
        assertEquals("2030-01-01", opened["expiry"])
        assertEquals(1000L, opened["createdAt"])
        assertNull("the ciphertext does not survive the open", opened["enc"])
    }

    @Test
    fun `a row that will not open is marked unreadable and cannot be edited`() {
        val (key, _) = vault("1234")
        val shown = VaultRowView.display(key, boxlessRow("d5"), unreadableTitle = "مستند مش قابل للقراءة", unreadableReason = "البيانات تالفة")
        assertEquals(true, shown[VaultRowView.UNREADABLE])
        assertEquals("مستند مش قابل للقراءة", shown["title"])
        assertEquals("البيانات تالفة", shown["cat"])
        assertFalse("«تعديل» must be gone, or the editor saves over the ciphertext", VaultRowView.editable(shown))
        assertEquals("the stored row itself is untouched", linkedMapOf<String, Any?>("iv" to "AAAAAAAAAAAAAAAA"), shown["enc"])
    }

    @Test
    fun `a sound row and a plain row stay editable`() {
        val (key, _) = vault("1234")
        val sealed = VaultRowView.display(key, VaultCrypto.sealDoc(key, plainDoc("d6")), "x", "y")
        assertEquals("passport", sealed["title"])
        assertNull(sealed[VaultRowView.UNREADABLE])
        assertTrue(VaultRowView.editable(sealed))

        val plain = VaultRowView.display(key, plainDoc("d7"), "x", "y")
        assertTrue("a row written before the lock existed is not unreadable", VaultRowView.editable(plain))
    }

    @Test
    fun `recovery stops at the row it cannot open instead of reporting Done`() {
        val store = MemoryStore()
        val (oldKey, meta) = vault("1234")
        VaultLock(store).saveMeta(meta)
        val good = VaultCrypto.sealDoc(oldKey, plainDoc("ok"))
        val docs = MemoryVaultDocuments(listOf(good, boxlessRow("bad")))
        VaultRecoveryFlow.prepare(store, oldKey, VaultRecoveryKey.SOURCE_ACCOUNT, uid)
        val wrap = VaultRecoveryFlow.readWrap(store)!!
        val before = Json.parse(Json.write(docs.list()))
        val metaBefore = store.get(VaultCrypto.VAULT_META_KEY)

        val outcome = VaultRecoveryFlow.recover(store, docs, wrap, uid, "9876")

        assertEquals(VaultRecoveryFlow.Outcome.UnreadableDoc("bad"), outcome)
        assertEquals("no row was resealed over the one that would not open", before, Json.parse(Json.write(docs.list())))
        assertEquals("and the lock is left on the old PIN", metaBefore, store.get(VaultCrypto.VAULT_META_KEY))
        assertTrue("the old PIN still opens the vault", VaultCrypto.open("1234", VaultLock(store).meta()!!) is VaultCrypto.VaultOpen.Open)
    }
}
