package app.nora.client

import org.json.JSONArray
import org.json.JSONObject

internal data class ConfigField(
    val fa: String,
    val en: String,
    val path: List<String>,
    val options: List<String> = emptyList(),
    val kind: Kind = Kind.TEXT,
    val fallback: String = ""
) {
    enum class Kind { TEXT, PORT, INTEGER, NUMBER, LIST, BOOLEAN }

    fun read(root: JSONObject): String {
        var node: Any? = root
        for (key in path) {
            node = when (val current = node) {
                is JSONObject -> current.opt(key)
                is JSONArray -> current.opt(key.toInt())
                else -> null
            }
        }
        return when (val current = node) {
            null, JSONObject.NULL -> fallback
            is JSONArray -> (0 until current.length()).joinToString(",") { current.optString(it) }
            else -> current.toString()
        }
    }

    fun write(root: JSONObject, value: String) {
        val parsed: Any = when (kind) {
            Kind.TEXT -> value
            Kind.BOOLEAN -> value == "true"
            Kind.LIST -> JSONArray(value.split(',').map(String::trim).filter(String::isNotEmpty))
            Kind.NUMBER -> value.toLongOrNull() ?: value.toDoubleOrNull()?.takeIf(Double::isFinite)
                ?: throw IllegalArgumentException("Invalid number")
            Kind.INTEGER, Kind.PORT -> {
                val digits = value.map { it.digitToIntOrNull()?.digitToChar() ?: it }.joinToString("")
                val number = digits.toIntOrNull()
                require(number != null && number in (if (kind == Kind.PORT) 1 else 0)..65535)
                number
            }
        }
        var node: Any = root
        for ((index, key) in path.withIndex()) {
            val existing = when (val current = node) {
                is JSONObject -> current.opt(key)
                is JSONArray -> current.opt(key.toInt())
                else -> null
            }
            if (index < path.lastIndex && (existing is JSONObject || existing is JSONArray)) {
                node = existing
                continue
            }
            val next = when {
                index == path.lastIndex -> parsed
                path[index + 1].toIntOrNull() != null -> JSONArray()
                else -> JSONObject()
            }
            when (val current = node) {
                is JSONObject -> current.put(key, next)
                is JSONArray -> current.put(key.toInt(), next)
            }
            node = next
        }
    }
}

internal class ConfigForm(private val profile: ServerProfile) {
    private val json = JSONObject(profile.outboundJson)
    val protocol: String = json.optString("protocol", "Xray").lowercase()
    private val settings = json.optJSONObject("settings")
    private val stream = json.optJSONObject("streamSettings")
    private val endpoint = when {
        settings?.optJSONArray("vnext")?.optJSONObject(0) != null -> "settings.vnext.0"
        settings?.optJSONArray("servers")?.optJSONObject(0) != null -> "settings.servers.0"
        else -> "settings"
    }
    private val credentials = if (endpoint != "settings" &&
        settings?.optJSONArray(endpoint.split('.')[1])?.optJSONObject(0)?.optJSONArray("users") != null
    ) "$endpoint.users.0" else endpoint
    val name = ConfigField("نام کانفیگ", "Remarks", listOf("tag"))
    val network = ConfigField("شبکه", "Network", listOf("streamSettings", "network"),
        listOf("raw", "tcp", "ws", "grpc", "xhttp", "httpupgrade", "kcp", "http"), fallback = "raw")
    val security = ConfigField("امنیت انتقال", "Transport security", listOf("streamSettings", "security"),
        listOf("none", "tls", "reality"), fallback = "none")

