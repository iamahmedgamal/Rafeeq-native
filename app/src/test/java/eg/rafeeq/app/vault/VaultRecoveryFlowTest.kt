package eg.rafeeq.app.vault

import eg.rafeeq.app.expenses.Json
import eg.rafeeq.app.storage.MemoryStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Recovery for a forgotten vault PIN.
 *
 * The vault key is PBKDF2(PIN, salt) and nothing else can produce it, so a forgotten PIN is permanent loss
 * today. [VaultRecoveryKey] keeps a sealed copy of that key under a KEK, and [VaultRecoveryFlow] uses it to
 * set a new PIN over the same documents. These tests hold the four promises the path makes:
 *
 * - a recovery with the right secret opens the vault under a new PIN, and every document keeps its contents;
 * - the old PIN stops working, and the new wrap holds the new key (a wrap for a dead key is a trap);
 * - a wrong secret, an edited wrap, or one document that will not open changes nothing at all;
 * - a phone with no vault file can adopt the Drive backup with the same wrap.
 */
class VaultRecoveryFlowTest {

    private val uid = "uid-test-account"

    private fun vault(pin: String): Pair<javax.crypto.SecretKey, VaultMeta> = VaultCrypto.createVaultMeta(pin)

    private fun doc(id: String, createdAt: Long, title: String): Map<String, Any?> =
        linkedMapOf("id" to id, "createdAt" to createdAt, "cat" to "أوراق", "title" to title, "expiry" to "2030-01-01")

    @Test
    fun `the account wrap opens only with its own account`() {
        val salt = VaultRecoveryKey.newSaltB64()
        val (key, _) = vault("1234")
        val kek = VaultRecoveryKey.kekForAccount(uid, salt)
        val wrap = VaultRecoveryKey.wrap(key, kek, VaultRecoveryKey.SOURCE_ACCOUNT, salt)

        val opened = VaultRecoveryKey.unwrap(wrap, kek)
        assertTrue(opened != null && opened.encoded.contentEquals(key.encoded))
        assertNull(VaultRecoveryKey.unwrap(wrap, VaultRecoveryKey.kekForAccount("uid-someone-else", salt)))
    }

    @Test
    fun `an edited wrap does not open`() {
        val salt = VaultRecoveryKey.newSaltB64()
        val (key, _) = vault("1234")
        val kek = VaultRecoveryKey.kekForAccount(uid, salt)
        val wrap = VaultRecoveryKey.wrap(key, kek, VaultRecoveryKey.SOURCE_ACCOUNT, salt)
        val edited = wrap.copy(ct = wrap.ct.dropLast(4) + "AAAA")

        assertNull(VaultRecoveryKey.unwrap(edited, kek))
    }

    @Test
    fun `a wrap survives the store and is refused when it is not well shaped`() {
        val salt = VaultRecoveryKey.newSaltB64()
        val (key, _) = vault("1234")
        val wrap = VaultRecoveryKey.wrap(key, VaultRecoveryKey.kekForAccount(uid, salt), VaultRecoveryKey.SOURCE_ACCOUNT, salt)

        assertEquals(wrap, RecoveryWrap.parse(Json.write(wrap.toMap())))
        assertNull(RecoveryWrap.from(wrap.toMap() + ("source" to "server")))
        assertNull(RecoveryWrap.from(wrap.toMap() + ("salt" to "AAAA")))
        assertNull(RecoveryWrap.parse("not json"))
    }

