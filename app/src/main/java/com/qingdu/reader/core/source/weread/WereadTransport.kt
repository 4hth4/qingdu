package com.qingdu.reader.core.source.weread

import java.io.ByteArrayInputStream
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

internal object WereadTransport {
    private val MAGIC = byteArrayOf(0x51, 0x44, 0x30, 0x31)
    private const val HEADER_SIZE = 5
    private const val IV_SIZE = 12
    private const val TAG_SIZE = 16
    private const val TAG_BITS = TAG_SIZE * 8
    private const val FLAG_PLAIN = 0
    private const val FLAG_GZIP = 1
    private const val TRANSFORM = "AES/GCM/NoPadding"

    fun deriveKey(secret: String): ByteArray = MessageDigest.getInstance("SHA-256")
        .digest("qingdu:transport:api:$secret".toByteArray(Charsets.UTF_8))

    fun seal(value: String, key: ByteArray): ByteArray {
        val header = ByteArray(HEADER_SIZE)
        System.arraycopy(MAGIC, 0, header, 0, MAGIC.size)
        header[HEADER_SIZE - 1] = FLAG_PLAIN.toByte()
        val iv = ByteArray(IV_SIZE).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(header)
        val sealed = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        if (sealed.size <= TAG_SIZE) throw IOException("加密报文生成失败")
        val cipherText = sealed.copyOfRange(0, sealed.size - TAG_SIZE)
        val tag = sealed.copyOfRange(sealed.size - TAG_SIZE, sealed.size)
        return header + iv + tag + cipherText
    }

    fun isEnvelope(frame: ByteArray): Boolean {
        if (frame.size <= HEADER_SIZE + IV_SIZE + TAG_SIZE) return false
        if (!frame.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) return false
        val flags = frame[HEADER_SIZE - 1].toInt() and 0xFF
        return flags == FLAG_GZIP || flags == FLAG_PLAIN
    }

    fun open(frame: ByteArray, key: ByteArray): String {
        if (frame.size <= HEADER_SIZE + IV_SIZE + TAG_SIZE) throw IOException("加密响应格式无效")
        if (!frame.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) throw IOException("加密响应格式无效")
        val flags = frame[HEADER_SIZE - 1].toInt() and 0xFF
        if (flags != FLAG_GZIP && flags != FLAG_PLAIN) throw IOException("加密响应版本不受支持")
        val header = frame.copyOfRange(0, HEADER_SIZE)
        val iv = frame.copyOfRange(HEADER_SIZE, HEADER_SIZE + IV_SIZE)
        val tag = frame.copyOfRange(HEADER_SIZE + IV_SIZE, HEADER_SIZE + IV_SIZE + TAG_SIZE)
        val body = frame.copyOfRange(HEADER_SIZE + IV_SIZE + TAG_SIZE, frame.size)
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(header)
        val plain = try {
            cipher.doFinal(body + tag)
        } catch (error: Exception) {
            throw IOException("加密响应校验失败", error)
        }
        return (if (flags == FLAG_GZIP) gunzip(plain) else plain).toString(Charsets.UTF_8)
    }

    private fun gunzip(value: ByteArray): ByteArray {
        val input = GZIPInputStream(ByteArrayInputStream(value))
        return input.use { it.readBytes() }
    }
}
