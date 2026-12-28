package eg.rafeeq.app.vault

import eg.rafeeq.app.expenses.Json
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.vault.drive.VaultDrive
import eg.rafeeq.app.vault.drive.VaultDriveBackup
import eg.rafeeq.app.sync.VaultSync
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.io.File

/**
 * The vault's Drive backup: what leaves the device, what does not, and what each failure means. The Drive itself
 * is a fake here; the file it holds is the same sealed payload the vault already keeps.
 */
class VaultDriveBackupTest {

    private class FakeDrive(var token: String? = "tok", var failUpload: Boolean = false) : VaultDrive {
        var uploads = 0
        var stored: String? = null
        var fileId: String? = null
        override suspend fun token(): String? = token
        override suspend fun ensureFolder(): String? = "folder-1"
        override suspend fun findBackup(): Pair<String, String>? = fileId?.let { it to "2026-12-12T10:00:00Z" }
        override suspend fun upload(fileId: String?, json: String): String? {
            if (failUpload) return null
            uploads++
            stored = json
            this.fileId = fileId ?: "file-1"
            return this.fileId
        }
        override suspend fun download(fileId: String): String? = stored
        var deleted = false
        override suspend fun deleteBackup(): Boolean { deleted = true; stored = null; fileId = null; return true }
    }

    private fun sealedVault(): Pair<MemoryStore, MemoryVaultDocuments> {
        val store = MemoryStore()
        val (key, meta) = VaultCrypto.createVaultMeta("1234")
        VaultLock(store).saveMeta(meta)
        val docs = MemoryVaultDocuments()
        docs.put(VaultCrypto.sealDoc(key, mapOf("id" to "d1", "createdAt" to 1L, "title" to "عقد", "body" to "سري")))
        return store to docs
    }

    @Test
    fun withoutDrivePermissionNothingIsSent() = runBlocking {
        val (store, docs) = sealedVault()
        val drive = FakeDrive(token = null)
        assertTrue(VaultDriveBackup.backup(drive, store, docs) is VaultDriveBackup.Backup.NeedsSignIn)
        assertEquals(0, drive.uploads)
        assertNull("no backup time is claimed without a backup", VaultDriveBackup.lastBackupAt(store))
    }

    @Test
    fun anEmptyVaultIsNotUploaded() = runBlocking {
        val drive = FakeDrive()
        assertTrue(VaultDriveBackup.backup(drive, MemoryStore(), MemoryVaultDocuments()) is VaultDriveBackup.Backup.NothingToBackup)
        assertEquals(0, drive.uploads)
    }

    @Test
    fun whatGoesUpIsCiphertextAndTheTimeIsRecorded() = runBlocking {
        val (store, docs) = sealedVault()
        val drive = FakeDrive()
        val result = VaultDriveBackup.backup(drive, store, docs, nowMs = 1_766_000_000_000L)
        assertTrue(result is VaultDriveBackup.Backup.Done)
        assertEquals(1, (result as VaultDriveBackup.Backup.Done).docs)
        val sent = drive.stored!!
        assertTrue("the sealed row travels", sent.contains("enc"))
        assertFalse("the document text never travels", sent.contains("سري"))
        assertFalse("the PIN never travels", sent.contains("1234"))
        assertEquals(1, VaultDriveBackup.lastBackupDocs(store))
        assertTrue("a backup time is recorded", (VaultDriveBackup.lastBackupAt(store) ?: "").isNotEmpty())
    }

    @Test
    fun aFailedUploadIsNotRecordedAsABackup() = runBlocking {
        val (store, docs) = sealedVault()
        val drive = FakeDrive(failUpload = true)
        assertTrue(VaultDriveBackup.backup(drive, store, docs) is VaultDriveBackup.Backup.Failed)
        assertNull(VaultDriveBackup.lastBackupAt(store))
    }

    @Test
    fun theSecondBackupOverwritesTheFirstFile() = runBlocking {
        val (store, docs) = sealedVault()
        val drive = FakeDrive()
        VaultDriveBackup.backup(drive, store, docs)
        val firstId = drive.fileId
        VaultDriveBackup.backup(drive, store, docs)
        assertEquals("the same file is updated, not a second one created", firstId, drive.fileId)
        assertEquals(2, drive.uploads)
    }

