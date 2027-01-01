package com.example.universalremote.tv.roku

import android.os.Handler
import android.os.Looper
import com.example.universalremote.tv.RemoteKey
import com.example.universalremote.tv.TvApp
import com.example.universalremote.tv.TvBrand
import com.example.universalremote.tv.TvCapabilities
import com.example.universalremote.tv.TvConnectionState
import com.example.universalremote.tv.TvRemoteClient
import com.example.universalremote.tv.TvRemoteListener
import com.example.universalremote.tv.isLocalLanIp
import com.example.universalremote.tv.normalizeHost
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

private const val ROKU_ECP_PORT = 8060

private val ROKU_KEY_MAP: Map<RemoteKey, String> =
    mapOf(
        RemoteKey.POWER to "Power",
        RemoteKey.MUTE to "VolumeMute",
        RemoteKey.UP to "Up",
        RemoteKey.DOWN to "Down",
        RemoteKey.LEFT to "Left",
        RemoteKey.RIGHT to "Right",
        RemoteKey.OK to "Select",
        RemoteKey.BACK to "Back",
        RemoteKey.HOME to "Home",
        RemoteKey.VOLUME_UP to "VolumeUp",
        RemoteKey.VOLUME_DOWN to "VolumeDown",
        RemoteKey.CHANNEL_UP to "ChannelUp",
        RemoteKey.CHANNEL_DOWN to "ChannelDown"
    )

internal fun RemoteKey.toRokuKey(): String? = ROKU_KEY_MAP[this]

private val ROKU_APP_IDS: Map<TvApp, String> =
    mapOf(
        TvApp.NETFLIX to "12",
        TvApp.YOUTUBE to "837",
        TvApp.PRIME_VIDEO to "13",
        TvApp.DISNEY_PLUS to "291097"
    )

internal fun TvApp.toRokuAppId(): String? = ROKU_APP_IDS[this]

internal fun buildRokuUrl(rawHost: String, path: String): String? {
    val host = normalizeHost(rawHost) ?: return null
    if (!isLocalLanIp(host)) return null
    return runCatching {
        HttpUrl
            .Builder()
            .scheme("http")
            .host(host)
            .port(ROKU_ECP_PORT)
            .addPathSegments(path.trimStart('/'))
            .build()
            .toString()
    }.getOrNull()
}

internal fun buildRokuLiteralInputPayload(text: String): String {
    val escaped =
        text
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
    return """{"keyboardData":[{"kbdKeyText":"$escaped"}]}"""
}

internal fun parseRokuDeviceName(xml: String): String? {
    val match =
        Regex("<friendly-device-name>([^<]+)</friendly-device-name>", RegexOption.IGNORE_CASE)
            .find(xml)
            ?: Regex("<user-device-name>([^<]+)</user-device-name>", RegexOption.IGNORE_CASE).find(xml)
            ?: Regex("<model-name>([^<]+)</model-name>", RegexOption.IGNORE_CASE).find(xml)
    return match
        ?.groupValues
        ?.get(1)
        ?.trim()
        ?.ifBlank { null }
}

class RokuRemoteClient(private val listener: TvRemoteListener) : TvRemoteClient {
    override val brand: TvBrand = TvBrand.ROKU

    override val capabilities: TvCapabilities =
        TvCapabilities(
            supportsWakeOnLan = true,
            supportsTextInput = true,
            supportsAppLaunch = true
        )

    private val client =
        OkHttpClient
            .Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .build()

    private val mainHandler = Handler(Looper.getMainLooper())
    private val activeConnectionId = AtomicLong(0L)

    @Volatile
    private var connectedHost: String? = null

    @Volatile
    private var lastState = TvConnectionState()

    private fun postState(status: String, isConnected: Boolean = lastState.isConnected) {
        val next = TvConnectionState(status = status, isConnected = isConnected)
        lastState = next
        mainHandler.post { listener.onStateChanged(next) }
    }