    fun fields(networkValue: String, securityValue: String): List<ConfigField> = buildList {
        fun field(path: String, fa: String, en: String, options: List<String> = emptyList(),
                  kind: ConfigField.Kind = ConfigField.Kind.TEXT, fallback: String = "") {
            add(ConfigField(fa, en, path.split('.'), options, kind, fallback))
        }
        add(name)
        val native = json.optJSONObject("native")
        if (native != null) {
            val core = ProfileCore.forOutbound(json)
            if (core.isDnsTcp) {
                field("native.domain", "دامنهٔ تونل", "Tunnel domain")
                field("native.resolver", "آدرس DNS", "DNS resolver")
                if (core == ProfileCore.DNSTT) {
                    field("native.pubkey", "کلید عمومی", "Public key")
                } else if (core == ProfileCore.MASTERDNS) {
                    field("native.encryption_key", "کلید تونل", "Tunnel key")
                    field("native.encryption_method", "روش رمزنگاری", "Encryption method",
                        listOf("2", "3", "4", "5"), ConfigField.Kind.INTEGER, "5")
                    return@buildList
                } else {
                    field("native.congestion_control", "کنترل ازدحام", "Congestion control", fallback = "dcubic")
                    field("native.keep_alive_interval", "بازهٔ زنده‌نگه‌داشتن", "Keep-alive interval",
                        kind = ConfigField.Kind.INTEGER, fallback = "400")
                    field("native.gso", "‏GSO", "GSO", listOf("false", "true"), ConfigField.Kind.BOOLEAN, "false")
                }
                field("native.username", "نام کاربری SOCKS", "SOCKS username")
                field("native.password", "رمز عبور SOCKS", "SOCKS password")
                return@buildList
            }
            val portName = if (core == ProfileCore.MIHOMO) "port" else "server_port"
            field("native.server", "آدرس سرور", "Address")
            field("native." + portName, "پورت", "Port", kind = ConfigField.Kind.PORT)
            for (key in native.keys().asSequence().sorted()) {
                if (key in setOf("server", portName, "tag", "name", "type")) continue
                val item = native.opt(key)
                if (item is JSONObject || item is JSONArray || item == JSONObject.NULL) continue
                when (item) {
                    is Boolean -> field("native." + key, key, key, listOf("false", "true"), ConfigField.Kind.BOOLEAN)
                    is Number -> field("native." + key, key, key, kind = ConfigField.Kind.NUMBER)
                    is String -> field("native." + key, key, key)
                }
            }
            return@buildList
        }
        if (protocol !in setOf("vless", "vmess", "trojan", "shadowsocks", "socks", "http", "hysteria")) return@buildList
        field("$endpoint.address", "آدرس سرور", "Address")
        field("$endpoint.port", "پورت", "Port", kind = ConfigField.Kind.PORT)
        when (protocol) {
            "vless", "vmess" -> {
                field("$credentials.id", "شناسه", "ID")
                if (protocol == "vless") {
                    field("$credentials.encryption", "رمزنگاری", "Encryption", fallback = "none")
                    field("$credentials.flow", "فلو", "Flow", listOf("", "xtls-rprx-vision", "xtls-rprx-vision-udp443"))
                } else {
                    field("$credentials.security", "رمزنگاری", "Cipher",
                        listOf("auto", "aes-128-gcm", "chacha20-poly1305", "none", "zero"), fallback = "auto")
                    if (credentials.endsWith(".0")) {
                        field("$credentials.alterId", "شناسهٔ جایگزین", "Alter ID", kind = ConfigField.Kind.INTEGER, fallback = "0")
                    }
                }
            }
            "shadowsocks", "trojan" -> {
                if (protocol == "shadowsocks") field("$credentials.method", "روش رمزنگاری", "Method")
                field("$credentials.password", "رمز عبور", "Password")
            }
            "socks", "http" -> {
                field("$credentials.user", "نام کاربری", "Username")
                field("$credentials.pass", "رمز عبور", "Password")
            }
            "hysteria" -> field("streamSettings.hysteriaSettings.auth", "رمز عبور", "Password")
        }
        if (protocol != "hysteria") add(network)
        when (networkValue) {
            "raw", "tcp" -> {
                val key = if (stream?.has("tcpSettings") == true && !stream.has("rawSettings")) "tcpSettings" else "rawSettings"
                val header = "streamSettings.$key.header"
                field("$header.type", "نوع هدر", "Header type", listOf("none", "http"), fallback = "none")
                field("$header.request.headers.Host", "میزبان HTTP", "HTTP host", kind = ConfigField.Kind.LIST)
                field("$header.request.path", "مسیر", "Path", kind = ConfigField.Kind.LIST)
            }
            "ws", "httpupgrade", "http", "xhttp", "splithttp" -> {
                val key = if (networkValue == "xhttp" && stream?.has("splithttpSettings") == true &&
                    !stream.has("xhttpSettings")) "splithttpSettings" else networkValue + "Settings"
                val legacyHost = networkValue == "ws" && stream?.optJSONObject(key)?.let {
                    !it.has("host") && it.optJSONObject("headers")?.has("Host") == true
                } == true
                val hostKey = if (legacyHost) "headers.Host" else "host"
                field("streamSettings.$key.$hostKey", "میزبان HTTP", "HTTP host",
                    kind = if (networkValue == "http") ConfigField.Kind.LIST else ConfigField.Kind.TEXT)
                field("streamSettings.$key.path", "مسیر", "Path")
                if (networkValue == "xhttp" || networkValue == "splithttp") {
                    field("streamSettings.$key.mode", "حالت انتقال", "Transport mode",
                        listOf("auto", "packet-up", "stream-up", "stream-one"), fallback = "auto")
                }
            }
            "grpc" -> {
                field("streamSettings.grpcSettings.serviceName", "نام سرویس", "Service name")
                field("streamSettings.grpcSettings.authority", "مرجع", "Authority")
                field("streamSettings.grpcSettings.multiMode", "حالت چندگانه", "Multi mode",
                    listOf("false", "true"), ConfigField.Kind.BOOLEAN, "false")
            }
        }
        if (protocol != "hysteria") add(security)
        if (securityValue == "tls" || securityValue == "reality") {
            val prefix = "streamSettings." + securityValue + "Settings"
            field("$prefix.serverName", "نام سرور SNI", "Server name (SNI)")
            field("$prefix.fingerprint", "اثر انگشت TLS", "TLS fingerprint")
            if (securityValue == "tls") {
                field("$prefix.alpn", "‏ALPN (با کاما)", "ALPN (comma-separated)", kind = ConfigField.Kind.LIST)
            } else {
                val reality = stream?.optJSONObject("realitySettings")
                val key = if (reality?.has("publicKey") == true && !reality.has("password")) "publicKey" else "password"
                field("$prefix.$key", "کلید عمومی", "Public key")
                field("$prefix.shortId", "شناسهٔ کوتاه", "Short ID")
                field("$prefix.spiderX", "مسیر SpiderX", "SpiderX")
            }
        }
    }