    @Test
    fun `recovery re-keys the vault and keeps every document`() {
        val store = MemoryStore()
        val docs = MemoryVaultDocuments()
        val (oldKey, meta) = vault("1234")
        VaultLock(store).saveMeta(meta)
        VaultLock(store).saveAttempts(4, 99L)
        val rows = listOf(doc("d1", 1000L, "passport"), doc("d2", 2000L, "licence"), doc("d3", 3000L, "lease"))
        docs.put(VaultCrypto.sealDoc(oldKey, rows[0]))
        docs.put(VaultCrypto.sealDoc(oldKey, rows[1]))
        docs.put(rows[2]) // written before the lock existed: plain, and it must come out sealed like the rest
        VaultRecoveryFlow.prepare(store, oldKey, VaultRecoveryKey.SOURCE_ACCOUNT, uid)
        val wrap = VaultRecoveryFlow.readWrap(store)!!
        val wrapSalt = wrap.salt

        assertEquals(VaultRecoveryFlow.Outcome.Done(3), VaultRecoveryFlow.recover(store, docs, wrap, uid, "9876"))

        val newMeta = VaultLock(store).meta()!!
        val opened = VaultCrypto.open("9876", newMeta)
        assertTrue(opened is VaultCrypto.VaultOpen.Open)
        assertTrue(VaultCrypto.open("1234", newMeta) is VaultCrypto.VaultOpen.WrongPin)
        assertEquals(0, VaultLock(store).attempts().fails)

        val newKey = (opened as VaultCrypto.VaultOpen.Open).key
        val byId = docs.list().associateBy { Json.string(it["id"]) }
        for (row in rows) {
            val sealed = byId[Json.string(row["id"])]!!
            assertTrue("every row is sealed after recovery", sealed["enc"] != null)
            val plain = VaultCrypto.unsealDoc(newKey, sealed)
            assertEquals(row["title"], plain["title"])
            assertEquals(row["cat"], plain["cat"])
            assertEquals(row["expiry"], plain["expiry"])
            assertEquals(row["createdAt"], plain["createdAt"])
        }

        val rewritten = VaultRecoveryFlow.readWrap(store)!!
        assertEquals(wrapSalt, rewritten.salt)
        assertEquals(VaultRecoveryKey.SOURCE_ACCOUNT, rewritten.source)
        val recoveredKey = VaultRecoveryKey.unwrap(rewritten, VaultRecoveryKey.kekFor(rewritten, uid))
        assertTrue(recoveredKey != null && recoveredKey.encoded.contentEquals(newKey.encoded))
    }

    @Test
    fun `creating the lock does not enroll recovery on its own`() {
        // The old test here asserted the opposite and called it correct. It was not: an automatic wrap makes the
        // account a second key to the vault, and the KEK behind it is derived from uid + salt, so reading the
        // settings document and a Drive copy opened the vault with no PIN (main, 22 Dec). Recovery is a choice.
        val store = MemoryStore()
        assertFalse("nothing enrolled before a lock exists", VaultRecoveryFlow.isOn(store))

        VaultSetup.create(store, "123456", uid)

        assertFalse("a new lock carries no wrap until the person asks for one", VaultRecoveryFlow.isOn(store))
        assertFalse("and the screen must not offer the path", VaultRecoveryFlow.isOptIn(store))
    }

    @Test
    fun `a lock enrolls once the person opts in`() {
        val store = MemoryStore()
        VaultSetup.create(store, "123456", uid)
        VaultRecoveryFlow.setOptIn(store, true)

        assertTrue("the choice alone is not a wrap yet", !VaultRecoveryFlow.isOn(store))
        assertTrue("opting in keeps the choice", VaultRecoveryFlow.isOptIn(store))
    }

    @Test
    fun `a lock made without an account is not enrolled`() {
        val store = MemoryStore()
        VaultSetup.create(store, "123456", null)
        assertFalse("no account means no wrap, not a button that ends in WrongKey", VaultRecoveryFlow.isOn(store))
    }

    @Test
    fun `a vault that predates enrollment stays unenrolled without the opt-in`() {
        val store = MemoryStore()
        val (key, meta) = vault("123456")
        VaultLock(store).saveMeta(meta)
        assertFalse("created before this existed: no wrap", VaultRecoveryFlow.isOn(store))

        VaultRecoveryFlow.ensureEnrolled(store, key, uid)

        assertFalse("unlocking is not consent", VaultRecoveryFlow.isOn(store))
        assertFalse("nothing to offer on the screen", VaultRecoveryFlow.usableFor(store, uid))
    }

    @Test
    fun `an answer-sealed wrap can be written, stored and read back`() {
        // The answer source has its own KEK (24 Dec), and it used to be refused by the wrap's own whitelists: the
        // write threw and the read returned null, so setting up a new lock with a security question crashed.
        val store = MemoryStore()
        val (key, _) = vault("123456")
        val salt = VaultRecoveryKey.newSaltB64()
        val wrap = VaultRecoveryKey.wrap(
            key, VaultRecoveryKey.kekForAnswer("الرياض", salt), VaultRecoveryKey.SOURCE_ANSWER, salt,
        )
        VaultRecoveryFlow.saveWrap(store, wrap)

        val read = VaultRecoveryFlow.readWrap(store)
        assertTrue("an answer wrap survives the store", read != null)
        assertEquals(VaultRecoveryKey.SOURCE_ANSWER, read!!.source)
        val opened = VaultRecoveryKey.unwrap(read, VaultRecoveryKey.kekForAnswer("الرياض", salt))
        assertTrue("the answer opens it", opened != null && opened.encoded.contentEquals(key.encoded))
        assertNull("a different answer does not", VaultRecoveryKey.unwrap(read, VaultRecoveryKey.kekForAnswer("القاهرة", salt)))
    }

