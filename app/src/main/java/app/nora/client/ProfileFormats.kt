package app.nora.client

import org.json.JSONArray
import org.json.JSONObject
import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.Yaml
import org.yaml.snakeyaml.constructor.SafeConstructor
import java.net.URI
import java.net.URLDecoder
import java.util.UUID

internal enum class ProfileCore(val id: String, val label: String, val binary: String?) {
    XRAY("xray", "Xray", null),
    SING_BOX("sing-box", "sing-box", "libnora_sing_box.so"),
    HIDDIFY("hiddify", "Hiddify", "libhiddifycore.so"),
    MIHOMO("mihomo", "Mihomo", "libnora_mihomo.so"),
    DNSTT("dnstt", "DNSTT", "libnora_dnstt.so"),
    SLIPSTREAM("slipstream", "Slipstream", "libnora_slipstream.so"),
    MASTERDNS("masterdns", "MasterDNS", "libnora_masterdns.so");

    val isDnsTcp: Boolean get() = this == DNSTT || this == SLIPSTREAM || this == MASTERDNS

    companion object {
        fun fromId(id: String): ProfileCore? = entries.firstOrNull { it.id == id }
        fun forOutbound(outbound: JSONObject): ProfileCore = fromId(outbound.optString("noraCore")) ?: XRAY
    }
}

internal object ProfileFormats {
    private val xrayProxyTypes = setOf("vless", "vmess", "trojan", "shadowsocks", "socks", "http", "hysteria")
    private val singBoxProxyTypes = setOf(
        "vless", "vmess", "trojan", "shadowsocks", "socks", "http", "hysteria", "hysteria2",
        "tuic", "ssh", "anytls", "naive", "shadowtls"
    )
    private val hiddifyProxyTypes = singBoxProxyTypes + setOf("openconnect", "shadowquic")
    private val mihomoProxyTypes = setOf(
        "vless", "vmess", "trojan", "ss", "ssr", "socks5", "http", "hysteria", "hysteria2", "tuic",
        "wireguard", "ssh", "anytls", "shadowtls", "snell", "masque", "mieru", "trusttunnel"
    )

    fun readNative(content: String): List<ServerProfile>? {
        val text = content.trim()
        if (ProfileCore.entries.any { it.isDnsTcp && text.startsWith(it.id + "://", true) }) {
            return text.lineSequence().filter(String::isNotBlank).map(::dnsTunnelLink).toList()
        }
        val root = when {
            text.startsWith("{") -> JSONObject(text)
            text.startsWith("[") -> JSONObject().put("proxies", JSONArray(text))
            !text.lineSequence().first().contains("://") -> {
                val settings = LoaderOptions().apply {
                    isAllowDuplicateKeys = false
                    maxAliasesForCollections = 12
                    nestingDepthLimit = 40
                    codePointLimit = 2 * 1024 * 1024
                }
                val map = Yaml(SafeConstructor(settings)).load<Any?>(text) ?: return null
                when (val converted = yamlValue(map, 0, intArrayOf(0))) {
                    is JSONObject -> converted
                    is JSONArray -> JSONObject().put("proxies", converted)
                    else -> return null
                }
            }
            else -> return null
        }
        val proxies = root.optJSONArray("proxies")
        val outbounds = root.optJSONArray("outbounds")
        val core: ProfileCore
        val configs = when {
            ProfileCore.fromId(root.optString("type"))?.isDnsTcp == true && root.has("domain") -> {
                core = requireNotNull(ProfileCore.fromId(root.getString("type")))
                JSONArray().put(root)
            }
            root.optJSONArray("dnstt") != null -> {
                core = ProfileCore.DNSTT
                root.getJSONArray("dnstt")
            }
            proxies != null -> {
                core = ProfileCore.MIHOMO
                proxies
            }
            outbounds != null && (0 until outbounds.length()).any { outbounds.optJSONObject(it)?.has("type") == true } -> {
                core = if (root.optString("noraCore") == ProfileCore.HIDDIFY.id ||
                    (0 until outbounds.length()).any {
                        val type = outbounds.optJSONObject(it)?.optString("type").orEmpty()
                        type in hiddifyProxyTypes && type !in singBoxProxyTypes
                    }
                ) ProfileCore.HIDDIFY else ProfileCore.SING_BOX
                outbounds
            }
            root.has("type") && (root.has("server_port") || root.has("tag")) -> {
                core = if (root.optString("type") in hiddifyProxyTypes &&
                    root.optString("type") !in singBoxProxyTypes
                ) ProfileCore.HIDDIFY else ProfileCore.SING_BOX
                JSONArray().put(root)
            }
            root.has("type") && (root.has("server") || root.has("name")) -> {
                core = ProfileCore.MIHOMO
                JSONArray().put(root)
            }
            else -> return null
        }
        val allowed = when (core) {
            ProfileCore.MIHOMO -> mihomoProxyTypes
            ProfileCore.HIDDIFY -> hiddifyProxyTypes
            ProfileCore.DNSTT, ProfileCore.SLIPSTREAM, ProfileCore.MASTERDNS -> setOf(core.id)
            else -> singBoxProxyTypes
        }
        return (0 until configs.length()).mapNotNull { index ->
            val entry = configs.optJSONObject(index) ?: return@mapNotNull null
            if (entry.optString("type") !in allowed ||
                entry.optString("dialer-proxy").isNotBlank() || entry.optString("detour").isNotBlank()
            ) return@mapNotNull null
            val name = entry.optString(if (core == ProfileCore.MIHOMO) "name" else "tag")
                .ifBlank { entry.optString("server").ifBlank { entry.optString("type") } }
            if (core.isDnsTcp) validateDnsTunnel(entry, core)
            ServerProfile(UUID.randomUUID().toString(), name, wrap(core, entry).toString())
        }
    }

