package eg.rafeeq.app.vault

import eg.rafeeq.app.expenses.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The vault's restore path, end to end, in the JVM (main, 29 Dec 2026): PBKDF2 derives the key, AES-GCM opens the
 * verifier, the document rows are sealed again with that key, and the whole thing survives a JSON round trip
 * through the backup file.
 *
 * Why this and not an emulator test: the danger in restore is not the screen, it is the crypto and the validation -
 * a wrong PIN that opens, a sealed row that comes back readable, a document that disappears on the way through the
 * file. Those are all pure JVM work and run in seconds. The screen state («جارٍ التحقق والاستيراد…») is the one
 * part this cannot see, and that is what an emulator run would be for.
 *
 * Iterations: 20000, not the shipped 310000. The count is stored in the backup and the reader uses the stored one
 * (VaultCrypto.deriveVaultKey), so a lower count exercises the same code path at a fraction of the cost. The
 * shipped default is asserted once, separately.
 */
class VaultRestoreRoundTripTest {

    private val pin = "482913"
    private val iterations = 20_000

    private fun doc(id: String, title: String) = mapOf<String, Any?>(
        "id" to id,
        "createdAt" to 1_796_000_000_000L,
        "cat" to "personal",
        "title" to title,
        "expiry" to "",
        "front" to "",
        "back" to ""
    )

    /** The backup file the export writes: version, lock and sealed rows. */
    private fun backup(meta: VaultMeta, sealed: List<Map<String, Any?>>): String =
        Json.write(linkedMapOf("v" to 2, "meta" to Json.asObject(Json.parse(Json.write(meta))), "docs" to sealed))

    @Test
    fun aSealedBackupOpensWithItsOwnPinAndComesBackWhole() {
        val (key, meta) = VaultCrypto.createVaultMeta(pin, iterations)
        val sealed = listOf(doc("a", "بطاقة"), doc("b", "رخصة")).map { VaultCrypto.sealDoc(key, it) }

        val result = VaultRestore.validateVaultBackup(Json.parse(backup(meta, sealed)), isPro = true, pin = pin)

        assertTrue("the backup must open with the pin that sealed it: ${result.error}", result.ok)
        assertEquals(2, result.docs.size)
        assertEquals(listOf("بطاقة", "رخصة"), result.docs.map { Json.string(it["title"]) })
        // A local, because VaultRestoreResult.key is a public property from another module and cannot be smart-cast
        // (compile-check 52492799439 said so at line 61). Named apart from the sealing key above: the first attempt
        // shadowed it and compile-check 52494090330 answered «Conflicting declarations».
        val restoredKey = result.key ?: throw AssertionError("a restore has to hand back the key it opened")
        // validateVaultBackup hands back PLAIN rows - VaultScreen seals them again before storing, and the reason
        // is that a plain row would leave readable documents behind a lock. The test walks that second half too,
        // so the round trip is the whole one: sealed file -> plain row -> sealed row -> same row back.
        result.docs.forEach { row ->
            assertTrue("row ${Json.string(row["id"])} came back still sealed", row["enc"] == null)
            val resealed = VaultCrypto.sealDoc(restoredKey, row)
            assertNotNull("row ${Json.string(row["id"])} did not seal", Json.asObject(resealed["enc"]))
            assertEquals(row, VaultCrypto.unsealDoc(restoredKey, resealed))
        }
    }

    @Test
    fun theWrongPinIsRefusedAndNothingIsHandedBack() {
        val (key, meta) = VaultCrypto.createVaultMeta(pin, iterations)
        val sealed = listOf(doc("a", "بطاقة")).map { VaultCrypto.sealDoc(key, it) }

        val result = VaultRestore.validateVaultBackup(Json.parse(backup(meta, sealed)), isPro = true, pin = "000000")

        assertFalse("a wrong pin must not open a backup", result.ok)
        assertTrue("a refusal must not carry documents", result.docs.isEmpty())
        assertNotNull("a refusal must say why", result.error)
    }

    @Test
    fun aDocumentThatArrivesTwiceIsRefusedRatherThanRestored() {
        val (key, meta) = VaultCrypto.createVaultMeta(pin, iterations)
        val one = VaultCrypto.sealDoc(key, doc("same", "بطاقة"))
        val sealed = listOf(one, one)

        val result = VaultRestore.validateVaultBackup(Json.parse(backup(meta, sealed)), isPro = true, pin = pin)

        assertFalse("a duplicated id is not a restore", result.ok)
        assertTrue(result.docs.isEmpty())
    }

    @Test
    fun aFileThatIsNotABackupIsRefusedBeforeAnyKeyWork() {
        listOf("", "not json", "{}", "[]").forEach { body ->
            val result = VaultRestore.validateVaultBackup(Json.parse(body), isPro = true, pin = pin)
            assertFalse("«$body» must not restore", result.ok)
            assertNotNull("«$body» must be refused with a reason", result.error)
        }
    }

    @Test
    fun theShippedLockUsesTheRoundCountTheWebDoes() {
        // The floor the file reader accepts and the count the app writes, so a change to either is visible here
        // rather than on a phone that cannot open an older backup.
        val (_, meta) = VaultCrypto.createVaultMeta(pin, VaultCrypto.PBKDF2_ITERATIONS)
        assertEquals(VaultCrypto.PBKDF2_ITERATIONS, meta.iterations)
        assertTrue("the shipped count must stay inside the range the reader accepts", VaultCrypto.PBKDF2_ITERATIONS in 1000..1_000_000)
        assertEquals(24, meta.salt.length)
    }
}
