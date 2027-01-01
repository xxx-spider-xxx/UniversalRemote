package com.example.universalremote.tv

interface TvRemoteListener {
    fun onStateChanged(state: TvConnectionState)

    fun onTokenReceived(brand: TvBrand, host: String, token: String)
}

interface TvRemoteClient {
    val brand: TvBrand
    val capabilities: TvCapabilities
    val requiresHostAddress: Boolean
        get() = true

    fun connect(rawIp: String, token: String? = null)

    fun submitPairingCode(code: String) {}

    fun disconnect()

    fun sendKey(key: RemoteKey)

    fun launchApp(app: TvApp)

    /**
     * Types a string into whichever text field the TV currently has focused.
     * Clients that cannot type override this to report why; the default is a
     * silent no-op so simple clients (IR) stay compiling.
     */
    fun sendText(text: String) {}

    fun close()
}
