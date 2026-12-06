package com.moremoney.app.offline

import org.bouncycastle.crypto.InvalidCipherTextException
import org.bouncycastle.crypto.engines.AESEngine
import org.bouncycastle.crypto.modes.GCMBlockCipher
import org.bouncycastle.crypto.params.AEADParameters
import org.bouncycastle.crypto.params.KeyParameter
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

internal object BackupCrypto {
    private val magic = byteArrayOf(0x4D, 0x4D, 0x42, 0x41, 0x4B, 0x01)
    private const val saltLength = 16
    private const val nonceLength = 12
    private const val tagLength = 16
    private const val iterations = 600_000
    private const val maxCiphertext = 40 * 1024 * 1024
    private val random = SecureRandom()

    fun encrypt(output: OutputStream, passphrase: CharArray, writePayload: (OutputStream) -> Unit) {
        val salt = ByteArray(saltLength).also(random::nextBytes)
        val nonce = ByteArray(nonceLength).also(random::nextBytes)
        val header = magic + salt + nonce
        val cipher = encryptionCipher(passphrase, salt, nonce, header)
        val bounded = BoundedOutput(output, maxCiphertext, "加密备份超过 40 MB")
        bounded.write(header)
        val encryption = object : OutputStream() {
            private val single = ByteArray(1)
            override fun write(value: Int) {
                single[0] = value.toByte()
                write(single, 0, 1)
            }

            override fun write(bytes: ByteArray, offset: Int, length: Int) {
                cipher.update(bytes, offset, length)?.let(bounded::write)
            }
        }
        writePayload(encryption)
        bounded.write(cipher.doFinal())
        bounded.flush()
    }

    fun decrypt(input: InputStream, passphrase: CharArray, temporaryArchive: File, checkCancelled: () -> Unit = {}) {
        var verified = false
        try {
            val header = ByteArray(magic.size + saltLength + nonceLength)
            try {
                DataInputStream(input).readFully(header)
            } catch (_: EOFException) {
                throw IllegalArgumentException("无法识别该 .mmbak 文件或备份版本")
            }
            require(magic.indices.all { header[it] == magic[it] }) { "无法识别该 .mmbak 文件或备份版本" }
            val saltEnd = magic.size + saltLength
            val salt = header.copyOfRange(magic.size, saltEnd)
            val nonce = header.copyOfRange(saltEnd, header.size)

            // Use the lightweight API to keep both buffers bounded even if the system
            // Cipher provider buffers a whole GCM message during decryption.
            val gcm = GCMBlockCipher.newInstance(AESEngine.newInstance())
            val key = deriveKey(passphrase, salt)
            try {
                gcm.init(false, AEADParameters(KeyParameter(key), tagLength * 8, nonce, header))
            } finally {
                key.fill(0)
            }
            val encrypted = ByteArray(8192)
            val plain = ByteArray(encrypted.size + tagLength)
            try {
                temporaryArchive.outputStream().buffered().use { output ->
                    var total = header.size
                    while (true) {
                        checkCancelled()
                        val count = input.read(encrypted)
                        if (count == -1) break
                        require(count <= maxCiphertext - total) { "加密备份超过 40 MB" }
                        total += count
                        val produced = gcm.processBytes(encrypted, 0, count, plain, 0)
                        output.write(plain, 0, produced)
                    }
                    output.write(plain, 0, gcm.doFinal(plain, 0))
                }
            } catch (_: InvalidCipherTextException) {
                throw IllegalArgumentException("备份口令错误或文件已损坏")
            } finally {
                plain.fill(0)
                encrypted.fill(0)
            }
            checkCancelled()
            verified = true
        } finally {
            if (!verified) temporaryArchive.delete()
        }
    }

    private fun encryptionCipher(passphrase: CharArray, salt: ByteArray, nonce: ByteArray, header: ByteArray): Cipher {
        val key = deriveKey(passphrase, salt)
        return try {
            Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(tagLength * 8, nonce))
                updateAAD(header)
            }
        } finally {
            key.fill(0)
        }
    }

    private fun deriveKey(passphrase: CharArray, salt: ByteArray): ByteArray {
        require(passphrase.size in 8..128) { "备份口令须为 8 至 128 个字符" }
        val spec = PBEKeySpec(passphrase, salt, iterations, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}

internal class BoundedInput(input: InputStream, private val limit: Int, private val error: String) : FilterInputStream(input) {
    private var size = 0

    override fun read(): Int = `in`.read().also { if (it >= 0) count(1) }

    override fun read(bytes: ByteArray, offset: Int, length: Int): Int = `in`.read(bytes, offset, length)
        .also { if (it > 0) count(it) }

    private fun count(amount: Int) {
        require(amount <= limit - size) { error }
        size += amount
    }
}

internal class BoundedOutput(output: OutputStream, private val limit: Int, private val error: String) :
    FilterOutputStream(output) {
    private var size = 0

    override fun write(value: Int) {
        require(size < limit) { error }
        out.write(value)
        size++
    }

    override fun write(bytes: ByteArray, offset: Int, length: Int) {
        require(length <= limit - size) { error }
        out.write(bytes, offset, length)
        size += length
    }
}
