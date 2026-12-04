package parity.vault

import eg.rafeeq.app.expenses.Json
import eg.rafeeq.app.vault.VaultBox
import eg.rafeeq.app.vault.VaultCrypto
import eg.rafeeq.app.vault.VaultMeta
import eg.rafeeq.app.vault.VaultPolicy
import eg.rafeeq.app.vault.VaultRestore
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Vault crypto parity. The fixtures come from the web app's own WebCrypto path with fixed IVs, so this
 * proves the Kotlin port writes the same bytes and reads what the browser wrote: a backup made in the
 * old app opens here, and the other way round.
 */
class VaultParityTest {
    private val fixtures = JSONObject(javaClass.getResourceAsStream("/vault/js.json")!!.bufferedReader().readText())

    @Test
    fun encryptsAndDecryptsTheSameBytesAsTheWebApp() {
        val cases = fixtures.getJSONArray("cases")
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val key = VaultCrypto.deriveVaultKey(c.getString("pin"), c.getString("salt"), c.getInt("iterations"))

            val verifierIv = c.getString("verifierIv")
            val verifierCt = c.getString("verifierCt")
            val verifier = VaultCrypto.encryptText(key, "\"${VaultCrypto.VERIFIER_TEXT}\"", VaultCrypto.fromB64(verifierIv))
            assertEquals("verifier ciphertext, case $i", verifierCt, verifier.ct)
            assertEquals(verifierIv, verifier.iv)
            assertEquals("\"${VaultCrypto.VERIFIER_TEXT}\"", VaultCrypto.decryptText(key, VaultBox(verifierIv, verifierCt)))

            val docJson = c.getString("docSecretJson")
            val docIv = c.getString("docIv")
            val docCt = c.getString("docCt")
            val docBox = VaultCrypto.encryptText(key, docJson, VaultCrypto.fromB64(docIv))
            assertEquals("document ciphertext, case $i", docCt, docBox.ct)
            assertEquals(docJson, VaultCrypto.decryptText(key, VaultBox(docIv, docCt)))
        }
    }

    @Test
    fun opensWithTheRightPinOnly() {
        val cases = fixtures.getJSONArray("cases")
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val meta = VaultMeta(
                v = 2,
                salt = c.getString("salt"),
                iterations = c.getInt("iterations"),
                verifier = VaultBox(c.getString("verifierIv"), c.getString("verifierCt"))
            )
            assertTrue("case $i opens", VaultCrypto.openVault(c.getString("pin"), meta) != null)
            assertNull("case $i rejects a wrong pin", VaultCrypto.openVault(c.getString("pin") + "0", meta))
            assertTrue("case $i checks the key", VaultCrypto.checkKey(VaultCrypto.openVault(c.getString("pin"), meta), meta))
        }
    }

    @Test
    fun unsealsADocumentTheWebAppSealed() {
        val cases = fixtures.getJSONArray("cases")
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val key = VaultCrypto.deriveVaultKey(c.getString("pin"), c.getString("salt"), c.getInt("iterations"))
            val sealed = Json.asObject(Json.parse(c.getJSONObject("sealed").toString()))!!
            val plain = VaultCrypto.unsealDoc(key, sealed)
            val expected = Json.asObject(Json.parse(c.getJSONObject("docPlain").toString()))!!
            for ((k, v) in expected) assertEquals("case $i field $k", v, plain[k])
            assertEquals(expected["id"], plain["id"])
            assertEquals((expected["createdAt"] as Number).toDouble(), (plain["createdAt"] as Number).toDouble(), 0.0)
        }
    }

    @Test
    fun legacyPinHashAndLockoutMatchTheWebApp() {
        val cases = fixtures.getJSONArray("cases")
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            assertEquals("legacy hash, case $i", c.getString("legacyHash"), VaultCrypto.legacyPinHash(c.getString("pin")))
        }
        val lockouts = fixtures.getJSONArray("lockouts")
        for (i in 0 until lockouts.length()) {
            val l = lockouts.getJSONObject(i)
            assertEquals(
                "lockout, case $i (fails ${l.getInt("fails")})",
                l.getLong("expect"),
                VaultCrypto.lockoutRemainingMs(l.getInt("fails"), l.getLong("lastFailMs"), l.getLong("nowMs"))
            )
        }
    }

    @Test
    fun backupValidationMatchesTheWebApp() {
        val doc = JSONObject(javaClass.getResourceAsStream("/vault/validate.json")!!.bufferedReader().readText())
        val policyJson = doc.getJSONObject("policy")
        val policy = VaultPolicy(
            freeDocuments = policyJson.getInt("freeDocuments"),
            proDocuments = policyJson.getInt("proDocuments"),
            documentMiB = policyJson.getInt("documentMiB"),
            vaultMiB = policyJson.getInt("vaultMiB")
        )
        val cases = doc.getJSONArray("cases")
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val backup = Json.parse(c.getJSONObject("backup").toString())
            val result = VaultRestore.validateVaultBackup(
                backup,
                policy = policy,
                isPro = c.getBoolean("isPro"),
                fileBytes = c.getLong("fileBytes"),
                pin = c.getString("pin")
            )
            val expect = c.getJSONObject("expect")
            val name = c.getString("name")
            assertEquals("case $i ($name) accepted", expect.getBoolean("ok"), result.ok)
            if (expect.getBoolean("ok")) {
                assertEquals("case $i ($name) ids", expect.getJSONArray("ids").toString(), org.json.JSONArray(result.docs.map { it["id"] }.map { id -> id as String }.sorted()).toString())
                assertEquals("case $i ($name) key", expect.getBoolean("hasKey"), result.key != null)
            } else {
                assertEquals("case $i ($name) error", expect.getString("error"), result.error)
            }
        }
    }
}