    @Test
    fun restorePutsTheSealedDocumentsBackAndSaysWhenThereIsNoBackup() = runBlocking {
        val (store, docs) = sealedVault()
        val drive = FakeDrive()
        VaultDriveBackup.backup(drive, store, docs)

        val fresh = MemoryStore()
        val freshDocs = MemoryVaultDocuments()
        val restored = VaultDriveBackup.restore(drive, fresh, freshDocs)
        assertTrue(restored is VaultDriveBackup.Restore.Done)
        assertEquals(1, freshDocs.list().size)
        assertTrue("the lock comes back with the documents", VaultLock(fresh).meta() != null)

        assertTrue(
            "no backup in the account is an answer, not a failure",
            VaultDriveBackup.restore(FakeDrive(), MemoryStore(), MemoryVaultDocuments()) is VaultDriveBackup.Restore.NoBackup
        )
    }

    @Test
    fun theDriveFolderIsOnlyRemovedWhenThePersonAsks() = runBlocking {
        val (store, docs) = sealedVault()
        val drive = FakeDrive()
        VaultDriveBackup.backup(drive, store, docs)
        assertFalse("a backup alone never deletes anything", drive.deleted)
        assertTrue(VaultDriveBackup.deleteBackup(drive, store))
        assertTrue(drive.deleted)
        assertNull("the recorded time goes with the file", VaultDriveBackup.lastBackupAt(store))
    }

    @Test
    fun theStoredPayloadIsTheOneTheVaultAlreadyWrites() = runBlocking {
        val (store, docs) = sealedVault()
        val drive = FakeDrive()
        VaultDriveBackup.backup(drive, store, docs)
        val root = Json.asObject(Json.parse(drive.stored!!))!!
        assertEquals(2.0, Json.number(root["v"]))
        assertTrue(Json.asObject(root["meta"]) != null)
        assertEquals(1, Json.asArray(root["docs"])!!.size)
    }

    @Test
    fun aPlainDocumentInADownloadedPayloadIsRefusedAndNothingIsReplaced() {
        val (store, docs) = sealedVault()
        val before = docs.list()
        val plain = Json.write(
            linkedMapOf<String, Any?>(
                "v" to 2,
                "meta" to VaultLock(store).meta()!!.toMap(),
                "docs" to listOf(mapOf("id" to "p1", "createdAt" to 2L, "title" to "مكشوف"))
            )
        )
        val result = VaultSync.applyPayload(plain, store, docs)
        assertFalse("only ciphertext travels, in both directions", result.ok)
        assertEquals("the vault here is untouched", before, docs.list())
    }

    @Test
    fun corruptLocalDocumentsFailBackupAndRestoreWithoutBeingOverwritten() = runBlocking {
        val (store, docs) = sealedVault()
        val drive = FakeDrive()
        VaultDriveBackup.backup(drive, store, docs)
        assertEquals(1, drive.uploads)

        val file = File.createTempFile("vault-corrupt", ".json")
        file.writeText("not json")
        val before = file.readBytes()
        val corruptDocs = FileVaultDocuments(file)

        assertTrue(
            "a corrupt local vault is a failed backup, not an empty one to upload",
            VaultDriveBackup.backup(drive, store, corruptDocs) is VaultDriveBackup.Backup.Failed
        )
        assertEquals("nothing was uploaded over the good Drive copy", 1, drive.uploads)
        assertTrue(
            // Still a refusal: the unreadable vault now has its own outcome (LocalUnreadable) instead of a
            // generic failure, so the screen can say why. Nothing is replaced in either case.
            "restore refuses to replace a local file it cannot read",
            VaultDriveBackup.restore(drive, store, corruptDocs) is VaultDriveBackup.Restore.LocalUnreadable
        )
        assertArrayEquals("the corrupt original is untouched", before, file.readBytes())
    }
    @Test
    fun partialOrUnsealedVaultCannotOverwriteLastGoodDriveBackup() = runBlocking {
        val (store, docs) = sealedVault()
        val drive = FakeDrive()
        assertTrue(VaultDriveBackup.backup(drive, store, docs) is VaultDriveBackup.Backup.Done)
        val before = drive.stored
        docs.put(mapOf("id" to "plain", "createdAt" to 2L, "title" to "Synthetic"))
        assertTrue(VaultDriveBackup.backup(drive, store, docs) is VaultDriveBackup.Backup.Unsealed)
        assertEquals(1, drive.uploads); assertEquals(before, drive.stored)
        docs.delete("d1") // only plaintext with valid lock: used to upload docs:[]
        assertTrue(VaultDriveBackup.backup(drive, store, docs) is VaultDriveBackup.Backup.Unsealed)
        assertEquals(1, drive.uploads); assertEquals(before, drive.stored)
        docs.clear()
        assertTrue(VaultDriveBackup.backup(drive, store, docs) is VaultDriveBackup.Backup.Done) // genuine empty vault
        assertEquals(2, drive.uploads)
    }

