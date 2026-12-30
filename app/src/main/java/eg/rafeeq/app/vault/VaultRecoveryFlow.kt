package eg.rafeeq.app.vault

import eg.rafeeq.app.expenses.Json
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.sync.VaultSync
import javax.crypto.SecretKey

/**
 * The recovery half of the vault: what happens when the PIN is forgotten.
 *
 * Today there is no path at all — the key is `PBKDF2(PIN, salt)` and nothing else can produce it, so a
 * forgotten PIN is permanent loss (the screen says so in so many words). This object is the one action that
 * ends that: take the sealed copy of the vault key ([RecoveryWrap]), open it with the KEK the person has
 * proved they can obtain, and set a new PIN over the same documents.
 *
 * What it deliberately does not do: it never sends a document anywhere, and it never shows a document to
 * whoever asked for a reset. The reset re-keys the vault on the device in front of the person; the code
 * they received only proves which account they are.
 *
 * The new PIN produces a brand-new vault key (the same PBKDF2 the app always uses), so every document is
 * re-sealed under it. All of that happens in memory first: if one document cannot be opened, nothing is
 * written and the vault stays exactly as it was — a half-rewritten vault is worse than a locked one.
 */
object VaultRecoveryFlow {

    /** The wrap itself. It travels in the settings sync group, so the account holds the only copy a reset needs. */
    const val KEY_WRAP = "rfq_vault_recovery"

    /** The chosen security question, beside the wrap it belongs to. Never the answer. */
    const val KEY_QUESTION = "rfq_vault_recovery_question"

    /** "1" once this device has a recovery wrap. The screen uses it to know whether to offer the path at all. */
    const val KEY_ON = "rfq_vault_recovery_on"

    /**
     * "1" only after the person chose recovery themselves (main, 22 Dec, Ahmed's decision).
     *
     * Recovery used to switch itself on: [VaultSetup.create] wrote a wrap the moment a PIN existed and
     * [ensureEnrolled] added one on the next unlock for every vault that predated it. That made the account a
     * second key to every vault without anyone agreeing to it, and the KEK behind it is derived from `uid + salt`,
     * neither of which is a secret: whoever reads the `settings` document and a Drive copy can open the vault with
     * no PIN at all. Nothing enrolls now until this flag is set by an explicit action.
     */
    const val KEY_OPT_IN = "rfq_vault_recovery_opt_in"

    /** A PIN this short is not a lock. The screen enforces its own rule; this is the floor the flow refuses to cross. */
    const val MIN_PIN_LENGTH = 4

    /**
     * The one switch: which KEK a vault set up from now on gets. Both kinds are built and tested; changing the
     * recovery model is this line, not a code change.
     *
     * [VaultRecoveryKey.SOURCE_ACCOUNT] is the default because it is what Ahmed asked for («كود على إيميله»).
     * Its cost is stated in [VaultRecoveryKey]: the account becomes a second key to the vault.
     * [VaultRecoveryKey.SOURCE_PHRASE] keeps the vault zero-knowledge and moves the second key to a phrase
     * the person keeps.
     *
     * A wrap already stored keeps its own source whatever this says: [prepare] writes the source into the
     * wrap, and every read path takes it from there. Switching this never strands an existing vault.
     */
    val source: String = VaultRecoveryKey.SOURCE_ACCOUNT

    sealed interface Outcome {
        /** [docs] documents are now sealed under the new PIN. */
        data class Done(val docs: Int) : Outcome
        /** The KEK is not the one that sealed this wrap: another account, another phrase, or an edited wrap. */
        object WrongKey : Outcome
        /** No recovery was ever set up on this account. Nothing to open. */
        object NoWrap : Outcome
        /** The documents file exists but cannot be read. Nothing was written. */
        object UnreadableDocuments : Outcome
        /** One document would not open under the recovered key. Nothing was written. */
        data class UnreadableDoc(val id: String) : Outcome
        data class Refused(val reason: String) : Outcome
    }

    /**
     * Enrolls this device the moment its vault key exists, with the signed-in account as the second key.
     *
     * A person with no account is not enrolled: the wrap is opened by an account, and a wrap nothing can open
     * would put a «نسيت الرقم السري؟» button on the screen that ends in [Outcome.WrongKey].
     */
    fun enroll(store: KeyValueStore, vaultKey: SecretKey, uid: String?) {
        if (uid.isNullOrBlank()) return
        if (!isOptIn(store)) return
        prepare(store, vaultKey, source, uid)
    }

