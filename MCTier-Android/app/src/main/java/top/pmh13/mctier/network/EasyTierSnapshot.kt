package top.pmh13.mctier.network

import org.json.JSONObject

internal data class PeerRoute(
    val type: String,
    val latencyMs: Int?,
    val estimated: Boolean = type == "relay",
)

// JNI returns a map keyed by instance name. Never combine an address from
// one route (or the local node) with the next route's cost.
internal class EasyTierSnapshot private constructor(private val instance: JSONObject) {
    companion object {
        fun parse(json: String, name: String): EasyTierSnapshot? = runCatching {
            JSONObject(json).getJSONObject("map").getJSONObject(name)
                // Protobuf JSON omits false booleans, including a stopped instance's running flag.
                .takeIf { it.optBoolean("running", false) }?.let(::EasyTierSnapshot)
        }.getOrNull()
    }

    private fun address(inet: JSONObject): String? {
        val raw = inet.optJSONObject("address")?.optLong("addr", Long.MIN_VALUE) ?: return null
        if (raw !in Int.MIN_VALUE.toLong()..0xffffffffL) return null
        val ip = raw and 0xffffffffL
        val host = ip and 255L
        if ((ip ushr 8) != 0x0a7e7eL || host !in 1L..254L) return null
        return "10.126.126.$host"
    }

    fun localIp(): String? {
        val node = instance.optJSONObject("my_node_info") ?: instance.optJSONObject("myNodeInfo") ?: return null
        val inet = node.optJSONObject("virtual_ipv4") ?: node.optJSONObject("virtualIpv4") ?: return null
        val prefix = inet.optInt("network_length", inet.optInt("networkLength", -1))
        return address(inet)?.takeIf { prefix == 24 }?.let { "$it/$prefix" }
    }

    // Peer IDs are uint32, including values above Int.MAX_VALUE. Never use an array
    // position, next hop, or the connection's local peer ID to identify the target.
    private fun JSONObject.peerId(): Long? = optLong("peer_id", optLong("peerId", 0L))
        .takeIf { it in 1L..0xffffffffL }

    private fun directRtts(): Map<Long, Int> = buildMap {
        val peers = instance.optJSONArray("peers") ?: return@buildMap
        for (i in 0 until peers.length()) {
            val peer = peers.optJSONObject(i) ?: continue
            val id = peer.peerId() ?: continue
            val connections = peer.optJSONArray("conns") ?: continue
            for (j in 0 until connections.length()) {
                val conn = connections.optJSONObject(j) ?: continue
                if (conn.optBoolean("is_closed", conn.optBoolean("isClosed", false))) continue
                if ((conn.has("peer_id") || conn.has("peerId")) && conn.peerId() != id) continue
                if (conn.optDouble("loss_rate", conn.optDouble("lossRate", 0.0)) >= 1.0) continue
                val stats = conn.optJSONObject("stats") ?: continue
                // Protobuf JSON encodes uint64 as a decimal string; zero is not sampled yet.
                val us = stats.optLong("latency_us", stats.optLong("latencyUs", 0L))
                if (us !in 1L..60_000_000L) continue
                val ms = ((us + 500) / 1000).toInt().coerceAtLeast(1)
                put(id, minOf(get(id) ?: ms, ms))
            }
        }
    }

    fun routes(): Map<String, PeerRoute> = buildMap {
        val routes = instance.optJSONArray("routes") ?: return@buildMap
        val rtts = directRtts()
        for (i in 0 until routes.length()) {
            val route = routes.optJSONObject(i) ?: continue
            val inet = route.optJSONObject("ipv4_addr") ?: route.optJSONObject("ipv4Addr") ?: continue
            val ip = address(inet) ?: continue
            val cost = route.optInt("cost", 0)
            if (cost <= 0) continue
            // Path costs can still contain the default per-hop weight on direct links.
            val measured = if (cost == 1) route.peerId()?.let(rtts::get) else null
            val latency = measured ?: sequenceOf("path_latency_latency_first", "pathLatencyLatencyFirst", "path_latency", "pathLatency")
                .map { route.optInt(it, 0) }.firstOrNull { it in 1..60_000 }
            put(ip, PeerRoute(if (cost == 1) "p2p" else "relay", latency, estimated = measured == null))
        }
    }
}
