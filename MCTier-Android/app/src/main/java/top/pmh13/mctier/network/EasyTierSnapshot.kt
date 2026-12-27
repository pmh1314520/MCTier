package top.pmh13.mctier.network

import org.json.JSONObject

internal data class PeerRoute(val type: String, val latencyMs: Int?)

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

    fun routes(): Map<String, PeerRoute> = buildMap {
        val routes = instance.optJSONArray("routes") ?: return@buildMap
        for (i in 0 until routes.length()) {
            val route = routes.optJSONObject(i) ?: continue
            val inet = route.optJSONObject("ipv4_addr") ?: route.optJSONObject("ipv4Addr") ?: continue
            val ip = address(inet) ?: continue
            val cost = route.optInt("cost", 0)
            if (cost <= 0) continue
            val latency = sequenceOf("path_latency_latency_first", "pathLatencyLatencyFirst", "path_latency", "pathLatency")
                .map { route.optInt(it, 0) }.firstOrNull { it in 1..60_000 }
            put(ip, PeerRoute(if (cost == 1) "p2p" else "relay", latency))
        }
    }
}
