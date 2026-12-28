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

    @Test fun directRouteUsesMeasuredRttByPeerIdRatherThanDefaultPathCost() {
        val json = """{"map":{"room":{"running":true,"routes":[
            {"peer_id":3874214566,"cost":1,"path_latency":500,"ipv4_addr":{"address":{"addr":176061954}}},
            {"peer_id":42,"cost":1,"path_latency":500,"ipv4_addr":{"address":{"addr":176061955}}}],
            "peers":[{"peer_id":42,"conns":[{"stats":{"latency_us":"500000"}}]},
            {"peer_id":3874214566,"conns":[{"stats":{"latency_us":"19000"}},
            {"peer_id":3874214566,"stats":{"latency_us":"347"}}]}]}}}"""
        val routes = EasyTierSnapshot.parse(json, "room")!!.routes()
        val local = peerQuality(routes["10.126.126.2"], timeout, null)
        assertEquals(1, local.latencyMs)
        assertFalse(local.estimated)
        val slow = peerQuality(routes["10.126.126.3"], timeout, null)
        assertEquals(500, slow.latencyMs)
        assertFalse(slow.estimated) // A measured 500 ms must not be treated as a placeholder.
        assertEquals(0, peerQuality(routes["10.126.126.2"], PeerProbe(0, 0), null).latencyMs)
    }

    @Test fun unsampledOrUnusableConnectionsCannotTurnPathWeightsIntoMeasurements() {
        val json = """{"map":{"room":{"running":true,"routes":[
            {"peerId":2,"cost":1,"pathLatency":500,"ipv4Addr":{"address":{"addr":176061954}}},
            {"peerId":3,"cost":2,"pathLatency":501,"ipv4Addr":{"address":{"addr":176061955}}},
            {"peerId":4,"cost":1,"pathLatency":500,"ipv4Addr":{"address":{"addr":176061956}}}],
            "peers":[{"peerId":2,"conns":[{"isClosed":true,"stats":{"latencyUs":"1"}},
            {"peerId":3,"stats":{"latencyUs":1000}}, {"loss_rate":1,"stats":{"latency_us":2000}},
            {"stats":{"latencyUs":0}}, {"stats":{"latencyUs":"invalid"}}]},
            {"peerId":3,"conns":[{"stats":{"latencyUs":8000}}]},
            {"peerId":4,"conns":[{"stats":{"latencyUs":"12500"}}]}]}}}"""
        val routes = EasyTierSnapshot.parse(json, "room")!!.routes()
        for ((host, cost) in listOf(2 to 500, 3 to 501)) {
            val route = routes["10.126.126.$host"]
            val sample = peerQuality(route, timeout, null)
            assertTrue(sample.estimated)
            assertEquals(cost, sample.latencyMs)
            assertNull(sample.tcpFailurePercent)
            assertFalse(peerQuality(route, PeerProbe(8, 0), sample).estimated)
        }
        assertEquals(PeerRoute("p2p", 13), routes["10.126.126.4"])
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