    @Test
    fun pendingJournalPreventsDriveUpload() = runBlocking {
        val (store, docs) = sealedVault()
        val drive = FakeDrive()
        VaultDriveBackup.backup(drive, store, docs)
        val before = drive.stored
        store.set(VaultSync.JOURNAL_KEY, """{"v":1,"docs":[]}""")
        assertTrue(VaultDriveBackup.backup(drive, store, docs) is VaultDriveBackup.Backup.Failed)
        assertEquals(1, drive.uploads); assertEquals(before, drive.stored)
    }

    @Test
    fun aReadableLegacyDocumentIsNamedAndSealingItLetsTheBackupCarryIt() = runBlocking {
        val (store, docs) = sealedVault()
        val drive = FakeDrive()
        assertTrue(VaultDriveBackup.backup(drive, store, docs) is VaultDriveBackup.Backup.Done)
        val before = drive.stored
        docs.put(
            linkedMapOf<String, Any?>(
                "id" to "legacy", "createdAt" to 2L, "cat" to "أوراق أخرى", "title" to "قديم",
                "front" to "data:image/png;base64,QQ==", "future" to mapOf("label" to "keep", "n" to 2.0)
            )
        )
        // The refusal names the reason instead of «جرّب تاني»: a document stored readable is something the
        // person can seal, and the last good Drive copy is left alone until they do.
        assertEquals(VaultDriveBackup.Backup.Unsealed(1), VaultDriveBackup.backup(drive, store, docs))
        assertEquals(1, drive.uploads)
        assertEquals(before, drive.stored)

        val key = VaultCrypto.openVault("1234", VaultLock(store).meta()!!)!!
        assertEquals("one readable document is sealed", 1, VaultSeal.unsealed(store, docs, key))
        assertTrue("nothing readable is left behind", docs.list().all { it["enc"] != null })
        // The sealed row still holds every field it had, images and unknown fields included.
        val restored = VaultCrypto.unsealDoc(key, docs.list().first { Json.string(it["id"]) == "legacy" })
        assertEquals("قديم", restored["title"])
        assertEquals("data:image/png;base64,QQ==", restored["front"])
        assertEquals("keep", Json.asObject(restored["future"])?.get("label"))

        val done = VaultDriveBackup.backup(drive, store, docs)
        assertTrue(done is VaultDriveBackup.Backup.Done)
        assertEquals(2, (done as VaultDriveBackup.Backup.Done).docs)
        assertEquals(2, drive.uploads)
        assertFalse("no readable title travels", drive.stored!!.contains("قديم"))
    }

