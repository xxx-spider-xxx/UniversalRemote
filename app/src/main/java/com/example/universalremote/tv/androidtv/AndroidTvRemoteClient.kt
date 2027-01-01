package com.example.universalremote.tv.androidtv

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Base64
import com.example.universalremote.tv.RemoteKey
import com.example.universalremote.tv.TvApp
import com.example.universalremote.tv.TvBrand
import com.example.universalremote.tv.TvCapabilities
import com.example.universalremote.tv.TvConnectionState
import com.example.universalremote.tv.TvRemoteClient
import com.example.universalremote.tv.TvRemoteListener
import com.example.universalremote.tv.isLocalLanIp
import com.example.universalremote.tv.normalizeHost
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.security.KeyStore
import java.security.MessageDigest
import java.security.Principal
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import javax.net.ssl.KeyManager
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509KeyManager
import javax.net.ssl.X509TrustManager

private const val PAIRING_PORT = 6467
private const val REMOTE_PORT = 6466
private const val PAIRING_PROTOCOL_VERSION = 2L
private const val STATUS_OK = 200L
private const val ENCODING_TYPE_HEX = 3L
private const val ROLE_TYPE_INPUT = 1L
private const val KEY_DIRECTION_SHORT = 3L
private const val ACTIVE_FEATURES = 622L

// Android KeyEvent.KEYCODE_* values used by Android TV Remote Protocol v2
private val ANDROID_TV_KEY_CODES: Map<RemoteKey, Int> =
    mapOf(
        RemoteKey.POWER to 26,
        RemoteKey.MUTE to 164,
        RemoteKey.UP to 19,
        RemoteKey.DOWN to 20,
        RemoteKey.LEFT to 21,
        RemoteKey.RIGHT to 22,
        RemoteKey.OK to 23,
        RemoteKey.BACK to 4,
        RemoteKey.HOME to 3,
        RemoteKey.VOLUME_UP to 24,
        RemoteKey.VOLUME_DOWN to 25,
        RemoteKey.CHANNEL_UP to 166,
        RemoteKey.CHANNEL_DOWN to 167
    )

private val ANDROID_TV_APP_LINKS: Map<TvApp, String> =
    mapOf(
        TvApp.NETFLIX to "https://www.netflix.com/title",
        TvApp.YOUTUBE to "https://www.youtube.com",
        TvApp.PRIME_VIDEO to "https://app.primevideo.com",
        TvApp.DISNEY_PLUS to "https://www.disneyplus.com"
    )

internal fun RemoteKey.toAndroidTvKeyCode(): Int? = ANDROID_TV_KEY_CODES[this]

internal fun TvApp.toAndroidTvAppLink(): String? = ANDROID_TV_APP_LINKS[this]

/**
 * Android KeyEvent key codes, used to type text on Android TV by injecting
 * one key event per character. Android TV Remote has no dedicated "type string"
 * message, so character-by-character key injection is the supported route.
 */
internal fun charToAndroidTvKeyCode(char: Char): Int? = when {
    char.isDigit() -> char.code - '0'.code + 7 // KEYCODE_0..9 = 7..16
    char.isLetter() -> char.lowercaseChar().code - 'a'.code + 29 // KEYCODE_A..Z = 29..54
    char == ' ' -> 62 // KEYCODE_SPACE
    char == '.' -> 76 // KEYCODE_PERIOD
    char == ',' -> 55 // KEYCODE_COMMA
    char == '-' -> 69 // KEYCODE_MINUS
    char == '/' -> 75 // KEYCODE_SLASH
    char == '@' -> 71 // KEYCODE_AT
    else -> null
}

internal fun buildPairingRequestMessage(clientName: String = "UniversalRemote"): ByteArray = encodeProto {
    writeVarintField(1, PAIRING_PROTOCOL_VERSION)
    writeVarintField(2, STATUS_OK)
    writeMessageField(10) {
        writeStringField(1, "androidtvremote")
        writeStringField(2, clientName)
    }
}

