package com.example.universalremote

import android.app.Application
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import com.example.universalremote.tv.CertPinStore
import com.example.universalremote.tv.DiscoveredTv
import com.example.universalremote.tv.PrefsCertPinStore
import com.example.universalremote.tv.RemoteKey
import com.example.universalremote.tv.RemoteStyle
import com.example.universalremote.tv.SavedTv
import com.example.universalremote.tv.SavedTvStore
import com.example.universalremote.tv.TvApp
import com.example.universalremote.tv.TvBrand
import com.example.universalremote.tv.TvConnectionState
import com.example.universalremote.tv.TvRemoteClient
import com.example.universalremote.tv.TvRemoteListener
import com.example.universalremote.tv.androidtv.AndroidTvRemoteClient
import com.example.universalremote.tv.discovery.SsdpTvDiscovery
import com.example.universalremote.tv.ir.IrBlasterRemoteClient
import com.example.universalremote.tv.ir.IrProfile
import com.example.universalremote.tv.ir.hasConsumerIrEmitter
import com.example.universalremote.tv.lg.LgWebOsRemoteClient
import com.example.universalremote.tv.normalizeHost
import com.example.universalremote.tv.roku.RokuRemoteClient
import com.example.universalremote.tv.samsung.SamsungRemoteClient
import com.example.universalremote.tv.wol.WakeOnLan
import java.util.concurrent.Executors

private const val PREFS_NAME = "universal_remote_prefs"
private const val KEY_TV_IP = "tv_ip"
private const val KEY_TV_MAC = "tv_mac"
private const val KEY_TOKEN = "token"
private const val KEY_TOKEN_HOST = "token_host"
private const val KEY_BRAND = "brand"
private const val KEY_STYLE = "remote_style"
private const val KEY_IR_PROFILE = "ir_profile"
private const val KEY_LAST_CONNECTED_HOST = "last_connected_host"

class RemoteViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val discovery = SsdpTvDiscovery(application)
    private val certPinStore: CertPinStore = PrefsCertPinStore(prefs)
    private val savedTvStore = SavedTvStore(application)
    private val wolExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    val hasIrHardware: Boolean = hasConsumerIrEmitter(appContext)

    var selectedBrand by mutableStateOf(loadSavedBrand())
        private set

    var selectedStyle by mutableStateOf(loadSavedStyle(selectedBrand))
        private set

    var selectedIrProfile by mutableStateOf(loadSavedIrProfile())
        private set

    var tvIp by mutableStateOf(prefs.getString(ipKey(selectedBrand), null) ?: loadLegacyIp())
        private set

    var tvMac by mutableStateOf(prefs.getString(macKey(selectedBrand), "").orEmpty())
        private set

    var lastCommand by mutableStateOf("Ready")
        private set

    var connectionState by mutableStateOf(TvConnectionState())
        private set

    var isScanning by mutableStateOf(value = false)
        private set

    var scanMessage by mutableStateOf<String?>(null)
        private set

    var discoveredTvs by mutableStateOf<List<DiscoveredTv>>(emptyList())
        private set

    /** Every TV ever found or connected to, persisted across app launches. */
    var savedTvs by mutableStateOf<List<SavedTv>>(savedTvStore.savedTvs())
        private set

    val supportsWakeOnLan: Boolean
        get() = remoteClient.capabilities.supportsWakeOnLan

    val supportsTextInput: Boolean
        get() = remoteClient.capabilities.supportsTextInput

    val requiresHostAddress: Boolean
        get() = remoteClient.requiresHostAddress

    private val listener =
        object : TvRemoteListener {
            override fun onStateChanged(state: TvConnectionState) {
                connectionState = state
                // Remembering the last host we actually reached lets launch auto-reconnect
                // only when the previous session ended successfully, instead of hammering
                // a TV that is off every time the app opens.
                if (state.isConnected) {
                    val host = tvIp.trim().ifBlank { savedTvs.firstOrNull()?.host.orEmpty() }
                    if (host.isNotBlank()) {
                        prefs.edit { putString(KEY_LAST_CONNECTED_HOST, host) }
                    }
                }
            }

            override fun onTokenReceived(brand: TvBrand, host: String, token: String) {
                prefs.edit {
                    putString(tokenHostKey(brand), host)
                    putString(tokenKey(brand), token)
                }
                // Keyed by host as well, so reconnecting after an IP change keeps the token.
                savedTvStore.rememberPairingToken(host, token)
            }
        }

    private var remoteClient: TvRemoteClient =
        createClient(selectedBrand).also { client ->
            if (!client.requiresHostAddress) {
                client.connect("")
            }
        }

    /** Tracks whether the user deliberately picked a brand, so a scan may adopt one. */
    private var hasChosenBrand = prefs.contains(KEY_BRAND)

    init {
        restoreLastTv()
    }

    /**
     * Reconnects to a remembered TV on launch so a returning user lands on a working remote
     * instead of a disconnected screen. Falls back to the current brand's saved address.
     */
    private fun restoreLastTv() {
        val saved = savedTvs.firstOrNull() ?: return
        val savedStyle =
            saved.style?.let { name ->
                RemoteStyle.entries.firstOrNull { it.name == name }
            }
        if (saved.brand != selectedBrand) {
            switchBrand(saved.brand, overrideStyle = savedStyle ?: saved.brand.defaultStyle)
        } else if (savedStyle != null) {
            // Each remembered TV keeps its own remote look.
            selectedStyle = savedStyle
        }
        tvIp = prefs.getString(ipKey(saved.brand), null) ?: saved.host
        saved.macAddress?.let { mac ->
            tvMac = mac
            prefs.edit { putString(macKey(saved.brand), mac) }
        }
        val lastConnectedHost = prefs.getString(KEY_LAST_CONNECTED_HOST, null)
        if (lastConnectedHost.equals(saved.host, ignoreCase = true)) {
            // The previous session ended connected, so retrying is likely to work.
            connect()
        } else {
            // Never reached this TV before (or it was off last time): don't auto-dial it,
            // which would just show a failure on every launch.
            connectionState =
                connectionState.copy(
                    status = "TV ${saved.name.ifBlank { saved.host }} is not connected — tap Connect"
                )
        }
    }

    private fun loadSavedBrand(): TvBrand {
        val savedName = prefs.getString(KEY_BRAND, null)
        return TvBrand.entries.firstOrNull { it.name == savedName } ?: TvBrand.SAMSUNG
    }

    private fun loadSavedStyle(brand: TvBrand): RemoteStyle {
        val savedName = prefs.getString(KEY_STYLE, null)
        return RemoteStyle.entries.firstOrNull { it.name == savedName } ?: brand.defaultStyle
    }

    private fun loadSavedIrProfile(): IrProfile {
        val savedName = prefs.getString(KEY_IR_PROFILE, null)
        return IrProfile.entries.firstOrNull { it.name == savedName } ?: IrProfile.SAMSUNG
    }

    private fun loadLegacyIp(): String = if (selectedBrand ==
        TvBrand.SAMSUNG
    ) {
        prefs.getString(KEY_TV_IP, "").orEmpty()
    } else {
        ""
    }

    private fun createClient(brand: TvBrand): TvRemoteClient = when (brand) {
        TvBrand.SAMSUNG -> SamsungRemoteClient(listener, certPinStore)
        TvBrand.ROKU -> RokuRemoteClient(listener)
        TvBrand.LG_WEBOS -> LgWebOsRemoteClient(listener, certPinStore)
        TvBrand.ANDROID_TV -> AndroidTvRemoteClient(appContext, listener)
        TvBrand.IR_BLASTER -> IrBlasterRemoteClient(appContext, listener, selectedIrProfile)
    }

    private fun ipKey(brand: TvBrand): String = if (brand ==
        TvBrand.SAMSUNG
    ) {
        KEY_TV_IP
    } else {
        "${KEY_TV_IP}_${brand.name.lowercase()}"
    }

    private fun macKey(brand: TvBrand): String = "${KEY_TV_MAC}_${brand.name.lowercase()}"

    private fun tokenKey(brand: TvBrand): String = if (brand ==
        TvBrand.SAMSUNG
    ) {
        KEY_TOKEN
    } else {
        "${KEY_TOKEN}_${brand.name.lowercase()}"
    }

    private fun tokenHostKey(brand: TvBrand): String =
        if (brand == TvBrand.SAMSUNG) KEY_TOKEN_HOST else "${KEY_TOKEN_HOST}_${brand.name.lowercase()}"

    fun onTvIpChange(value: String) {
        tvIp = value
    }

    fun onTvMacChange(value: String) {
        tvMac = value
        prefs.edit { putString(macKey(selectedBrand), value.trim()) }
    }

    fun selectIrProfile(profile: IrProfile) {
        selectedIrProfile = profile
        prefs.edit { putString(KEY_IR_PROFILE, profile.name) }
        (remoteClient as? IrBlasterRemoteClient)?.setIrProfile(profile)
    }

    fun selectStyle(style: RemoteStyle) {
        selectedStyle = style
        prefs.edit { putString(KEY_STYLE, style.name) }
        if ((style != RemoteStyle.CLASSIC) && (style.defaultBrand != selectedBrand)) {
            switchBrand(style.defaultBrand, overrideStyle = style)
        }
    }

    fun selectBrand(brand: TvBrand) {
        if (brand == selectedBrand) return
        hasChosenBrand = true
        switchBrand(brand, overrideStyle = brand.defaultStyle)
    }

    private fun switchBrand(brand: TvBrand, overrideStyle: RemoteStyle) {
        remoteClient.close()
        selectedBrand = brand
        selectedStyle = overrideStyle
        remoteClient = createClient(brand)
        // Keep whatever the user typed if the new brand has no saved address yet;
        // a saved address for this brand always wins.
        tvIp = prefs.getString(ipKey(brand), null) ?: tvIp
        tvMac = prefs.getString(macKey(brand), "").orEmpty()
        connectionState = TvConnectionState()
        prefs.edit {
            putString(KEY_BRAND, brand.name)
            putString(KEY_STYLE, overrideStyle.name)
        }
        if (!remoteClient.requiresHostAddress) {
            remoteClient.connect("")
        }
    }

    fun scanWifi() {
        if (isScanning) return
        isScanning = true
        scanMessage = "Scanning local Wi-Fi..."
        // Only the transient scan set is cleared. Saved TVs are intentionally
        // kept, so a TV that simply isn't reachable this time stays available.
        discoveredTvs = emptyList()
        val liveScan = mutableListOf<DiscoveredTv>()
        discovery.scan(
            onDeviceFound = { tv ->
                if (liveScan.none { it.brand == tv.brand && it.host == tv.host }) {
                    liveScan += tv
                    discoveredTvs += tv
                    savedTvStore.remember(tv)
                    savedTvs = savedTvStore.savedTvs()
                    // A user who never picked a brand gets theirs adopted from discovery,
                    // rather than being stuck on the Samsung default.
                    if (!hasChosenBrand && tv.brand != selectedBrand) {
                        switchBrand(tv.brand, overrideStyle = tv.brand.defaultStyle)
                    }
                }
            }
        ) { count, error ->
            isScanning = false
            savedTvStore.saveAll(
                liveScan.map { SavedTv(name = it.name, host = it.host, brand = it.brand, macAddress = it.macAddress) }
            )
            savedTvs = savedTvStore.savedTvs()
            scanMessage =
                when {
                    error != null -> "Scan error: $error"
                    count == 0 -> "No new TVs found — saved TVs are still listed below"
                    count == 1 -> "Found 1 TV"
                    else -> "Found $count TVs"
                }
        }
    }

    fun selectDiscoveredTv(tv: DiscoveredTv) {
        // Restore this TV's own saved look rather than the brand default, so
        // switching between TVs keeps each one's remote styling.
        val savedStyle =
            savedTvs
                .firstOrNull { it.host.equals(tv.host, ignoreCase = true) }
                ?.style
                ?.let { name -> RemoteStyle.entries.firstOrNull { it.name == name } }
        if (tv.brand != selectedBrand) {
            switchBrand(tv.brand, overrideStyle = savedStyle ?: tv.brand.defaultStyle)
        } else if (savedStyle != null && savedStyle != selectedStyle) {
            selectedStyle = savedStyle
            prefs.edit { putString(KEY_STYLE, savedStyle.name) }
        }
        tvIp = tv.host
        tv.macAddress?.let { mac ->
            tvMac = mac
            prefs.edit { putString(macKey(selectedBrand), mac) }
        }
        savedTvStore.remember(tv)
        savedTvs = savedTvStore.savedTvs()
        connect()
    }

    /** Drops a TV from the saved list (and forgets its pairing token). */
    fun forgetSavedTv(tv: SavedTv) {
        val remaining = savedTvs.filterNot { it.key == tv.key }
        savedTvs = remaining
        discoveredTvs = discoveredTvs.filterNot { it.brand == tv.brand && it.host == tv.host }
        savedTvStore.forget(tv.host)
        // Also clear the legacy brand-scoped token if it belonged to this TV.
        if (legacyTokenHostFor(selectedBrand).equals(tv.host, ignoreCase = true)) {
            prefs.edit {
                remove(tokenKey(selectedBrand))
                remove(tokenHostKey(selectedBrand))
            }
        }
        certPinStore.remove(tv.host)
        savedTvStore.saveAll(remaining)
    }

    private fun legacyTokenHostFor(brand: TvBrand): String? = prefs.getString(tokenHostKey(brand), null)

    fun connect() {
        if (!remoteClient.requiresHostAddress) {
            remoteClient.connect("")
            return
        }
        val raw = tvIp.trim()
        if (raw.isEmpty()) {
            connectionState = connectionState.copy(status = "Enter TV IP address")
            return
        }
        val normalized = normalizeHost(raw)
        if (normalized == null) {
            connectionState = connectionState.copy(status = "Invalid TV IP address")
            return
        }
        tvIp = normalized
        prefs.edit {
            putString(ipKey(selectedBrand), normalized)
            putString(KEY_BRAND, selectedBrand.name)
        }
        savedTvStore.remember(
            DiscoveredTv(
                name = tvIp.ifBlank { savedTvs.firstOrNull { it.host == normalized }?.name.orEmpty() },
                host = normalized,
                brand = selectedBrand,
                macAddress = tvMac.trim().ifBlank { null }
            )
        )
        savedTvStore.rememberStyle(normalized, selectedStyle.name)
        savedTvs = savedTvStore.savedTvs()

        // Reuse the pairing token for this host regardless of any earlier IP, so a DHCP
        // lease change does not force the user to re-pair. Fall back to the legacy
        // brand-scoped token only when the host has no token stored yet.
        val tokenForHost = savedTvStore.pairingToken(normalized) ?: legacyTokenFor(selectedBrand, normalized)
        remoteClient.connect(normalized, tokenForHost)
    }

    private fun legacyTokenFor(brand: TvBrand, host: String): String? {
        val savedTokenHost = prefs.getString(tokenHostKey(brand), null)
        if (!host.equals(savedTokenHost, ignoreCase = true)) return null
        return prefs.getString(tokenKey(brand), null)
    }

    fun submitPairingCode(code: String) {
        remoteClient.submitPairingCode(code)
    }

    fun disconnect() {
        remoteClient.disconnect()
    }

    fun wakeTv() {
        val mac = tvMac.trim()
        if (mac.isEmpty()) {
            connectionState = connectionState.copy(status = "Enter TV MAC address to wake")
            return
        }
        connectionState = connectionState.copy(status = "Sending wake packet...")
        wolExecutor.execute {
            val result = WakeOnLan.send(mac)
            mainHandler.post {
                connectionState =
                    connectionState.copy(
                        status =
                        result.fold(
                            // The packet is fire-and-forget broadcast UDP: sending it proves nothing
                            // about whether the TV heard it, so don't claim success.
                            onSuccess = {
                                "Wake packet broadcast — if the TV stays off, its network card " +
                                    "isn't listening in standby (common on Wi-Fi)"
                            }
                        ) { err -> "Wake failed: ${err.message ?: "invalid MAC"}" }
                    )
            }
        }
    }

    fun sendKey(key: RemoteKey) {
        lastCommand = key.label
        remoteClient.sendKey(key)
    }

    fun launchApp(app: TvApp) {
        lastCommand = app.label
        remoteClient.launchApp(app)
    }

    fun sendText(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        lastCommand = "Text: $trimmed"
        remoteClient.sendText(trimmed)
    }

    /** Host whose stored certificate no longer matches, or null when there is no mismatch. */
    val certMismatchHost: String?
        get() = connectionState.certMismatchHost

    /**
     * Re-trusts a TV whose certificate changed (firmware update or DHCP reassigned the IP).
     * Clearing the pin lets the next connect accept the new cert and store it.
     */
    fun retrustTv(host: String) {
        val target = normalizeHost(host) ?: return
        certPinStore.remove(target)
        connectionState =
            connectionState.copy(
                status = "Re-trusting $target — accept the connection prompt on the TV",
                certMismatchHost = null
            )
        tvIp = target
        prefs.edit { putString(ipKey(selectedBrand), target) }
        // Reconnect immediately: the user's intent in re-trusting is to get back in.
        connect()
    }

    override fun onCleared() {
        remoteClient.close()
        discovery.close()
        mainHandler.removeCallbacksAndMessages(null)
        wolExecutor.shutdownNow()
        // No super.onCleared(): ViewModel.onCleared is @EmptySuper (lint: EmptySuperCall).
    }
}