    private fun yamlValue(value: Any?, depth: Int, count: IntArray): Any {
        require(depth <= 40 && ++count[0] <= 150_000) { "YAML document is too complex." }
        return when (value) {
            is Map<*, *> -> JSONObject().apply {
                for ((key, child) in value) {
                    require(key is String) { "YAML keys must be text." }
                    put(key, yamlValue(child, depth + 1, count))
                }
            }
            is List<*> -> JSONArray().apply {
                value.forEach { put(yamlValue(it, depth + 1, count)) }
            }
            is String, is Number, is Boolean -> value
            null -> JSONObject.NULL
            else -> throw IllegalArgumentException("Unsupported YAML value.")
        }
    }

    private fun dnsTunnelLink(link: String): ServerProfile {
        val uri = URI(link.trim())
        val core = ProfileCore.fromId(uri.scheme.orEmpty().lowercase())
        require(core != null && core.isDnsTcp)
        val query = uri.rawQuery.orEmpty().split('&').filter { '=' in it }.groupBy(
            { URLDecoder.decode(it.substringBefore('='), "UTF-8") },
            { URLDecoder.decode(it.substringAfter('='), "UTF-8") }
        )
        val domain = query["domain"]?.singleOrNull() ?: uri.host.orEmpty()
        val resolver = query["resolver"]?.let { values ->
            if (core == ProfileCore.MASTERDNS) values.joinToString(",") else values.singleOrNull().orEmpty()
        }.orEmpty()
        val key = query["publicKey"]?.singleOrNull() ?: query["pubkey"]?.singleOrNull().orEmpty()
        val name = uri.fragment?.takeIf(String::isNotBlank) ?: domain
        val proxy = JSONObject().put("type", core.id).put("tag", name).put("domain", domain)
            .put("resolver", resolver)
            .put("username", query["username"]?.singleOrNull().orEmpty())
            .put("password", query["password"]?.singleOrNull().orEmpty())
        if (core == ProfileCore.DNSTT) {
            proxy.put("pubkey", key)
        } else if (core == ProfileCore.MASTERDNS) {
            proxy.put("encryption_key", query["encryption_key"]?.singleOrNull().orEmpty())
            query["encryption_method"]?.singleOrNull()?.let { proxy.put("encryption_method", it.toInt()) }
        } else {
            query["congestion_control"]?.singleOrNull()?.let { proxy.put("congestion_control", it) }
            query["keep_alive_interval"]?.singleOrNull()?.let { proxy.put("keep_alive_interval", it.toInt()) }
            query["gso"]?.singleOrNull()?.let { proxy.put("gso", it.toBooleanStrict()) }
        }
        validateDnsTunnel(proxy, core)
        return ServerProfile(UUID.randomUUID().toString(), name, wrap(core, proxy).toString())
    }

