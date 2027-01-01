package com.example.universalremote.tv

/**
 * Shared wording and rules for the certificate-mismatch flow, kept as pure functions so both
 * the Samsung and LG clients (and unit tests) agree on what the user is told and when the
 * unencrypted fallback is allowed.
 */

/** Status shown when a stored pin no longer matches the certificate the TV presented. */
internal fun certMismatchStatus(host: String): String =
    "Certificate for $host changed — re-trust this TV to continue"

/**
 * Failure text for a socket that never connected: a pending cert mismatch takes precedence over
 * the raw transport error, because the mismatch is the actionable cause.
 */
internal fun connectionFailureMessage(pendingMismatchHost: String?, reason: String?): String {
    val fallbackReason = reason?.takeIf { it.isNotBlank() } ?: "Connection failed"
    return if (pendingMismatchHost != null) certMismatchStatus(pendingMismatchHost) else "Error: $fallbackReason"
}

/**
 * Whether a failed secure connection may retry over plain HTTP. A pending cert mismatch blocks
 * the fallback so the user's re-trust decision isn't bypassed by silently downgrading.
 */
internal fun allowsPlainHttpFallback(
    allowFallback: Boolean,
    useTls: Boolean,
    pendingMismatchHost: String?,
): Boolean = allowFallback && useTls && pendingMismatchHost == null