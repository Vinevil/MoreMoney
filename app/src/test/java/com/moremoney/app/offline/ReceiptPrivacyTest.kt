package com.moremoney.app.offline

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ReceiptPrivacyTest {
    @Test
    fun removesExifGpsXmpAndTrailingBytesWithoutRecompressingJpeg() {
        val jpeg = jpegFixture()
        val withMetadata = jpeg.copyOfRange(0, 2) +
            segment(0xE1, "Exif\u0000\u0000GPSLatitude-测试已知值") +
            segment(0xE1, "http://ns.adobe.com/xap/1.0/\u0000DeviceModel-测试已知值") +
            segment(0xED, "IPTC-测试已知值") +
            segment(0xFE, "JPEG comment") +
            jpeg.copyOfRange(2, jpeg.size) + "原图尾部元数据".encodeToByteArray()

        val cleaned = strip(withMetadata)
        // The original fixture begins with one 18-byte JFIF APP0 segment.
        // The rest of its codestream, including the image dimensions and scan, must survive unchanged.
        assertArrayEquals(jpeg.copyOfRange(0, 2) + jpeg.copyOfRange(20, jpeg.size), cleaned)
        assertArrayEquals(cleaned, strip(cleaned))
    }

    @Test
    fun rejectsIncompleteJpegAndBoundsNativeDecodeSize() {
        val jpeg = jpegFixture()
        assertThrows(IOException::class.java) { strip(jpeg.copyOf(jpeg.size - 2)) }
        assertEquals(1, ReceiptImage.sampleSize(1440, 1440))
        assertEquals(2, ReceiptImage.sampleSize(1441, 1440))
        assertEquals(4, ReceiptImage.sampleSize(5760, 1440))
    }

    @Test
    fun rejectsMixedCaseDoctypeInBomEncodedWorkbook() {
        val xml = " ".repeat(8190) + "<!dOcTyPe worksheet><worksheet/>"
        val archive = ByteArrayOutputStream().also { output ->
            ZipOutputStream(output).use { zip ->
                zip.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
                zip.write(byteArrayOf(0xFF.toByte(), 0xFE.toByte()))
                zip.write(xml.toByteArray(Charsets.UTF_16LE))
                zip.closeEntry()
            }
        }.toByteArray()
        assertThrows(IllegalArgumentException::class.java) {
            readWorkbook(ByteArrayInputStream(archive))
        }
    }

    private fun segment(marker: Int, value: String): ByteArray {
        val bytes = value.encodeToByteArray()
        val length = bytes.size + 2
        return byteArrayOf(0xFF.toByte(), marker.toByte(), (length ushr 8).toByte(), length.toByte()) + bytes
    }

    private fun strip(bytes: ByteArray): ByteArray = ByteArrayOutputStream().also { output ->
        stripJpegMetadata(ByteArrayInputStream(bytes), output)
    }.toByteArray()

    private fun jpegFixture(): ByteArray =
        checkNotNull(javaClass.getResourceAsStream("/receipt-48x25.jpg")).use { it.readBytes() }
}
