package com.example.universalremote.tv.samsung

import android.os.Handler
import android.os.Looper
import android.util.Base64
import com.example.universalremote.tv.CertPinStore
import com.example.universalremote.tv.InMemoryCertPinStore
import com.example.universalremote.tv.LanTlsClient
import com.example.universalremote.tv.RemoteKey
import com.example.universalremote.tv.TvApp
import com.example.universalremote.tv.TvBrand
import com.example.universalremote.tv.TvCapabilities
import com.example.universalremote.tv.TvConnectionState
import com.example.universalremote.tv.TvRemoteClient
import com.example.universalremote.tv.TvRemoteListener
import com.example.universalremote.tv.certMismatchStatus
import com.example.universalremote.tv.connectionFailureMessage
import com.example.universalremote.tv.normalizeHost
import java.util.concurrent.atomic.AtomicLong
import okhttp3.HttpUrl
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject

private const val SAMSUNG_WS_PORT = 8002
private const val SAMSUNG_WS_PATH = "api/v2/channels/samsung.remote.control"
private const val APP_NAME = "UniversalRemote"

private val SAMSUNG_KEY_MAP: Map<RemoteKey, String> =
    mapOf(
        RemoteKey.POWER to "KEY_POWER",
        RemoteKey.MUTE to "KEY_MUTE",
        RemoteKey.UP to "KEY_UP",
        RemoteKey.DOWN to "KEY_DOWN",
        RemoteKey.LEFT to "KEY_LEFT",
        RemoteKey.RIGHT to "KEY_RIGHT",
        RemoteKey.OK to "KEY_ENTER",
        RemoteKey.BACK to "KEY_RETURN",
        RemoteKey.HOME to "KEY_HOME",
        RemoteKey.VOLUME_UP to "KEY_VOLUP",
        RemoteKey.VOLUME_DOWN to "KEY_VOLDOWN",
        RemoteKey.CHANNEL_UP to "KEY_CHUP",
        RemoteKey.CHANNEL_DOWN to "KEY_CHDOWN"
    )

internal fun RemoteKey.toSamsungKeyCode(): String? = SAMSUNG_KEY_MAP[this]

private val SAMSUNG_APP_IDS: Map<TvApp, String> =
    mapOf(
        // Samsung app IDs differ by country/region. These are the US/NA values;
        // a mismatched ID makes the TV silently ignore the launch request.
        TvApp.NETFLIX to "3201907018807",
        TvApp.YOUTUBE to "111299001912",
        TvApp.PRIME_VIDEO to "3201910019365",
        TvApp.DISNEY_PLUS to "3201901017640"
    )

internal fun TvApp.toSamsungAppId(): String? = SAMSUNG_APP_IDS[this]

internal sealed interface SamsungEvent {
    data class Connected(val token: String?) : SamsungEvent

    data object Unauthorized : SamsungEvent

    data object TimedOut : SamsungEvent

    data class Error(val message: String) : SamsungEvent

    data object Ignored : SamsungEvent

    data class Unknown(val event: String?) : SamsungEvent
}

internal fun buildSamsungRemoteUrl(rawHost: String, encodedAppName: String, token: String? = null): String? {
    val host = normalizeHost(rawHost) ?: return null
    val httpUrl =
        runCatching {
            HttpUrl
                .Builder()
                .scheme("https")
                .host(host)
                .port(SAMSUNG_WS_PORT)
                .addPathSegments(SAMSUNG_WS_PATH)
                .addQueryParameter("name", encodedAppName)
                .apply {
                    if (!token.isNullOrBlank()) {
                        addQueryParameter("token", token)
                    }
                }.build()
        }.getOrNull() ?: return null
    return httpUrl.toString().replaceFirst("https://", "wss://")
}

internal fun buildKeyPayload(keyCode: String): String {
    val escapedKey =
        keyCode
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
    return """
        {
          "method": "ms.remote.control",
          "params": {
            "Cmd": "Click",
            "DataOfCmd": "$escapedKey",
            "Option": "false",
            "TypeOfRemote": "SendRemoteKey"
          }
        }
    """.trimIndent()
}

internal fun buildSamsungAppLaunchPayload(appId: String): String {
    val escapedId =
        appId
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
    return """
        {
          "method": "ms.channel.emit",
          "params": {
            "event": "ed.apps.launch",
            "to": "host",
            "data": {
              "action_type": "DEEP_LINK",
              "appId": "$escapedId"
            }
          }
        }
    """.trimIndent()
}

internal fun parseSamsungEvent(rawJson: String): SamsungEvent {
    val json =
        runCatching { JSONObject(rawJson) }.getOrNull()
            ?: return SamsungEvent.Unknown(null)
    val event = json.optString("event").ifBlank { null }
    val data = json.optJSONObject("data")
    return when (event) {
        "ms.channel.connect" -> {
            val token = data?.optString("token")?.ifBlank { null }
            SamsungEvent.Connected(token)
        }
        "ms.channel.unauthorized" -> SamsungEvent.Unauthorized
        "ms.channel.timeOut" -> SamsungEvent.TimedOut
        "ms.error" -> {
            val message =
                data?.optString("message")?.ifBlank { null }
                    ?: "TV returned an error"
            SamsungEvent.Error(message)
        }
        "ms.channel.clientConnect", "ms.channel.clientDisconnect" -> SamsungEvent.Ignored
        else -> SamsungEvent.Unknown(event)
    }
}

