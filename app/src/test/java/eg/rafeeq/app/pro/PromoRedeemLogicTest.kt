package eg.rafeeq.app.pro

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PromoRedeemLogicTest {

    @Test
    fun `cleaning matches the server`() {
        assertEquals("RAFEEQ-PRO-30", PromoRedeemLogic.cleanCode(" rafeeq-pro-30 "))
        assertEquals("AB12", PromoRedeemLogic.cleanCode("a b!1.2"))
    }

    @Test
    fun `proven activation parses`() {
        val r = PromoRedeemLogic.parse(
            JSONObject("""{"ok":true,"packageName":"Pro","expiresAt":"2027-01-16T00:00:00.000Z"}""")
        )
        assertEquals("Pro", r.packageName)
        assertEquals("2027-01-16T00:00:00.000Z", r.expiresAt)
    }

    @Test
    fun `ok without a real expiry is not an activation`() {
        assertThrows(IllegalStateException::class.java) {
            PromoRedeemLogic.parse(JSONObject("""{"ok":true,"packageName":"Pro"}"""))
        }
        assertThrows(IllegalStateException::class.java) {
            PromoRedeemLogic.parse(JSONObject("""{"ok":true,"expiresAt":"soon"}"""))
        }
    }

    @Test
    fun `server refusal reaches the screen verbatim`() {
        val e = assertThrows(IllegalStateException::class.java) {
            PromoRedeemLogic.parse(JSONObject("""{"error":"انتهت صلاحية هذا الكود"}"""))
        }
        assertEquals("انتهت صلاحية هذا الكود", e.message)
    }
}