    fun initial(field: ConfigField): String = if (field == name) profile.name else field.read(json)

    fun save(values: Map<ConfigField, String>): ServerProfile {
        val nameValue = (values[name] ?: profile.name).trim()
        require(nameValue.isNotBlank())
        val networkValue = values[network] ?: initial(network)
        val securityValue = values[security] ?: initial(security)
        val output = JSONObject(profile.outboundJson)
        for (field in fields(networkValue, securityValue)) {
            val value = values[field]?.trim() ?: continue
            if (field == name || value == initial(field).trim()) continue
            when (field.path.last()) {
                "address", "server" -> require(value.isNotBlank() && "://" !in value && value.none(Char::isWhitespace))
                "id" -> require(value.isNotBlank())
            }
            field.write(output, value)
        }
        val core = ProfileCore.forOutbound(output)
        if (core.isDnsTcp) {
            ProfileFormats.validateDnsTunnel(output.getJSONObject("native"), core)
        } else if (profile.name.isEmpty()) {
            val candidate = output.optJSONObject("native") ?: output.getJSONObject("settings")
            val address = candidate.optString(if (core == ProfileCore.XRAY) "address" else "server")
            require(address.isNotBlank() && address.none(Char::isWhitespace) && "://" !in address)
            if (protocol in setOf("vless", "vmess", "tuic")) {
                require(candidate.optString(if (core == ProfileCore.XRAY) "id" else "uuid").isNotBlank())
            }
            if (protocol in setOf("trojan", "ss", "shadowsocks", "hysteria2", "tuic")) {
                require(candidate.optString("password").isNotBlank())
            }
        }
        val outputText = if (output.toString() == json.toString()) profile.outboundJson else output.toString()
        return profile.copy(name = nameValue, outboundJson = outputText)
    }
}
