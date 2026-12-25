package com.jestk.browser.proxy

import com.google.common.truth.Truth.assertThat
import com.jestk.browser.engine.core.BrowserProxyScheme
import org.junit.Test
import java.io.File
import java.util.Base64

class ProxyDohWireGuardTest {

    private fun sampleKey(seed: Byte): String =
        Base64.getEncoder().encodeToString(ByteArray(32) { seed })

    @Test
    fun proxyAndBypassPolicy_handlesOrbotAndLocalOrSuffixRules() {
        val orbot = NetworkPrivacyProfile.ORBOT_DEFAULT
        assertThat(orbot.isProxyActive()).isTrue()
        assertThat(orbot.proxy!!.scheme).isEqualTo(BrowserProxyScheme.SOCKS5)
        assertThat(orbot.proxy.host).isEqualTo("127.0.0.1")
        assertThat(orbot.proxy.port).isEqualTo(9050)
        assertThat(orbot.shouldBlockDirectConnection(proxyHealthy = false)).isTrue()
        assertThat(orbot.shouldBlockDirectConnection(proxyHealthy = true)).isFalse()

        val bypass = listOf("localhost", "127.0.0.1", ".local", "*.bank.in")
        assertThat(ProxyBypassPolicy.shouldBypass("http://localhost:8080/api", bypass)).isTrue()
        assertThat(ProxyBypassPolicy.shouldBypass("https://printer.local/status", bypass)).isTrue()
        assertThat(ProxyBypassPolicy.shouldBypass("https://net.bank.in/login", bypass)).isTrue()
        assertThat(ProxyBypassPolicy.shouldBypass("https://example.com", bypass)).isFalse()
    }

    @Test
    fun dohPresets_resolveHttpsOnlyAndRejectPlainHttp() {
        assertThat(DohPreset.SYSTEM_DEFAULT.resolveUrl(null)).isNull()
        assertThat(DohPreset.CLOUDFLARE.resolveUrl(null)).startsWith("https://")
        assertThat(DohPreset.QUAD9.resolveUrl(null)).startsWith("https://")
        assertThat(DohPreset.ADGUARD.resolveUrl(null)).startsWith("https://")
        assertThat(DohPreset.CUSTOM.resolveUrl("https://dns.example.org/dns-query"))
            .isEqualTo("https://dns.example.org/dns-query")
        assertThat(DohPreset.CUSTOM.resolveUrl("http://insecure.example.org/dns-query")).isNull()
        assertThat(DohValidator.isValidHttpsDohUrl("not-a-url")).isFalse()
    }

    @Test
    fun wireGuardParser_parsesValidConfigAndRedactsSecretsInToString() {
        val priv = sampleKey(1)
        val pub = sampleKey(2)
        val psk = sampleKey(3)
        val conf = """
            # User-owned config (₹0)
            [Interface]
            PrivateKey = $priv
            Address = 10.0.0.2/32, fd00::2/128
            DNS = 1.1.1.1, 9.9.9.9
            MTU = 1420

            [Peer]
            PublicKey = $pub
            PresharedKey = $psk
            Endpoint = vpn.example.org:51820
            AllowedIPs = 0.0.0.0/0, ::/0
            PersistentKeepalive = 25
        """.trimIndent()

        val parsed = WireGuardConfigParser.parse(conf).getOrThrow()
        assertThat(parsed.privateKey).isEqualTo(priv)
        assertThat(parsed.addresses).containsExactly("10.0.0.2/32", "fd00::2/128")
        assertThat(parsed.dnsServers).containsExactly("1.1.1.1", "9.9.9.9")
        assertThat(parsed.mtu).isEqualTo(1420)
        assertThat(parsed.peers).hasSize(1)
        assertThat(parsed.peers[0].endpointHost).isEqualTo("vpn.example.org")
        assertThat(parsed.peers[0].endpointPort).isEqualTo(51820)
        assertThat(parsed.peers[0].persistentKeepaliveSec).isEqualTo(25)

        val safeText = parsed.toString()
        assertThat(safeText).doesNotContain(priv)
        assertThat(safeText).doesNotContain(psk)
        assertThat(safeText).contains("[REDACTED]")
    }

    @Test
    fun wireGuardParser_rejectsInvalidKeysPortsAndMissingPeer() {
        val badKey = """
            [Interface]
            PrivateKey = not-base64
            Address = 10.0.0.2/32
            [Peer]
            PublicKey = ${sampleKey(2)}
            Endpoint = host:51820
            AllowedIPs = 0.0.0.0/0
        """.trimIndent()
        assertThat(WireGuardConfigParser.parse(badKey).isFailure).isTrue()

        val badPort = """
            [Interface]
            PrivateKey = ${sampleKey(1)}
            Address = 10.0.0.2/32
            [Peer]
            PublicKey = ${sampleKey(2)}
            Endpoint = host:99999
            AllowedIPs = 0.0.0.0/0
        """.trimIndent()
        assertThat(WireGuardConfigParser.parse(badPort).isFailure).isTrue()

        val noPeer = """
            [Interface]
            PrivateKey = ${sampleKey(1)}
            Address = 10.0.0.2/32
        """.trimIndent()
        assertThat(WireGuardConfigParser.parse(noPeer).isFailure).isTrue()
    }

    @Test
    fun proxyPackage_containsZeroAndroidImportsForWindowsReuse() {
        val files = listOf(
            File("src/main/kotlin/com/jestk/browser/proxy/ProxyAndDohConfig.kt"),
            File("src/main/kotlin/com/jestk/browser/proxy/WireGuardConfig.kt"),
        )
        for (file in files) {
            assertThat(file.exists()).isTrue()
            assertThat(file.readText()).doesNotContain("import android.")
        }
    }
}
