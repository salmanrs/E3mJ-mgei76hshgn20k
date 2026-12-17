package app.nora.client

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import libXray.LibXray
import org.json.JSONArray
import org.json.JSONObject

data class ProfileProbeOutcome(
    val latencies: Map<String, Long?>,
    val message: String? = null
)

object ProfileProbe {
    private const val BATCH_SIZE = 5
    private const val TIMEOUT_SECONDS = 7
    private const val PRIMARY_URL = "https://www.gstatic.com/generate_204"
    private const val FALLBACK_URL = "https://www.google.com/generate_204"
    private val probeLock = Mutex()

    suspend fun measureAll(
        profiles: List<ServerProfile>,
        onBatch: (Map<String, Long?>) -> Unit = {}
    ): ProfileProbeOutcome = probeLock.withLock {
        withContext(Dispatchers.IO) {
            if (profiles.isEmpty()) return@withContext ProfileProbeOutcome(emptyMap())

            val state = runCatching {
                invoke("getXrayState")
            }.getOrNull()
            if (state == null || !state.optBoolean("success")) {
                return@withContext ProfileProbeOutcome(
                    emptyMap(),
                    "سنجش تأخیر Xray در دسترس نیست."
                )
            }
            if (state.optJSONObject("data")?.optBoolean("running") == true) {
                return@withContext ProfileProbeOutcome(
                    profiles.associate { it.id to null },
                    "برای پینگ واقعی، اتصال نورا را موقتاً قطع کن."
                )
            }

            val results = linkedMapOf<String, Long?>()
            for (batch in profiles.chunked(BATCH_SIZE)) {
                val primary = runBatch(batch, PRIMARY_URL)
                results.putAll(primary.latencies)
                if (primary.message != null) {
                    return@withContext ProfileProbeOutcome(results, primary.message)
                }

                val failedProfiles = batch.filter { primary.latencies[it.id] == null }
                if (failedProfiles.isNotEmpty()) {
                    val fallback = runBatch(failedProfiles, FALLBACK_URL)
                    results.putAll(fallback.latencies)
                    if (fallback.message != null) {
                        return@withContext ProfileProbeOutcome(results, fallback.message)
                    }
                }
                val chunk = batch.associate { it.id to results[it.id] }
                withContext(Dispatchers.Main.immediate) { onBatch(chunk) }
            }
            ProfileProbeOutcome(results)
        }
    }

    private fun runBatch(profiles: List<ServerProfile>, url: String): ProfileProbeOutcome {
        val configs = JSONArray()
        profiles.forEachIndexed { index, profile ->
            val outbound = JSONObject(profile.outboundJson)
            val tag = outbound.optString("tag").ifBlank { "nora-profile-$index" }
            outbound.put("tag", tag)
            val profileConfig = JSONObject()
                .put("outbounds", JSONArray().put(outbound))
            configs.put(
                JSONObject()
                    .put("xrayJson", profileConfig.toString())
                    .put("outboundTag", tag)
            )
        }

        val response = invoke(
            method = "pingBatch",
            payload = JSONObject()
                .put("configs", configs)
                .put("timeout", TIMEOUT_SECONDS)
                .put("url", url)
        )
        if (!response.optBoolean("success")) {
            val error = response.optString("error").takeIf { it.isNotBlank() }
            return ProfileProbeOutcome(
                profiles.associate { it.id to null },
                error?.let { "سنجش واقعی انجام نشد: $it" } ?: "سنجش واقعی انجام نشد."
            )
        }

        val measured = response.optJSONObject("data")?.optJSONArray("results")
            ?: return ProfileProbeOutcome(
                profiles.associate { it.id to null },
                "پاسخ سنجش تأخیر از Xray قابل خواندن نبود."
            )

        val latencies = profiles.mapIndexed { index, profile ->
            val item = measured.optJSONObject(index)
            val latency = if (item != null && item.optBoolean("success")) {
                item.optLong("delay", -1L).takeIf { it >= 0L }
            } else null
            profile.id to latency
        }.toMap()
        return ProfileProbeOutcome(latencies)
    }

    private fun invoke(method: String, payload: JSONObject = JSONObject()): JSONObject {
        val request = JSONObject()
            .put("apiVersion", 3)
            .put("method", method)
            .put("payload", payload)
        return JSONObject(LibXray.invoke(request.toString()))
    }
}

object ProfileProbeState {
    var latencies by mutableStateOf<Map<String, Long?>>(emptyMap())
    var pendingIds by mutableStateOf<Set<String>>(emptySet())
}
