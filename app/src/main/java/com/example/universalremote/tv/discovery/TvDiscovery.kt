package com.example.universalremote.tv.discovery

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.example.universalremote.tv.DiscoveredTv
import com.example.universalremote.tv.TvBrand
import com.example.universalremote.tv.isLocalLanIp
import com.example.universalremote.tv.normalizeHost
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URI
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

private const val SSDP_ADDRESS = "239.255.255.250"
private const val SSDP_PORT = 1900
private const val SCAN_WINDOW_MS = 3500L
private const val ANDROID_TV_MDNS_TYPE = "_androidtvremote2._tcp."

private val SEARCH_TARGETS =
    listOf(
        "roku:ecp",
        "urn:samsung.com:device:RemoteControlReceiver:1",
        "urn:lge-com:service:webos-second-screen:1",
        "ssdp:all"
    )

internal data class SsdpResponse(
    val host: String,
    val location: String?,
    val st: String,
    val server: String,
    val usn: String
)

internal fun parseSsdpResponse(rawPacket: String, fallbackHost: String): SsdpResponse? {
    val lines = rawPacket.split("\r\n", "\n")
    val headers = mutableMapOf<String, String>()
    for (line in lines.drop(1)) {
        val colon = line.indexOf(':')
        if (colon <= 0) continue
        val key = line.substring(0, colon).trim().lowercase()
        val value = line.substring(colon + 1).trim()
        if (key.isNotEmpty() && value.isNotEmpty()) {
            headers[key] = value
        }
    }
    val location = headers["location"]
    val locationHost =
        location?.let { loc ->
            runCatching { URI(loc).host }.getOrNull()
        }
    val host = normalizeHost(locationHost ?: fallbackHost) ?: return null
    if (!isLocalLanIp(host)) return null
    return SsdpResponse(
        host = host,
        location = location,
        st = headers["st"].orEmpty(),
        server = headers["server"].orEmpty(),
        usn = headers["usn"].orEmpty()
    )
}

internal fun classifySsdpTv(response: SsdpResponse): DiscoveredTv? {
    val combined =
        "${response.st} ${response.server} ${response.usn} ${response.location.orEmpty()}"
            .lowercase()
    return when {
        "roku:ecp" in combined || "roku" in combined ->
            DiscoveredTv(
                name = "Roku (${response.host})",
                host = response.host,
                brand = TvBrand.ROKU
            )
        "samsung.com:device:remotecontrolreceiver" in combined ||
            (
                "samsung" in combined &&
                    (
                        ":8001" in combined ||
                            ":8002" in combined ||
                            "tizen" in combined ||
                            "ue" in combined ||
                            "qn" in combined ||
                            "un" in combined
                        )
                ) -> {
            DiscoveredTv(
                name = "Samsung TV (${response.host})",
                host = response.host,
                brand = TvBrand.SAMSUNG
            )
        }
        "webos-second-screen" in combined || "webos" in combined || "lge-com" in combined -> {
            DiscoveredTv(
                name = "LG webOS (${response.host})",
                host = response.host,
                brand = TvBrand.LG_WEBOS
            )
        }
        else -> null
    }
}

class SsdpTvDiscovery(context: Context) {
    private val appContext = context.applicationContext
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scanning = AtomicBoolean(false)
    private val nsdManager = appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private var activeNsdListener: NsdManager.DiscoveryListener? = null

