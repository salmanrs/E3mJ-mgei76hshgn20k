package app.nora.client

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object NoraPreferences {
    private const val FILE = "nora_preferences"

    var darkTheme by mutableStateOf(false)
        private set
    var language by mutableStateOf("fa")
        private set
    var accent by mutableStateOf("orange")
        private set
    var proxyOnly by mutableStateOf(false)
        private set
    var splitMode by mutableStateOf("all")
        private set
    var splitPackages by mutableStateOf<Set<String>>(emptySet())
        private set
    var socksPort by mutableStateOf(10808)
        private set

    fun load(context: Context) {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        darkTheme = prefs.getBoolean("dark_theme", false)
        language = prefs.getString("language", "fa") ?: "fa"
        accent = prefs.getString("accent", "orange") ?: "orange"
        proxyOnly = prefs.getBoolean("proxy_only", false)
        splitMode = prefs.getString("split_mode", "all") ?: "all"
        splitPackages = prefs.getStringSet("split_packages", emptySet())?.toSet().orEmpty()
        socksPort = prefs.getInt("socks_port", 10808).coerceIn(1024, 65535)
    }

    fun setDarkTheme(context: Context, value: Boolean) {
        darkTheme = value
        prefs(context).edit().putBoolean("dark_theme", value).apply()
    }

    fun setLanguage(context: Context, value: String) {
        language = if (value == "en") "en" else "fa"
        prefs(context).edit().putString("language", language).apply()
    }

    fun setAccent(context: Context, value: String) {
        accent = value
        prefs(context).edit().putString("accent", value).apply()
    }

    fun setProxyOnly(context: Context, value: Boolean) {
        proxyOnly = value
        prefs(context).edit().putBoolean("proxy_only", value).apply()
    }

    fun setSplitMode(context: Context, value: String) {
        splitMode = value
        prefs(context).edit().putString("split_mode", value).apply()
    }

    fun setSplitPackages(context: Context, value: Set<String>) {
        splitPackages = value.toSet()
        prefs(context).edit().putStringSet("split_packages", splitPackages).apply()
    }

    fun setSocksPort(context: Context, value: Int) {
        socksPort = value.coerceIn(1024, 65535)
        prefs(context).edit().putInt("socks_port", socksPort).apply()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}
