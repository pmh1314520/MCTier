package top.pmh13.mctier.network

import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class EasyTierConfigTest {
    private fun config(enabled: Boolean) = buildEasyTierConfig(
        instanceName = "private-mode-test",
        networkName = "MCTier-test",
        networkSecret = "test-password",
        hostname = "test-player",
        peers = listOf("tcp://127.0.0.1:11010"),
        virtualIp = "10.126.126.42/24",
        privateMode = enabled,
        enableUdpFec = enabled,
        allowUpnp = enabled,
        compressionZstd = enabled,
        acceptDns = enabled,
    )

    @Test fun privateModeIsAnExplicitBooleanInFlags() {
        for (enabled in listOf(false, true)) {
            val text = config(enabled)
            val flags = text.substringAfter("[flags]\n").substringBefore("\n[")
            assertTrue(flags.lines().contains("private_mode = $enabled"))
            assertEquals(1, text.lines().count { it.startsWith("private_mode =") })
            assertTrue(text.contains("network_name = \"MCTier-test\""))
            assertTrue(text.contains("network_secret = \"test-password\""))
        }
    }

    @Test fun tomlStringsEscapeSpecialCharactersWithoutChangingTableLayout() {
        val config = buildEasyTierConfig("test", "大厅", "a\nb\r\t\"\\", "name", emptyList(), "10.126.126.9/24")
        assertTrue(config.lines().contains("network_secret = \"a\\u000ab\\u000d\\u0009\\\"\\\\\""))
        assertTrue(config.lines().contains("network_name = \"大厅\""))
    }

    @Test fun flagsAndRoutesMatchThePinnedKernel() {
        assertTrue(config(false).contains("disable_upnp = true"))
        assertTrue(config(false).contains("enable_udp_fec = false"))
        assertTrue(config(true).contains("enable_udp_fec = true"))
        assertTrue(config(true).contains("disable_upnp = false"))
        assertTrue(config(true).contains("data_compress_algo = \"Zstd\""))
        val json = """{"map":{"a":{"routes":[]},"ab":{"running":true,
            "my_node_info":{"virtual_ipv4":{"address":{"addr":176061953},"network_length":24}},
            "routes":[{"cost":1},{"cost":2,"path_latency":37,"ipv4_addr":{"address":{"addr":176061954}}},
            {"cost":1,"ipv4_addr":{"address":{"addr":2130706433}}}]}}}"""
        val snapshot = EasyTierSnapshot.parse(json, "ab")!!
        assertEquals("10.126.126.1/24", snapshot.localIp())
        assertEquals(mapOf("10.126.126.2" to PeerRoute("relay", 37)), snapshot.routes())
        assertNull(EasyTierSnapshot.parse(json, "a"))
        assertNull(EasyTierSnapshot.parse(json.replace("true", "false"), "ab"))
        assertNull(EasyTierSnapshot.parse(json, "missing"))
        assertNull(EasyTierSnapshot.parse("{", "ab"))
    }

    @Test fun parsesNativeProtobufSnapshot() {
        // Serialized with EasyTier 2.7.2's own NetworkInstanceRunningInfoMap and serde_json.
        val json = """{"map":{"ab":{"my_node_info":{"virtual_ipv4":{"address":{"addr":176061953},"network_length":24}},"routes":[{"ipv4_addr":{"address":{"addr":176061954},"network_length":24},"cost":2,"path_latency":37}],"running":true}}}"""
        val snapshot = EasyTierSnapshot.parse(json, "ab")!!
        assertEquals("10.126.126.1/24", snapshot.localIp())
        assertEquals(PeerRoute("relay", 37), snapshot.routes()["10.126.126.2"])
    }

    @Test fun privateModeConfigurationsPassNativeParser() {
        // Optional on hosts without the desktop binary; set this in cross-platform checks.
        val core = System.getenv("MCTIER_EASYTIER_CORE")
        assumeTrue("Set MCTIER_EASYTIER_CORE to validate with EasyTier", !core.isNullOrBlank())
        assertTrue(File(core!!).isFile)
        for (enabled in listOf(false, true)) {
            val file = File.createTempFile("mctier-private-mode-", ".toml")
            try {
                file.writeText(config(enabled))
                val process = ProcessBuilder(core, "--check-config", "--config-file", file.absolutePath)
                    .redirectErrorStream(true).start()
                try {
                    assertTrue("EasyTier validation timed out", process.waitFor(15, TimeUnit.SECONDS))
                    val output = process.inputStream.bufferedReader().readText()
                    assertEquals("privateMode=$enabled: $output", 0, process.exitValue())
                } finally {
                    if (process.isAlive) process.destroyForcibly()
                }
            } finally {
                file.delete()
            }
        }
    }
}