    override fun connect(rawIp: String, token: String?) {
        val host = normalizeHost(rawIp)
        if (host == null) {
            postState(status = "Enter a valid Roku IP address", isConnected = false)
            return
        }
        if (!isLocalLanIp(host)) {
            postState(status = "Roku ECP only supports local LAN IPs", isConnected = false)
            return
        }
        val url = buildRokuUrl(host, "query/device-info")
        if (url == null) {
            postState(status = "Invalid Roku IP address", isConnected = false)
            return
        }

        val connectionId = activeConnectionId.incrementAndGet()
        connectedHost = null
        postState(status = "Connecting to $host...", isConnected = false)

        val request =
            Request
                .Builder()
                .url(url)
                .get()
                .build()
        client.newCall(request).enqueue(
            object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (connectionId != activeConnectionId.get()) return
                    val reason = e.message?.takeIf { it.isNotBlank() } ?: "Connection failed"
                    postState(status = "Error: $reason", isConnected = false)
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use {
                        if (connectionId != activeConnectionId.get()) return
                        if (!it.isSuccessful) {
                            postState(status = "Roku returned HTTP ${it.code}", isConnected = false)
                            return
                        }
                        val body = it.body?.string().orEmpty()
                        val deviceName = parseRokuDeviceName(body) ?: host
                        connectedHost = host
                        postState(status = "Connected to $deviceName", isConnected = true)
                    }
                }
            }
        )
    }

    override fun disconnect() {
        activeConnectionId.incrementAndGet()
        connectedHost = null
        postState(status = "Disconnected", isConnected = false)
    }

    override fun sendKey(key: RemoteKey) {
        val host = connectedHost
        if (host == null) {
            postState(status = "Not connected", isConnected = false)
            return
        }
        val rokuKey = key.toRokuKey()
        if (rokuKey == null) {
            postState(status = "${key.label} not supported on ${brand.displayName}")
            return
        }
        val url = buildRokuUrl(host, "keypress/$rokuKey") ?: return
        val connectionId = activeConnectionId.incrementAndGet()
        val request =
            Request
                .Builder()
                .url(url)
                .post(ByteArray(0).toRequestBody(null))
                .build()
        client.newCall(request).enqueue(
            object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    // Only the newest command may mutate connection state, so a slow
                    // earlier command cannot clobber a newer connection.
                    if ((connectionId != activeConnectionId.get()) || (connectedHost != host)) return
                    postState(status = "Command failed: ${e.message ?: "network error"}", isConnected = false)
                    connectedHost = null
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use {
                        if ((connectionId != activeConnectionId.get()) || (connectedHost != host)) return
                        if (!it.isSuccessful) {
                            postState(status = "Roku rejected ${key.label} (HTTP ${it.code})")
                        }
                    }
                }
            }
        )
    }

    override fun launchApp(app: TvApp) {
        val host = connectedHost
        if (host == null) {
            postState(status = "Not connected", isConnected = false)
            return
        }
        val appId = app.toRokuAppId()
        if (appId == null) {
            postState(status = "${app.label} not supported on ${brand.displayName}")
            return
        }
        val url = buildRokuUrl(host, "launch/$appId") ?: return
        val connectionId = activeConnectionId.incrementAndGet()
        val request =
            Request
                .Builder()
                .url(url)
                .post(ByteArray(0).toRequestBody(null))
                .build()
        client.newCall(request).enqueue(
            object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if ((connectionId != activeConnectionId.get()) || (connectedHost != host)) return
                    postState(status = "Launch failed: ${e.message ?: "network error"}", isConnected = false)
                    connectedHost = null
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use {
                        if ((connectionId != activeConnectionId.get()) || (connectedHost != host)) return
                        if (!it.isSuccessful) {
                            postState(status = "${app.label} may not be installed (HTTP ${it.code})")
                        }
                    }
                }
            }
        )
    }

    override fun sendText(text: String) {
        val host = connectedHost
        if (host == null) {
            postState(status = "Not connected", isConnected = false)
            return
        }
        if (text.isBlank()) return
        val url = buildRokuUrl(host, "input/literal") ?: return
        val payload = buildRokuLiteralInputPayload(text).toRequestBody("application/json".toMediaType())
        val connectionId = activeConnectionId.incrementAndGet()
        val request =
            Request
                .Builder()
                .url(url)
                .post(payload)
                .build()
        client.newCall(request).enqueue(
            object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if ((connectionId != activeConnectionId.get()) || (connectedHost != host)) return
                    postState(status = "Text failed: ${e.message ?: "network error"}", isConnected = false)
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use {
                        if ((connectionId != activeConnectionId.get()) || (connectedHost != host)) return
                        if (!it.isSuccessful) {
                            // Roku rejects literal input on some firmware/models.
                            postState(status = "Roku rejected text (HTTP ${it.code}) — use the TV's own keyboard")
                        } else {
                            postState(status = "Sent text to TV")
                        }
                    }
                }
            }
        )
    }

    override fun close() {
        activeConnectionId.incrementAndGet()
        connectedHost = null
        mainHandler.removeCallbacksAndMessages(null)
        client.dispatcher.cancelAll()
        client.connectionPool.evictAll()
        client.dispatcher.executorService.shutdown()
    }
}
