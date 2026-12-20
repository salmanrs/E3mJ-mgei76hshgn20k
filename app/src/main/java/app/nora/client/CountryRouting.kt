package app.nora.client

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

internal enum class DirectCountry(val code: String, val geosite: String, val fa: String, val en: String) {
    CHINA("cn", "cn", "چین", "China"),
    RUSSIA("ru", "category-ru", "روسیه", "Russia"),
    IRAN("ir", "category-ir", "ایران", "Iran")
}

internal object CountryRouting {
    private const val ASSET_DIR = "nora-geo-v1"

    @Synchronized
    fun installAssets(context: Context): File {
        val path = File(context.filesDir, ASSET_DIR)
        check(path.isDirectory || path.mkdirs())
        for (name in listOf("geoip.dat", "geosite.dat")) {
            val file = File(path, name)
            if (file.isFile && file.length() > 0) continue
            val temporary = File(path, name + ".part")
            context.assets.open(ASSET_DIR + "/" + name).use { source ->
                temporary.outputStream().use { target -> source.copyTo(target) }
            }
            check(temporary.renameTo(file))
        }
        return path
    }

    fun xrayRules(countries: Set<String>, inboundTag: String): JSONArray {
        val selected = DirectCountry.entries.filter { it.code in countries }
        val result = JSONArray()
        if (selected.isEmpty()) return result
        val domains = JSONArray(selected.map { "geosite:" + it.geosite })
        val addresses = JSONArray(selected.map { "geoip:" + it.code })
        for ((key, values) in listOf("domain" to domains, "ip" to addresses)) {
            result.put(JSONObject().put("type", "field").put("inboundTag", JSONArray().put(inboundTag))
                .put(key, values).put("outboundTag", "direct"))
        }
        return result
    }
}
