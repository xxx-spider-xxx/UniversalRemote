package com.example.universalremote.tv.androidtv

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal data class ClientIdentity(val certificate: X509Certificate, val privateKey: PrivateKey)

/**
 * Generates and persists a self-signed RSA-2048 X.509 v3 client certificate using
 * only standard JDK APIs + minimal ASN.1 DER encoding (no BouncyCastle dependency).
 */
internal object SelfSignedClientCert {
    private const val CERT_FILE_NAME = "android_tv_client.der"
    private const val KEY_FILE_NAME = "android_tv_client.pk8"

    // OID 1.2.840.113549.1.1.11 = sha256WithRSAEncryption
    private val OID_SHA256_WITH_RSA =
        byteArrayOf(
            0x2A,
            0x86.toByte(),
            0x48,
            0x86.toByte(),
            0xF7.toByte(),
            0x0D,
            0x01,
            0x01,
            0x0B
        )

    // OID 2.5.4.3 = commonName (CN)
    private val OID_COMMON_NAME = byteArrayOf(0x55, 0x04, 0x03)

    fun loadOrCreate(storageDir: File, commonName: String = "UniversalRemote"): ClientIdentity {
        val certFile = File(storageDir, CERT_FILE_NAME)
        val keyFile = File(storageDir, KEY_FILE_NAME)
        if (certFile.exists() && keyFile.exists()) {
            runCatching {
                val cert =
                    CertificateFactory
                        .getInstance("X.509")
                        .generateCertificate(ByteArrayInputStream(certFile.readBytes())) as X509Certificate
                val keySpec = PKCS8EncodedKeySpec(keyFile.readBytes())
                val privateKey = KeyFactory.getInstance("RSA").generatePrivate(keySpec)
                return ClientIdentity(cert, privateKey)
            }
        }
        val identity = generate(commonName)
        runCatching {
            certFile.writeBytes(identity.certificate.encoded)
            keyFile.writeBytes(identity.privateKey.encoded)
        }
        return identity
    }

    fun generate(commonName: String = "UniversalRemote"): ClientIdentity {
        val keyPair: KeyPair =
            KeyPairGenerator
                .getInstance("RSA")
                .apply {
                    initialize(2048, SecureRandom())
                }.generateKeyPair()

        val notBefore =
            Calendar
                .getInstance(TimeZone.getTimeZone("UTC"))
                .apply {
                    add(Calendar.DAY_OF_YEAR, -1)
                }.time
        val notAfter =
            Calendar
                .getInstance(TimeZone.getTimeZone("UTC"))
                .apply {
                    add(Calendar.YEAR, 20)
                }.time
        val serial = BigInteger(63, SecureRandom()).add(BigInteger.ONE)

        val algorithmId =
            derSequence(
                derOid(OID_SHA256_WITH_RSA),
                derNull()
            )
        val name =
            derSequence(
                derSet(
                    derSequence(
                        derOid(OID_COMMON_NAME),
                        derUtf8String(commonName)
                    )
                )
            )
        val validity =
            derSequence(
                derUtcTime(notBefore),
                derUtcTime(notAfter)
            )
        val tbsCertificate =
            derSequence(
                derContextExplicit(0, derInteger(BigInteger.valueOf(2))), // v3
                derInteger(serial),
                algorithmId,
                name,
                validity,
                name,
                keyPair.public.encoded // already valid DER SubjectPublicKeyInfo
            )

        val signatureBytes =
            Signature
                .getInstance("SHA256withRSA")
                .apply {
                    initSign(keyPair.private)
                    update(tbsCertificate)
                }.sign()

        val certDer =
            derSequence(
                tbsCertificate,
                algorithmId,
                derBitString(signatureBytes)
            )
        val certificate =
            CertificateFactory
                .getInstance("X.509")
                .generateCertificate(ByteArrayInputStream(certDer)) as X509Certificate
        return ClientIdentity(certificate, keyPair.private)
    }

    private fun derSequence(vararg parts: ByteArray): ByteArray = derWrap(0x30, concat(*parts))

    private fun derSet(vararg parts: ByteArray): ByteArray = derWrap(0x31, concat(*parts))

    private fun derContextExplicit(tagNumber: Int, value: ByteArray): ByteArray = derWrap(0xA0 or tagNumber, value)

    private fun derInteger(value: BigInteger): ByteArray = derWrap(0x02, value.toByteArray())

    private fun derOid(oidBytes: ByteArray): ByteArray = derWrap(0x06, oidBytes)

    private fun derNull(): ByteArray = byteArrayOf(0x05, 0x00)

    private fun derUtf8String(text: String): ByteArray = derWrap(0x0C, text.toByteArray(Charsets.UTF_8))

    private fun derBitString(bytes: ByteArray): ByteArray = derWrap(0x03, byteArrayOf(0x00) + bytes)

    private fun derUtcTime(date: Date): ByteArray {
        val formatter =
            SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
        return derWrap(0x17, formatter.format(date).toByteArray(Charsets.US_ASCII))
    }

    private fun derWrap(tag: Int, content: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(tag)
        writeDerLength(out, content.size)
        out.write(content)
        return out.toByteArray()
    }

    private fun writeDerLength(out: ByteArrayOutputStream, length: Int) {
        when {
            length < 128 -> out.write(length)
            length < 256 -> {
                out.write(0x81)
                out.write(length)
            }
            length < 65_536 -> {
                out.write(0x82)
                out.write(length ushr 8)
                out.write(length and 0xFF)
            }
            else -> {
                out.write(0x83)
                out.write(length ushr 16)
                out.write((length ushr 8) and 0xFF)
                out.write(length and 0xFF)
            }
        }
    }

    private fun concat(vararg parts: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        for (part in parts) out.write(part)
        return out.toByteArray()
    }
}

internal fun BigInteger.toUnsignedBytes(): ByteArray {
    val raw = toByteArray()
    return if (raw.size > 1 && raw[0] == 0.toByte()) raw.copyOfRange(1, raw.size) else raw
}

internal fun parseHexPin(rawCode: String): ByteArray? {
    val cleaned = rawCode.trim().uppercase()
    if (cleaned.length != 6 || !cleaned.all { it in '0'..'9' || it in 'A'..'F' }) {
        return null
    }
    return ByteArray(3) { i ->
        cleaned.substring(i * 2, i * 2 + 2).toInt(16).toByte()
    }
}

/**
 * Computes the Android TV Remote v2 SHA-256 pairing secret and verifies the first PIN byte.
 */
internal fun computeAndroidTvPairingSecret(
    clientCert: X509Certificate,
    serverCert: X509Certificate,
    pinCode: String
): Result<ByteArray> = runCatching {
    val pinBytes =
        parseHexPin(pinCode)
            ?: throw IllegalArgumentException("Enter the 6-character hex code shown on the TV")
    val clientKey =
        clientCert.publicKey as? RSAPublicKey
            ?: throw IllegalArgumentException("Client certificate must use RSA")
    val serverKey =
        serverCert.publicKey as? RSAPublicKey
            ?: throw IllegalArgumentException("TV certificate must use RSA")

    val digest =
        MessageDigest
            .getInstance("SHA-256")
            .apply {
                update(clientKey.modulus.toUnsignedBytes())
                update(clientKey.publicExponent.toUnsignedBytes())
                update(serverKey.modulus.toUnsignedBytes())
                update(serverKey.publicExponent.toUnsignedBytes())
                update(pinBytes, 1, 2)
            }.digest()

    if (digest[0] != pinBytes[0]) {
        throw IllegalArgumentException("Pairing code does not match — check the code on TV")
    }
    digest
}
