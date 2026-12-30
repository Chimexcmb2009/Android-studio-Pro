package com.example.build

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Pure-Kotlin 4-byte (and 4096-byte page for uncompressed .so) ZipAlign writer.
 * Ensures uncompressed entries (especially resources.arsc and native libs) start
 * on aligned data offsets as required by Android runtime mmap.
 */
object ZipAligner {
    data class EntryPayload(
        val name: String,
        val bytes: ByteArray,
        val storeUncompressed: Boolean
    )

    private class CountingOutputStream(private val delegate: OutputStream) : OutputStream() {
        var count: Long = 0L
        override fun write(b: Int) {
            delegate.write(b)
            count++
        }
        override fun write(b: ByteArray, off: Int, len: Int) {
            delegate.write(b, off, len)
            count += len
        }
        override fun flush() = delegate.flush()
        override fun close() = delegate.close()
    }

    fun writeAlignedZip(
        outputFile: File,
        entries: List<EntryPayload>,
        alignEnabled: Boolean
    ): Int {
        outputFile.parentFile?.mkdirs()
        var alignedCount = 0
        val counting = CountingOutputStream(BufferedOutputStream(FileOutputStream(outputFile)))
        ZipOutputStream(counting).use { zos ->
            for (item in entries) {
                val entry = ZipEntry(item.name)
                if (item.storeUncompressed) {
                    val crc = CRC32().apply { update(item.bytes) }.value
                    entry.method = ZipEntry.STORED
                    entry.size = item.bytes.size.toLong()
                    entry.compressedSize = item.bytes.size.toLong()
                    entry.crc = crc
                    if (alignEnabled) {
                        val alignment = if (item.name.endsWith(".so")) 4096 else 4
                        // Local file header size = 30 + name UTF-8 byte length
                        val nameBytesLen = item.name.toByteArray(Charsets.UTF_8).size
                        val projectedDataOffset = counting.count + 30L + nameBytesLen
                        val remainder = (projectedDataOffset % alignment).toInt()
                        if (remainder != 0) {
                            val padLen = alignment - remainder
                            entry.extra = ByteArray(padLen)
                        }
                        alignedCount++
                    }
                } else {
                    entry.method = ZipEntry.DEFLATED
                }
                zos.putNextEntry(entry)
                zos.write(item.bytes)
                zos.closeEntry()
            }
        }
        return alignedCount
    }
}
