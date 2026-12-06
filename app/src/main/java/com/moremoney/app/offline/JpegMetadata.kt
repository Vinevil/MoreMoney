package com.moremoney.app.offline

import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Keep the image codestream while removing application markers, comments and trailers. */
internal fun stripJpegMetadata(input: InputStream, output: OutputStream) {
    val jpeg = DataInputStream(input)
    if (jpeg.readUnsignedShort() != 0xFFD8) throw IOException("Not JPEG")
    output.write(0xFF)
    output.write(0xD8)
    val buffer = ByteArray(8192)
    var hadScan = false
    var marker = jpeg.readJpegMarker()
    while (marker != 0xD9) {
        val keep = marker in 0xC0..0xCF && marker != 0xC8 || marker in 0xDA..0xDD
        val metadata = marker in 0xE0..0xEF || marker == 0xFE
        if (!keep && !metadata) throw IOException("Unsupported JPEG marker")
        val length = jpeg.readUnsignedShort()
        if (length < 2) throw IOException("Invalid JPEG segment length")
        if (keep) {
            output.write(0xFF)
            output.write(marker)
            output.write(length ushr 8)
            output.write(length and 0xFF)
        }
        var remaining = length - 2
        while (remaining > 0) {
            val size = minOf(buffer.size, remaining)
            jpeg.readFully(buffer, 0, size)
            if (keep) output.write(buffer, 0, size)
            remaining -= size
        }
        marker = if (marker == 0xDA) {
            hadScan = true
            jpeg.copyJpegScan(output)
        } else jpeg.readJpegMarker()
    }
    if (!hadScan) throw IOException("Missing JPEG scan")
    output.write(0xFF)
    output.write(0xD9)
}

private fun DataInputStream.readJpegMarker(): Int {
    if (readUnsignedByte() != 0xFF) throw IOException("Missing JPEG marker")
    var marker = readUnsignedByte()
    while (marker == 0xFF) marker = readUnsignedByte()
    return marker
}

private fun DataInputStream.copyJpegScan(output: OutputStream): Int {
    while (true) {
        val value = readUnsignedByte()
        if (value != 0xFF) {
            output.write(value)
            continue
        }
        var after = readUnsignedByte()
        while (after == 0xFF) after = readUnsignedByte()
        if (after != 0 && after !in 0xD0..0xD7) return after
        output.write(0xFF)
        output.write(after)
    }
}
