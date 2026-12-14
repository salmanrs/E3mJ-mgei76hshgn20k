package app.nora.client

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection

data class FreeConfigSource(
    val id: String,
    val name: String,
    val url: String
)

object FreeConfigRepository {
    const val CATALOG_URL = "https://raw.githubusercontent.com/salmanrs/E3mJ-mgei76hshgn20k/main/config/free-configs.json"
    private const val MAX_CATALOG_BYTES = 256 * 1024
    private const val MAX_SOURCES = 20

    fun fetchCatalog(): List<FreeConfigSource> {
        val connection = URL(CATALOG_URL).openConnection() as? HttpsURLConnection
            ?: throw IllegalStateException("نشانی فهرست کانفیگ امن نیست.")
        connection.connectTimeout = 8_000
        connection.readTimeout = 10_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "Nora VPN Android")
        return try {
            require(connection.url.protocol.equals("https", ignoreCase = true)) {
                "فهرست کانفیگ به نشانی ناامن هدایت شد."
            }
            val bytes = connection.inputStream.use { stream ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                var total = 0
                while (true) {
                    val count = stream.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= MAX_CATALOG_BYTES) { "فهرست کانفیگ بیش از حد بزرگ است." }
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            val catalog = JSONObject(String(bytes, Charsets.UTF_8))
            require(catalog.optInt("schemaVersion", 0) == 1) { "نسخهٔ فهرست کانفیگ پشتیبانی نمی‌شود." }
            val entries = catalog.optJSONArray("sources") ?: return emptyList()
            require(entries.length() <= MAX_SOURCES) { "تعداد اشتراک‌های رایگان از حد مجاز بیشتر است." }
            buildList {
                for (index in 0 until entries.length()) {
                    val item = entries.optJSONObject(index) ?: continue
                    val id = item.optString("id").trim()
                    val name = item.optString("name").trim().take(80)
                    val url = item.optString("url").trim()
                    if (!id.matches(Regex("[A-Za-z0-9._-]{1,64}"))) continue
                    if (name.isBlank() || !url.startsWith("https://", ignoreCase = true)) continue
                    add(FreeConfigSource(id, name, url))
                }
            }
        } finally {
            connection.disconnect()
        }
    }
}
