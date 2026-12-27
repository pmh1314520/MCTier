package top.pmh13.mctier.network

import org.junit.Assert.*
import org.junit.Test
import top.pmh13.mctier.data.Player

class PeerQualityTest {
    private val timeout = PeerProbe(null, 100)

    @Test fun requiresThreeRealFailuresAndResetsOnResponse() {
        val first = peerQuality(null, timeout, null)
        assertFalse(first.timedOut)
        assertNull(first.tcpFailurePercent)
        val missing = peerQuality(null, null, first)
        assertEquals(1, missing.failedRounds)
        val second = peerQuality(PeerRoute("p2p", 0), timeout, missing)
        assertFalse(second.timedOut)
        val third = peerQuality(null, timeout, second)
        assertTrue(third.timedOut)
        assertEquals(100, third.tcpFailurePercent)
        assertEquals(3, peerQuality(null, timeout, third).failedRounds)
        val back = peerQuality(null, PeerProbe(0, 50), third)
        assertEquals(0, back.latencyMs)
        assertEquals(50, back.tcpFailurePercent)
        assertEquals(0, back.failedRounds)
    }

    @Test fun liveRouteAvoidsFalseTimeoutAndBogusLossScore() {
        val down = PeerQuality(null, 100, null, 3)
        val route = PeerRoute("relay", 37)
        val live = peerQuality(route, timeout, down)
        assertFalse(live.timedOut)
        assertEquals(0, live.failedRounds)
        assertEquals("relay", live.connectionType)
        assertEquals(37, live.latencyMs)
        assertNull(live.tcpFailurePercent)
        assertEquals(37, peerQuality(route, null, down).latencyMs)
        assertEquals(19, peerQuality(route, PeerProbe(19, 0), live).latencyMs)
    }

    @Test fun relayCostIsOnlyAnEstimateUnlessWeGetAnEndToEndReply() {
        val route = PeerRoute("relay", 1000)
        val fallback = peerQuality(route, timeout, null)
        assertTrue(fallback.estimated)
        assertFalse(fallback.timedOut)
        assertNull(fallback.tcpFailurePercent)
        for (ms in listOf(0, 12, 1000, 1400)) {
            val measured = peerQuality(route, PeerProbe(ms, 0), fallback)
            assertFalse(measured.estimated)
            assertEquals(ms, measured.latencyMs)
        }
        assertFalse(peerQuality(PeerRoute("p2p", 1000), timeout, null).estimated)
        assertFalse(peerQuality(null, timeout, fallback).estimated)
    }

    @Test fun addressOrSessionChangeCannotInheritOldFailures() {
        val p = Player("p", "Alex", "10.126.126.2", sessionGeneration = 7L)
        val samples = mapOf(p.peerKey()!! to PeerQuality(null, 100, null, 3))
        assertTrue(samples[p.copy(speaking = true).peerKey()]!!.timedOut)
        assertNull(samples[p.copy(id = "new").peerKey()])
        assertNull(samples[p.copy(sessionGeneration = 8L).peerKey()])
        assertNull(samples[p.copy(virtualIp = "10.126.126.3").peerKey()])
        assertNull(p.copy(virtualIp = " ").peerKey())
    }
}
