package com.example.universalremote.tv

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Remembers every TV the app has ever found or been given, so the user taps a name
 * instead of re-typing an IP on every launch. Also stores the pairing token per host
 * so an IP change (DHCP lease renewal) does not force a re-pair.
 */
class SavedTvStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun savedTvs(): List<SavedTv> {
        val raw = prefs.getString(KEY_TVS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val host = normalizeHost(item.optString("host"))
                if (host.isNullOrBlank()) return@mapNotNull null
                val brand =
                    runCatching {
                        TvBrand.valueOf(item.optString("brand", TvBrand.SAMSUNG.name))
                    }.getOrDefault(TvBrand.SAMSUNG)
                val mac = item.optString("mac").takeIf { it.isNotBlank() }
                val style = item.optString("style").takeIf { it.isNotBlank() }
                SavedTv(
                    name = item.optString("name").ifBlank { host },
                    host = host,
                    brand = brand,
                    macAddress = mac,
                    style = style
                )
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Merges newly discovered TVs into the saved list, keeping the first appearance order
     * and updating the name/mac when a later scan reports a friendlier value.
     */
    fun saveAll(tvs: List<SavedTv>) {
        val merged = LinkedHashMap<String, SavedTv>()
        savedTvs().forEach { merged[it.key] = it }
        tvs.forEach {
            val existing = merged[it.key]
            merged[it.key] =
                it.copy(
                    macAddress = it.macAddress ?: existing?.macAddress,
                    // Remembering a TV from a scan must not erase the look the user chose for it.
                    style = it.style ?: existing?.style
                )
        }

        val array = JSONArray()
        merged.values.forEach { tv ->
            array.put(
                JSONObject()
                    .put("name", tv.name)
                    .put("host", tv.host)
                    .put("brand", tv.brand.name)
                    .put("mac", tv.macAddress.orEmpty())
                    .put("style", tv.style.orEmpty())
            )
        }
        prefs.edit().putString(KEY_TVS, array.toString()).apply()
    }

    fun remember(tv: DiscoveredTv) {
        saveAll(
            listOf(
                SavedTv(
                    name = tv.name,
                    host = tv.host,
                    brand = tv.brand,
                    macAddress = tv.macAddress
                )
            )
        )
    }

    /** Remembers the remote look the user chose for this TV, so it survives app restarts. */
    fun rememberStyle(host: String, style: String) {
        val normalized = normalizeHost(host) ?: return
        val target = savedTvs().firstOrNull { it.host.equals(normalized, ignoreCase = true) } ?: return
        saveAll(listOf(target.copy(style = style)))
    }

    fun pairingToken(host: String): String? {
        val normalized = normalizeHost(host) ?: return null
        val token = prefs.getString(tokenKey(normalized), null)
        return token?.takeIf { it.isNotBlank() }
    }

    fun rememberPairingToken(host: String, token: String) {
        val normalized = normalizeHost(host) ?: return
        if (token.isBlank()) return
        prefs.edit().putString(tokenKey(normalized), token).apply()
    }

    /** Removes a host's pairing token so "forget" really forgets the TV's secret. */
    fun forget(host: String) {
        val normalized = normalizeHost(host) ?: return
        prefs.edit().remove(tokenKey(normalized)).apply()
    }

    private fun tokenKey(host: String) = "$KEY_TOKEN_PREFIX$host"

    private companion object {
        const val PREFS_NAME = "universal_remote_saved_tvs"
        const val KEY_TVS = "saved_tvs"
        const val KEY_TOKEN_PREFIX = "pairing_token_"
    }
}

/** A TV the user can reconnect to without retyping its address. */
data class SavedTv(
    val name: String,
    val host: String,
    val brand: TvBrand,
    val macAddress: String? = null,
    val style: String? = null
) {
    val key: String get() = "${brand.name}:$host"

    fun toDiscoveredTv(): DiscoveredTv = DiscoveredTv(name = name, host = host, brand = brand, macAddress = macAddress)
}
