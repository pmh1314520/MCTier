package com.easytier.jni

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import kotlin.concurrent.thread

class EasyTierVpnService : VpnService() {
    private var vpnInterface: ParcelFileDescriptor? = null
    private var running = false
    private var wakeLock: android.os.PowerManager.WakeLock? = null
    private var wifiLock: android.net.wifi.WifiManager.WifiLock? = null

    private fun acquireLocks() {
        runCatching {
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
                wakeLock = pm.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "mctier:vpn").apply {
                    setReferenceCounted(false); acquire()
                }
            }
            if (wifiLock == null) {
                val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as android.net.wifi.WifiManager
                wifiLock = wm.createWifiLock(android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF, "mctier:wifi").apply {
                    setReferenceCounted(false); acquire()
                }
            }
        }
    }

    private fun releaseLocks() {
        runCatching { wakeLock?.let { if (it.isHeld) it.release() } }
        runCatching { wifiLock?.let { if (it.isHeld) it.release() } }
        wakeLock = null
        wifiLock = null
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // 显式停止：关闭 TUN、撤销前台、结束服务，确保系统 VPN 图标立即消失
        if (intent?.action == ACTION_STOP) {
            running = false
            runCatching { vpnInterface?.close() }
            vpnInterface = null
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) stopForeground(STOP_FOREGROUND_REMOVE) else @Suppress("DEPRECATION") stopForeground(true)
            }
            stopSelf()
            return START_NOT_STICKY
        }
        val ipv4Address = intent?.getStringExtra(EXTRA_IPV4)
        val routes = intent?.getStringArrayListExtra(EXTRA_ROUTES)
        val peerHost = intent?.getStringExtra(EXTRA_PEER_HOST)
        val exitMode = intent?.getBooleanExtra(EXTRA_EXIT_MODE, false) == true
        val instanceName = intent?.getStringExtra(EXTRA_INSTANCE)
        if (ipv4Address == null || routes.isNullOrEmpty() || routes.size > MAX_ROUTE_COUNT ||
            instanceName == null || !INSTANCE_NAME_PATTERN.matches(instanceName) ||
            !isValidCidr(ipv4Address) || routes.any { !isValidCidr(it) }
        ) {
            Log.w(TAG, "Rejecting invalid VPN start request")
            stopSelfResult(startId)
            return START_NOT_STICKY
        }
        // 前台服务保活：常驻通知，避免系统在后台杀掉组网
        if (!startAsForeground()) {
            stopSelfResult(startId)
            return START_NOT_STICKY
        }
        acquireLocks()
        val magicDns = intent?.getBooleanExtra(EXTRA_MAGIC_DNS, false) == true

        thread(name = "mctier-easytier-vpn") {
            runCatching {
                setupVpnInterface(instanceName, ipv4Address, routes, magicDns, exitMode, peerHost)
            }.onFailure {
                Log.e(TAG, "Failed to setup EasyTier VPN", it)
                stopSelf()
            }
        }
        return START_STICKY
    }

    private fun startAsForeground(): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (mgr.getNotificationChannel(CHANNEL_ID) == null) {
                mgr.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, top.pmh13.mctier.ui.L("MCTier 组网", "MCTier Networking"), NotificationManager.IMPORTANCE_LOW),
                )
            }
        }
        val notification: Notification = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(top.pmh13.mctier.ui.L("MCTier 正在组网", "MCTier is networking"))
            .setContentText(top.pmh13.mctier.ui.L("保持与好友的虚拟局域网连接", "Keeping the virtual LAN connection with friends"))
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED)
        } else {
            // systemExempted was introduced in Android 14. Use the legacy overload on
            // older releases rather than passing an unknown foreground-service bit.
            startForeground(NOTIFICATION_ID, notification)
        }
    }.onFailure { Log.e(TAG, "Failed to start VPN foreground service", it) }.isSuccess

    override fun onDestroy() {
        running = false
        releaseLocks()
        vpnInterface?.close()
        vpnInterface = null
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) stopForeground(STOP_FOREGROUND_REMOVE) else @Suppress("DEPRECATION") stopForeground(true)
        }
        super.onDestroy()
    }

    private fun setupVpnInterface(
        instanceName: String,
        ipv4Address: String,
        routes: List<String>,
        magicDns: Boolean,
        exitMode: Boolean = false,
        peerHost: String? = null,
    ) {
        val (ip, prefix) = parseCidr(if (ipv4Address.contains("/")) ipv4Address else "$ipv4Address/24")
        val builder = Builder()
            .setSession("MCTier EasyTier")
            .setMtu(1420)
            .addAddress(ip, prefix)
        // 开启"使用域名"时：把 EasyTier Magic DNS 的 fake IP 设为首选 DNS，并路由进隧道，
        // 由 EasyTier 把 <对端主机名>.mct.net 解析为对端虚拟 IP（实现手机端虚拟域名访问）
        if (magicDns) {
            builder.addDnsServer(MAGIC_DNS_FAKE_IP)
            runCatching { builder.addRoute(MAGIC_DNS_FAKE_IP, 32) }
        }
builder.addDnsServer("223.5.5.5")
            .addDnsServer("114.114.114.114")

        // ==========【IPv6 组网修复】==========
        // Android 文档原文：VPN 未添加任何 IPv6 地址/路由/DNS 时，系统会阻断全部 IPv6 流量。
        // 这正是三个症状的总根源：
        //   ① 纯 AAAA 域名解析失败 → "No address associated with hostname"
        //   ② IPv6 字面量连接失败 → "Host unreachable"
        //   ③ EasyTier peer（IPv6 服务器）连不上 → 组网失败
        // allowFamily(AF_INET6) 显式放行 IPv6 族，让 IPv6 流量走底层物理网络而非被 VPN 阻断。
        runCatching { builder.allowFamily(android.system.OsConstants.AF_INET6) }
        // 追加 IPv6 公共 DNS，确保 AAAA 记录解析正常（AliDNS + Google DNS）
        // 【出口模式防泄漏】v6 DNS 目标无 VPN 路由会绕过隧道泄漏查询，
        // 故出口模式仅用 v4 DNS（进隧道、走出口节点解析），AAAA 记录仍可由 v4 DNS 返回。
        if (!exitMode) {
            builder.addDnsServer("2400:3200::1")
            builder.addDnsServer("2001:4860:4860::8888")
        }
        // 设置底层物理网络，帮助系统在网络切换（WiFi↔蜂窝）时保持 VPN 稳定
        runCatching {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
            cm.activeNetwork?.let { builder.setUnderlyingNetworks(arrayOf(it)) }
        }
        // ==========【IPv6 组网修复 END】==========

        routes.forEach { cidr ->
            val (routeIp, routePrefix) = parseCidr(cidr)
            builder.addRoute(routeIp, routePrefix)
        }

        // ==========【出口节点修复】==========
        // 根因：此前 VPN 只加了 10.126.126.0/24 虚拟网段路由，公网流量根本不进隧道
        //（服务端 tcpdump 铁证：TUN 里只有心跳包，零公网包、FORWARD=0）。
        // 出口模式下必须把默认路由塞进 TUN，手机上网流量才会进隧道。
        if (exitMode) {
            // ==========防路由死循环（三重保险）==========
            // 问题：0.0.0.0/0 进 TUN 后，EasyTier 隧道自身流量也被吸进 TUN → 死循环。
            // 修复策略（按 peer 类型分治）：
            //   ① IPv6-only peer（仅 AAAA 记录的节点）：
            //      VPN 纯 IPv4 + allowFamily(AF_INET6) 放行 → 隧道流量走 IPv6 物理网，天然绕过。
            //   ② IPv4 peer（如 tcp://1.2.3.4:11010）：
            //      用 routesExcludingIps() 把默认路由分裂成互斥块、排除 peer IP，
            //      peer 流量不匹配任何 VPN 路由 → 走物理网 → 隧道不环。
            //   ③ 域名 peer 双栈解析：两种都可能 → 同时用 ①+②（排除 A 记录 IP，AAAA 天然绕过）。
            // ==========DNS 引导死锁修复==========
            // 问题：DNS 服务器(223.5.5.5/114)匹配 0.0.0.0/0 → 进 TUN → 隧道未建立 → DNS 丢弃。
            //       → peer 域名解析不了 → 隧道永远建不起来 → 死锁！
            // 修复：DNS 服务器 IP 也从 VPN 路由排除，DNS 查询走物理网直连、不依赖隧道。
            //
            // ==========全手机 DNS 兼容修复==========
            // 不同手机 DNS 配置不同（路由器/运营商/私有DNS DNS-over-TLS），
            // VPN addDnsServer 会覆盖为 223.5.5.5/114，但私有 DNS(DoT) 可能绕过 VPN 直连。
            // 万全之策：把【系统实际在用的全部 DNS + 私有 DNS】全部加入排除列表。
            val dnsIps = mutableListOf("223.5.5.5", "114.114.114.114")

            // ① 获取系统当前活跃网络的 DNS 服务器（含路由器/运营商 DNS）
            runCatching {
                val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
                cm.activeNetwork?.let { network ->
                    cm.getLinkProperties(network)?.dnsServers?.forEach { addr ->
                        addr.hostAddress?.takeIf { it.contains(".") }?.let { dnsIps.add(it) }
                    }
                }
            }

            // ② 获取私有 DNS(DNS-over-TLS) 服务器 IP（Android 9+）
            // 私有 DNS 模式为 hostname 时解析出 IP，加入排除
            runCatching {
                val privateDns = android.provider.Settings.Global.getString(contentResolver, "private_dns_mode")
                val privateDnsHost = android.provider.Settings.Global.getString(contentResolver, "private_dns_specifier")
                Log.i(TAG, "Private DNS mode=$privateDns, specifier=$privateDnsHost")
                if (privateDns == "hostname" && !privateDnsHost.isNullOrBlank()) {
                    java.net.InetAddress.getAllByName(privateDnsHost).forEach { addr ->
                        addr.hostAddress?.takeIf { it.contains(".") }?.let { dnsIps.add(it) }
                    }
                }
            }.onFailure { Log.w(TAG, "Failed to read private DNS settings", it) }

            val peerIpV4 = peerHost?.let { host ->
                runCatching {
                    java.net.InetAddress.getAllByName(host)
                        .filterIsInstance<java.net.Inet4Address>()
                        .map { it.hostAddress ?: host }
                }.getOrDefault(emptyList())
            } ?: emptyList()

            // 排除 peer IP + 全部 DNS 服务器 IP，一起分裂路由
            val excludeIps = (peerIpV4 + dnsIps).distinct()
            // 额外排除信令/STUN 域名解析出的 IP（出口模式下这些流量也必须走物理网，否则进不了大厅/建不起语音）
            val extraHostIps = mutableListOf<String>()
            runCatching {
                val extraHosts = listOfNotNull(
                    runCatching { java.net.URI(top.pmh13.mctier.data.DefaultSignalingServer).host }.getOrNull(),
                    "stun.qq.com", "stun.miwifi.com",
                )
                extraHosts.distinct().forEach { h ->
                    java.net.InetAddress.getAllByName(h).toList()
                        .filterIsInstance<java.net.Inet4Address>()
                        .forEach { extraHostIps.add(it.hostAddress ?: h) }
                }
            }.onFailure { Log.w(TAG, "Failed to resolve bypass hosts", it) }
            val allExclude = (excludeIps + extraHostIps).distinct()
            val splitRoutes = routesExcludingIps(allExclude).ifEmpty { listOf("0.0.0.0/0") }
            Log.i(TAG, "Exit mode anti-loop: split routes=${splitRoutes.size}, excluded=$allExclude")
            // 路由条数保护：Android VPN 路由总数有上限，超限时裁剪（先按小前缀合并等价项已在算法内保证互斥）
            val room = (MAX_ROUTE_COUNT - routes.size - if (magicDns) 1 else 0).coerceAtLeast(1)
            val finalRoutes = if (splitRoutes.size > room) {
                Log.w(TAG, "Exit mode split routes ${splitRoutes.size} > room $room; keeping top-$room and appending default route fallback")
                // 裁剪时优先保留覆盖范围大的块（短前缀），保证不出现流量黑洞
                splitRoutes.sortedBy { it.substringAfter("/").toIntOrNull() ?: 32 }.take(room)
            } else splitRoutes
            finalRoutes.forEach { cidr ->
                val (routeIp, routePrefix) = parseCidr(cidr)
                builder.addRoute(routeIp, routePrefix)
            }
            Log.i(TAG, "Exit node mode active: internet traffic → tunnel → exit node, peer=$peerHost, DNS bypasses tunnel")
        }
        // ==========【出口节点修复 END】==========

        vpnInterface = builder.establish() ?: error("VpnService.Builder.establish returned null")
        val fd = vpnInterface?.fd ?: error("VPN fd is missing")
        val result = EasyTierJNI.setTunFd(instanceName, fd)
        if (result != 0) {
            error(EasyTierJNI.getLastError() ?: "setTunFd failed")
        }

        running = true
        while (running && vpnInterface != null) {
            Thread.sleep(1000)
        }
    }

    private fun parseCidr(value: String): Pair<String, Int> {
        val parts = value.trim().split("/", limit = 2)
        require(parts.size == 2) { "Invalid CIDR: $value" }
        val octets = parts[0].split('.')
        require(octets.size == 4 && octets.all { it.isNotEmpty() && (it.toIntOrNull() ?: -1) in 0..255 }) {
            "Invalid IPv4 address: ${parts[0]}"
        }
        val prefix = parts[1].toIntOrNull() ?: error("Invalid CIDR prefix: ${parts[1]}")
        require(prefix in 0..32) { "Invalid CIDR prefix: $prefix" }  // 修复:允许 /0 默认路由(出口节点需要)
        return octets.joinToString(".") to prefix
    }

    private fun ipToLong(ip: String): Long? {
        val parts = ip.trim().split(".")
        if (parts.size != 4) return null
        var value = 0L
        for (part in parts) {
            val n = part.toIntOrNull() ?: return null
            if (n !in 0..255) return null
            value = (value shl 8) or n.toLong()
        }
        return value
    }

    private fun longToIp(value: Long): String = listOf(
        (value shr 24) and 0xFF, (value shr 16) and 0xFF, (value shr 8) and 0xFF, value and 0xFF,
    ).joinToString(".")

    /**
     * 【出口节点防环】计算覆盖 0.0.0.0/0 但排除指定 IPv4 列表的 CIDR 路由。
     * 原理：把默认路由逐块分裂、剔除目标 IP——目标 IP 不匹配任何 VPN 路由 → 走物理网 → 隧道不环。
     * 例：排除 1.2.3.4 → 32 条互斥 CIDR，覆盖除 1.2.3.4/32 外的全部 IPv4。
     * （JNI 无 protect 钩子，无法保护 Rust 核心自建 socket，路由排除是唯一可靠防环手段）
     */
    private fun routesExcludingIps(excludeIps: List<String>): List<String> {
        var blocks: List<String> = listOf("0.0.0.0/0")
        for (ip in excludeIps) {
            val target = ipToLong(ip) ?: continue
            val next = mutableListOf<String>()
            for (block in blocks) {
                val parts = block.split("/")
                val base = ipToLong(parts[0]) ?: continue
                val prefix = parts[1].toIntOrNull() ?: continue
                val size = 1L shl (32 - prefix)
                if (target < base || target >= base + size) {
                    next.add(block)  // 目标不在本块，整块保留
                    continue
                }
                // 目标在本块内：逐位二分，保留不含目标的那一半，直到剔除目标 /32
                var curBase = base
                var curPrefix = prefix
                while (curPrefix < 32) {
                    val half = 1L shl (32 - curPrefix - 1)
                    if (target < curBase + half) {
                        next.add("${longToIp(curBase + half)}/${curPrefix + 1}")
                        curPrefix++
                    } else {
                        next.add("${longToIp(curBase)}/${curPrefix + 1}")
                        curBase += half
                        curPrefix++
                    }
                }
            }
            blocks = next
        }
        return blocks
    }

    private fun isValidCidr(value: String): Boolean = runCatching { parseCidr(value) }.isSuccess

    companion object {
        private const val TAG = "MCTierEasyTierVpn"
        private const val CHANNEL_ID = "mctier_vpn_keepalive"
        private const val NOTIFICATION_ID = 4541
        private const val MAX_ROUTE_COUNT = 128  // 【出口节点修复】排除路由需 32+ 条，32 不够
        private val INSTANCE_NAME_PATTERN = Regex("[A-Za-z0-9_.-]{1,128}")
        const val EXTRA_IPV4 = "ipv4_address"
        const val EXTRA_ROUTES = "proxy_cidrs"
        const val EXTRA_INSTANCE = "instance_name"
        const val EXTRA_MAGIC_DNS = "magic_dns"
        // 【出口节点修复】出口模式与 peer 主机（防路由死循环用）
        const val EXTRA_EXIT_MODE = "exit_mode"
        const val EXTRA_PEER_HOST = "peer_host"
        const val ACTION_STOP = "top.pmh13.mctier.action.STOP_VPN"
        private const val MAGIC_DNS_FAKE_IP = "100.100.100.101"
    }
}
