package app.nora.client

import libXray.LibXray
import org.json.JSONObject
import java.net.URL
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.UUID
import javax.net.ssl.HttpsURLConnection

object ProfileImporter {
    fun parse(input: String): List<ServerProfile> {
        val source = input.trim()
        require(source.isNotEmpty()) { "یک لینک یا کانفیگ وارد کن." }

        val content = when {
            source.startsWith("https://", ignoreCase = true) -> downloadSubscription(source)
            source.startsWith("http://", ignoreCase = true) ->
                throw IllegalArgumentException("لینک اشتراک باید با HTTPS شروع شود.")
            else -> source
        }

        require(content.toByteArray(Charsets.UTF_8).size <= 2 * 1024 * 1024) {
            "حجم کانفیگ یا اشتراک بیش از حد مجاز است."
        }

        val request = JSONObject()
            .put("apiVersion", 3)
            .put("method", "convertShareLinksToXrayJson")
            .put("payload", JSONObject().put("text", content))

        val response = JSONObject(LibXray.invoke(request.toString()))
        if (!response.optBoolean("success")) {
            val detail = response.optString("error").takeIf { it.isNotBlank() }
            throw IllegalArgumentException(detail ?: "کانفیگ قابل شناسایی نبود.")
        }

        val outbounds = response.optJSONObject("data")?.optJSONArray("outbounds")
            ?: throw IllegalArgumentException("در این فایل، سرور قابل استفاده‌ای پیدا نشد.")
        require(outbounds.length() > 0) { "در این اشتراک، سرور قابل استفاده‌ای پیدا نشد." }

        val fallbackName = readLinkName(source)
        val usedTags = mutableSetOf<String>()
        return buildList {
            for (index in 0 until outbounds.length()) {
                val outbound = outbounds.optJSONObject(index) ?: continue
                val tag = outbound.optString("tag").trim()
                val uniqueTag = when {
                    tag.isBlank() -> "nora-proxy-" + (index + 1)
                    !usedTags.contains(tag) -> tag
                    else -> tag + "-" + (index + 1)
                }
                usedTags += uniqueTag
                outbound.put("tag", uniqueTag)

                val displayName = when {
                    tag.isNotBlank() && !tag.startsWith("outbound-", ignoreCase = true) -> tag
                    !fallbackName.isNullOrBlank() -> fallbackName
                    else -> "سرور " + (index + 1)
                }
                add(
                    ServerProfile(
                        id = UUID.randomUUID().toString(),
                        name = displayName,
                        outboundJson = outbound.toString()
                    )
                )
            }
        }.ifEmpty {
            throw IllegalArgumentException("در این ورودی، سرور قابل استفاده‌ای پیدا نشد.")
        }
    }

    private fun downloadSubscription(address: String): String {
        val connection = URL(address).openConnection() as? HttpsURLConnection
            ?: throw IllegalArgumentException("برای اشتراک، لینک HTTPS وارد کن.")
        connection.connectTimeout = 12_000
        connection.readTimeout = 15_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "Nora Android Client")
        return try {
            val finalUrl = connection.url
            require(finalUrl.protocol.equals("https", ignoreCase = true)) {
                "اشتراک به یک نشانی ناامن هدایت شد."
            }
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