    @Test
    fun `unlocking never replaces an answer-sealed wrap with the account wrap`() {
        val store = MemoryStore()
        val (key, meta) = vault("123456")
        VaultLock(store).saveMeta(meta)
        VaultRecoveryFlow.setOptIn(store, true)
        val salt = VaultRecoveryKey.newSaltB64()
        val answerWrap = VaultRecoveryKey.wrap(
            key, VaultRecoveryKey.kekForAnswer("الرياض", salt), VaultRecoveryKey.SOURCE_ANSWER, salt,
        )
        VaultRecoveryFlow.saveWrap(store, answerWrap)
        val before = store.get(VaultRecoveryFlow.KEY_WRAP)

        // The account wrap would open for anyone holding the uid, which is not a secret; the answer wrap would not.
        VaultRecoveryFlow.ensureEnrolled(store, key, uid)

        assertEquals("the stronger wrap is left exactly as it was", before, store.get(VaultRecoveryFlow.KEY_WRAP))
        assertEquals(VaultRecoveryKey.SOURCE_ANSWER, VaultRecoveryFlow.readWrap(store)?.source)
    }

    @Test
    fun `the security answer still opens the vault after it was unlocked without the account opt-in`() = kotlinx.coroutines.runBlocking {
        // 30 Dec: the unlock purged the answer wrap as "unconsented", so the question the screen calls the only way
        // back opened nothing.
        val store = MemoryStore()
        val docs = MemoryVaultDocuments()
        val created = VaultSetup.create(store, "123456", uid)
        docs.put(VaultCrypto.sealDoc(created.key, doc("d1", 1000L, "passport")))
        VaultRecoveryFlow.prepareWithAnswer(store, created.key, VaultAnswer.QUESTIONS.first(), "مدرسة النصر")

        VaultRecoveryFlow.ensureEnrolled(store, created.key, uid)

        val wrap = VaultRecoveryFlow.readWrap(store)!!
        assertEquals(VaultRecoveryKey.SOURCE_ANSWER, wrap.source)
        assertEquals(VaultAnswer.QUESTIONS.first(), VaultRecoveryFlow.question(store))
        assertFalse(VaultRecoveryFlow.answerOpens(wrap, "مدرسة تانية"))
        assertTrue(VaultRecoveryFlow.answerOpens(wrap, "مدرسه النصر "))
        assertEquals(VaultRecoveryFlow.Outcome.WrongKey, VaultRecoveryFlow.recover(store, docs, wrap, uid, "654321"))
        assertEquals(VaultRecoveryFlow.Outcome.Done(1), VaultRecoveryFlow.recover(store, docs, wrap, "مدرسة النصر", "654321"))
        val reopened = VaultCrypto.open("654321", VaultLock(store).meta()!!)
        assertTrue(reopened is VaultCrypto.VaultOpen.Open)
        assertTrue(VaultRecoveryFlow.answerOpens(VaultRecoveryFlow.readWrap(store)!!, "مدرسة النصر"))
    }

    @Test
    fun `turning the opt-in off drops the wrap it wrote`() {
        val store = MemoryStore()
        val (key, meta) = vault("123456")
        VaultLock(store).saveMeta(meta)
        VaultRecoveryFlow.setOptIn(store, true)
        VaultRecoveryFlow.ensureEnrolled(store, key, uid)
        assertTrue("with the opt-in the wrap is written", VaultRecoveryFlow.isOn(store))

        VaultRecoveryFlow.setOptIn(store, false)

        assertFalse("and turning it off takes the wrap with it", VaultRecoveryFlow.isOn(store))
        assertEquals(null, VaultRecoveryFlow.readWrap(store))
    }