    fun scan(onDeviceFound: (DiscoveredTv) -> Unit, onComplete: (foundCount: Int, error: String?) -> Unit) {
        if (!scanning.compareAndSet(false, true)) return
        executor.execute {
            val found = linkedMapOf<String, DiscoveredTv>()
            val foundLock = Any()
            var multicastLock: WifiManager.MulticastLock? = null
            var errorMessage: String? = null

            fun recordDevice(tv: DiscoveredTv) {
                val added =
                    synchronized(foundLock) {
                        val key = "${tv.brand.name}:${tv.host}"
                        found.putIfAbsent(key, tv) == null
                    }
                if (added) {
                    mainHandler.post { onDeviceFound(tv) }
                }
            }

            startAndroidTvMdnsScan(::recordDevice)

            try {
                val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                multicastLock =
                    wifiManager?.createMulticastLock("universal_remote_ssdp")?.apply {
                        setReferenceCounted(false)
                        runCatching { acquire() }
                    }

                val group = InetAddress.getByName(SSDP_ADDRESS)
                DatagramSocket().use { socket ->
                    socket.soTimeout = 450
                    SEARCH_TARGETS.forEach { target ->
                        val query =
                            buildString {
                                append("M-SEARCH * HTTP/1.1\r\n")
                                append("HOST: $SSDP_ADDRESS:$SSDP_PORT\r\n")
                                append("MAN: \"ssdp:discover\"\r\n")
                                append("MX: 2\r\n")
                                append("ST: $target\r\n")
                                append("\r\n")
                            }.toByteArray(Charsets.UTF_8)
                        socket.send(DatagramPacket(query, query.size, group, SSDP_PORT))
                    }

                    val buffer = ByteArray(4096)
                    val deadline = System.currentTimeMillis() + SCAN_WINDOW_MS
                    while (System.currentTimeMillis() < deadline && scanning.get()) {
                        try {
                            val packet = DatagramPacket(buffer, buffer.size)
                            socket.receive(packet)
                            val raw = String(packet.data, packet.offset, packet.length, Charsets.UTF_8)
                            val senderIp = packet.address?.hostAddress.orEmpty()
                            val parsed = parseSsdpResponse(raw, senderIp) ?: continue
                            val tv = classifySsdpTv(parsed) ?: continue
                            recordDevice(tv)
                        } catch (_: SocketTimeoutException) {
                            // Continue until scan window expires
                        }
                    }
                }
            } catch (e: IOException) {
                errorMessage = e.message ?: "Scan failed"
            } finally {
                stopAndroidTvMdnsScan()
                runCatching { multicastLock?.release() }
                scanning.set(false)
                val count = synchronized(foundLock) { found.size }
                mainHandler.post { onComplete(count, errorMessage) }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun startAndroidTvMdnsScan(onTv: (DiscoveredTv) -> Unit) {
        val manager = nsdManager ?: return
        stopAndroidTvMdnsScan()
        val discoveryListener =
            object : NsdManager.DiscoveryListener {
                override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) = Unit

                override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) = Unit

                override fun onDiscoveryStarted(serviceType: String?) = Unit

                override fun onDiscoveryStopped(serviceType: String?) = Unit

                override fun onServiceLost(serviceInfo: NsdServiceInfo?) = Unit

                override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                    runCatching {
                        manager.resolveService(
                            serviceInfo,
                            object : NsdManager.ResolveListener {
                                override fun onResolveFailed(info: NsdServiceInfo?, errorCode: Int) = Unit

                                override fun onServiceResolved(info: NsdServiceInfo) {
                                    val host =
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                            info.hostAddresses.firstOrNull()?.hostAddress
                                        } else {
                                            info.host?.hostAddress
                                        } ?: return
                                    if (!isLocalLanIp(host)) return
                                    val name =
                                        info.serviceName?.takeIf { it.isNotBlank() }
                                            ?: "Android TV ($host)"
                                    onTv(
                                        DiscoveredTv(
                                            name = name,
                                            host = host,
                                            brand = TvBrand.ANDROID_TV
                                        )
                                    )
                                }
                            }
                        )
                    }
                }
            }
        activeNsdListener = discoveryListener
        runCatching {
            manager.discoverServices(
                ANDROID_TV_MDNS_TYPE,
                NsdManager.PROTOCOL_DNS_SD,
                discoveryListener
            )
        }
    }

    private fun stopAndroidTvMdnsScan() {
        val listener = activeNsdListener ?: return
        activeNsdListener = null
        runCatching { nsdManager?.stopServiceDiscovery(listener) }
    }

    fun close() {
        scanning.set(false)
        stopAndroidTvMdnsScan()
        mainHandler.removeCallbacksAndMessages(null)
        executor.shutdownNow()
    }
}
