package com.example.universalremote.tv.lg

import android.os.Handler
import android.os.Looper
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
import com.example.universalremote.tv.allowsPlainHttpFallback
import com.example.universalremote.tv.certMismatchStatus
import com.example.universalremote.tv.connectionFailureMessage
import com.example.universalremote.tv.isLocalLanIp
import com.example.universalremote.tv.normalizeHost
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject

private const val LG_WS_PORT = 3000
private const val LG_WSS_PORT = 3001
private const val REGISTER_ID = "register_0"
private const val POINTER_SOCKET_ID = "pointer_socket_1"

internal sealed interface LgKeyCommand {
    data class Ssap(val uri: String, val payload: JSONObject? = null) : LgKeyCommand

    data class PointerButton(val name: String) : LgKeyCommand
}

internal fun RemoteKey.toLgCommand(muted: Boolean): LgKeyCommand = when (this) {
    RemoteKey.POWER -> LgKeyCommand.Ssap("ssap://system/turnOff")
    RemoteKey.MUTE ->
        LgKeyCommand.Ssap(
            "ssap://audio/setMute",
            JSONObject().put("mute", !muted)
        )
    RemoteKey.VOLUME_UP -> LgKeyCommand.Ssap("ssap://audio/volumeUp")
    RemoteKey.VOLUME_DOWN -> LgKeyCommand.Ssap("ssap://audio/volumeDown")
    RemoteKey.CHANNEL_UP -> LgKeyCommand.Ssap("ssap://tv/channelUp")
    RemoteKey.CHANNEL_DOWN -> LgKeyCommand.Ssap("ssap://tv/channelDown")
    RemoteKey.HOME -> LgKeyCommand.PointerButton("HOME")
    RemoteKey.BACK -> LgKeyCommand.PointerButton("BACK")
    RemoteKey.UP -> LgKeyCommand.PointerButton("UP")
    RemoteKey.DOWN -> LgKeyCommand.PointerButton("DOWN")
    RemoteKey.LEFT -> LgKeyCommand.PointerButton("LEFT")
    RemoteKey.RIGHT -> LgKeyCommand.PointerButton("RIGHT")
    RemoteKey.OK -> LgKeyCommand.PointerButton("ENTER")
}

private val LG_APP_IDS: Map<TvApp, String> =
    mapOf(
        TvApp.NETFLIX to "netflix",
        TvApp.YOUTUBE to "youtube.leanback.v4",
        TvApp.PRIME_VIDEO to "amazon",
        TvApp.DISNEY_PLUS to "com.disney.disneyplus-prod"
    )

internal fun TvApp.toLgAppId(): String? = LG_APP_IDS[this]

internal fun buildLgTextInputPayload(text: String): String {
    val payload =
        JSONObject()
            .put("type", "text")
            .put("text", text)
            .put("showCursor", true)
            .put("inputMethod", "text")
            .put("sendAsEnter", false)
            .put("cursorColor", "#FFFFFF")
            .put("cursorFontColor", "#000000")
    return JSONObject()
        .put("id", "req_${System.currentTimeMillis()}")
        .put("type", "request")
        .put("uri", "ssap://textinput/inputText")
        .put("payload", payload)
        .toString()
}

internal fun buildLgPointerFrame(buttonName: String): String = "type:button\nname:$buttonName\n\n"

internal fun buildLgRegisterPayload(clientKey: String?): String {
    val permissions =
        JSONArray(
            listOf(
                "LAUNCH",
                "CONTROL_AUDIO",
                "CONTROL_POWER",
                "CONTROL_INPUT_TV",
                "CONTROL_INPUT_JOYSTICK",
                "CONTROL_MOUSE_AND_KEYBOARD",
                "READ_CURRENT_CHANNEL"
            )
        )
    val manifest =
        JSONObject()
            .put("manifestVersion", 1)
            .put("appVersion", "1.0")
            .put("permissions", permissions)
    val payload =
        JSONObject()
            .put("forcePairing", false)
            .put("pairingType", "PROMPT")
            .put("manifest", manifest)
    if (!clientKey.isNullOrBlank()) {
        payload.put("client-key", clientKey)
    }
    return JSONObject()
        .put("id", REGISTER_ID)
        .put("type", "register")
        .put("payload", payload)
        .toString()
}

internal fun buildLgRequestUrl(rawHost: String, useTls: Boolean): String? {
    val host = normalizeHost(rawHost) ?: return null
    if (!isLocalLanIp(host)) return null
    val scheme = if (useTls) "wss" else "ws"
    val port = if (useTls) LG_WSS_PORT else LG_WS_PORT
    val formattedHost = if (':' in host) "[$host]" else host
    return "$scheme://$formattedHost:$port"
}