    /**
     * Enrolls on unlock when this device is not enrolled, or when the wrap it holds belongs to another account.
     *
     * A vault created before enrollment existed has no wrap, and without this the only way to get recovery
     * would be to delete the vault and build it again. One unwrap attempt, only on unlock, only when the key
     * is already in hand.
     */
    fun ensureEnrolled(store: KeyValueStore, vaultKey: SecretKey, uid: String?) {
        purgeUnconsentedWrap(store)
        if (uid.isNullOrBlank()) return
        if (!isOptIn(store)) return
        // A wrap the person sealed under their security-question answer is the stronger model: it needs the answer,
        // not the uid, and the uid is not a secret. Writing the account wrap over it on an ordinary unlock would be
        // a silent downgrade from the stronger model to the weaker one (main, 25 Dec). Replacing it stays possible,
        // but only as the person's own act - the button on the vault screen - never as a side effect of unlocking.
        if (readWrap(store)?.source == VaultRecoveryKey.SOURCE_ANSWER) return
        if (isOn(store) && usableFor(store, uid)) return
        prepare(store, vaultKey, source, uid)
    }

    /** The wrap stored on this device, or null when there is none (or it is malformed). */
    fun readWrap(store: KeyValueStore): RecoveryWrap? = RecoveryWrap.parse(store.get(KEY_WRAP))

    /**
     * The question the person chose, stored next to the wrap: the restore screen has to show it before it can ask
     * for the answer, and the question is not a secret (the answer is, and it is never stored).
     */
    fun question(store: KeyValueStore): String? = store.get(KEY_QUESTION)?.takeIf { it.isNotBlank() }

