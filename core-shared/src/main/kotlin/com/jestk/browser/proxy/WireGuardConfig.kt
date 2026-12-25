package com.jestk.browser.proxy

import kotlinx.coroutines.flow.StateFlow
import java.util.Base64

/** Lifecycle states for a user-owned WireGuard VPN tunnel (zero shady/paid servers, ₹0). */
enum class WireGuardTunnelState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    ERROR,
}

/** Split tunneling scope for the WireGuard `VpnService`. */
enum class SplitTunnelMode {
    BROWSER_ONLY,
    ALL_APPS,
}

/** Immutable WireGuard peer section parsed from a user-provided `.conf` or QR payload. */
data class WireGuardPeerConfig(
    val publicKey: String,
    val presharedKey: String? = null,
    val endpointHost: String,
    val endpointPort: Int,
    val allowedIps: List<String>,
    val persistentKeepaliveSec: Int? = null,
) {
    override fun toString(): String =
        "WireGuardPeerConfig(publicKey=$publicKey, presharedKey=${if (presharedKey != null) "[REDACTED]" else "null"}, " +
            "endpoint=$endpointHost:$endpointPort, allowedIps=$allowedIps, keepalive=$persistentKeepaliveSec)"
}

/** Immutable WireGuard tunnel config. Secrets are redacted in [toString]. */
data class WireGuardConfig(
    val privateKey: String,
    val addresses: List<String>,
    val dnsServers: List<String> = emptyList(),
    val mtu: Int? = null,
    val peers: List<WireGuardPeerConfig>,
) {
    override fun toString(): String =
        "WireGuardConfig(privateKey=[REDACTED], addresses=$addresses, dnsServers=$dnsServers, mtu=$mtu, peers=$peers)"
}

/** Pure Kotlin engine-agnostic controller implemented by Android `VpnService` (and future Windows). */
interface WireGuardTunnelController {
    val state: StateFlow<WireGuardTunnelState>
    fun connect(config: WireGuardConfig, splitTunnelMode: SplitTunnelMode = SplitTunnelMode.BROWSER_ONLY): Result<Unit>
    fun disconnect()
}

/**
 * Strict parser for standard WireGuard `.conf` / QR text files (Phase 14.2).
 * Pure Kotlin (zero `android.*` imports). Rejects missing/invalid Base64 keys, bad endpoints,
 * invalid ports, and out-of-range MTU values.
 */
object WireGuardConfigParser {
    private const val MIN_MTU = 576
    private const val MAX_MTU = 9000
    private const val WIREGUARD_KEY_BYTES = 32

    fun parse(rawConfig: String): Result<WireGuardConfig> = runCatching {
        val interfaceMap = mutableMapOf<String, String>()
        val peerMaps = mutableListOf<MutableMap<String, String>>()
        var currentSection: MutableMap<String, String>? = null

        for (rawLine in rawConfig.lineSequence()) {
            val line = rawLine.substringBefore('#').trim()
            if (line.isEmpty()) continue
            when {
                line.equals("[Interface]", ignoreCase = true) -> {
                    currentSection = interfaceMap
                }
                line.equals("[Peer]", ignoreCase = true) -> {
                    val peer = mutableMapOf<String, String>()
                    peerMaps.add(peer)
                    currentSection = peer
                }
                line.startsWith("[") && line.endsWith("]") -> {
                    throw IllegalArgumentException("Unsupported WireGuard section: $line")
                }
                else -> {
                    val section = currentSection
                        ?: throw IllegalArgumentException("Key outside section: $line")
                    val eqIdx = line.indexOf('=')
                    require(eqIdx > 0) { "Malformed config line: $line" }
                    val key = line.substring(0, eqIdx).trim().lowercase()
                    val value = line.substring(eqIdx + 1).trim()
                    section[key] = value
                }
            }
        }

        val privateKey = interfaceMap["privatekey"].orEmpty()
        require(isValidKey(privateKey)) { "Invalid or missing Interface PrivateKey" }

        val addresses = splitCsv(interfaceMap["address"])
        require(addresses.isNotEmpty() && addresses.all { it.contains('/') }) {
            "Interface Address must contain CIDR entries"
        }

        val dns = splitCsv(interfaceMap["dns"])
        val mtuRaw = interfaceMap["mtu"]
        val mtu = mtuRaw?.let {
            val parsed = it.toIntOrNull() ?: throw IllegalArgumentException("Invalid MTU: $it")
            require(parsed in MIN_MTU..MAX_MTU) { "MTU out of range ($MIN_MTU..$MAX_MTU)" }
            parsed
        }

        require(peerMaps.isNotEmpty()) { "At least one [Peer] section is required" }
        val peers = peerMaps.map { parsePeer(it) }

        WireGuardConfig(
            privateKey = privateKey,
            addresses = addresses,
            dnsServers = dns,
            mtu = mtu,
            peers = peers,
        )
    }

    private fun parsePeer(map: Map<String, String>): WireGuardPeerConfig {
        val publicKey = map["publickey"].orEmpty()
        require(isValidKey(publicKey)) { "Invalid or missing Peer PublicKey" }

        val presharedKey = map["presharedkey"]?.takeIf { it.isNotEmpty() }
        if (presharedKey != null) {
            require(isValidKey(presharedKey)) { "Invalid Peer PresharedKey" }
        }

        val endpoint = map["endpoint"].orEmpty()
        val (host, port) = parseEndpoint(endpoint)

        val allowedIps = splitCsv(map["allowedips"])
        require(allowedIps.isNotEmpty() && allowedIps.all { it.contains('/') }) {
            "Peer AllowedIPs must contain CIDR entries"
        }

        val keepalive = map["persistentkeepalive"]?.let {
            val parsed = it.toIntOrNull() ?: throw IllegalArgumentException("Invalid PersistentKeepalive")
            require(parsed in 0..65535) { "PersistentKeepalive out of range" }
            parsed
        }

        return WireGuardPeerConfig(
            publicKey = publicKey,
            presharedKey = presharedKey,
            endpointHost = host,
            endpointPort = port,
            allowedIps = allowedIps,
            persistentKeepaliveSec = keepalive,
        )
    }

    private fun parseEndpoint(endpoint: String): Pair<String, Int> {
        require(endpoint.isNotBlank()) { "Peer Endpoint is required" }
        val host: String
        val portStr: String
        if (endpoint.startsWith("[")) {
            val closeBracket = endpoint.indexOf(']')
            require(closeBracket > 1 && endpoint.getOrNull(closeBracket + 1) == ':') {
                "Invalid IPv6 Endpoint format"
            }
            host = endpoint.substring(1, closeBracket)
            portStr = endpoint.substring(closeBracket + 2)
        } else {
            val colon = endpoint.lastIndexOf(':')
            require(colon > 0) { "Endpoint must be host:port" }
            host = endpoint.substring(0, colon)
            portStr = endpoint.substring(colon + 1)
        }
        val port = portStr.toIntOrNull() ?: throw IllegalArgumentException("Invalid Endpoint port")
        require(port in 1..65535) { "Endpoint port out of range" }
        require(host.isNotBlank() && host.none { it.isWhitespace() }) { "Invalid Endpoint host" }
        return host to port
    }

    private fun splitCsv(raw: String?): List<String> =
        raw?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()

    private fun isValidKey(value: String): Boolean {
        if (value.isBlank()) return false
        return runCatching { Base64.getDecoder().decode(value).size == WIREGUARD_KEY_BYTES }.getOrDefault(false)
    }
}