    fun validateDnsTunnel(proxy: JSONObject, core: ProfileCore) {
        val resolver = proxy.optString("resolver")
        val domain = proxy.optString("domain")
        val key = proxy.optString("pubkey")
        require(
            resolver.isNotBlank() && resolver != "auto" && resolver.none(Char::isWhitespace) &&
                domain.contains('.') && domain.none { it.isWhitespace() || it in "/:@;" } &&
                (core != ProfileCore.DNSTT || (key.length == 64 && key.all { it in "0123456789abcdefABCDEF" }))
        ) {
            profileLabel("دامنه، یک resolver و کلید عمومی لازم برای DNSTT را بررسی کن.",
                "Check the domain, resolver and, for DNSTT, the public key.")
        }
        if (core == ProfileCore.SLIPSTREAM) {
            require(!resolver.contains("://") && proxy.optInt("keep_alive_interval", 400) in 1..65535)
        }
        if (core == ProfileCore.MASTERDNS) {
            require(!resolver.contains("://") && '/' !in resolver && ';' !in resolver &&
                proxy.optInt("encryption_method", 5) in 2..5 && proxy.optString("encryption_key").isNotBlank()
            ) {
                profileLabel("آدرس DNS و کلید و روش رمزنگاری MasterDNS را بررسی کن.",
                    "Check the MasterDNS resolver, encryption key, and method.")
            }
        }
    }

    fun manualProtocols(core: ProfileCore): List<String> = when (core) {
        ProfileCore.XRAY -> listOf("vless", "vmess", "trojan", "shadowsocks", "socks", "http")
        ProfileCore.SING_BOX, ProfileCore.HIDDIFY -> listOf("vless", "vmess", "trojan", "shadowsocks", "socks", "http", "hysteria2", "tuic")
        ProfileCore.MIHOMO -> listOf("vless", "vmess", "trojan", "ss", "socks5", "http", "hysteria2", "tuic")
        else -> listOf(core.id)
    }

    fun draft(core: ProfileCore, protocol: String): ServerProfile {
        require(protocol in manualProtocols(core))
        val outbound = when {
            core.isDnsTcp -> wrap(core, JSONObject().put("type", core.id))
            core == ProfileCore.XRAY -> JSONObject().put("protocol", protocol)
                .put("settings", JSONObject().put("address", "").put("port", 443))
            else -> {
                val entry = JSONObject().put("type", protocol).put("server", "")
                    .put(if (core == ProfileCore.MIHOMO) "port" else "server_port", 443)
                if (protocol in setOf("vless", "vmess", "tuic")) entry.put("uuid", "")
                if (protocol in setOf("trojan", "ss", "shadowsocks", "hysteria2", "tuic", "socks", "socks5", "http")) {
                    entry.put("password", "")
                }
                if (protocol in setOf("socks", "socks5", "http")) entry.put("username", "")
                if (protocol == "ss") entry.put("cipher", "aes-128-gcm")
                if (protocol == "shadowsocks") entry.put("method", "aes-128-gcm")
                if (protocol in setOf("vless", "vmess")) {
                    if (core == ProfileCore.MIHOMO) entry.put("tls", false).put("network", "tcp").put("servername", "")
                    else entry.put("tls", JSONObject().put("enabled", false).put("server_name", ""))
                }
                if (protocol == "vmess") {
                    if (core == ProfileCore.MIHOMO) entry.put("cipher", "auto").put("alterId", 0)
                    else entry.put("security", "auto")
                }
                wrap(core, entry)
            }
        }
        return ServerProfile(UUID.randomUUID().toString(), "", outbound.toString())
    }

    fun wrap(core: ProfileCore, entry: JSONObject): JSONObject =
        JSONObject().put("noraCore", core.id).put("protocol", entry.optString("type")).put("native", entry)

    fun nativeDocument(profile: ServerProfile): String? {
        val wrapper = JSONObject(profile.outboundJson)
        val core = ProfileCore.forOutbound(wrapper)
        val proxy = wrapper.optJSONObject("native") ?: return null
        val copy = JSONObject(proxy.toString()).put(if (core == ProfileCore.MIHOMO) "name" else "tag", profile.name)
        if (core.isDnsTcp) return copy.toString()
        val key = if (core == ProfileCore.MIHOMO) "proxies" else "outbounds"
        return JSONObject().put(key, JSONArray().put(copy)).toString()
    }

