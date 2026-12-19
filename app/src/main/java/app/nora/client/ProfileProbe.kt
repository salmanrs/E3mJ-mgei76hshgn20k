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
    private const val TIMEOUT_SECONDS = 12
    private const val PRIMARY_URL = "https://www.gstatic.com/generate_204"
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
                    emptyMap(),
                    "برای پینگ واقعی، اتصال نورا را موقتاً قطع کن."
                )
            }

            val results = linkedMapOf<String, Long?>()
            for (batch in profiles.chunked(BATCH_SIZE)) {
                val outcome = runBatch(batch, PRIMARY_URL)
                if (outcome.message != null) {
                    return@withContext ProfileProbeOutcome(results, outcome.message)
                }
                val chunk = outcome.latencies
                results.putAll(chunk)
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
                .put("warm", true)
                .put("timeout", TIMEOUT_SECONDS)
                .put("url", url)
        )
        if (!response.optBoolean("success")) {
            return ProfileProbeOutcome(emptyMap(), "سنجش واقعی انجام نشد.")
        }

        val measured = response.optJSONObject("data")?.optJSONArray("results")
            ?: return ProfileProbeOutcome(
                emptyMap(),
                "پاسخ سنجش تأخیر از Xray قابل خواندن نبود."
            )

        // An unavailable core or a malformed response must never mark a whole group for deletion.
        val invalid = ProfileProbeOutcome(emptyMap(), "پاسخ سنجش تأخیر از Xray قابل خواندن نبود.")
        if (measured.length() != profiles.size) return invalid
        val latencies = profiles.mapIndexed { index, profile ->
            val item = measured.optJSONObject(index) ?: return invalid
            val success = item.opt("success") as? Boolean ?: return invalid
            val delay = (item.opt("delay") as? Number)?.toLong() ?: return invalid
            if (success && delay < 0L) return invalid
            profile.id to if (success) delay else null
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

    fun failedIds(profiles: List<ServerProfile>): Set<String> {
        val results = latencies
        val pending = pendingIds
        return profiles.mapNotNullTo(mutableSetOf()) { profile ->
            profile.id.takeIf { it !in pending && it in results && results[it] == null }
        }
    }
}
