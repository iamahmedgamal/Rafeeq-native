package eg.rafeeq.app.community

/** UI-only, short-lived capability. Mutation authority always stays on the server. */
data class ModerationAccess(val uid: String, val issuedAtMs: Long) {
    fun allows(currentUid: String?, nowMs: Long) = uid.isNotBlank() && uid == currentUid &&
        nowMs >= issuedAtMs && nowMs - issuedAtMs < MAX_AGE_MS
    companion object {
        const val MAX_AGE_MS = 120_000L
        fun granted(requestUid: String, currentUid: String?, ok: Any?, capability: Any?) =
            requestUid.isNotBlank() && requestUid == currentUid && ok == true && capability == true
    }
}

/** Capture canonical raw fields before legacy alias normalization; no inferred UID or text. */
class ModerationTarget private constructor(
    val postId: String, val commentId: String?, val uid: String, val status: String,
    val title: String?, val body: String?,
) {
    val targetType get() = if (commentId == null) "post" else "comment"
    fun otherThan(viewer: String?) = !viewer.isNullOrBlank() && viewer != uid && status == "active"
    companion object {
        const val LOCAL_KEY = "__localModerationSnapshot"
        fun capture(raw: Map<String, Any?>, postId: String, commentId: String? = null): ModerationTarget? {
            if (postId.isBlank() || "/" in postId || (commentId != null && (commentId.isBlank() || "/" in commentId))) return null
            val status = raw["status"] as? String ?: return null
            if (status != "active") return null
            val uid = (raw["uid"] as? String)?.takeIf { it.isNotBlank() } ?: return null
            if (raw["title"] != null && raw["title"] !is String || raw["body"] != null && raw["body"] !is String) return null
            val title = raw["title"] as? String; val body = raw["body"] as? String
            if (title.isNullOrBlank() && body.isNullOrBlank()) return null
            return ModerationTarget(postId, commentId, uid, status, title, body)
        }
        fun fromRow(row: Map<String, Any?>) = row[LOCAL_KEY] as? ModerationTarget
    }
}
