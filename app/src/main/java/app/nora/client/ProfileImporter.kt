package app.nora.client

import android.util.Base64
import libXray.LibXray
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.UUID
import javax.net.ssl.HttpsURLConnection

object ProfileImporter {
    fun parse(input: String, subscriptionIdOverride: String? = null): List<ServerProfile> {
        val source = input.trim()
        require(source.isNotEmpty()) { "یک لینک یا کانفیگ وارد کن." }

        val isSubscription = source.startsWith("https://", ignoreCase = true)
        val downloadedContent = when {
            isSubscription -> downloadSubscription(source)
            source.startsWith("http://", ignoreCase = true) ->
                throw IllegalArgumentException("لینک اشتراک باید با HTTPS شروع شود.")
            else -> source
        }

        require(downloadedContent.toByteArray(Charsets.UTF_8).size <= 2 * 1024 * 1024) {
            "حجم کانفیگ یا اشتراک بیش از حد مجاز است."
        }

        val content = normalizeSubscriptionText(downloadedContent)
        val subscriptionId = subscriptionIdOverride ?: if (isSubscription) {
            "subscription-" + UUID.nameUUIDFromBytes(source.toByteArray(Charsets.UTF_8)).toString().take(16)
        } else null
        ProfileFormats.readNative(content)?.let { profiles ->
            require(profiles.isNotEmpty()) { "در این ورودی، سرور قابل استفاده‌ای پیدا نشد." }
            return profiles.map { it.copy(subscriptionId = subscriptionId) }
        }
        val legacyVmess = mutableListOf<Pair<JSONObject, String>>()
        val shareText = content.lineSequence().mapNotNull { rawLine ->
            val line = rawLine.trim()
            if (line.startsWith("vmess://", ignoreCase = true)) {
                val parsed = parseLegacyVmess(line)
                if (parsed != null) {
                    legacyVmess += parsed
                    null
                } else rawLine
            } else rawLine
        }.joinToString("\n").trim()

        val outbounds = JSONArray()
        val legacyNames = mutableMapOf<String, String>()
        if (shareText.isNotBlank()) {
            val request = JSONObject()
                .put("apiVersion", 3)
                .put("method", "convertShareLinksToXrayJson")
                .put("payload", JSONObject().put("text", shareText))

            val response = JSONObject(LibXray.invoke(request.toString()))
            if (!response.optBoolean("success")) {
                val detail = response.optString("error").takeIf { it.isNotBlank() }
                throw IllegalArgumentException(detail ?: "کانفیگ قابل شناسایی نبود.")
            }
            val converted = response.optJSONObject("data")?.optJSONArray("outbounds")
            if (converted != null) {
                for (index in 0 until converted.length()) {
                    converted.optJSONObject(index)?.let(outbounds::put)
                }
            }
        }
        legacyVmess.forEach { (outbound, name) ->
            outbounds.put(outbound)
            legacyNames[outbound.optString("tag")] = name
        }
        require(outbounds.length() > 0) { "در این ورودی، سرور قابل استفاده‌ای پیدا نشد." }

        val fallbackName = if (!isSubscription && !source.contains('\n') && !source.startsWith("{")) readLinkName(source) else null
        val usedTags = mutableSetOf<String>()
        return buildList {
            for (index in 0 until outbounds.length()) {
                val outbound = outbounds.optJSONObject(index) ?: continue
                val tag = outbound.optString("tag").trim()
                val preferredName = legacyNames[tag]
                val uniqueTag = when {
                    tag.isBlank() -> "nora-proxy-" + (index + 1)
                    !usedTags.contains(tag) -> tag
                    else -> tag + "-" + (index + 1)
                }
                usedTags += uniqueTag
                outbound.put("tag", uniqueTag)

                val displayName = when {
                    !preferredName.isNullOrBlank() -> preferredName
                    tag.isNotBlank() && !tag.startsWith("outbound-", ignoreCase = true) -> tag
                    !fallbackName.isNullOrBlank() -> fallbackName
                    else -> "سرور " + (index + 1)
                }
                add(
                    ServerProfile(
                        id = UUID.randomUUID().toString(),
                        name = displayName,
                        outboundJson = outbound.toString(),
                        subscriptionId = subscriptionId
                    )
                )
            }
        }.ifEmpty {
            throw IllegalArgumentException("در این ورودی، سرور قابل استفاده‌ای پیدا نشد.")
        }
    }