class SamsungRemoteClient(private val listener: TvRemoteListener, pinStore: CertPinStore = InMemoryCertPinStore()) :
    TvRemoteClient {
    override val brand: TvBrand = TvBrand.SAMSUNG

    override val capabilities: TvCapabilities =
        TvCapabilities(
            supportsWakeOnLan = true,
            supportsTextInput = false,
            supportsAppLaunch = true
        )

    @Volatile
    private var socket: WebSocket? = null
    private val activeConnectionId = AtomicLong(0L)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val lanTlsClient =
        LanTlsClient(
            pinStore = pinStore,
            onPinMismatch = { host ->
                postState(
                    status = certMismatchStatus(host),
                    isConnected = false,
                    certMismatchHost = host
                )
            }
        )

    @Volatile
    private var lastState = TvConnectionState()

    private fun postState(
        status: String,
        isConnected: Boolean = lastState.isConnected,
        certMismatchHost: String? = lastState.certMismatchHost
    ) {
        val next =
            TvConnectionState(
                status = status,
                isConnected = isConnected,
                certMismatchHost = certMismatchHost
            )
        lastState = next
        mainHandler.post { listener.onStateChanged(next) }
    }

    override fun connect(rawIp: String, token: String?) {
        val host = normalizeHost(rawIp)
        if (host == null) {
            postState(status = "Enter a valid TV IP address", isConnected = false)
            return
        }
        val appNameB64 =
            Base64.encodeToString(
                APP_NAME.toByteArray(Charsets.UTF_8),
                Base64.NO_WRAP
            )
        val url = buildSamsungRemoteUrl(host, appNameB64, token)
        val request =
            url?.let {
                runCatching { Request.Builder().url(it).build() }.getOrNull()
            }
        if (request == null) {
            postState(status = "Invalid TV IP address", isConnected = false)
            return
        }

        val connectionId = activeConnectionId.incrementAndGet()
        val previousSocket = socket
        socket = null
        previousSocket?.cancel()

        postState(status = "Connecting to $host...", isConnected = false, certMismatchHost = null)

        val newSocket =
            lanTlsClient.clientForHost(host).newWebSocket(
                request,
                object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        if (connectionId != activeConnectionId.get()) return
                        postState(
                            status = "Check your TV — accept the \"Allow device connection\" prompt to pair",
                            isConnected = true
                        )
                    }

                    override fun onMessage(webSocket: WebSocket, text: String) {
                        if (connectionId != activeConnectionId.get()) return
                        when (val event = parseSamsungEvent(text)) {
                            is SamsungEvent.Connected -> {
                                mainHandler.post {
                                    event.token?.let {
                                        listener.onTokenReceived(brand, host, it)
                                    }
                                }
                                postState(status = "Connected to $host", isConnected = true)
                            }
                            SamsungEvent.Unauthorized -> {
                                postState(status = "Pairing rejected on TV", isConnected = false)
                            }
                            SamsungEvent.TimedOut -> {
                                postState(status = "Pairing timed out", isConnected = false)
                            }
                            is SamsungEvent.Error -> {
                                postState(status = "TV error: ${event.message}")
                            }
                            SamsungEvent.Ignored -> Unit
                            is SamsungEvent.Unknown -> {
                                val label = event.event ?: "message"
                                postState(status = "TV sent $label")
                            }
                        }
                    }

                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                        if (connectionId != activeConnectionId.get()) return
                        socket = null
                        postState(
                            status = connectionFailureMessage(lastState.certMismatchHost, t.message),
                            isConnected = false
                        )
                    }

                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                        if (connectionId != activeConnectionId.get()) return
                        socket = null
                        postState(status = "Disconnected", isConnected = false)
                    }
                }
            )

        if (connectionId == activeConnectionId.get()) {
            socket = newSocket
        } else {
            newSocket.cancel()
        }
    }

    override fun disconnect() {
        activeConnectionId.incrementAndGet()
        val existing = socket
        socket = null
        existing?.close(1000, "Disconnected by user")
        postState(status = "Disconnected", isConnected = false)
    }

    override fun close() {
        activeConnectionId.incrementAndGet()
        val existing = socket
        socket = null
        existing?.cancel()
        mainHandler.removeCallbacksAndMessages(null)
        lanTlsClient.shutdown()
    }

    override fun sendKey(key: RemoteKey) {
        val keyCode = key.toSamsungKeyCode()
        if (keyCode == null) {
            postState(status = "${key.label} not supported on ${brand.displayName}")
            return
        }
        val sent = socket?.send(buildKeyPayload(keyCode)) ?: false
        if (!sent) {
            postState(status = "Not connected", isConnected = false)
        }
    }

    override fun sendText(text: String) {
        val socket = socket
        if (socket == null) {
            postState(status = "Not connected", isConnected = false)
            return
        }
        if (text.isBlank()) return
        // Tizen's remote-control socket exposes only KEY_ codes (no per-character
        // text method), so typing has to happen through the TV's own keyboard.
        // Pressing OK/Enter on the TV opens its on-screen keyboard.
        postState(status = "Samsung TVs have no remote text API — use the TV's on-screen keyboard")
    }

    override fun launchApp(app: TvApp) {
        val appId = app.toSamsungAppId()
        if (appId == null) {
            postState(status = "${app.label} not supported on ${brand.displayName}")
            return
        }
        val sent = socket?.send(buildSamsungAppLaunchPayload(appId)) ?: false
        if (!sent) {
            postState(status = "Not connected", isConnected = false)
            return
        }
        // Samsung returns no confirmation for a launch, and its app IDs are
        // region-specific, so a missing app is indistinguishable from success.
        postState(status = "Launching ${app.label}… if nothing opens, it may not be installed in your region")
    }
}
