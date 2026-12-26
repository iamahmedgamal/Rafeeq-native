package eg.rafeeq.app.config

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class LiveControlBridgeTest {
    private fun parse(config: String) = LiveControlBridge.parse(JSONObject("""{"schemaVersion":1,"config":$config}"""))

    @Test fun endpointEnvelopeAndSafeGates() {
        val live = parse("""{"schemaVersion":1,"cards":[{"id":"transit","state":"maintenance","maintenanceEn":"Try later"},{"id":"profile","state":"hidden"},{"id":"worship","state":"hidden"},{"id":"goals","hidden":true}],"banner":{}}""")!!
        val got = LiveControlBridge.merge(RemoteConfig.BUNDLED, live)
        assertFalse(got.isEnabled("transit"))
        assertEquals("Try later", got.section("transit").maintenanceEn)
        assertTrue(got.isEnabled("profile"))
        assertTrue(got.isEnabled("worship"))
        assertTrue(got.isEnabled("goals")) // legacy flag only removes the home card
        assertFalse(got.isEnabled("family"))
        assertEquals(listOf("transit","profile","worship","goals"), got.live!!.cards.map { it.id })
    }

    @Test fun malformedResponseCannotClearLastGoodAndExplicitEmptyCan() {
        assertNull(LiveControlBridge.parse(null))
        assertNull(parse("""{"schemaVersion":1,"banner":{}}"""))
        assertNull(parse("""{"schemaVersion":1,"cards":[{"id":"ask","state":"bogus"}],"banner":{}}"""))
        assertNotNull(parse("""{"schemaVersion":1,"cards":[],"banner":{}}"""))
    }

    @Test fun normalizedCacheRoundTripAndLocalizedBanner() {
        val live = parse("""{"schemaVersion":1,"cards":[{"id":"ask","state":"hidden","titleEn":"Assistant","source":"https://example.invalid/private"}],"banner":{"text":"تنبيه","textEn":"Notice","target":"ask"},"reviewedBy":"private@example.invalid"}""")!!
        val cached = LiveControlBridge.cachePayload(live)
        assertFalse(cached.contains("private"))
        assertEquals(live, LiveControlBridge.parse(JSONObject(cached)))
        assertEquals("Notice", LiveControlBridge.banner(live,true)!!.text)
        assertEquals("", LiveControlBridge.banner(live,true)!!.target)
    }

    @Test fun ttlAndBackoffBoundRequestsWithoutFutureClockLockout() {
        val now = 2_000_000L
        assertTrue(LiveControlBridge.shouldFetch(now,0,0))
        assertFalse(LiveControlBridge.shouldFetch(now,now-1,0))
        assertFalse(LiveControlBridge.shouldFetch(now,0,now-1))
        assertTrue(LiveControlBridge.shouldFetch(now,now-LiveControlBridge.SUCCESS_TTL_MS,now-LiveControlBridge.FAILURE_BACKOFF_MS))
        assertTrue(LiveControlBridge.shouldFetch(now,now+1,now+1))
    }
}