class LgWebOsRemoteClient(private val listener: TvRemoteListener, pinStore: CertPinStore = InMemoryCertPinStore()) :
    TvRemoteClient {
    override val brand: TvBrand = TvBrand.LG_WEBOS

    override val capabilities: TvCapabilities =
        TvCapabilities(
            supportsWakeOnLan = true,
            supportsTextInput = true,
            supportsAppLaunch = true
        )

    private val plainClient = OkHttpClient()
    private val lanTlsClient =
        LanTlsClient(
            baseClient = plainClient,
            pinStore = pinStore,
            onPinMismatch = { host ->
                postState(
                    status = certMismatchStatus(host),
                    isConnected = false,
                    certMismatchHost = host
                )
            }
        )
    private val mainHandler = Handler(Looper.getMainLooper())
    private val activeConnectionId = AtomicLong(0L)
    private val nextRequestId = AtomicInteger(10)

    @Volatile
    private var socket: WebSocket? = null

    @Volatile
    private var pointerSocket: WebSocket? = null

    @Volatile
    private var isMuted = false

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
            postState(status = "Enter a valid LG TV IP address", isConnected = false)
            return
        }
        if (!isLocalLanIp(host)) {
            postState(status = "LG webOS only supports local LAN IPs", isConnected = false)
            return
        }
        val connectionId = activeConnectionId.incrementAndGet()
        closeSockets()
        postState(status = "Connecting to $host...", isConnected = false, certMismatchHost = null)
        // Try secure port 3001 first (modern webOS 4+), falling back to port 3000 (older webOS)
        openConnection(host, token, useTls = true, allowFallback = true, connectionId = connectionId)
    }

    private fun openConnection(
        host: String,
        token: String?,
        useTls: Boolean,
        allowFallback: Boolean,
        connectionId: Long
    ) {
        val url =
            buildLgRequestUrl(host, useTls) ?: run {
                postState(status = "Invalid LG TV IP address", isConnected = false)
                return
            }
        val request =
            runCatching { Request.Builder().url(url).build() }.getOrNull() ?: run {
                postState(status = "Invalid LG TV IP address", isConnected = false)
                return
            }
        val httpClient = if (useTls) lanTlsClient.clientForHost(host) else plainClient
        val ws =
            httpClient.newWebSocket(
                request,
                object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        if (connectionId != activeConnectionId.get()) return
                        postState(status = "Waiting for LG TV approval...", isConnected = true)
                        webSocket.send(buildLgRegisterPayload(token))
                    }

                    override fun onMessage(webSocket: WebSocket, text: String) {
                        if (connectionId != activeConnectionId.get()) return
                        handleMessage(webSocket, host, useTls, text, connectionId)
                    }

                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                        if (connectionId != activeConnectionId.get()) return
                        socket = null
                        pointerSocket?.cancel()
                        pointerSocket = null
                        // A refused certificate is a decision for the user, not something to work
                        // around by dropping to the unencrypted port.
                        if (allowsPlainHttpFallback(allowFallback, useTls, lastState.certMismatchHost)) {
                            openConnection(
                                host = host,
                                token = token,
                                useTls = false,
                                allowFallback = false,
                                connectionId = connectionId
                            )
                            return
                        }
                        postState(
                            status = connectionFailureMessage(lastState.certMismatchHost, t.message),
                            isConnected = false
                        )
                    }

                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                        if (connectionId != activeConnectionId.get()) return
                        socket = null
                        pointerSocket?.cancel()
                        pointerSocket = null
                        postState(status = "Disconnected", isConnected = false)
                    }
                }
            )
        if (connectionId == activeConnectionId.get()) {
            socket = ws
        } else {
            ws.cancel()
        }
    }

    private fun handleMessage(
        webSocket: WebSocket,
        host: String,
        useTls: Boolean,
        rawText: String,
        connectionId: Long
    ) {
        val json = runCatching { JSONObject(rawText) }.getOrNull() ?: return
        val id = json.optString("id")
        val type = json.optString("type")
        val payload = json.optJSONObject("payload")

        if ((id == REGISTER_ID) && (type == "registered")) {
            val clientKey = payload?.optString("client-key")?.ifBlank { null }
            if (clientKey != null) {
                mainHandler.post { listener.onTokenReceived(brand, host, clientKey) }
            }
            postState(status = "Connected to LG TV ($host)", isConnected = true)
            requestPointerSocket(webSocket)
            return
        }
        if ((id == REGISTER_ID) && (type == "response")) {
            val pairingType = payload?.optString("pairingType")
            if (pairingType == "PROMPT") {
                postState(status = "Accept prompt on LG TV", isConnected = true)
            }
            return
        }
        if ((id == POINTER_SOCKET_ID) && (type == "response")) {
            val socketPath = payload?.optString("socketPath")?.ifBlank { null } ?: return
            openPointerSocket(host, useTls, socketPath, connectionId)
            return
        }
        if (type == "error") {
            val msg = json.optString("error").ifBlank { "LG TV error" }
            postState(status = "TV error: $msg")
        }
    }

    private fun requestPointerSocket(webSocket: WebSocket) {
        val msg =
            JSONObject()
                .put("id", POINTER_SOCKET_ID)
                .put("type", "request")
                .put("uri", "ssap://com.webos.service.networkinput/getPointerInputSocket")
                .toString()
        webSocket.send(msg)
    }

    private fun openPointerSocket(host: String, useTls: Boolean, socketPath: String, connectionId: Long) {
        val uriHost = runCatching { java.net.URI(socketPath).host }.getOrNull() ?: return
        if (!isLocalLanIp(uriHost)) return
        val request = runCatching { Request.Builder().url(socketPath).build() }.getOrNull() ?: return
        val httpClient =
            if (useTls || socketPath.startsWith("wss://")) {
                lanTlsClient.clientForHost(host)
            } else {
                plainClient
            }
        val oldPointer = pointerSocket
        pointerSocket = null
        oldPointer?.cancel()
        val ws =
            httpClient.newWebSocket(
                request,
                object : WebSocketListener() {
                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                        if ((connectionId == activeConnectionId.get()) && (pointerSocket === webSocket)) {
                            pointerSocket = null
                        }
                    }

                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                        if ((connectionId == activeConnectionId.get()) && (pointerSocket === webSocket)) {
                            pointerSocket = null
                        }
                    }
                }
            )
        if (connectionId == activeConnectionId.get()) {
            pointerSocket = ws
        } else {
            ws.cancel()
        }
    }

    override fun sendKey(key: RemoteKey) {
        val mainSocket = socket
        if (mainSocket == null) {
            postState(status = "Not connected", isConnected = false)
            return
        }
        when (val cmd = key.toLgCommand(isMuted)) {
            is LgKeyCommand.Ssap -> {
                if (key == RemoteKey.MUTE) isMuted = !isMuted
                val msg =
                    JSONObject()
                        .put("id", "req_${nextRequestId.incrementAndGet()}")
                        .put("type", "request")
                        .put("uri", cmd.uri)
                        .apply { cmd.payload?.let { put("payload", it) } }
                        .toString()
                if (!mainSocket.send(msg)) {
                    postState(status = "Not connected", isConnected = false)
                }
            }
            is LgKeyCommand.PointerButton -> {
                val ptr = pointerSocket
                if ((ptr == null) || !ptr.send(buildLgPointerFrame(cmd.name))) {
                    // Retry requesting the pointer socket on demand
                    requestPointerSocket(mainSocket)
                    postState(status = "Initializing TV navigation...")
                }
            }
        }
    }

    override fun launchApp(app: TvApp) {
        val mainSocket = socket
        if (mainSocket == null) {
            postState(status = "Not connected", isConnected = false)
            return
        }
        val appId = app.toLgAppId()
        if (appId == null) {
            postState(status = "${app.label} not supported on ${brand.displayName}")
            return
        }
        val msg =
            JSONObject()
                .put("id", "req_${nextRequestId.incrementAndGet()}")
                .put("type", "request")
                .put("uri", "ssap://system.launcher/launch")
                .put("payload", JSONObject().put("id", appId))
                .toString()
        if (!mainSocket.send(msg)) {
            postState(status = "Not connected", isConnected = false)
        }
    }

    override fun sendText(text: String) {
        val mainSocket = socket
        if (mainSocket == null) {
            postState(status = "Not connected", isConnected = false)
            return
        }
        if (text.isBlank()) return
        // Typing needs CONTROL_MOUSE_AND_KEYBOARD, which the register payload requests.
        if (!mainSocket.send(buildLgTextInputPayload(text))) {
            postState(status = "Not connected", isConnected = false)
            return
        }
        postState(status = "Sent text — focus a text field on the TV first")
    }

    private fun closeSockets() {
        val main = socket
        val ptr = pointerSocket
        socket = null
        pointerSocket = null
        ptr?.cancel()
        main?.cancel()
    }

    override fun disconnect() {
        activeConnectionId.incrementAndGet()
        val main = socket
        val ptr = pointerSocket
        socket = null
        pointerSocket = null
        ptr?.close(1000, "Disconnected")
        main?.close(1000, "Disconnected")
        postState(status = "Disconnected", isConnected = false)
    }

    override fun close() {
        activeConnectionId.incrementAndGet()
        closeSockets()
        mainHandler.removeCallbacksAndMessages(null)
        lanTlsClient.shutdown()
    }
}
