package eg.rafeeq.app.vault

import eg.rafeeq.app.i18n.VaultChrome
import javax.crypto.SecretKey

/**
 * The rows the vault list draws.
 *
 * A row that will not unseal is MARKED, not silently turned into a nameless document (Claude's review, item 6):
 * the list used to hand back a placeholder title and category, and the editor then filled its form from that
 * placeholder and saved it over the original ciphertext. Marking the row is what keeps the «تعديل» control off
 * it, so the ciphertext can never be written over by a document the app could not read.
 *
 * Pulled out of [eg.rafeeq.app.vault.ui.VaultScreen] so the promise is testable: the row keeps every field it
 * arrived with, its `enc` included, byte for byte - only the two display fields and the marker are added.
 */
object VaultRows {

    /** The marker the list and the editor read. A row carrying it is never editable. */
    const val UNREADABLE = "unreadable"

    /**
     * [rows] with every row unsealed under [key]. A null key means the vault is not open yet and the rows are
     * returned exactly as stored; a row without `enc` was never sealed and is returned as it is.
     */
    fun forList(key: SecretKey?, rows: List<Map<String, Any?>>): List<Map<String, Any?>> {
        if (key == null) return rows
        return rows.map { row ->
            if (row["enc"] == null) {
                row
            } else {
                runCatching { VaultCrypto.unsealDoc(key, row) }.getOrElse {
                    row +
                        ("title" to VaultChrome.tr("مستند مش قابل للقراءة")) +
                        ("cat" to VaultChrome.tr("البيانات المحفوظة تالفة أو برقم سري مختلف")) +
                        (UNREADABLE to true)
                }
            }
        }
    }
}