    fun convert(profile: ServerProfile, target: ProfileCore): ServerProfile? {
        val original = JSONObject(profile.outboundJson)
        val from = ProfileCore.forOutbound(original)
        if (target == from) return profile
        if (target == ProfileCore.HIDDIFY && from == ProfileCore.SING_BOX) {
            val proxy = original.getJSONObject("native")
            if (proxy.optString("type") !in hiddifyProxyTypes) return null
            return profile.copy(outboundJson = wrap(target, proxy).toString())
        }
        val canonical = when (from) {
            ProfileCore.XRAY -> readXray(original)
            ProfileCore.MIHOMO -> readMihomo(original.getJSONObject("native"))
            ProfileCore.SING_BOX, ProfileCore.HIDDIFY -> readSingBox(original.getJSONObject("native"))
            ProfileCore.DNSTT, ProfileCore.SLIPSTREAM, ProfileCore.MASTERDNS -> null
        } ?: return null
        val converted = canonical.toOutbound(target, profile.name) ?: return null
        return profile.copy(outboundJson = converted.toString())
    }

    private data class SharedProxy(
        val protocol: String, val server: String, val port: Int, val username: String, val password: String,
        val cipher: String, val tls: Boolean, val sni: String, val flow: String
    ) {
        fun toOutbound(core: ProfileCore, name: String): JSONObject? {
            if (server.isBlank() || port !in 1..65535) return null
            when (core) {
                ProfileCore.DNSTT, ProfileCore.SLIPSTREAM, ProfileCore.MASTERDNS -> return null
                ProfileCore.XRAY -> {
                    if (protocol !in xrayProxyTypes || protocol == "hysteria") return null
                    val settings = JSONObject().put("address", server).put("port", port)
                    when (protocol) {
                        "vless", "vmess" -> {
                            settings.put("id", username)
                            if (protocol == "vless") settings.put("encryption", "none").putIf("flow", flow)
                            else settings.put("security", cipher.ifBlank { "auto" })
                        }
                        "shadowsocks" -> settings.put("method", cipher).put("password", password)
                        "trojan" -> settings.put("password", password)
                        "socks", "http" -> settings.putIf("user", username).putIf("pass", password)
                    }
                    val stream = JSONObject().put("network", "raw")
                    if (tls) stream.put("security", "tls").put("tlsSettings", JSONObject().putIf("serverName", sni))
                    return JSONObject().put("protocol", protocol).put("tag", name)
                        .put("settings", settings).put("streamSettings", stream)
                }
                ProfileCore.SING_BOX, ProfileCore.HIDDIFY -> {
                    val outbound = JSONObject().put("type", protocol).put("tag", name)
                        .put("server", server).put("server_port", port)
                    when (protocol) {
                        "vless", "vmess" -> {
                            outbound.put("uuid", username)
                            if (protocol == "vless") outbound.putIf("flow", flow)
                            else outbound.put("security", cipher.ifBlank { "auto" })
                        }
                        "shadowsocks" -> outbound.put("method", cipher).put("password", password)
                        "trojan" -> outbound.put("password", password)
                        "socks", "http" -> outbound.putIf("username", username).putIf("password", password)
                        else -> return null
                    }
                    if (tls) outbound.put("tls", JSONObject().put("enabled", true).putIf("server_name", sni))
                    return wrap(core, outbound)
                }
                ProfileCore.MIHOMO -> {
                    val type = when (protocol) {
                        "shadowsocks" -> "ss"
                        "socks" -> "socks5"
                        else -> protocol
                    }
                    val proxy = JSONObject().put("type", type).put("name", name).put("server", server).put("port", port)
                    when (protocol) {
                        "vless", "vmess" -> {
                            proxy.put("uuid", username).put("network", "tcp").put("tls", tls).putIf("servername", sni)
                            if (protocol == "vmess") proxy.put("alterId", 0).put("cipher", cipher.ifBlank { "auto" })
                            else proxy.putIf("flow", flow)
                        }
                        "shadowsocks" -> {
                            if (tls) return null
                            proxy.put("cipher", cipher).put("password", password)
                        }
                        "trojan" -> {
                            if (!tls) return null
                            proxy.put("password", password).putIf("sni", sni)
                        }
                        "socks", "http" -> proxy.putIf("username", username).putIf("password", password)
                            .put("tls", tls).putIf("sni", sni)
                        else -> return null
                    }
                    return wrap(core, proxy)
                }
            }
        }
    }

