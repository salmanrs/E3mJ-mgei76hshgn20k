package app.nora.client

import android.content.Context
import java.net.Socket
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class VpnStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    ERROR
}

data class ConnectionSessionStats(
    val active: Boolean = false,
    val hasSession: Boolean = false,
    val elapsedMillis: Long = 0,
    val downloadedBytes: Long? = 0,
    val uploadedBytes: Long? = 0
)

object NoraState {
    @Volatile
    var protectSocket: ((Socket) -> Boolean)? = null

    private val mutableStatus = MutableStateFlow(VpnStatus.DISCONNECTED)
    private val mutableProfile = MutableStateFlow<String?>(null)
    private val mutableMessage = MutableStateFlow<String?>(null)
    private val mutableSessionStats = MutableStateFlow(ConnectionSessionStats())

    val status = mutableStatus.asStateFlow()
    val activeProfile = mutableProfile.asStateFlow()
    val message = mutableMessage.asStateFlow()
    val sessionStats = mutableSessionStats.asStateFlow()

    fun update(status: VpnStatus, profile: String? = null, message: String? = null) {
        mutableStatus.value = status
        mutableProfile.value = profile
        mutableMessage.value = message
    }

    fun updateSessionStats(stats: ConnectionSessionStats) {
        mutableSessionStats.value = stats
    }

    fun restoreSessionStats(context: Context) {
        if (mutableSessionStats.value.active) return
        val prefs = context.getSharedPreferences("nora_session_stats", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("has_session", false)) return
        mutableSessionStats.value = ConnectionSessionStats(
            active = false,
            hasSession = true,
            elapsedMillis = prefs.getLong("elapsed_ms", 0L),
            downloadedBytes = prefs.getLong("downloaded_bytes", -1L).takeIf { it >= 0L },
            uploadedBytes = prefs.getLong("uploaded_bytes", -1L).takeIf { it >= 0L }
        )
    }

    fun persistSessionStats(context: Context, stats: ConnectionSessionStats) {
        context.getSharedPreferences("nora_session_stats", Context.MODE_PRIVATE).edit()
            .putBoolean("has_session", stats.hasSession)
            .putLong("elapsed_ms", stats.elapsedMillis)
            .putLong("downloaded_bytes", stats.downloadedBytes ?: -1L)
            .putLong("uploaded_bytes", stats.uploadedBytes ?: -1L)
            .apply()
    }
}
