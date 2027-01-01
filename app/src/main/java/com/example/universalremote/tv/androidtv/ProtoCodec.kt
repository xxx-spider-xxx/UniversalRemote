package com.example.universalremote.tv.androidtv

import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream

private const val WIRE_VARINT = 0
private const val WIRE_FIXED_64 = 1
private const val WIRE_LENGTH_DELIMITED = 2
private const val WIRE_FIXED_32 = 5

/**
 * Minimal zero-dependency protobuf wire-format encoder for Android TV Remote v2 messages.
 */
internal class ProtoWriter {
    private val out = ByteArrayOutputStream()

    fun writeVarintField(fieldNumber: Int, value: Long) {
        writeRawVarint(((fieldNumber shl 3) or WIRE_VARINT).toLong())
        writeRawVarint(value)
    }

    fun writeBytesField(fieldNumber: Int, bytes: ByteArray) {
        writeRawVarint(((fieldNumber shl 3) or WIRE_LENGTH_DELIMITED).toLong())
        writeRawVarint(bytes.size.toLong())
        out.write(bytes)
    }

    fun writeStringField(fieldNumber: Int, value: String) {
        writeBytesField(fieldNumber, value.toByteArray(Charsets.UTF_8))
    }

    fun writeMessageField(fieldNumber: Int, block: ProtoWriter.() -> Unit) {
        val nested = ProtoWriter().apply(block).toByteArray()
        writeBytesField(fieldNumber, nested)
    }

    fun toByteArray(): ByteArray = out.toByteArray()

    private fun writeRawVarint(initialValue: Long) {
        var value = initialValue
        while (true) {
            if ((value and 0x7FL.inv()) == 0L) {
                out.write(value.toInt())
                return
            }
            out.write(((value and 0x7FL) or 0x80L).toInt())
            value = value ushr 7
        }
    }
}

internal inline fun encodeProto(block: ProtoWriter.() -> Unit): ByteArray =
    ProtoWriter().apply(block).toByteArray()

/**
 * Minimal protobuf wire-format decoder returning fields grouped by field number.
 */
internal class ProtoMessage(
    val varints: Map<Int, Long>,
    val bytesFields: Map<Int, ByteArray>,
) {
    fun getVarint(fieldNumber: Int): Long? = varints[fieldNumber]
    fun getBytes(fieldNumber: Int): ByteArray? = bytesFields[fieldNumber]
    fun getMessage(fieldNumber: Int): ProtoMessage? = bytesFields[fieldNumber]?.let(::decodeProto)
    fun hasField(fieldNumber: Int): Boolean = fieldNumber in varints || fieldNumber in bytesFields
}

internal fun decodeProto(data: ByteArray): ProtoMessage {
    val varints = mutableMapOf<Int, Long>()
    val bytesFields = mutableMapOf<Int, ByteArray>()
    var offset = 0

    fun readVarint(): Long {
        var result = 0L
        var shift = 0
        while (shift < 64) {
            if (offset >= data.size) throw EOFException("Truncated protobuf varint")
            val b = data[offset++].toInt() and 0xFF
            result = result or ((b.toLong() and 0x7FL) shl shift)
            if ((b and 0x80) == 0) return result
            shift += 7
        }
        throw IllegalArgumentException("Malformed protobuf varint")
    }

    while (offset < data.size) {
        val tag = readVarint()
        val fieldNumber = (tag ushr 3).toInt()
        val wireType = (tag and 0x07L).toInt()
        when (wireType) {
            WIRE_VARINT -> varints[fieldNumber] = readVarint()
            WIRE_FIXED_64 -> offset = (offset + 8).coerceAtMost(data.size)
            WIRE_LENGTH_DELIMITED -> {
                val len = readVarint().toInt()
                if (len < 0 || offset + len > data.size) {
                    throw IllegalArgumentException("Malformed length-delimited field $fieldNumber")
                }
                bytesFields[fieldNumber] = data.copyOfRange(offset, offset + len)
                offset += len
            }
            WIRE_FIXED_32 -> offset = (offset + 4).coerceAtMost(data.size)
            else -> throw IllegalArgumentException("Unsupported protobuf wire type: $wireType")
        }
    }
    return ProtoMessage(varints, bytesFields)
}

internal fun writeFramedProto(output: OutputStream, payload: ByteArray) {
    var len = payload.size
    while (true) {
        if ((len and 0x7F.inv()) == 0) {
            output.write(len)
            break
        }
        output.write((len and 0x7F) or 0x80)
        len = len ushr 7
    }
    output.write(payload)
    output.flush()
}

internal fun readFramedProto(input: InputStream, maxSizeBytes: Int = 1_048_576): ByteArray {
    var length = 0
    var shift = 0
    while (shift < 32) {
        val b = input.read()
        if (b < 0) throw EOFException("Stream closed while reading frame length")
        length = length or ((b and 0x7F) shl shift)
        if ((b and 0x80) == 0) break
        shift += 7
    }
    if (length < 0 || length > maxSizeBytes) {
        throw IllegalArgumentException("Invalid frame length: $length")
    }
    val buffer = ByteArray(length)
    var readTotal = 0
    while (readTotal < length) {
        val n = input.read(buffer, readTotal, length - readTotal)
        if (n < 0) throw EOFException("Stream closed while reading frame payload")
        readTotal += n
    }
    return buffer
}
