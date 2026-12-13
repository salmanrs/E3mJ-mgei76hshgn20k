package app.nora.client

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.InetSocketAddress
import java.net.InetAddress
import java.net.Socket

object ProfileProbe {
    fun endpoint(profile: ServerProfile): Pair<String, Int>? {
        return runCatching {
            val outbound = JSONObject(profile.outboundJson)
            val settings = outbound.optJSONObject("settings") ?: return@runCatching null
            val server = settings.optJSONArray("vnext")?.optJSONObject(0)
                ?: settings.optJSONArray("servers")?.optJSONObject(0)
                ?: settings.optJSONArray("peers")?.optJSONObject(0)
                ?: return@runCatching null
            val address = server.optString("address").trim()
            val port = server.optInt("port", -1)
            if (address.isBlank() || port !in 1..65535) null else address to port
        }.getOrNull()
    }

    suspend fun tcpLatencyMs(context: Context, profile: ServerProfile, timeoutMs: Int = 2500): Long? = withContext(Dispatchers.IO) {
        val target = endpoint(profile) ?: return@withContext null
        runCatching {
            val connectivity = context.getSystemService(ConnectivityManager::class.java)
            val physicalNetwork = connectivity.allNetworks.firstOrNull { network ->
                val caps = connectivity.getNetworkCapabilities(network)
                caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            }
            val address = physicalNetwork?.getByName(target.first) ?: InetAddress.getByName(target.first)
            val startedAt = System.nanoTime()
            Socket().use { socket ->
                NoraState.protectSocket?.invoke(socket)
                socket.connect(InetSocketAddress(address, target.second), timeoutMs)
            }
            (System.nanoTime() - startedAt) / 1_000_000L
        }.getOrNull()
    }

    suspend fun measureAll(context: Context, profiles: List<ServerProfile>): Map<String, Long?> = coroutineScope {
        profiles.chunked(8).flatMap { batch ->
            batch.map { profile ->
                async { profile.id to tcpLatencyMs(context, profile) }
            }.awaitAll()
        }.toMap()
    }
}

object ProfileProbeState {
    var latencies by mutableStateOf<Map<String, Long?>>(emptyMap())
    var pendingIds by mutableStateOf<Set<String>>(emptySet())
}