internal fun buildPairingOptionMessage(): ByteArray = encodeProto {
    writeVarintField(1, PAIRING_PROTOCOL_VERSION)
    writeVarintField(2, STATUS_OK)
    writeMessageField(20) {
        writeMessageField(1) {
            writeVarintField(1, ENCODING_TYPE_HEX)
            writeVarintField(2, 6L)
        }
        writeVarintField(3, ROLE_TYPE_INPUT)
    }
}

internal fun buildPairingConfigMessage(): ByteArray = encodeProto {
    writeVarintField(1, PAIRING_PROTOCOL_VERSION)
    writeVarintField(2, STATUS_OK)
    writeMessageField(30) {
        writeMessageField(1) {
            writeVarintField(1, ENCODING_TYPE_HEX)
            writeVarintField(2, 6L)
        }
        writeVarintField(2, ROLE_TYPE_INPUT)
    }
}

internal fun buildPairingSecretMessage(secret: ByteArray): ByteArray = encodeProto {
    writeVarintField(1, PAIRING_PROTOCOL_VERSION)
    writeVarintField(2, STATUS_OK)
    writeMessageField(40) {
        writeBytesField(1, secret)
    }
}

internal fun buildRemoteConfigureMessage(code1: Long = ACTIVE_FEATURES): ByteArray = encodeProto {
    writeMessageField(1) {
        writeVarintField(1, code1)
        writeMessageField(2) {
            writeStringField(1, "Android")
            writeStringField(2, "UniversalRemote")
            writeVarintField(3, 1L)
            writeStringField(4, "1")
            writeStringField(5, "com.example.universalremote")
            writeStringField(6, "1.0")
        }
    }
}

internal fun buildRemoteSetActiveMessage(active: Long = ACTIVE_FEATURES): ByteArray = encodeProto {
    writeMessageField(2) {
        writeVarintField(1, active)
    }
}

internal fun buildRemotePingResponse(val1: Long): ByteArray = encodeProto {
    writeMessageField(9) {
        writeVarintField(1, val1)
    }
}

internal fun buildRemoteKeyInject(keyCode: Int): ByteArray = encodeProto {
    writeMessageField(10) {
        writeVarintField(1, keyCode.toLong())
        writeVarintField(2, KEY_DIRECTION_SHORT)
    }
}

internal fun buildRemoteAppLinkLaunch(appLink: String): ByteArray = encodeProto {
    writeMessageField(90) {
        writeStringField(1, appLink)
    }
}

class AndroidTvRemoteClient(context: Context, private val listener: TvRemoteListener) : TvRemoteClient {
    override val brand: TvBrand = TvBrand.ANDROID_TV

    override val capabilities: TvCapabilities =
        TvCapabilities(
            supportsWakeOnLan = true,
            supportsTextInput = true,
            supportsAppLaunch = true
        )

    private val storageDir: File = context.applicationContext.filesDir
    private val ioExecutor = Executors.newCachedThreadPool()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val activeConnectionId = AtomicLong(0L)
    private val pinnedCerts = ConcurrentHashMap<String, String>()
    private val writeLock = Any()

    @Volatile
    private var identity: ClientIdentity? = null

    @Volatile
    private var activeSocket: SSLSocket? = null

    @Volatile
    private var pairingServerCert: X509Certificate? = null

    @Volatile
    private var pairingHost: String? = null

    @Volatile
    private var remoteReady = false

    @Volatile
    private var lastState = TvConnectionState()

    private fun postState(
        status: String,
        isConnected: Boolean = lastState.isConnected,
        requiresPinPairing: Boolean = false,
        pinPromptMessage: String? = null
    ) {
        val next =
            TvConnectionState(
                status = status,
                isConnected = isConnected,
                requiresPinPairing = requiresPinPairing,
                pinPromptMessage = pinPromptMessage
            )
        lastState = next
        mainHandler.post { listener.onStateChanged(next) }
    }

