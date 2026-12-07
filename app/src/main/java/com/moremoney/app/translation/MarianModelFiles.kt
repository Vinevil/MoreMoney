package com.moremoney.app.translation

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.Properties
import java.util.zip.GZIPInputStream

internal object MarianModelFiles {
    private val files = listOf("encoder.onnx", "decoder.onnx", "source.spm", "target.spm", "vocab.json", "config.json", "generation_config.json", "weights.bin")

    @Synchronized
    fun materialize(openAsset: (String) -> InputStream, directory: File): File {
        val manifest = openAsset("model.properties").use(InputStream::readBytes)
        val properties = Properties().apply { load(manifest.inputStream()) }
        val marker = directory.resolve("model.properties")
        if (marker.isFile && marker.readBytes().contentEquals(manifest) && files.all {
                directory.resolve(it).length() == properties.getProperty("$it.size").toLong()
            }) return directory

        val staging = File(directory.parentFile, ".${directory.name}.staging")
        staging.deleteRecursively()
        if (!staging.mkdirs()) throw IOException("Cannot create model staging directory")
        try {
            for (name in files) {
                val assetName = if (name == "weights.bin") "weights.nmt" else name
                val digest = MessageDigest.getInstance("SHA-256")
                val length = openAsset(assetName).use { asset ->
                    val bytes = if (name == "weights.bin") GZIPInputStream(asset, 65536) else asset
                    DigestInputStream(bytes, digest).use { verified ->
                        staging.resolve(name).outputStream().use { verified.copyTo(it, 65536) }
                    }
                }
                val hash = digest.digest().joinToString("") { "%02x".format(it) }
                if (length != properties.getProperty("$name.size").toLong() || hash != properties.getProperty("$name.sha256")) {
                    throw IOException("Corrupt bundled model asset: $name")
                }
            }
            staging.resolve(marker.name).writeBytes(manifest)
            if ((directory.exists() && !directory.deleteRecursively()) || !staging.renameTo(directory)) {
                throw IOException("Cannot install bundled model files")
            }
        } finally {
            staging.deleteRecursively()
        }
        return directory
    }
}
