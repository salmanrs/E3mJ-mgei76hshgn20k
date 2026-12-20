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
    var directCountries by mutableStateOf<Set<String>>(emptySet())
        private set
    var socksPort by mutableStateOf(10808)
        private set
    var muxEnabled by mutableStateOf(false)
        private set
    var muxConcurrency by mutableStateOf(8)
        private set
    var fragmentEnabled by mutableStateOf(false)
        private set
    var fragmentPackets by mutableStateOf("tlshello")
        private set
    var fragmentLength by mutableStateOf("50-100")
        private set
    var fragmentDelay by mutableStateOf("10-20")
        private set

    fun load(context: Context) {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        darkTheme = prefs.getBoolean("dark_theme", false)
        language = prefs.getString("language", "fa") ?: "fa"
        accent = prefs.getString("accent", "orange") ?: "orange"
        proxyOnly = prefs.getBoolean("proxy_only", false)
        splitMode = prefs.getString("split_mode", "all") ?: "all"
        splitPackages = prefs.getStringSet("split_packages", emptySet())?.toSet().orEmpty()
        directCountries = prefs.getStringSet("direct_countries", emptySet())?.toSet().orEmpty()
        socksPort = prefs.getInt("socks_port", 10808).coerceIn(1024, 65535)
        muxEnabled = prefs.getBoolean("mux_enabled", false)
        muxConcurrency = prefs.getInt("mux_concurrency", 8).coerceIn(1, 64)
        fragmentEnabled = prefs.getBoolean("fragment_enabled", false)
        fragmentPackets = prefs.getString("fragment_packets", "tlshello")
            ?.takeIf { it == "tlshello" || it == "1-3" } ?: "tlshello"
        fragmentLength = prefs.getString("fragment_length", "50-100")
            ?.takeIf { isValidRange(it, 1, 65535) } ?: "50-100"
        fragmentDelay = prefs.getString("fragment_delay", "10-20")
            ?.takeIf { isValidRange(it, 0, 1000) } ?: "10-20"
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

    fun toggleSplitPackage(context: Context, packageName: String) {
        val saved = splitPackages
        val next = if (packageName in saved) saved - packageName else saved + packageName
        prefs(context).edit().putStringSet("split_packages", next.toSet()).apply()
        splitPackages = next
    }

    internal fun setDirectCountry(context: Context, country: DirectCountry, enabled: Boolean) {
        val next = if (enabled) directCountries + country.code else directCountries - country.code
        prefs(context).edit().putStringSet("direct_countries", next).apply()
        directCountries = next
    }

    fun setSocksPort(context: Context, value: Int) {
        socksPort = value.coerceIn(1024, 65535)
        prefs(context).edit().putInt("socks_port", socksPort).apply()
    }

    fun setMuxEnabled(context: Context, value: Boolean) {
        muxEnabled = value
        prefs(context).edit().putBoolean("mux_enabled", value).apply()
    }

    fun setMuxConcurrency(context: Context, value: Int) {
        muxConcurrency = value.coerceIn(1, 64)
        prefs(context).edit().putInt("mux_concurrency", muxConcurrency).apply()
    }

    fun setFragmentEnabled(context: Context, value: Boolean) {
        fragmentEnabled = value
        prefs(context).edit().putBoolean("fragment_enabled", value).apply()
    }

    fun setFragmentPackets(context: Context, value: String) {
        fragmentPackets = if (value == "1-3") "1-3" else "tlshello"
        prefs(context).edit().putString("fragment_packets", fragmentPackets).apply()
    }

    fun setFragmentLength(context: Context, value: String) {
        if (!isValidRange(value, 1, 65535)) return
        fragmentLength = value
        prefs(context).edit().putString("fragment_length", value).apply()
    }

    fun setFragmentDelay(context: Context, value: String) {
        if (!isValidRange(value, 0, 1000)) return
        fragmentDelay = value
        prefs(context).edit().putString("fragment_delay", value).apply()
    }

    private fun isValidRange(value: String, min: Int, max: Int): Boolean {
        val parts = value.trim().split('-')
        if (parts.size !in 1..2) return false
        if (parts.any { it.isBlank() }) return false
        val start = parts[0].toIntOrNull() ?: return false
        val end = parts.getOrNull(1)?.toIntOrNull() ?: start
        return start in min..max && end in min..max && start <= end
    }

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}
