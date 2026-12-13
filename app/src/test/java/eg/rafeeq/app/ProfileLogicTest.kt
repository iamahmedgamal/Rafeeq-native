package eg.rafeeq.app
import eg.rafeeq.app.profile.ProfileLogic
import org.junit.Assert.assertEquals
import org.junit.Test

/** Expected values come from the legacy referralCodeForUid and withReferral run in node. */
class ProfileLogicTest {
    @Test fun codes() {
        val c = listOf("" to "RFQZTNTFP", "abc" to "RFQ7AIGAZ", "Xk3JdQ9fLm2pRt7vWz81nYb0cAe4" to "RFQ1QM366", "user-1" to "RFQ1W2HRW", "أحمد" to "RFQ1KE3VL", "a".repeat(40) to "RFQ1TCHMJ")
        for ((u, o) in c) assertEquals(u, o, ProfileLogic.referralCodeForUid(u))
    }
    @Test fun links() {
        val c = listOf(
            Triple("https://play.google.com/store/apps/details?id=eg.rafeeq.app", "rfqabc12", "https://play.google.com/store/apps/details?id=eg.rafeeq.app&referrer=ref%3DRFQABC12"),
            Triple("https://rafeeq.example/", "RFQ0001", "https://rafeeq.example/?ref=RFQ0001"),
            Triple("https://rafeeq.example", "ab", "https://rafeeq.example"),
            Triple("https://rafeeq.example/x?y=1", "A_B-C", "https://rafeeq.example/x?y=1&ref=A_B-C"),
            Triple("", "RFQ1", ""), Triple("notaurl", "RFQ123", "notaurl"))
        for ((u, k, o) in c) assertEquals(u, o, ProfileLogic.withReferral(u, k))
    }
}
