package com.example.universalremote.tv

import java.net.InetAddress

internal fun normalizeHost(rawInput: String): String? {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) return null
    if (trimmed.contains("://") || trimmed.any { it.isWhitespace() || (it in "/?#@\\") }) {
        return null
    }
    val unbracketed =
        if (trimmed.startsWith('[') && trimmed.endsWith(']')) {
            trimmed.substring(1, trimmed.length - 1)
        } else if ('[' in trimmed || ']' in trimmed) {
            return null
        } else {
            trimmed
        }
    return unbracketed.ifEmpty { null }
}

internal fun isLocalLanIp(host: String): Boolean {
    val normalized = normalizeHost(host) ?: return false
    val ipv4Parts = normalized.split('.')
    if (ipv4Parts.size == 4) {
        val octets =
            ipv4Parts.map { part ->
                if (part.isEmpty() || part.length > 3 || !part.all { it.isDigit() }) return false
                if (part.length > 1 && part.startsWith('0')) return false
                part.toIntOrNull()?.takeIf { it in 0..255 } ?: return false
            }
        val (a, b) = octets
        return a == 10 ||
            (a == 172 && b in 16..31) ||
            (a == 192 && b == 168) ||
            (a == 169 && b == 254) ||
            a == 127
    }
    if (':' in normalized && normalized.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' || it == ':' }) {
        val addr = runCatching { InetAddress.getByName(normalized) }.getOrNull() ?: return false
        val firstByte =
            addr.address
                .firstOrNull()
                ?.toInt()
                ?.and(0xFF) ?: return false
        return addr.isSiteLocalAddress ||
            addr.isLinkLocalAddress ||
            addr.isLoopbackAddress ||
            (firstByte and 0xFE) == 0xFC
    }
    return false
}