    @Test
    fun sealingNeedsTheKeyTheLockWasMadeWithAndAPendingJournalStopsIt() {
        val store = MemoryStore()
        val (key, meta) = VaultCrypto.createVaultMeta("1234")
        VaultLock(store).saveMeta(meta)
        val docs = MemoryVaultDocuments()
        docs.put(linkedMapOf<String, Any?>("id" to "legacy", "createdAt" to 1L, "title" to "قديم"))
        val (otherKey, _) = VaultCrypto.createVaultMeta("9999")
        assertEquals("a key the lock does not open seals nothing", 0, VaultSeal.unsealed(store, docs, otherKey))
        assertNull("the document is untouched", docs.list().single()["enc"])
        store.set(VaultSync.JOURNAL_KEY, """{"v":1,"docs":[]}""")
        assertEquals("a half-finished rekey is not a sealing job", 0, VaultSeal.unsealed(store, docs, key))
        store.remove(VaultSync.JOURNAL_KEY)
        assertEquals(1, VaultSeal.unsealed(store, docs, key))
        assertTrue(docs.list().single()["enc"] != null)
    }

    @Test
    fun aDamagedRowIsNamedAndDroppingItLetsTheBackupRun() = runBlocking {
        val store = MemoryStore()
        val (key, meta) = VaultCrypto.createVaultMeta("1234")
        VaultLock(store).saveMeta(meta)
        val good = VaultCrypto.sealDoc(key, mapOf("id" to "d1", "createdAt" to 1L, "title" to "عقد"))
        // No id: no key can turn this into a row the vault can carry, and the old answer said «جرّب تاني».
        val damaged = linkedMapOf<String, Any?>("createdAt" to 2L, "title" to "تالف")
        val docs = MemoryVaultDocuments(listOf(good, damaged))
        val drive = FakeDrive()
        assertEquals(VaultDriveBackup.Backup.Damaged(1), VaultDriveBackup.backup(drive, store, docs))
        assertEquals("nothing is uploaded over the last good copy", 0, drive.uploads)
        assertEquals("the row is only dropped when the person asks", 1, VaultSync.dropDamaged(store, docs))
        assertEquals(1, docs.list().size)
        val done = VaultDriveBackup.backup(drive, store, docs)
        assertTrue(done is VaultDriveBackup.Backup.Done)
        assertEquals(1, (done as VaultDriveBackup.Backup.Done).docs)
        assertEquals(1, drive.uploads)
    }

    @Test
    fun refusalSeparatesSealableRowsFromDamagedOnes() {
        val store = MemoryStore()
        val (key, meta) = VaultCrypto.createVaultMeta("1234")
        VaultLock(store).saveMeta(meta)
        val good = VaultCrypto.sealDoc(key, mapOf("id" to "d1", "createdAt" to 1L, "title" to "عقد"))
        assertEquals(VaultSync.Refusal.None, VaultSync.refusal(store, MemoryVaultDocuments(listOf(good))))
        assertEquals(
            VaultSync.Refusal.Sealable(1),
            VaultSync.refusal(
                store,
                MemoryVaultDocuments(listOf(good, linkedMapOf("id" to "plain", "createdAt" to 2L, "title" to "قديم")))
            )
        )
        assertEquals(
            "a row with no id is one no key can fix",
            VaultSync.Refusal.Damaged(1),
            VaultSync.refusal(
                store,
                MemoryVaultDocuments(listOf(good, linkedMapOf<String, Any?>("createdAt" to 2L, "title" to "تالف")))
            )
        )
        assertEquals(
            "an envelope this build cannot read is damaged, not a connection problem",
            VaultSync.Refusal.Damaged(1),
            VaultSync.refusal(
                store,
                MemoryVaultDocuments(
                    listOf(good, mapOf<String, Any?>("id" to "broken", "createdAt" to 3L, "enc" to mapOf("ct" to "no-iv")))
                )
            )
        )
        assertEquals(
            "the same id twice is one row the backup cannot carry",
            VaultSync.Refusal.Damaged(1),
            VaultSync.refusal(store, MemoryVaultDocuments(listOf(good, good)))
        )
        store.set(VaultSync.JOURNAL_KEY, """{"v":1,"docs":[]}""")
        assertEquals(
            "a pending rekey is not a row problem",
            VaultSync.Refusal.None,
            VaultSync.refusal(store, MemoryVaultDocuments(listOf(good, linkedMapOf<String, Any?>("createdAt" to 2L))))
        )
    }
}