    private fun readXray(source: JSONObject): SharedProxy? {
        if (!source.only("protocol", "settings", "streamSettings", "tag")) return null
        val root = source.optJSONObject("settings") ?: return null
        val protocol = source.optString("protocol")
        val stream = source.optJSONObject("streamSettings") ?: JSONObject()
        val tls = stream.optJSONObject("tlsSettings") ?: JSONObject()
        val raw = stream.optJSONObject("rawSettings") ?: stream.optJSONObject("tcpSettings")
        if (!stream.only("network", "security", "tlsSettings", "rawSettings", "tcpSettings") ||
            stream.optString("network", "tcp") !in setOf("tcp", "raw") ||
            stream.optString("security", "none") !in setOf("", "none", "tls") ||
            !tls.only("serverName") ||
            (raw != null && (!raw.only("header") || raw.optJSONObject("header")?.optString("type", "none") !in setOf(null, "none")))) {
            return null
        }
        val list = root.optJSONArray("vnext") ?: root.optJSONArray("servers")
        if (list != null && list.length() != 1) return null
        val endpoint = list?.optJSONObject(0) ?: root
        val users = endpoint.optJSONArray("users")
        if (users != null && users.length() != 1) return null
        val user = users?.optJSONObject(0) ?: endpoint
        if (!endpoint.only("address", "port", "users", "id", "alterId", "security", "encryption", "flow", "user", "pass", "password", "method") ||
            !user.only("address", "port", "id", "alterId", "security", "encryption", "flow", "user", "pass", "password", "method") ||
            user.optInt("alterId") != 0 || user.optString("encryption", "none") != "none") return null
        return SharedProxy(protocol, endpoint.optString("address"), endpoint.optInt("port"),
            user.optString("id").ifBlank { user.optString("user") },
            user.optString("password").ifBlank { user.optString("pass") },
            user.optString("method").ifBlank { user.optString("security") },
            stream.optString("security") == "tls", tls.optString("serverName"), user.optString("flow"))
    }

    private fun readMihomo(proxy: JSONObject): SharedProxy? {
        if (!proxy.only("name", "type", "server", "port", "uuid", "username", "password", "cipher", "alterId",
                "network", "tls", "sni", "servername", "flow", "skip-cert-verify") ||
            proxy.optString("network", "tcp") !in setOf("tcp", "") ||
            proxy.optBoolean("skip-cert-verify") || proxy.optInt("alterId") != 0) return null
        val type = proxy.optString("type")
        val protocol = when (type) {
            "ss" -> "shadowsocks"
            "socks5" -> "socks"
            else -> type
        }
        return SharedProxy(protocol, proxy.optString("server"), proxy.optInt("port"),
            proxy.optString("uuid").ifBlank { proxy.optString("username") }, proxy.optString("password"),
            proxy.optString("cipher"), type == "trojan" || proxy.optBoolean("tls"),
            proxy.optString("servername").ifBlank { proxy.optString("sni") }, proxy.optString("flow"))
    }

    private fun readSingBox(proxy: JSONObject): SharedProxy? {
        val tls = proxy.optJSONObject("tls") ?: JSONObject()
        if (!proxy.only("type", "tag", "server", "server_port", "uuid", "username", "password",
                "security", "method", "flow", "tls") || !tls.only("enabled", "server_name")) return null
        return SharedProxy(proxy.optString("type"), proxy.optString("server"), proxy.optInt("server_port"),
            proxy.optString("uuid").ifBlank { proxy.optString("username") }, proxy.optString("password"),
            proxy.optString("method").ifBlank { proxy.optString("security") },
            tls.optBoolean("enabled"), tls.optString("server_name"), proxy.optString("flow"))
    }

    private fun JSONObject.only(vararg keys: String) = this.keys().asSequence().all { it in keys }
    private fun JSONObject.putIf(key: String, value: String): JSONObject = apply { if (value.isNotEmpty()) put(key, value) }
}