    @Test
    fun `recovery after creating the lock reopens the documents with a new pin`() {
        val store = MemoryStore()
        val docs = MemoryVaultDocuments()
        val created = VaultSetup.create(store, "123456", uid)
        docs.put(VaultCrypto.sealDoc(created.key, doc("d1", 1000L, "passport")))
        // Recovery is a choice now (22 Dec), so the test makes it instead of assuming the lock wrote a wrap.
        VaultRecoveryFlow.setOptIn(store, true)
        VaultRecoveryFlow.ensureEnrolled(store, created.key, uid)

        val wrap = VaultRecoveryFlow.readWrap(store)
        assertTrue("the opt-in wrote the wrap recovery needs", wrap != null)
        assertEquals(VaultRecoveryFlow.Outcome.Done(1), VaultRecoveryFlow.recover(store, docs, wrap!!, uid, "987654"))

        val opened = VaultCrypto.open("987654", VaultLock(store).meta()!!)
        assertTrue(opened is VaultCrypto.VaultOpen.Open)
        assertEquals("passport", VaultCrypto.unsealDoc((opened as VaultCrypto.VaultOpen.Open).key, docs.list()[0])["title"])
    }

    @Test
    fun `a wrong account changes nothing`() {
        val store = MemoryStore()
        val docs = MemoryVaultDocuments()
        val (key, meta) = vault("1111")
        VaultLock(store).saveMeta(meta)
        docs.put(VaultCrypto.sealDoc(key, doc("x", 1L, "t")))
        val wrap = VaultRecoveryFlow.prepare(store, key, VaultRecoveryKey.SOURCE_ACCOUNT, uid)

        assertEquals(VaultRecoveryFlow.Outcome.WrongKey, VaultRecoveryFlow.recover(store, docs, wrap, "uid-someone-else", "2222"))
        assertTrue(VaultCrypto.open("1111", VaultLock(store).meta()!!) is VaultCrypto.VaultOpen.Open)
        assertEquals("t", VaultCrypto.unsealDoc(key, docs.list()[0])["title"])
    }

    @Test
    fun `a document that will not open stops the whole recovery`() {
        val store = MemoryStore()
        val docs = MemoryVaultDocuments()
        val (key, meta) = vault("1234")
        VaultLock(store).saveMeta(meta)
        docs.put(VaultCrypto.sealDoc(key, doc("good", 1L, "ok")))
        // A row sealed with a different key: the file is partly foreign, so nothing may be rewritten.
        val (otherKey, _) = vault("0000")
        docs.put(VaultCrypto.sealDoc(otherKey, doc("foreign", 2L, "no")))
        val wrap = VaultRecoveryFlow.prepare(store, key, VaultRecoveryKey.SOURCE_ACCOUNT, uid)

        assertEquals(VaultRecoveryFlow.Outcome.UnreadableDoc("foreign"), VaultRecoveryFlow.recover(store, docs, wrap, uid, "9876"))
        // The lock and the row that did open are exactly as they were: nothing was half-rewritten.
        assertTrue(VaultCrypto.open("1234", VaultLock(store).meta()!!) is VaultCrypto.VaultOpen.Open)
        assertEquals("ok", VaultCrypto.unsealDoc(key, docs.list().first { it["id"] == "good" })["title"])
    }

    @Test
    fun `a short pin is refused before anything is touched`() {
        val store = MemoryStore()
        val docs = MemoryVaultDocuments()
        val (key, meta) = vault("1234")
        VaultLock(store).saveMeta(meta)
        val wrap = VaultRecoveryFlow.prepare(store, key, VaultRecoveryKey.SOURCE_ACCOUNT, uid)

        assertEquals(VaultRecoveryFlow.Outcome.Refused("pin_too_short"), VaultRecoveryFlow.recover(store, docs, wrap, uid, "12"))
        assertTrue(VaultCrypto.open("1234", VaultLock(store).meta()!!) is VaultCrypto.VaultOpen.Open)
    }

    @Test
    fun `a phrase is the same phrase however it is typed`() {
        val phrase = VaultRecoveryKey.generatePhrase()
        assertTrue(Regex("^([A-Z2-9]{5}-){5}[A-Z2-9]{5}$").matches(phrase))
        assertEquals(phrase, VaultRecoveryKey.normalizePhrase(phrase.lowercase().replace('-', ' ')))
        assertTrue(VaultRecoveryKey.phraseLooksComplete(phrase))
        assertFalse(VaultRecoveryKey.phraseLooksComplete("ABCDE-FGHJK"))
    }

