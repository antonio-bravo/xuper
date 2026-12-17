package com.example.xuper

import com.example.xuper.data.TvNow247Deobfuscator
import org.junit.Assert.assertArrayEquals
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.GZIPOutputStream

class TvNow247DeobfuscatorTest {

    @Test
    fun `raw mpeg-ts segment is returned unchanged`() {
        val ts = byteArrayOf(0x47, 0x40, 0x00, 0x10, 0x01, 0x02)
        assertArrayEquals(ts, TvNow247Deobfuscator.deobfuscateSegment(ts))
    }

    @Test
    fun `webp exif segment extracts raw mpeg-ts payload`() {
        val tsPayload = byteArrayOf(0x47, 0x11, 0x22, 0x33, 0x44)
        val webp = buildWebpWithExif(tsPayload)
        assertArrayEquals(tsPayload, TvNow247Deobfuscator.deobfuscateSegment(webp))
    }

    @Test
    fun `webp exif segment decompresses gzipped mpeg-ts payload`() {
        val tsPayload = byteArrayOf(0x47, 0x55, 0x66, 0x77, 0x88.toByte())
        val gzipped = ByteArrayOutputStream().use { baos ->
            GZIPOutputStream(baos).use { it.write(tsPayload) }
            baos.toByteArray()
        }
        val webp = buildWebpWithExif(gzipped)
        assertArrayEquals(tsPayload, TvNow247Deobfuscator.deobfuscateSegment(webp))
    }

    private fun buildWebpWithExif(exifPayload: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write("RIFF".toByteArray(Charsets.US_ASCII))
        out.write(byteArrayOf(0, 0, 0, 0))
        out.write("WEBP".toByteArray(Charsets.US_ASCII))
        out.write("VP8 ".toByteArray(Charsets.US_ASCII))
        out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(4).array())
        out.write(byteArrayOf(0, 0, 0, 0))
        out.write("EXIF".toByteArray(Charsets.US_ASCII))
        out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(exifPayload.size).array())
        out.write(exifPayload)
        return out.toByteArray()
    }
}
