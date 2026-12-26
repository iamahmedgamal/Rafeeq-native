package eg.rafeeq.app.sync

import eg.rafeeq.app.storage.KeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * User-visible sync state (Instinct review 2026-12-10: the 900k oversize
 * refusal must not be silent, and merge conflicts must surface).
 *
 * The engine publishes one [SyncStatus] after every pass; the profile/sync
 * card renders [SyncStatus.message] verbatim. Nothing here blocks a screen:
 * local data is always usable, this only says whether the cloud copy is
 * current, and if not, why — in words a non-technical user understands.
 */
data class SyncStatus(
    /** Documents whose payload exceeded the Firestore size cap and did not upload. */
    val tooLargeDocs: List<String> = emptyList(),
    /** Same-key edits on two devices since the last agreed sync (newer kept). */
    val conflicts: List<SyncMerge.Conflict> = emptyList(),
    val lastPassAt: Long = 0L,
    val signedIn: Boolean = false
) {
    val needsAttention: Boolean get() = tooLargeDocs.isNotEmpty() || conflicts.isNotEmpty()

    /** Arabic, plain, Western digits only. Null when there is nothing to say. */
    val message: String?
        get() = when {
            tooLargeDocs.contains(SyncDocs.VAULT) ->
                "خزنتك كبيرة على المزامنة السحابية، فهي محفوظة على تليفونك بس دلوقتي. " +
                    "لو غيّرت التليفون مش هتلاقيها هناك. قلّل الصور اللي فيها أو خد نسخة احتياطية."
            tooLargeDocs.isNotEmpty() ->
                "فيه بيانات كبيرة على المزامنة السحابية ومحفوظة على تليفونك بس دلوقتي."
            conflicts.isNotEmpty() ->
                "عدّلت نفس البيانات من تليفونين، فخدنا الأحدث. راجع آخر تعديلاتك للتأكد."
            else -> null
        }
}

object SyncStatusHolder {
    private val _status = MutableStateFlow(SyncStatus())
    val status: StateFlow<SyncStatus> = _status

    fun publish(status: SyncStatus) {
        _status.value = status
    }
}

/**
 * One-time PIN-loss warning gate. The vault PIN is unrecoverable by design
 * (no reset, no wipe-and-restart shortcut): the user must see that once,
 * before the first PIN is set, and explicitly acknowledge it.
 */
object VaultPinWarning {
    const val ACK_KEY = "rfq_vault_pin_warning_ack_v1"

    const val TITLE = "قبل ما تعمل الرقم السري"
    /**
     * The sentence says what is true (build review, 25 Dec): the PIN is what opens the vault and nobody here holds a
     * copy of it - but "nobody can ever open it" was a lie once [eg.rafeeq.app.vault.VaultRecoveryFlow] existed. When
     * the person opted into recovery, the account is a second key: a code reaches their email and they set a new PIN.
     * When they did not, the old sentence was true. Both cases are in the text, and neither overstates the safety.
     */
    const val BODY =
        "الرقم السري ده هو اللي بيفتح خزنتك، ومحدش عندنا شايفه ولا محفوظ عنده. لو نسيته، الطريق الوحيد " +
            "هو الاسترجاع بالحساب: كود بيوصلك على إيميلك وتعمل رقم سري جديد — وده بيشتغل بس لو انت فعّلته. " +
            "من غيره الخزنة بتفضل مقفولة. احفظه في مكان آمن بره التليفون."

    fun shouldShow(store: KeyValueStore, vaultAlreadyHasPin: Boolean): Boolean =
        !vaultAlreadyHasPin && store.get(ACK_KEY) != "1"

    fun acknowledge(store: KeyValueStore) {
        store.set(ACK_KEY, "1")
    }
}