    private fun ensureIdentity(): ClientIdentity {
        identity?.let { return it }
        return synchronized(this) {
            identity ?: SelfSignedClientCert.loadOrCreate(storageDir).also { identity = it }
        }
    }

    @SuppressLint("CustomX509TrustManager")
    private fun createMutualTlsSocket(host: String, port: Int): SSLSocket {
        val (cert, pKey) = ensureIdentity()
        val keyManager =
            object : X509KeyManager {
                override fun getClientAliases(keyType: String?, issuers: Array<out Principal>?): Array<String> =
                    arrayOf("client")

                override fun chooseClientAlias(
                    keyType: Array<out String>?,
                    issuers: Array<out Principal>?,
                    socket: Socket?
                ): String = "client"

                override fun getServerAliases(keyType: String?, issuers: Array<out Principal>?): Array<String>? = null

                override fun chooseServerAlias(
                    keyType: String?,
                    issuers: Array<out Principal>?,
                    socket: Socket?
                ): String? = null

                override fun getCertificateChain(alias: String?): Array<X509Certificate> = arrayOf(cert)

                override fun getPrivateKey(alias: String?): PrivateKey = pKey
            }

        val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        factory.init(null as KeyStore?)
        val defaultTm =
            factory.trustManagers
                .asSequence()
                .filterIsInstance<X509TrustManager>()
                .first()

        val trustManager =
            object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {
                    defaultTm.checkClientTrusted(chain, authType)
                }

                override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
                    try {
                        defaultTm.checkServerTrusted(chain, authType)
                    } catch (e: CertificateException) {
                        if (!isLocalLanIp(host) || chain.isEmpty()) throw e
                        val digest = MessageDigest.getInstance("SHA-256").digest(chain[0].encoded)
                        val fingerprint = Base64.encodeToString(digest, Base64.NO_WRAP)
                        val existing = pinnedCerts.putIfAbsent(host, fingerprint)
                        if ((existing != null) && (existing != fingerprint)) {
                            throw CertificateException(
                                "Android TV certificate changed for $host. Restart the app if replaced.",
                                e
                            )
                        }
                    }
                }

