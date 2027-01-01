package com.example.universalremote.tv

enum class TvBrand(
    val displayName: String,
    val protocolNote: String,
    val defaultStyle: RemoteStyle,
) {
    SAMSUNG(
        displayName = "Samsung TV",
        protocolNote = "Tizen Wi-Fi (2016+)",
        defaultStyle = RemoteStyle.SAMSUNG_SLIM,
    ),
    ROKU(
        displayName = "Roku",
        protocolNote = "Roku TV & Streaming Players",
        defaultStyle = RemoteStyle.ROKU_SIMPLE,
    ),
    LG_WEBOS(
        displayName = "LG webOS",
        protocolNote = "LG Smart TVs (webOS)",
        defaultStyle = RemoteStyle.LG_MAGIC,
    ),
    ANDROID_TV(
        displayName = "Android TV / Google TV",
        protocolNote = "Sony, TCL, Hisense, Chromecast, Shield",
        defaultStyle = RemoteStyle.ANDROID_TV_PILL,
    ),
    IR_BLASTER(
        displayName = "IR Blaster",
        protocolNote = "Legacy & offline TVs (requires IR hardware)",
        defaultStyle = RemoteStyle.CLASSIC,
    ),
}

enum class RemoteStyle(
    val displayName: String,
    val subtitle: String,
    val defaultBrand: TvBrand,
) {
    SAMSUNG_SLIM(
        displayName = "Slim Bar",
        subtitle = "Minimal rectangular bar (Samsung-style)",
        defaultBrand = TvBrand.SAMSUNG,
    ),
    ROKU_SIMPLE(
        displayName = "Compact Purple",
        subtitle = "Rounded wand with cross pad (Roku-style)",
        defaultBrand = TvBrand.ROKU,
    ),
    LG_MAGIC(
        displayName = "Sleek Wheel",
        subtitle = "Rounded dark body with ring OK (LG-style)",
        defaultBrand = TvBrand.LG_WEBOS,
    ),
    ANDROID_TV_PILL(
        displayName = "Clean Pill",
        subtitle = "White/slate minimalist wand (Google TV-style)",
        defaultBrand = TvBrand.ANDROID_TV,
    ),
    CLASSIC(
        displayName = "Classic Grid",
        subtitle = "Standard balanced universal layout",
        defaultBrand = TvBrand.SAMSUNG,
    ),
}

enum class RemoteKey(val label: String) {
    POWER("Power"),
    MUTE("Mute"),
    UP("Up"),
    DOWN("Down"),
    LEFT("Left"),
    RIGHT("Right"),
    OK("OK"),
    BACK("Back"),
    HOME("Home"),
    VOLUME_UP("Vol +"),
    VOLUME_DOWN("Vol -"),
    CHANNEL_UP("Ch +"),
    CHANNEL_DOWN("Ch -"),
}

enum class TvApp(val label: String) {
    NETFLIX("Netflix"),
    YOUTUBE("YouTube"),
    PRIME_VIDEO("Prime"),
    DISNEY_PLUS("Disney+"),
}

data class TvCapabilities(
    val supportsWakeOnLan: Boolean = false,
    val supportsTextInput: Boolean = false,
    val supportsAppLaunch: Boolean = false,
)

data class DiscoveredTv(
    val name: String,
    val host: String,
    val brand: TvBrand,
    val macAddress: String? = null,
)

data class TvConnectionState(
    val status: String = "Disconnected",
    val isConnected: Boolean = false,
    val requiresPinPairing: Boolean = false,
    val pinPromptMessage: String? = null,
    /**
     * Host whose stored certificate fingerprint no longer matches what it presents
     * (firmware update, or the router handing this IP to another device). Non-null means
     * the connection was refused until the user re-trusts it.
     */
    val certMismatchHost: String? = null,
)
