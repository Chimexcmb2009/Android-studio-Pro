package com.example.decompiler

import java.nio.ByteBuffer
import java.nio.ByteOrder

class BinaryReader(
    val bytes: ByteArray,
    offset: Int = 0,
    length: Int = bytes.size - offset
) {
    private val buf: ByteBuffer = ByteBuffer.wrap(bytes, offset, length).order(ByteOrder.LITTLE_ENDIAN)

    val size: Int = bytes.size
    var position: Int
        get() = buf.position()
        set(value) { buf.position(value.coerceIn(0, buf.limit())) }

    val remaining: Int get() = buf.remaining()

    fun u8(pos: Int = buf.position()): Int {
        if (pos < 0 || pos >= bytes.size) return 0
        return bytes[pos].toInt() and 0xFF
    }

    fun readU8(): Int {
        if (buf.remaining() < 1) return 0
        return buf.get().toInt() and 0xFF
    }

    fun u16(pos: Int): Int {
        if (pos < 0 || pos + 2 > bytes.size) return 0
        return (bytes[pos].toInt() and 0xFF) or ((bytes[pos + 1].toInt() and 0xFF) shl 8)
    }

    fun readU16(): Int {
        if (buf.remaining() < 2) return 0
        return buf.short.toInt() and 0xFFFF
    }

    fun readI16(): Int {
        if (buf.remaining() < 2) return 0
        return buf.short.toInt()
    }

    fun i32(pos: Int): Int {
        if (pos < 0 || pos + 4 > bytes.size) return 0
        return (bytes[pos].toInt() and 0xFF) or
            ((bytes[pos + 1].toInt() and 0xFF) shl 8) or
            ((bytes[pos + 2].toInt() and 0xFF) shl 16) or
            ((bytes[pos + 3].toInt() and 0xFF) shl 24)
    }

    fun readI32(): Int {
        if (buf.remaining() < 4) return 0
        return buf.int
    }

    fun u32(pos: Int): Long = i32(pos).toLong() and 0xFFFFFFFFL

    fun readU32(): Long = readI32().toLong() and 0xFFFFFFFFL

    fun skip(count: Int) {
        position = (position + count).coerceIn(0, buf.limit())
    }

    fun readUleb128(): Int {
        var result = 0
        var shift = 0
        while (shift < 35 && buf.hasRemaining()) {
            val b = buf.get().toInt() and 0xFF
            result = result or ((b and 0x7F) shl shift)
            if ((b and 0x80) == 0) break
            shift += 7
        }
        return result
    }

    fun readSleb128(): Int {
        var result = 0
        var shift = 0
        var b = 0
        while (shift < 35 && buf.hasRemaining()) {
            b = buf.get().toInt() and 0xFF
            result = result or ((b and 0x7F) shl shift)
            shift += 7
            if ((b and 0x80) == 0) break
        }
        if (shift < 32 && (b and 0x40) != 0) {
            result = result or (-(1 shl shift))
        }
        return result
    }

    fun readMutf8At(offset: Int): String {
        if (offset < 0 || offset >= bytes.size) return ""
        var pos = offset
        // skip ULEB128 utf16 length
        while (pos < bytes.size) {
            val b = bytes[pos++].toInt() and 0xFF
            if ((b and 0x80) == 0) break
        }
        val sb = StringBuilder()
        while (pos < bytes.size) {
            val a = bytes[pos++].toInt() and 0xFF
            if (a == 0) break
            when {
                a < 0x80 -> sb.append(a.toChar())
                (a and 0xE0) == 0xC0 && pos < bytes.size -> {
                    val b = bytes[pos++].toInt() and 0xFF
                    sb.append((((a and 0x1F) shl 6) or (b and 0x3F)).toChar())
                }
                (a and 0xF0) == 0xE0 && pos + 1 < bytes.size -> {
                    val b = bytes[pos++].toInt() and 0xFF
                    val c = bytes[pos++].toInt() and 0xFF
                    sb.append((((a and 0x0F) shl 12) or ((b and 0x3F) shl 6) or (c and 0x3F)).toChar())
                }
                else -> sb.append('?')
            }
            if (sb.length > 4096) break
        }
        return sb.toString()
    }

    companion object {
        fun readStringPool(bytes: ByteArray, chunkStart: Int): List<String> {
            val reader = BinaryReader(bytes)
            if (chunkStart + 28 > bytes.size) return emptyList()
            val headerSize = reader.u16(chunkStart + 2)
            val chunkSize = reader.i32(chunkStart + 4)
            val stringCount = reader.i32(chunkStart + 8)
            val flags = reader.i32(chunkStart + 16)
            val stringsStart = reader.i32(chunkStart + 20)
            val isUtf8 = (flags and (1 shl 8)) != 0
            val chunkEnd = (chunkStart + chunkSize).coerceAtMost(bytes.size)
            val offsetsBase = chunkStart + headerSize
            val dataBase = chunkStart + stringsStart

            if (stringCount <= 0 || stringCount > 250_000 || dataBase >= chunkEnd) return emptyList()

            val result = ArrayList<String>(stringCount)
            for (i in 0 until stringCount) {
                val offPos = offsetsBase + i * 4
                if (offPos + 4 > bytes.size) break
                val strOffset = dataBase + reader.i32(offPos)
                if (strOffset < 0 || strOffset >= chunkEnd) {
                    result.add("")
                    continue
                }
                if (isUtf8) {
                    result.add(readPoolUtf8(bytes, strOffset, chunkEnd))
                } else {
                    result.add(readPoolUtf16(bytes, strOffset, chunkEnd))
                }
            }
            return result
        }

        private fun readPoolUtf8(bytes: ByteArray, start: Int, limit: Int): String {
            var pos = start
            // Skip char length (1 or 2 bytes)
            if (pos >= limit) return ""
            var b = bytes[pos++].toInt() and 0xFF
            if ((b and 0x80) != 0 && pos < limit) pos++
            // Read byte length (1 or 2 bytes)
            if (pos >= limit) return ""
            var byteLen = bytes[pos++].toInt() and 0xFF
            if ((byteLen and 0x80) != 0 && pos < limit) {
                byteLen = ((byteLen and 0x7F) shl 8) or (bytes[pos++].toInt() and 0xFF)
            }
            val safeLen = byteLen.coerceIn(0, (limit - pos).coerceAtLeast(0))
            return String(bytes, pos, safeLen, Charsets.UTF_8)
        }

        private fun readPoolUtf16(bytes: ByteArray, start: Int, limit: Int): String {
            val reader = BinaryReader(bytes)
            var pos = start
            if (pos + 2 > limit) return ""
            var charLen = reader.u16(pos)
            pos += 2
            if ((charLen and 0x8000) != 0 && pos + 2 <= limit) {
                charLen = ((charLen and 0x7FFF) shl 16) or reader.u16(pos)
                pos += 2
            }
            val byteLen = (charLen * 2).coerceIn(0, (limit - pos).coerceAtLeast(0))
            return String(bytes, pos, byteLen, Charsets.UTF_16LE)
        }
    }
}