    fun singleConfig(profile: ServerProfile): String {
        ProfileFormats.nativeDocument(profile)?.let { return it }
        val outbound = JSONObject(profile.outboundJson).put("tag", profile.name)
        val config = JSONObject().put("outbounds", JSONArray().put(outbound)).toString()
        val settings = outbound.optJSONObject("settings")
        if (settings?.has("vnext") == true || settings?.has("servers") == true) return config
        val request = JSONObject()
            .put("apiVersion", 3)
            .put("method", "convertXrayJsonToShareLinks")
            .put("payload", JSONObject().put("xrayJson", config))
        val link = runCatching {
            JSONObject(LibXray.invoke(request.toString())).optJSONObject("data")
                ?.optString("links")?.trim()
        }.getOrNull()
        if (link.isNullOrBlank() || link.contains('\n') || !link.contains("://")) return config
        val roundTrip = runCatching { JSONObject(parse(link).single().outboundJson) }.getOrNull() ?: return config
        roundTrip.remove("tag")
        outbound.remove("tag")
        return if (equivalent(outbound, roundTrip)) link else config
    }

    private fun equivalent(first: Any?, second: Any?): Boolean = when {
        first is JSONObject && second is JSONObject ->
            first.length() == second.length() && first.keys().asSequence().all { equivalent(first.opt(it), second.opt(it)) }
        first is JSONArray && second is JSONArray ->
            first.length() == second.length() && (0 until first.length()).all { equivalent(first.opt(it), second.opt(it)) }
        else -> first == second
    }

    internal fun parseForCore(input: String, subscriptionId: String, coreId: String): List<ServerProfile> {
        val core = ProfileCore.fromId(coreId) ?: ProfileCore.XRAY
        val profiles = parse(input, subscriptionId).mapNotNull { ProfileFormats.convert(it, core) }
        require(profiles.isNotEmpty()) {
            profileLabel("هیچ کانفیگ سازگار با " + core.label + " پیدا نشد.", "No profiles compatible with " + core.label + " were found.")
        }
        return profiles
    }

    fun edit(profile: ServerProfile, name: String, input: String, original: String): ServerProfile {
        val text = input.trim()
        require(name.isNotBlank() && text.isNotEmpty())
        // A rename must not round-trip the outbound through a possibly lossy share URI.
        if (text == original) return profile.copy(name = name.trim())
        require(!text.startsWith("https://", true) && !text.startsWith("http://", true))
        val requested = parse(text).single()
        val core = ProfileCore.forOutbound(JSONObject(profile.outboundJson))
        val updated = ProfileFormats.convert(requested, core)
            ?: throw IllegalArgumentException("Config does not match the selected core.")
        return profile.copy(name = name.trim(), outboundJson = updated.outboundJson)
    }

    private fun normalizeSubscriptionText(content: String): String {
        val trimmed = content.trim()
        if (trimmed.contains("://") || trimmed.startsWith("{")) return trimmed
        val decoded = decodeBase64(trimmed) ?: return trimmed
        return String(decoded, StandardCharsets.UTF_8).trim().takeIf { it.contains("://") } ?: trimmed
    }

    private fun parseLegacyVmess(link: String): Pair<JSONObject, String>? = runCatching {
        val encoded = link.substringAfter("vmess://", "")
        val data = JSONObject(String(decodeBase64(encoded) ?: return null, StandardCharsets.UTF_8))
        val address = data.optString("add").ifBlank { data.optString("address") }
        val port = data.optString("port").toIntOrNull() ?: data.optInt("port", -1)
        val id = data.optString("id").trim()
        require(address.isNotBlank() && port in 1..65535 && id.isNotBlank())

        val user = JSONObject()
            .put("id", id)
            .put("alterId", data.optString("aid", "0").toIntOrNull()?.coerceIn(0, 65535) ?: 0)
            .put("security", data.optString("scy").ifBlank { "auto" })
        val server = JSONObject()
            .put("address", address)
            .put("port", port)
            .put("users", JSONArray().put(user))
        val outbound = JSONObject()
            .put("protocol", "vmess")
            .put("settings", JSONObject().put("vnext", JSONArray().put(server)))
            .put("streamSettings", legacyVmessStreamSettings(data))
        val name = data.optString("ps").trim().ifBlank { address }
        outbound.put("tag", name)
        outbound to name
    }.getOrNull()