    @Test
    fun `the phrase opens its own wrap and no other`() {
        val salt = VaultRecoveryKey.newSaltB64()
        val (key, _) = vault("1234")
        val phrase = VaultRecoveryKey.generatePhrase()
        val wrap = VaultRecoveryKey.wrap(key, VaultRecoveryKey.kekForPhrase(phrase, salt), VaultRecoveryKey.SOURCE_PHRASE, salt)

        assertTrue(VaultRecoveryKey.unwrap(wrap, VaultRecoveryKey.kekForPhrase(phrase, salt)) != null)
        assertNull(VaultRecoveryKey.unwrap(wrap, VaultRecoveryKey.kekForPhrase(VaultRecoveryKey.generatePhrase(), salt)))
    }

    @Test
    fun `a new phone adopts the drive backup with the wrap`() {
        val (key, meta) = vault("1111")
        // prepare() is the only thing that pairs a salt with its KEK, so the wrap comes from there.
        val prepared = MemoryStore().also { VaultRecoveryFlow.prepare(it, key, VaultRecoveryKey.SOURCE_ACCOUNT, uid) }
        val goodWrap = VaultRecoveryFlow.readWrap(prepared)!!
        val backup = Json.parse(
            Json.write(
                linkedMapOf<String, Any?>(
                    "v" to 2,
                    "meta" to meta.toMap(),
                    "docs" to listOf(VaultCrypto.sealDoc(key, doc("b1", 10L, "id card")))
                )
            )
        )

        val store = MemoryStore()
        val docs = MemoryVaultDocuments()
        assertEquals(
            VaultRecoveryFlow.AdoptOutcome.Done(1),
            VaultRecoveryFlow.adoptBackup(store, docs, backup, goodWrap, uid, "3333")
        )
        val adoptedMeta = VaultLock(store).meta()!!
        val opened = VaultCrypto.open("3333", adoptedMeta)
        assertTrue(opened is VaultCrypto.VaultOpen.Open)
        assertEquals("id card", VaultCrypto.unsealDoc((opened as VaultCrypto.VaultOpen.Open).key, docs.list()[0])["title"])
        // A vault that already has documents is never replaced by an adopt.
        assertEquals(
            VaultRecoveryFlow.AdoptOutcome.Refused("vault_not_empty"),
            VaultRecoveryFlow.adoptBackup(store, docs, backup, goodWrap, uid, "4444")
        )
    }

    @Test
    fun `a proof is rate limited and a guest cannot attempt one`() {
        val store = MemoryStore()
        val t0 = 1_000_000L
        assertEquals(VaultRecoveryGate.Attempt.NoAccount, VaultRecoveryGate.canAttempt(store, false, t0))
        assertEquals(VaultRecoveryGate.Attempt.Allowed, VaultRecoveryGate.canAttempt(store, true, t0))
        VaultRecoveryGate.noteAttempt(store, t0)
        assertEquals(VaultRecoveryGate.Attempt.Later(15_000), VaultRecoveryGate.canAttempt(store, true, t0 + 15_000))

        var now = t0
        repeat(9) { now += VaultRecoveryGate.MIN_GAP_MS; VaultRecoveryGate.noteAttempt(store, now) }
        assertTrue(VaultRecoveryGate.canAttempt(store, true, now + VaultRecoveryGate.MIN_GAP_MS) is VaultRecoveryGate.Attempt.Later)
        assertEquals(VaultRecoveryGate.Attempt.Allowed, VaultRecoveryGate.canAttempt(store, true, now + 3_700_000))
    }

    @Test
    fun `five failed proofs lock the path for fifteen minutes`() {
        val store = MemoryStore()
        val t0 = 1_000_000L
        repeat(4) { VaultRecoveryGate.noteFailedProof(store, t0) }
        assertEquals(0L, VaultRecoveryGate.lockRemainingMs(store, t0))
        VaultRecoveryGate.noteFailedProof(store, t0)
        assertEquals(VaultRecoveryGate.LOCK_MS, VaultRecoveryGate.lockRemainingMs(store, t0))
        assertEquals(0L, VaultRecoveryGate.lockRemainingMs(store, t0 + VaultRecoveryGate.LOCK_MS))
        VaultRecoveryGate.clearFails(store)
        assertEquals(0L, VaultRecoveryGate.lockRemainingMs(store, t0))
        assertNull(store.get(VaultRecoveryGate.KEY_FAILS))
    }
}
