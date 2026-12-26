package eg.rafeeq.app.community

/** Presentation only. A visible badge never grants a role, permissions or points. */
enum class IdentityBadge(val labelAr: String) {
    OFFICIAL("حساب رفيق الرسمي"), VERIFIED("حساب موثّق");

    companion object {
        private fun official(fields: Map<String, Any?>): Boolean =
            fields["isOfficialRafeeq"] == true || fields["official"] == true || fields["isOfficial"] == true

        /** The server writes authorVerified on posts/comments, including official authors. */
        fun author(fields: Map<String, Any?>): IdentityBadge? =
            when {
                official(fields) -> OFFICIAL
                fields["authorVerified"] == true -> VERIFIED
                else -> null
            }

        /** The public profile's server field is isVerified, not Auth emailVerified. */
        fun profile(fields: Map<String, Any?>): IdentityBadge? =
            when {
                official(fields) -> OFFICIAL
                fields["isVerified"] == true -> VERIFIED
                else -> null
            }
    }
}
