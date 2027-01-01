package com.example.stream

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

/**
 * Minimal AMF0 encoder/decoder sufficient for RTMP connect/createStream/publish/onMetaData commands.
 */
object Amf0Codec {
    private const val TYPE_NUMBER = 0x00
    private const val TYPE_BOOLEAN = 0x01
    private const val TYPE_STRING = 0x02
    private const val TYPE_OBJECT = 0x03
    private const val TYPE_NULL = 0x05
    private const val TYPE_UNDEFINED = 0x06
    private const val TYPE_ECMA_ARRAY = 0x08
    private const val TYPE_OBJECT_END = 0x09
    private const val TYPE_STRICT_ARRAY = 0x0A
    private const val TYPE_DATE = 0x0B
    private const val TYPE_LONG_STRING = 0x0C

    sealed class AmfValue {
        data class NumberVal(val value: Double) : AmfValue()
        data class BoolVal(val value: Boolean) : AmfValue()
        data class StringVal(val value: String) : AmfValue()
        data class ObjectVal(val properties: Map<String, AmfValue>) : AmfValue()
        data object NullVal : AmfValue()
    }

    fun writeString(out: ByteArrayOutputStream, value: String) {
        val bytes = value.toByteArray(StandardCharsets.UTF_8)
        out.write(TYPE_STRING)
        out.write((bytes.size shr 8) and 0xFF)
        out.write(bytes.size and 0xFF)
        out.write(bytes)
    }

    fun writePropertyName(out: ByteArrayOutputStream, name: String) {
        val bytes = name.toByteArray(StandardCharsets.UTF_8)
        out.write((bytes.size shr 8) and 0xFF)
        out.write(bytes.size and 0xFF)
        out.write(bytes)
    }

    fun writeNumber(out: ByteArrayOutputStream, value: Double) {
        out.write(TYPE_NUMBER)
        val buf = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putDouble(value).array()
        out.write(buf)
    }

    fun writeBoolean(out: ByteArrayOutputStream, value: Boolean) {
        out.write(TYPE_BOOLEAN)
        out.write(if (value) 1 else 0)
    }

    fun writeNull(out: ByteArrayOutputStream) {
        out.write(TYPE_NULL)
    }

    fun writeObject(out: ByteArrayOutputStream, props: Map<String, Any?>) {
        out.write(TYPE_OBJECT)
        for ((key, value) in props) {
            writePropertyName(out, key)
            writeAny(out, value)
        }
        writeObjectEnd(out)
    }

    fun writeEcmaArray(out: ByteArrayOutputStream, props: Map<String, Any?>) {
        out.write(TYPE_ECMA_ARRAY)
        val countBuf = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(props.size).array()
        out.write(countBuf)
        for ((key, value) in props) {
            writePropertyName(out, key)
            writeAny(out, value)
        }
        writeObjectEnd(out)
    }

    fun writeObjectEnd(out: ByteArrayOutputStream) {
        out.write(0x00)
        out.write(0x00)
        out.write(TYPE_OBJECT_END)
    }

    fun writeAny(out: ByteArrayOutputStream, value: Any?) {
        when (value) {
            null -> writeNull(out)
            is String -> writeString(out, value)
            is Number -> writeNumber(out, value.toDouble())
            is Boolean -> writeBoolean(out, value)
            is Map<*, *> -> {
                @Suppress("UNCHECKED_CAST")
                writeObject(out, value as Map<String, Any?>)
            }
            else -> writeNull(out)
        }
    }

    fun decodeAll(data: ByteArray, offset: Int = 0, length: Int = data.size - offset): List<AmfValue> {
        val safeOffset = offset.coerceIn(0, data.size)
        val safeLimit = (safeOffset + length.coerceAtLeast(0)).coerceAtMost(data.size)
        val cursor = Cursor(data, safeOffset, safeLimit)
        val result = ArrayList<AmfValue>(4)
        while (cursor.remaining() > 0) {
            val value = readValue(cursor) ?: break
            result.add(value)
        }
        return result
    }

    private class Cursor(val data: ByteArray, var pos: Int, val limit: Int) {
        fun remaining(): Int = (limit - pos).coerceAtLeast(0)
        fun readU8(): Int {
            if (pos >= limit) return -1
            return data[pos++].toInt() and 0xFF
        }
        fun readU16(): Int {
            val b1 = readU8()
            val b2 = readU8()
            if (b1 < 0 || b2 < 0) return -1
            return (b1 shl 8) or b2
        }
        fun readI32(): Int {
            if (remaining() < 4) return 0
            val v = ByteBuffer.wrap(data, pos, 4).order(ByteOrder.BIG_ENDIAN).int
            pos += 4
            return v
        }
        fun readDouble(): Double {
            if (remaining() < 8) return 0.0
            val v = ByteBuffer.wrap(data, pos, 8).order(ByteOrder.BIG_ENDIAN).double
            pos += 8
            return v
        }
        fun readString(len: Int): String {
            if (len <= 0) return ""
            val safeLen = len.coerceAtMost(remaining())
            val s = String(data, pos, safeLen, StandardCharsets.UTF_8)
            pos += safeLen
            return s
        }
        fun skip(count: Int) {
            pos = (pos + count).coerceAtMost(limit)
        }
    }

    private fun readValue(cursor: Cursor): AmfValue? {
        val type = cursor.readU8()
        if (type < 0) return null
        return when (type) {
            TYPE_NUMBER -> AmfValue.NumberVal(cursor.readDouble())
            TYPE_BOOLEAN -> AmfValue.BoolVal(cursor.readU8() != 0)
            TYPE_STRING -> {
                val len = cursor.readU16()
                if (len < 0) null else AmfValue.StringVal(cursor.readString(len))
            }
            TYPE_LONG_STRING -> {
                val len = cursor.readI32()
                if (len < 0) null else AmfValue.StringVal(cursor.readString(len))
            }
            TYPE_NULL, TYPE_UNDEFINED -> AmfValue.NullVal
            TYPE_OBJECT -> AmfValue.ObjectVal(readObjectProperties(cursor))
            TYPE_ECMA_ARRAY -> {
                cursor.readI32() // approximate count
                AmfValue.ObjectVal(readObjectProperties(cursor))
            }
            TYPE_STRICT_ARRAY -> {
                val count = cursor.readI32().coerceAtLeast(0)
                val map = LinkedHashMap<String, AmfValue>()
                for (i in 0 until count) {
                    val item = readValue(cursor) ?: break
                    map[i.toString()] = item
                }
                AmfValue.ObjectVal(map)
            }
            TYPE_DATE -> {
                val millis = cursor.readDouble()
                cursor.skip(2) // timezone
                AmfValue.NumberVal(millis)
            }
            TYPE_OBJECT_END -> null
            else -> null
        }
    }

    private fun readObjectProperties(cursor: Cursor): Map<String, AmfValue> {
        val props = LinkedHashMap<String, AmfValue>()
        while (cursor.remaining() >= 3) {
            val keyLen = cursor.readU16()
            if (keyLen < 0) break
            if (keyLen == 0) {
                val endMarker = cursor.readU8()
                if (endMarker == TYPE_OBJECT_END || endMarker < 0) break
                continue
            }
            val key = cursor.readString(keyLen)
            val value = readValue(cursor) ?: break
            props[key] = value
        }
        return props
    }
}
