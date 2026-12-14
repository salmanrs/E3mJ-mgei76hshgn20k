package app.nora.client

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object SubscriptionStore {
    private const val PREFS = "nora_private_subscriptions"
    private const val SOURCES_KEY = "encrypted_sources"

    fun load(context: Context): List<SubscriptionSource> {
        val encrypted = prefs(context).getString(SOURCES_KEY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(LocalVault.decrypt(encrypted))
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.getJSONObject(index)
                    add(
                        SubscriptionSource(
                            id = item.getString("id"),
                            title = item.getString("title"),
                            url = item.getString("url")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun upsert(context: Context, source: SubscriptionSource): List<SubscriptionSource> {
        val sources = load(context).filterNot { it.id == source.id } + source
        persist(context, sources)
        return sources
    }

    private fun persist(context: Context, sources: List<SubscriptionSource>) {
        val array = JSONArray()
        sources.forEach { source ->
            array.put(
                JSONObject()
                    .put("id", source.id)
                    .put("title", source.title)
                    .put("url", source.url)
            )
        }
        prefs(context).edit().putString(SOURCES_KEY, LocalVault.encrypt(array.toString())).apply()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
