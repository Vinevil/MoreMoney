package com.moremoney.app.offline

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorSpace
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.File
import java.io.IOException

internal object ReceiptImage {
    const val maxEdge = 1440
    private const val maxSourcePixels = 48_000_000L

    fun write(source: File, destination: File, preserveJpegQuality: Boolean) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(source.path, bounds)
        require(bounds.outWidth > 0 && bounds.outHeight > 0 &&
            bounds.outWidth.toLong() * bounds.outHeight <= maxSourcePixels
        ) { "请选择有效且不超过 4800 万像素的图片" }
        val orientation = runCatching {
            source.inputStream().use { input ->
                ExifInterface(input).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val longSide = maxOf(bounds.outWidth, bounds.outHeight)
        if (preserveJpegQuality && bounds.outMimeType == "image/jpeg" && longSide <= maxEdge &&
            orientation in ExifInterface.ORIENTATION_UNDEFINED..ExifInterface.ORIENTATION_NORMAL &&
            writeScans(source, destination)
        ) return

        val size = sampleSize(longSide, maxEdge * 2)
        val original = requireNotNull(BitmapFactory.decodeFile(source.path, BitmapFactory.Options().apply {
            inSampleSize = size
            inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
        })) { "小票图片无法读取" }
        try {
            val scale = (maxEdge.toFloat() / maxOf(original.width, original.height)).coerceAtMost(1f)
            val transform = orientationMatrix(orientation).apply { postScale(scale, scale) }
            val upright = Bitmap.createBitmap(original, 0, 0, original.width, original.height, transform, true)
            try {
                check(maxOf(upright.width, upright.height) <= maxEdge) { "无法缩放小票图片" }
                val compressed = destination.outputStream().buffered().use { stream ->
                    upright.compress(Bitmap.CompressFormat.JPEG, 85, stream)
                }
                check(compressed) { "无法保存小票图片" }
            } finally {
                if (upright !== original) upright.recycle()
            }
        } finally {
            original.recycle()
        }
    }

    fun sampleSize(longSide: Int, maxDecodeEdge: Int): Int {
        var sample = 1
        while ((longSide.toLong() + sample - 1) / sample > maxDecodeEdge) sample *= 2
        return sample
    }

    private fun writeScans(source: File, destination: File): Boolean {
        try {
            source.inputStream().buffered().use { input ->
                destination.outputStream().buffered().use { output -> stripJpegMetadata(input, output) }
            }
        } catch (_: IOException) {
            return false
        }
        val validated = BitmapFactory.decodeFile(destination.path) ?: return false
        validated.recycle()
        return true
    }

    private fun orientationMatrix(orientation: Int): Matrix = Matrix().apply {
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> setValues(floatArrayOf(0f, 1f, 0f, 1f, 0f, 0f, 0f, 0f, 1f))
            ExifInterface.ORIENTATION_ROTATE_90 -> setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> setValues(floatArrayOf(0f, -1f, 0f, -1f, 0f, 0f, 0f, 0f, 1f))
            ExifInterface.ORIENTATION_ROTATE_270 -> setRotate(270f)
        }
    }
}
