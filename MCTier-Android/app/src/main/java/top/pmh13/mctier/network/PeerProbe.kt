package top.pmh13.mctier.network

import java.net.InetAddress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import top.pmh13.mctier.data.ChatServerPort
import top.pmh13.mctier.data.Player

internal data class PeerProbe(val latencyMs: Int?, val failurePercent: Int)

// Never carry samples through an address change or a same-IP reconnect.
data class PeerKey(val playerId: String, val ip: String, val generation: Long?)

internal fun Player.peerKey(): PeerKey? = virtualIp?.takeIf { it.isNotBlank() }?.let {
    PeerKey(id, it, sessionGeneration)
}

data class PeerQuality(
    val latencyMs: Int?,
    val tcpFailurePercent: Int?,
    val connectionType: String?,
    val failedRounds: Int,
    val estimated: Boolean = false,
) {
    val timedOut: Boolean get() = failedRounds >= 3
}

internal fun peerQuality(route: PeerRoute?, probe: PeerProbe?, previous: PeerQuality?): PeerQuality {
    val latency = probe?.latencyMs ?: route?.latencyMs?.takeIf { it > 0 }
    val failures = when {
        latency != null -> 0
        probe == null -> previous?.failedRounds ?: 0 // No sample, not a timeout.
        else -> ((previous?.failedRounds ?: 0) + 1).coerceAtMost(3)
    }
    // A route RTT confirms reachability even if the chat port drops all probes.
    val loss = probe?.failurePercent?.takeIf { probe.latencyMs != null || failures >= 3 }
    // A relay path cost can include default weights before individual hops are measured.
    val estimated = route?.type == "relay" && probe?.latencyMs == null && latency != null
    return PeerQuality(latency, loss, route?.type, failures, estimated)
}

// A failed chat-port probe is not in itself evidence of tunnel packet loss.
// Ignore unassigned addresses and limit simultaneous sockets even in a large lobby.
internal suspend fun probeLobbyPeers(ips: List<String>): Map<String, PeerProbe> = withContext(Dispatchers.IO) {
    val results = mutableMapOf<String, PeerProbe>()
    ips.distinct().chunked(8).forEach { batch ->
        batch.map { ip -> async {
            val address = ChatHttpServer.parseUsableIp(ip) ?: return@async null
            val samples = List(2) {
                ensureActive()
                measureLatency(address)
            }.filterNotNull()
            ip to PeerProbe(samples.takeIf { it.isNotEmpty() }?.average()?.toInt(), (2 - samples.size) * 50)
        } }.awaitAll().filterNotNull().forEach { (ip, probe) -> results[ip] = probe }
    }
    results
}

private fun measureLatency(address: InetAddress): Int? {
    val start = System.nanoTime()
    try {
        java.net.Socket().use { sock ->
            sock.connect(java.net.InetSocketAddress(address, ChatServerPort), 1500)
        }
    } catch (e: java.net.ConnectException) {
        // An explicit TCP refusal still confirms a round trip to the host.
        if (e.message?.contains("refused", ignoreCase = true) != true) return null
    } catch (_: java.io.IOException) {
        return null
    }
    return ((System.nanoTime() - start) / 1_000_000).toInt()
}
