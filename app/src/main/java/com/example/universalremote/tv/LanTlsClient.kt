package com.example.universalremote.tv

import android.annotation.SuppressLint
import android.content.SharedPreferences
import android.util.Base64
import androidx.core.content.edit
import java.security.KeyManagementException
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import okhttp3.OkHttpClient

private const val PIN_KEY_PREFIX = "tls_pin_"

/**
 * Storage for trust-on-first-use certificate fingerprints.
 *
 * [InMemoryCertPinStore] forgets pins when the process dies, so every app restart
 * re-trusts whatever cert the TV presents. [PrefsCertPinStore] persists them, so a
 * pinned LAN TV stays trusted across restarts, while a swapped cert refuses the
 * handshake until the user explicitly re-trusts it.
 */
interface CertPinStore {
    fun get(host: String): String?

    fun put(host: String, fingerprint: String)

    /** Drops a stored pin so the next connection re-trusts whatever cert is presented. */
    fun remove(host: String)
}

class InMemoryCertPinStore : CertPinStore {
    private val pins = ConcurrentHashMap<String, String>()

    override fun get(host: String): String? = pins[normalizedPinKey(host)]

    override fun put(host: String, fingerprint: String) {
        pins[normalizedPinKey(host)] = fingerprint
    }

    override fun remove(host: String) {
        pins.remove(normalizedPinKey(host))
    }
}

class PrefsCertPinStore(private val prefs: SharedPreferences) : CertPinStore {
    override fun get(host: String): String? = prefs.getString(PIN_KEY_PREFIX + normalizedPinKey(host), null)

    override fun put(host: String, fingerprint: String) {
        prefs.edit { putString(PIN_KEY_PREFIX + normalizedPinKey(host), fingerprint) }
    }

    override fun remove(host: String) {
        prefs.edit { remove(PIN_KEY_PREFIX + normalizedPinKey(host)) }
    }
}

private fun normalizedPinKey(host: String): String = host.trim().lowercase()

/** Outcome of comparing a presented certificate against the stored pin. */
internal sealed interface CertPinDecision {
    /** No pin stored yet: trust this cert on first use. */
    data object TrustOnFirstUse : CertPinDecision

    /** Stored pin matches what the TV presented. */
    data object Matches : CertPinDecision

    /** Stored pin differs; the caller must refuse the handshake and ask the user to re-trust. */
    data class Changed(val host: String) : CertPinDecision
}

/**
 * Pure pin comparison, kept separate from the trust manager so the mismatch rule is unit-testable
 * without a live TLS handshake.
 */
internal fun resolveCertPin(existingPin: String?, presentedFingerprint: String, host: String): CertPinDecision = when {
    existingPin == null -> CertPinDecision.TrustOnFirstUse
    existingPin == presentedFingerprint -> CertPinDecision.Matches
    else -> CertPinDecision.Changed(host)
}

/**
 * Shared OkHttp TLS factory for local smart TVs (e.g. Samsung Tizen, LG webOS)
 * that expose wss:// endpoints on the home LAN using self-signed certificates.
 *
 * Delegates to the platform default [X509TrustManager] first and only falls back
 * to trust-on-first-use pinning for literal private/link-local/loopback IPs.
 * Pins are restricted to TLSv1.2/TLSv1.3 and persisted via [CertPinStore].
 */
class LanTlsClient(
    private val baseClient: OkHttpClient = OkHttpClient(),
    private val pinStore: CertPinStore = InMemoryCertPinStore(),
    /** Invoked when a stored pin no longer matches the certificate presented. */
    private val onPinMismatch: ((String) -> Unit)? = null
) {
    private val clientCache = ConcurrentHashMap<String, OkHttpClient>()

    private fun defaultTrustManager(): X509TrustManager {
        val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        factory.init(null as KeyStore?)
        return factory.trustManagers
            .asSequence()
            .filterIsInstance<X509TrustManager>()
            .first()
    }

    private fun certFingerprint(cert: X509Certificate): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
        return Base64.encodeToString(digest, Base64.NO_WRAP)
    }

    @SuppressLint("CustomX509TrustManager")
    fun clientForHost(host: String): OkHttpClient {
        val normalized = normalizeHost(host) ?: return baseClient
        if (!isLocalLanIp(normalized)) return baseClient
        return clientCache.getOrPut(normalized) {
            val defaultTm = defaultTrustManager()
            val trustManager =
                object : X509TrustManager {
                    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {
                        defaultTm.checkClientTrusted(chain, authType)
                    }

                    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
                        try {
                            defaultTm.checkServerTrusted(chain, authType)
                        } catch (e: CertificateException) {
                            if (chain.isEmpty()) throw e
                            val fingerprint = certFingerprint(chain[0])
                            val existing = pinStore.get(normalized)
                            when (val decision = resolveCertPin(existing, fingerprint, normalized)) {
                                CertPinDecision.TrustOnFirstUse -> pinStore.put(normalized, fingerprint)
                                CertPinDecision.Matches -> return
                                is CertPinDecision.Changed -> {
                                    // A changed cert on the LAN is normally a TV firmware update or the
                                    // router reassigning this IP to another device, not an attack. Silently
                                    // re-trusting would hide that, so refuse the handshake and let the user
                                    // decide: the pin is dropped, and the UI offers a re-trust action.
                                    pinStore.remove(normalized)
                                    clientCache.remove(normalized)
                                    onPinMismatch?.invoke(decision.host)
                                    throw CertificateException(certMismatchStatus(decision.host))
                                }
                            }
                        }
                    }

                    override fun getAcceptedIssuers(): Array<X509Certificate> = defaultTm.acceptedIssuers
                }
            val sslContext =
                lanSslContext().apply {
                    init(null, arrayOf<TrustManager>(trustManager), SecureRandom())
                }
            val defaultVerifier = HttpsURLConnection.getDefaultHostnameVerifier()
            baseClient
                .newBuilder()
                .sslSocketFactory(sslContext.socketFactory, trustManager)
                .hostnameVerifier { hostname, session ->
                    (hostname.equals(normalized, ignoreCase = true) && isLocalLanIp(hostname)) ||
                        defaultVerifier.verify(hostname, session)
                }.build()
        }
    }

    fun shutdown() {
        baseClient.connectionPool.evictAll()
        baseClient.dispatcher.executorService.shutdown()
    }

    companion object {
        /**
         * TLS context limited to TLSv1.3 and TLSv1.2. Plain getInstance("TLS") can
         * negotiate older, weaker protocol versions on some devices.
         */
        internal fun lanSslContext(): SSLContext {
            var lastError: Exception? = null
            for (protocol in listOf("TLSv1.3", "TLSv1.2")) {
                try {
                    return SSLContext.getInstance(protocol)
                } catch (e: Exception) {
                    lastError = e
                }
            }
            throw KeyManagementException("No TLSv1.2 or TLSv1.3 provider available", lastError)
        }
    }
}
