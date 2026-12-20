package app.nora.client

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

data class ServerProfile(
    val id: String,
    val name: String,
    val outboundJson: String,
    val subscriptionId: String? = null
)

data class SubscriptionSource(
    val id: String,
    val title: String,
    val url: String,
    val coreId: String = "xray"
)

object ProfileStore {
    private const val PREFS = "nora_private_profiles"
    private const val PROFILES_KEY = "encrypted_profiles"
    private const val SELECTED_KEY = "selected_profile"

    fun load(context: Context): List<ServerProfile> {
        val encrypted = prefs(context).getString(PROFILES_KEY, null) ?: return emptyList()
        val json = runCatching { LocalVault.decrypt(encrypted) }.getOrNull() ?: return emptyList()
        return runCatching {
            val array = JSONArray(json)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.getJSONObject(index)
                    add(
                        ServerProfile(
                            id = item.getString("id"),
                            name = item.getString("name"),
                            outboundJson = item.getString("outbound"),
                            subscriptionId = item.optString("subscriptionId").takeIf { it.isNotBlank() }
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun append(context: Context, current: List<ServerProfile>, added: List<ServerProfile>): List<ServerProfile> {
        val selected = selectedId(context)
        val groups = added.filter { it.subscriptionId != null }.groupBy { it.subscriptionId!! }
        val combined = current.toMutableList()
        groups.forEach { (subscriptionId, replacement) ->
            val firstIndex = combined.indexOfFirst { it.subscriptionId == subscriptionId }
                .takeIf { it >= 0 } ?: combined.size
            val previousIds = combined.asSequence()
                .filter { it.subscriptionId == subscriptionId }
                .groupBy({ it.outboundJson }, { it.id })
                .mapValues { (_, ids) -> ArrayDeque(ids) }
            val retained = replacement.map { profile ->
                previousIds[profile.outboundJson]?.removeFirstOrNull()?.let { profile.copy(id = it) } ?: profile
            }
            combined.removeAll { it.subscriptionId == subscriptionId }
            combined.addAll(firstIndex.coerceAtMost(combined.size), retained)
        }
        combined.addAll(added.filter { it.subscriptionId == null })
        persist(context, combined)
        if (selected.isNullOrBlank() || combined.none { it.id == selected }) {
            val replacedSelected = current.firstOrNull { it.id == selected }?.subscriptionId
                ?.let { subscriptionId -> combined.firstOrNull { it.subscriptionId == subscriptionId }?.id }
            select(context, replacedSelected ?: combined.firstOrNull()?.id)
        }
        return combined
    }

    fun removeSubscriptions(context: Context, current: List<ServerProfile>, ids: Set<String>): List<ServerProfile> {
        if (ids.isEmpty()) return current
        val selected = selectedId(context)
        val remaining = current.filterNot { profile ->
            profile.subscriptionId != null && profile.subscriptionId in ids
        }
        persist(context, remaining)
        if (remaining.none { it.id == selected }) select(context, remaining.firstOrNull()?.id)
        return remaining
    }

    fun replace(context: Context, current: List<ServerProfile>, original: ServerProfile, updated: ServerProfile): List<ServerProfile> {
        require(original.id == updated.id && original.subscriptionId == updated.subscriptionId)
        require(original in current)
        val replacement = current.map { if (it.id == original.id) updated else it }
        persist(context, replacement)
        return replacement
    }

    fun remove(context: Context, current: List<ServerProfile>, ids: Set<String>): List<ServerProfile> {
        val remaining = current.filterNot { it.id in ids }
        if (remaining.size == current.size) return current
        persist(context, remaining)
        if (selectedId(context) in ids) {
            select(context, remaining.firstOrNull()?.id)
        }
        return remaining
    }

    fun selectedId(context: Context): String? =
        prefs(context).getString(SELECTED_KEY, null)

    fun select(context: Context, id: String?) {
        prefs(context).edit().putString(SELECTED_KEY, id).apply()
    }

    private fun persist(context: Context, profiles: List<ServerProfile>) {
        val array = JSONArray()
        profiles.forEach { profile ->
            array.put(
                JSONObject()
                    .put("id", profile.id)
                    .put("name", profile.name)
                    .put("outbound", profile.outboundJson)
                    .put("subscriptionId", profile.subscriptionId)
            )
        }
        val encrypted = LocalVault.encrypt(array.toString())
        prefs(context).edit().putString(PROFILES_KEY, encrypted).apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

internal object LocalVault {
    private const val KEY_ALIAS = "nora_profile_key_v1"
    private const val IV_LENGTH = 12

    fun encrypt(value: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        val payload = cipher.iv + encrypted
        return Base64.encodeToString(payload, Base64.NO_WRAP)
    }

    fun decrypt(encoded: String): String {
        val payload = Base64.decode(encoded, Base64.NO_WRAP)
        require(payload.size > IV_LENGTH) { "ذخیرهٔ پروفایل قابل خواندن نیست." }
        val iv = payload.copyOfRange(0, IV_LENGTH)
        val encrypted = payload.copyOfRange(IV_LENGTH, payload.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), javax.crypto.spec.GCMParameterSpec(128, iv))
        return String(cipher.doFinal(encrypted), Charsets.UTF_8)
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null)
        if (existing is SecretKey) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }
}
