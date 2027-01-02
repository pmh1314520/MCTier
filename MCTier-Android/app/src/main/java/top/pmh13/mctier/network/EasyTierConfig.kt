package top.pmh13.mctier.network

internal fun buildEasyTierConfig(
    instanceName: String,
    networkName: String,
    networkSecret: String,
    hostname: String,
    peers: List<String>,
    virtualIp: String,
    mtu: Int = 1420,
    latencyFirst: Boolean = true,
    proxyCidrs: List<String> = emptyList(),
    exitNodes: List<String> = emptyList(),
    asExitNode: Boolean = false,
    multiThread: Boolean = true,
    useSmoltcp: Boolean = false,
    enableUdpFec: Boolean = false,
    allowUpnp: Boolean = false,
    enableKcpProxy: Boolean = false,
    enableQuicProxy: Boolean = false,
    disableP2p: Boolean = false,
    disableUdpHolePunching: Boolean = false,
    relayAllPeerRpc: Boolean = false,
    compressionZstd: Boolean = false,
    privateMode: Boolean = false,
    acceptDns: Boolean = false,
): String {
    // TOML basic strings cannot contain literal newlines or control characters.
    fun esc(value: String) = buildString {
        for (ch in value) when (ch) {
            '\\', '"' -> append('\\').append(ch)
            in '\u0000'..'\u001f', '\u007f' -> append("\\u").append(ch.code.toString(16).padStart(4, '0'))
            else -> append(ch)
        }
    }

    val sb = StringBuilder()
    // —— 顶层标量字段（必须位于所有 [table] 之前，否则会被解析成上一个表的字段）——
    sb.append("instance_name = \"").append(esc(instanceName)).append("\"\n")
    sb.append("hostname = \"").append(esc(hostname)).append("\"\n")
    sb.append("ipv4 = \"").append(esc(virtualIp)).append("\"\n")
    sb.append("dhcp = false\n")
    if (exitNodes.isNotEmpty()) {
        sb.append("exit_nodes = [")
        sb.append(exitNodes.joinToString(", ") { "\"${esc(it)}\"" })
        sb.append("]\n")
    }
    // —— 网络标识（决定加入哪个网络，必须与桌面端完全一致）——
    sb.append("\n[network_identity]\n")
    sb.append("network_name = \"").append(esc(networkName)).append("\"\n")
    sb.append("network_secret = \"").append(esc(networkSecret)).append("\"\n")
    // —— 用户选择的对端中继节点 ——
    peers.forEach { p ->
        sb.append("\n[[peer]]\nuri = \"").append(esc(p)).append("\"\n")
    }
    // —— 代理网段（可选）——
    if (proxyCidrs.isNotEmpty()) {
        proxyCidrs.forEach { cidr ->
            sb.append("\n[[proxy_network]]\ncidr = \"").append(esc(cidr)).append("\"\n")
        }
    }
    // —— flags：性能与出口节点开关 ——
    sb.append("\n[flags]\n")
    sb.append("enable_encryption = true\nencryption_algorithm = \"aes-256-gcm\"\n")
    sb.append("latency_first = ").append(latencyFirst).append("\n")
    sb.append("mtu = ").append(mtu).append("\n")
    sb.append("multi_thread = ").append(multiThread).append("\n")
    // 【IPv6 组网修复】multi_thread_count=2 与桌面端基准参数 1:1 对齐
    sb.append("multi_thread_count = 2\n")
    // 【IPv6 组网修复】default_protocol=udp 与桌面端基准参数 1:1 对齐
    sb.append("default_protocol = \"udp\"\n")
    // 【IPv6 组网修复】enable_ipv6 让 EasyTier 核心支持 IPv6 隧道端点连接
    // （从 libeasytier_ffi.so 提取确认 FlagsInConfig 含此字段）
    sb.append("enable_ipv6 = true\n")
    sb.append("enable_udp_fec = ").append(enableUdpFec).append("\n")
    sb.append("disable_upnp = ").append(!allowUpnp).append("\n")
    if (compressionZstd) sb.append("data_compress_algo = \"Zstd\"\n")
    sb.append("enable_kcp_proxy = ").append(enableKcpProxy).append("\n")
    sb.append("enable_quic_proxy = ").append(enableQuicProxy).append("\n")
    sb.append("disable_p2p = ").append(disableP2p).append("\n")
    sb.append("disable_udp_hole_punching = ").append(disableUdpHolePunching).append("\n")
    sb.append("relay_all_peer_rpc = ").append(relayAllPeerRpc).append("\n")
    sb.append("private_mode = ").append(privateMode).append("\n")
    if (useSmoltcp) sb.append("use_smoltcp = true\n")
    if (asExitNode) sb.append("enable_exit_node = true\n")
    if (acceptDns) {
        // 启用 EasyTier Magic DNS，并把域设为 mct.net.（与桌面端虚拟域名 <玩家名>.mct.net 一致）
        sb.append("accept_dns = true\n")
        sb.append("[dns]\ndomain = \"mct.net.\"\n")
    }
    return sb.toString()
}
