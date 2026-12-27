package top.pmh13.mctier.network

import java.net.InetAddress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import top.pmh13.mctier.data.ChatServerPort

internal data class PeerProbe(val latencyMs: Int?, val failurePercent: Int)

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
