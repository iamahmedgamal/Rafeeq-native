package eg.rafeeq.app.community

import org.junit.Assert.*
import org.junit.Test

class ModerationAccessTest {
    @Test fun capabilityIsStrictAndExpiresForTheSameUidOnly() {
        assertTrue(ModerationAccess.granted("a","a",true,true))
        assertFalse(ModerationAccess.granted("a","b",true,true))
        assertFalse(ModerationAccess.granted("a","a",true,"true"))
        assertFalse(ModerationAccess.granted("a","a",false,true))
        val grant = ModerationAccess("a",1000)
        assertTrue(grant.allows("a",120999))
        assertFalse(grant.allows("a",121000))
        assertFalse(grant.allows("a",999))
        assertFalse(grant.allows("b",1001))
        assertFalse(grant.allows(null,1001))
    }
    @Test fun rawSnapshotNeverUsesAliasOrOwnContent() {
        val raw = mapOf("status" to "active","uid" to "owner","authorUid" to "wrong","title" to " exact ","body" to "body")
        val target = ModerationTarget.capture(raw,"p","c")!!
        assertEquals("owner",target.uid)
        assertEquals(" exact ",target.title)
        assertEquals("comment",target.targetType)
        assertTrue(target.otherThan("staff"))
        assertFalse(target.otherThan("owner"))
        assertNull(ModerationTarget.capture(raw - "uid","p"))
        assertNull(ModerationTarget.capture(raw + ("status" to "hidden"),"p"))
        assertNull(ModerationTarget.capture(raw + ("body" to 42),"p"))
        assertNull(ModerationTarget.capture(raw,"bad/id"))
        assertNull(ModerationTarget.fromRow(mapOf(ModerationTarget.LOCAL_KEY to "fake")))
    }
}