    private fun legacyVmessStreamSettings(data: JSONObject): JSONObject {
        val network = data.optString("net").lowercase().ifBlank { "tcp" }
        val stream = JSONObject().put("network", if (network == "tcp") "raw" else network)
        when (network) {
            "ws" -> {
                val headers = JSONObject()
                data.optString("host").takeIf { it.isNotBlank() }?.let { headers.put("Host", it) }
                stream.put("wsSettings", JSONObject().put("path", data.optString("path", "/")).put("headers", headers))
            }
            "grpc" -> stream.put(
                "grpcSettings",
                JSONObject()
                    .put("serviceName", data.optString("path"))
                    .put("multiMode", data.optString("type").equals("multi", ignoreCase = true))
            )
            "http", "h2" -> stream
                .put("network", "http")
                .put("httpSettings", JSONObject()
                    .put("path", data.optString("path", "/"))
                    .put("host", JSONArray().put(data.optString("host"))))
            "tcp" -> {
                val headerType = data.optString("type").ifBlank { "none" }
                val header = JSONObject().put("type", headerType)
                if (headerType.equals("http", ignoreCase = true)) {
                    val headers = JSONObject()
                    data.optString("host").takeIf { it.isNotBlank() }?.let { headers.put("Host", JSONArray().put(it)) }
                    val request = JSONObject()
                        .put("version", "1.1")
                        .put("method", "GET")
                        .put("path", JSONArray().put("/"))
                        .put("headers", headers)
                    header.put("request", request)
                }
                stream.put("rawSettings", JSONObject().put("header", header))
            }
        }

        val tlsMode = data.optString("tls").lowercase()
        if (tlsMode == "tls" || tlsMode == "1") {
            val tls = JSONObject()
            val serverName = data.optString("sni").ifBlank { data.optString("host") }
            if (serverName.isNotBlank()) tls.put("serverName", serverName)
            data.optString("fp").takeIf { it.isNotBlank() }?.let { tls.put("fingerprint", it) }
            data.optString("alpn").takeIf { it.isNotBlank() }?.let { alpn ->
                tls.put("alpn", JSONArray().apply { alpn.split(',').map(String::trim).filter(String::isNotBlank).forEach(::put) })
            }
            stream.put("security", "tls").put("tlsSettings", tls)
        }
        return stream
    }

    private fun decodeBase64(value: String): ByteArray? {
        val clean = value.trim().replace("-", "+").replace("_", "/")
        val padded = clean + "=".repeat((4 - clean.length % 4) % 4)
        return runCatching { Base64.decode(padded, Base64.DEFAULT) }.getOrNull()
            ?: runCatching { Base64.decode(padded, Base64.URL_SAFE or Base64.NO_WRAP) }.getOrNull()
    }

    private fun downloadSubscription(address: String): String {
        val connection = URL(address).openConnection() as? HttpsURLConnection
            ?: throw IllegalArgumentException("برای اشتراک، لینک HTTPS وارد کن.")
        connection.connectTimeout = 12_000
        connection.readTimeout = 15_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "Nora Android Client")
        return try {
            val bytes = connection.inputStream.use { stream ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val count = stream.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= 2 * 1024 * 1024) { "حجم اشتراک بیش از حد مجاز است." }
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            require(connection.url.protocol.equals("https", ignoreCase = true)) {
                "اشتراک به یک نشانی ناامن هدایت شد."
            }
            String(bytes, StandardCharsets.UTF_8)
        } finally {
            connection.disconnect()
        }
    }

    private fun readLinkName(value: String): String? {
        val fragment = value.substringAfter("#", "")
        if (fragment.isBlank() || fragment == value) return null
        return runCatching { URLDecoder.decode(fragment, "UTF-8") }
            .getOrDefault(fragment)
            .take(64)
            .takeIf { it.isNotBlank() }
    }
}
