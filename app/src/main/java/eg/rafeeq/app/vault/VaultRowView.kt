package eg.rafeeq.app.vault

import javax.crypto.SecretKey

/**
 * What the vault list draws for one stored row.
 *
 * A sealed row that will not open must never be answered with a blank document. The editor saves under the
 * same id, so a row that "unseals" to nothing gets written over with a fresh ciphertext and the person's
 * original document is gone with no message. Marking the row [UNREADABLE] is what takes «تعديل» off it and
 * keeps the stored bytes exactly where they are; the row still lists, so the document is not mistaken for
 * deleted.
 */
object VaultRowView {
    const val UNREADABLE = "unreadable"

    fun display(
        key: SecretKey?,
        row: Map<String, Any?>,
        unreadableTitle: String,
        unreadableReason: String,
    ): Map<String, Any?> {
        if (key == null || row["enc"] == null) return row
        return runCatching { VaultCrypto.unsealDoc(key, row) }.getOrElse {
            row + ("title" to unreadableTitle) + ("cat" to unreadableReason) + (UNREADABLE to true)
        }
    }

    fun editable(row: Map<String, Any?>): Boolean = row[UNREADABLE] != true
}