    /**
     * Enrols the vault under a security question (Ahmed, 24 Dec). The wrap is sealed under a key derived from the
     * ANSWER, not from the account id: an account takeover no longer opens the vault, and the person is the only
     * one who can answer.
     *
     * The KDF is 310k PBKDF2 rounds, so it is run on [kotlinx.coroutines.Dispatchers.Default] — on the main thread
     * it would freeze the screen for about a fifth of a second on a fast phone and much longer on a cheap one.
     */
    suspend fun prepareWithAnswer(
        store: KeyValueStore,
        vaultKey: SecretKey,
        question: String,
        answer: String,
        nowMs: Long = System.currentTimeMillis()
    ): RecoveryWrap? {
        if (!VaultAnswer.usable(answer)) return null
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val salt = VaultRecoveryKey.newSaltB64()
            val kek = VaultRecoveryKey.kekForAnswer(answer, salt)
            val wrap = VaultRecoveryKey.wrap(vaultKey, kek, VaultRecoveryKey.SOURCE_ANSWER, salt, nowMs)
            saveWrap(store, wrap)
            store.set(KEY_QUESTION, question)
            wrap
        }
    }

    /** Whether [answer] opens [wrap]. Off the main thread: it is 310k PBKDF2 rounds. */
    suspend fun answerOpens(wrap: RecoveryWrap, answer: String): Boolean =
        wrap.source == VaultRecoveryKey.SOURCE_ANSWER && VaultAnswer.usable(answer) &&
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                VaultRecoveryKey.unwrap(wrap, VaultRecoveryKey.kekFor(wrap, answer)) != null
            }

    fun saveWrap(store: KeyValueStore, wrap: RecoveryWrap) {
        store.set(KEY_WRAP, Json.write(wrap.toMap()))
        store.set(KEY_ON, "1")
    }

    fun clear(store: KeyValueStore) {
        store.remove(KEY_WRAP)
        store.remove(KEY_QUESTION)
        store.remove(KEY_ON)
    }

    fun isOn(store: KeyValueStore): Boolean =
        isOptIn(store) && store.get(KEY_ON) == "1" && readWrap(store) != null

    /**
     * Deletes a wrap that no choice stands behind (main's reviewer, 22 Dec).
     *
     * Closing the automatic enrollment stopped NEW wraps, but every device that ran an older build still carries
     * the one it wrote for itself, sitting in the settings group and openable by the uid alone. A key at rest with
     * no consent behind it is not something to leave there: this removes it, and it runs on unlock - the first
     * moment a device with an old wrap is in hand.
     */
    fun purgeUnconsentedWrap(store: KeyValueStore) {
        if (isOptIn(store)) return
        // An answer-sealed wrap carries its own consent: it exists only because the person wrote an answer when they
        // made the lock. Purging it here deleted it on the very next unlock, so the question opened nothing (30 Dec).
        if (readWrap(store)?.source == VaultRecoveryKey.SOURCE_ANSWER) return
        if (readWrap(store) != null || store.get(KEY_ON) == "1") clear(store)
    }

    /** Whether the person chose recovery. Only [setOptIn] sets it; nothing infers it from a stored wrap. */
    fun isOptIn(store: KeyValueStore): Boolean = store.get(KEY_OPT_IN) == "1"

    /**
     * Records the person's choice. Turning it off also drops any wrap on this device: a wrap nothing may open is
     * not something to leave in the settings group.
     */
    fun setOptIn(store: KeyValueStore, on: Boolean) {
        if (on) store.set(KEY_OPT_IN, "1") else { store.remove(KEY_OPT_IN); clear(store) }
    }

    /**
     * Whether this device's wrap belongs to [uid] — the check the screen makes before offering the path.
     *
     * It exists because one phone can be signed in to more than one account over its life: the settings group
     * is the wrap's transport, and an account switch can leave a wrap behind that no KEK of the current
     * account opens. Offering recovery on that wrap would promise a reset that ends in [Outcome.WrongKey].
     * One PBKDF2 pass, and only when the screen opens.
     */
    fun usableFor(store: KeyValueStore, uid: String): Boolean {
        val wrap = readWrap(store) ?: return false
        return VaultRecoveryKey.unwrap(wrap, VaultRecoveryKey.kekFor(wrap, uid)) != null
    }

    /**
     * Seals the current vault key for later recovery. Called when a PIN is set or changed, and only when the
     * person is signed in to an account ([VaultRecoveryKey.SOURCE_ACCOUNT], [secret] is the uid) or has been
     * shown a phrase ([VaultRecoveryKey.SOURCE_PHRASE], [secret] is the phrase).
     *
     * The KEK and the wrap's salt are made together here on purpose: the salt in the wrap is what re-derives
     * the same KEK on the day of the recovery, so a caller that could pick them separately could store a wrap
     * nobody can open. It takes the secret, not a derived key, for the same reason.
     *
     * The old wrap, if any, is replaced: a wrap for a key that no longer opens the vault is a trap, not a backup.
     */
    fun prepare(
        store: KeyValueStore,
        vaultKey: SecretKey,
        source: String,
        secret: String,
        nowMs: Long = System.currentTimeMillis()
    ): RecoveryWrap {
        val salt = VaultRecoveryKey.newSaltB64()
        val kek = VaultRecoveryKey.kekFor(source, secret, salt)
        val wrap = VaultRecoveryKey.wrap(vaultKey, kek, source, salt, nowMs)
        saveWrap(store, wrap)
        return wrap
    }

    /**
     * Opens the vault with a new PIN, using [kek] to reach the vault key.
     *
     * [newPin] is the PIN the person chose now. On [Outcome.Done] the old PIN no longer opens anything, the
     * documents are the same ones (same ids, same dates, same contents), and the recovery wrap has been
     * re-sealed for the new key under the same KEK.
     */
    fun recover(
        store: KeyValueStore,
        docs: VaultDocuments,
        wrap: RecoveryWrap,
        secret: String,
        newPin: String,
        nowMs: Long = System.currentTimeMillis()
    ): Outcome = synchronized(VaultSync) {
        if (!VaultSync.ready(store, docs)) return Outcome.Refused("restore_incomplete")
        if (newPin.trim().length < MIN_PIN_LENGTH) return Outcome.Refused("pin_too_short")
        val kek = VaultRecoveryKey.kekFor(wrap, secret)
        val oldKey = VaultRecoveryKey.unwrap(wrap, kek) ?: return Outcome.WrongKey
        val rows = try {
            docs.list()
        } catch (e: Exception) {
            return Outcome.UnreadableDocuments
        }
        val (newKey, meta) = VaultCrypto.createVaultMeta(newPin)
        val resealed = ArrayList<Map<String, Any?>>(rows.size)
        val ids = HashSet<String>()
        for (row in rows) {
            val id = Json.string(row["id"])?.takeIf { it.isNotBlank() && ids.add(it) }
                ?: return Outcome.Refused("doc_without_id")
            val plain = try {
                if (row["enc"] != null) VaultCrypto.unsealDoc(oldKey, row) else row
            } catch (e: Exception) {
                return Outcome.UnreadableDoc(id)
            }
            resealed.add(VaultCrypto.sealDoc(newKey, plain))
        }
        // Everything opened: the journal must reach disk before any row changes.
        val nextWrap = VaultRecoveryKey.wrap(newKey, kek, wrap.source, wrap.salt, nowMs)
        val applied = VaultSync.journaledReplace(store, docs, rows, resealed, rekeyState(meta, nextWrap))
        return if (applied.ok) Outcome.Done(resealed.size) else Outcome.Refused(applied.error ?: "restore_failed")
    }

    private fun rekeyState(meta: VaultMeta, wrap: RecoveryWrap): Map<String, String?> = linkedMapOf(
        VaultCrypto.VAULT_META_KEY to Json.write(meta.toMap()),
        VaultCrypto.LEGACY_PIN_KEY to null,
        VaultCrypto.ATTEMPTS_KEY to Json.write(linkedMapOf("fails" to 0, "lastFail" to 0L)),
        KEY_WRAP to Json.write(wrap.toMap()),
        KEY_ON to "1"
    )

    sealed interface AdoptOutcome {
        data class Done(val docs: Int) : AdoptOutcome
        object WrongKey : AdoptOutcome
        object NoWrap : AdoptOutcome
        object NotABackup : AdoptOutcome
        object UnreadableDocuments : AdoptOutcome
        data class UnreadableDoc(val id: String) : AdoptOutcome
        data class Refused(val reason: String) : AdoptOutcome
    }

    /**
     * The same recovery on a phone that has no vault file at all — a reinstall, or a new phone.
     *
     * The ciphertext comes from the person's own Drive backup ([value] is the `{v, meta, docs}` file), and the
     * key comes from the wrap. Without one of the two this cannot work: the Drive file alone needs the PIN
     * that was forgotten, and the wrap alone has no documents in it.
     */
    fun adoptBackup(
        store: KeyValueStore,
        docs: VaultDocuments,
        value: Any?,
        wrap: RecoveryWrap,
        secret: String,
        newPin: String,
        nowMs: Long = System.currentTimeMillis()
    ): AdoptOutcome = synchronized(VaultSync) {
        if (!VaultSync.ready(store, docs)) return AdoptOutcome.Refused("restore_incomplete")
        if (newPin.trim().length < MIN_PIN_LENGTH) return AdoptOutcome.Refused("pin_too_short")
        val kek = VaultRecoveryKey.kekFor(wrap, secret)
        val oldKey = VaultRecoveryKey.unwrap(wrap, kek) ?: return AdoptOutcome.WrongKey
        val root = Json.asObject(value) ?: return AdoptOutcome.NotABackup
        val version = Json.number(root["v"])?.toInt()
        if (version != 1 && version != 2) return AdoptOutcome.NotABackup
        val rawDocs = Json.asArray(root["docs"]) ?: return AdoptOutcome.NotABackup
        val (newKey, meta) = VaultCrypto.createVaultMeta(newPin)
        val resealed = ArrayList<Map<String, Any?>>(rawDocs.size)
        val ids = HashSet<String>()
        for (raw in rawDocs) {
            val row = Json.asObject(raw) ?: return AdoptOutcome.NotABackup
            val id = Json.string(row["id"])?.takeIf { it.isNotBlank() && ids.add(it) }
                ?: return AdoptOutcome.NotABackup
            if (Json.number(row["createdAt"]) == null) return AdoptOutcome.NotABackup
            val plain = try {
                if (row["enc"] != null) VaultCrypto.unsealDoc(oldKey, row) else row
            } catch (e: Exception) {
                return AdoptOutcome.UnreadableDoc(id)
            }
            resealed.add(VaultCrypto.sealDoc(newKey, plain))
        }
        val existing = try {
            docs.list()
        } catch (e: Exception) {
            return AdoptOutcome.UnreadableDocuments
        }
        if (existing.isNotEmpty()) return AdoptOutcome.Refused("vault_not_empty")
        val nextWrap = VaultRecoveryKey.wrap(newKey, kek, wrap.source, wrap.salt, nowMs)
        val applied = VaultSync.journaledReplace(store, docs, existing, resealed, rekeyState(meta, nextWrap))
        return if (applied.ok) AdoptOutcome.Done(resealed.size) else AdoptOutcome.Refused(applied.error ?: "restore_failed")
    }
}