                override fun getAcceptedIssuers(): Array<X509Certificate> = defaultTm.acceptedIssuers
            }

        val sslContext =
            SSLContext.getInstance("TLS").apply {
                init(arrayOf<KeyManager>(keyManager), arrayOf<TrustManager>(trustManager), SecureRandom())
            }
        val sslSocket = sslContext.socketFactory.createSocket() as SSLSocket
        sslSocket.connect(InetSocketAddress(host, port), 5000)
        sslSocket.startHandshake()
        return sslSocket
    }

    override fun connect(rawIp: String, token: String?) {
        val host = normalizeHost(rawIp)
        if (host == null) {
            postState(status = "Enter a valid Android TV IP address", isConnected = false)
            return
        }
        if (!isLocalLanIp(host)) {
            postState(status = "Android TV Remote only supports local LAN IPs", isConnected = false)
            return
        }

        val connectionId = activeConnectionId.incrementAndGet()
        closeActiveSocket()
        remoteReady = false
        pairingServerCert = null
        pairingHost = host

        postState(status = "Connecting to Android TV ($host)...", isConnected = false)
        ioExecutor.execute {
            val alreadyPaired = (token != null) && token.equals(host, ignoreCase = true)
            if (alreadyPaired) {
                val remoteOk = tryOpenRemoteChannel(host, connectionId)
                if (remoteOk || (connectionId != activeConnectionId.get())) return@execute
            }
            startPairingSession(host, connectionId)
        }
    }

    private fun startPairingSession(host: String, connectionId: Long) {
        try {
            postState(status = "Starting pairing with $host...", isConnected = false)
            val sslSocket = createMutualTlsSocket(host, PAIRING_PORT)
            if (connectionId != activeConnectionId.get()) {
                runCatching { sslSocket.close() }
                return
            }
            activeSocket = sslSocket
            pairingServerCert = sslSocket.session.peerCertificates.firstOrNull() as? X509Certificate

            val input = sslSocket.inputStream
            val output = sslSocket.outputStream

            writeFramedProto(output, buildPairingRequestMessage())
            val reqAck = decodeProto(readFramedProto(input))
            if (!reqAck.hasField(11)) {
                throw IllegalStateException("TV rejected pairing request")
            }

            writeFramedProto(output, buildPairingOptionMessage())
            readFramedProto(input) // PairingOption reply

            writeFramedProto(output, buildPairingConfigMessage())
            val cfgAck = decodeProto(readFramedProto(input))
            if (!cfgAck.hasField(31)) {
                throw IllegalStateException("TV rejected pairing configuration")
            }

            if (connectionId == activeConnectionId.get()) {
                postState(
                    status = "Enter pairing code shown on TV",
                    isConnected = false,
                    requiresPinPairing = true,
                    pinPromptMessage = "Enter the 6-character code displayed on $host:"
                )
            }
        } catch (e: Exception) {
            if (connectionId != activeConnectionId.get()) return
            closeActiveSocket()
            val msg = e.message?.takeIf { it.isNotBlank() } ?: "Pairing failed"
            postState(status = "Error: $msg", isConnected = false)
        }
    }

    override fun submitPairingCode(code: String) {
        val connectionId = activeConnectionId.get()
        val host = pairingHost
        val sslSocket = activeSocket
        val serverCert = pairingServerCert
        if (host == null || sslSocket == null || serverCert == null) {
            postState(status = "Pairing session expired — tap Connect again", isConnected = false)
            return
        }

        val clientCert = ensureIdentity().certificate
        val secretResult = computeAndroidTvPairingSecret(clientCert, serverCert, code)
        if (secretResult.isFailure) {
            postState(
                status = secretResult.exceptionOrNull()?.message ?: "Invalid pairing code",
                isConnected = false,
                requiresPinPairing = true,
                pinPromptMessage = "Code didn't match — enter the 6-character code on $host:"
            )
            return
        }

        ioExecutor.execute {
            try {
                val secret = secretResult.getOrThrow()
                synchronized(writeLock) {
                    writeFramedProto(sslSocket.outputStream, buildPairingSecretMessage(secret))
                }
                val ack = decodeProto(readFramedProto(sslSocket.inputStream))
                if (!ack.hasField(41)) {
                    throw IllegalStateException("TV rejected pairing secret")
                }
                mainHandler.post { listener.onTokenReceived(brand, host, host) }
                closeActiveSocket()
                if (connectionId != activeConnectionId.get()) return@execute
                val ok = tryOpenRemoteChannel(host, connectionId)
                if (!ok && connectionId == activeConnectionId.get()) {
                    postState(status = "Paired, but control channel failed", isConnected = false)
                }
            } catch (e: Exception) {
                if (connectionId != activeConnectionId.get()) return@execute
                closeActiveSocket()
                postState(
                    status = "Pairing error: ${e.message ?: "failed"}",
                    isConnected = false
                )
            }
        }
    }

    private fun tryOpenRemoteChannel(host: String, connectionId: Long): Boolean {
        return try {
            val sslSocket = createMutualTlsSocket(host, REMOTE_PORT)
            if (connectionId != activeConnectionId.get()) {
                runCatching { sslSocket.close() }
                return false
            }
            activeSocket = sslSocket
            remoteReady = true
            postState(status = "Connected to Android TV ($host)", isConnected = true)

            val input = sslSocket.inputStream
            while (connectionId == activeConnectionId.get() && !sslSocket.isClosed) {
                val msg = decodeProto(readFramedProto(input))
                when {
                    msg.hasField(1) -> {
                        val code1 = msg.getMessage(1)?.getVarint(1) ?: ACTIVE_FEATURES
                        sendFramed(sslSocket, buildRemoteConfigureMessage(code1))
                    }
                    msg.hasField(2) -> {
                        sendFramed(sslSocket, buildRemoteSetActiveMessage())
                    }
                    msg.hasField(8) -> {
                        val val1 = msg.getMessage(8)?.getVarint(1) ?: 0L
                        sendFramed(sslSocket, buildRemotePingResponse(val1))
                    }
                }
            }
            true
        } catch (e: Exception) {
            if (connectionId == activeConnectionId.get()) {
                val wasReady = remoteReady
                remoteReady = false
                closeActiveSocket()
                if (wasReady) {
                    postState(
                        status = "Error: ${e.message ?: "Disconnected"}",
                        isConnected = false
                    )
                }
            }
            false
        }
    }

    private fun sendFramed(sslSocket: SSLSocket, payload: ByteArray) {
        synchronized(writeLock) {
            writeFramedProto(sslSocket.outputStream, payload)
        }
    }

    override fun sendKey(key: RemoteKey) {
        val sslSocket = activeSocket
        if (sslSocket == null || !remoteReady) {
            postState(status = "Not connected", isConnected = false)
            return
        }
        val keyCode = key.toAndroidTvKeyCode()
        if (keyCode == null) {
            postState(status = "${key.label} not supported on ${brand.displayName}")
            return
        }
        val connectionId = activeConnectionId.get()
        ioExecutor.execute {
            runCatching {
                sendFramed(sslSocket, buildRemoteKeyInject(keyCode))
            }.onFailure { e ->
                if (connectionId == activeConnectionId.get()) {
                    postState(status = "Error: ${e.message ?: "send failed"}", isConnected = false)
                }
            }
        }
    }

    override fun sendText(text: String) {
        val sslSocket = activeSocket
        if (sslSocket == null || !remoteReady) {
            postState(status = "Not connected", isConnected = false)
            return
        }
        if (text.isBlank()) return
        val unsupported = text.filterNot { charToAndroidTvKeyCode(it) != null }
        val connectionId = activeConnectionId.get()
        ioExecutor.execute {
            val result =
                runCatching {
                    for (char in text) {
                        val keyCode = charToAndroidTvKeyCode(char) ?: continue
                        sendFramed(sslSocket, buildRemoteKeyInject(keyCode))
                    }
                }
            if (connectionId != activeConnectionId.get()) return@execute
            result
                .onFailure { e ->
                    postState(status = "Error: ${e.message ?: "send failed"}", isConnected = false)
                }.onSuccess {
                    val skipped = unsupported.take(8).map { it }.joinToString("")
                    val note =
                        if (unsupported.isEmpty()) {
                            "Sent text — focus a search box on the TV first"
                        } else {
                            "Sent text; unsupported characters skipped: $skipped"
                        }
                    postState(status = note)
                }
        }
    }

    override fun launchApp(app: TvApp) {
        val sslSocket = activeSocket
        if (sslSocket == null || !remoteReady) {
            postState(status = "Not connected", isConnected = false)
            return
        }
        val appLink = app.toAndroidTvAppLink()
        if (appLink == null) {
            postState(status = "${app.label} not supported on ${brand.displayName}")
            return
        }
        val connectionId = activeConnectionId.get()
        ioExecutor.execute {
            runCatching {
                sendFramed(sslSocket, buildRemoteAppLinkLaunch(appLink))
            }.onFailure { e ->
                if (connectionId == activeConnectionId.get()) {
                    postState(status = "Error: ${e.message ?: "launch failed"}", isConnected = false)
                }
            }
        }
    }

    private fun closeActiveSocket() {
        val existing = activeSocket
        activeSocket = null
        remoteReady = false
        runCatching { existing?.close() }
    }

    override fun disconnect() {
        activeConnectionId.incrementAndGet()
        closeActiveSocket()
        postState(status = "Disconnected", isConnected = false)
    }

    override fun close() {
        activeConnectionId.incrementAndGet()
        closeActiveSocket()
        mainHandler.removeCallbacksAndMessages(null)
        ioExecutor.shutdownNow()
    }
}
