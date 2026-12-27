package com.qingdu.reader.core.source.qqread

import android.util.Base64
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

internal object QqreadFockDecoder {
    private const val KEYPOOL_SUFFIX = "KNVA76RTD8YZXZ6Z"
    private const val HEADER_SIZE = 256
    private const val BODY_OFFSET = 128
    private const val BLOCK_SIZE = 16
    private val POOL_ENTRY = Regex("[0-9a-fA-F]{16}")

    fun decrypt(encrypted: String, pool: String, fuid: String, additionalKey: String): String {
        if (encrypted.isBlank() || pool.isBlank() || fuid.isBlank() || additionalKey.isBlank()) {
            throw IOException("章节解密数据不完整，请稍后重试")
        }
        val payload = decodeBase64(encrypted)
        val poolData = decodeBase64(pool)
        val fuidBytes = fuid.toByteArray(Charsets.UTF_8)
        val additionalBytes = additionalKey.toByteArray(Charsets.UTF_8)
        if (payload.size < HEADER_SIZE || payload.size % BLOCK_SIZE != 0) {
            throw IOException("章节密文格式无效，请重新加载")
        }
        if (poolData.isEmpty() || poolData.size % BLOCK_SIZE != 0) {
            throw IOException("章节密钥数据无效，请重新加载")
        }
        val poolKey = sha256(fuidBytes + KEYPOOL_SUFFIX.toByteArray(Charsets.US_ASCII))
        val header = decryptBlocks(poolKey, ByteArray(BLOCK_SIZE), payload.copyOfRange(0, HEADER_SIZE))
        val body = header.copyOfRange(BODY_OFFSET, HEADER_SIZE) + payload.copyOfRange(HEADER_SIZE, payload.size)
        for (entry in decryptPool(poolData, poolKey)) {
            try {
                val chapterKey = sha256(entry.toByteArray(Charsets.US_ASCII) + fuidBytes + additionalBytes)
                val iv = chapterKey.copyOfRange(0, BLOCK_SIZE)
                val first = unpad(decryptBlocks(chapterKey, iv, body))
                val compressed = unpad(decryptBlocks(chapterKey, iv, first))
                if (compressed.size < 2 || compressed[0] != 0x1F.toByte() || compressed[1] != 0x8B.toByte()) continue
                val text = gunzip(compressed).toString(Charsets.UTF_8)
                    .replace("\r\n", "\n")
                    .replace('\r', '\n')
                    .trim()
                if (text.isNotEmpty()) return text
            } catch (_: Exception) {
            }
        }
        throw IOException("章节正文解密失败，请重新加载")
    }

    private fun decryptPool(poolData: ByteArray, poolKey: ByteArray): List<String> {
        val plaintext = try {
            unpad(decryptBlocks(poolKey, poolKey.copyOfRange(0, BLOCK_SIZE), poolData)).toString(Charsets.US_ASCII)
        } catch (_: Exception) {
            throw IOException("章节密钥池无效，请重新加载")
        }
        val entries = plaintext.split(',').filter { POOL_ENTRY.matches(it) }
        if (entries.isEmpty()) throw IOException("章节密钥池无效，请重新加载")
        return entries
    }

    private fun decodeBase64(value: String): ByteArray {
        val compact = value.filterNot { it.isWhitespace() }
        return try {
            Base64.decode(compact, Base64.NO_WRAP)
        } catch (_: IllegalArgumentException) {
            throw IOException("章节密文编码无效，请重新加载")
        }
    }

    private fun sha256(value: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(value)

    private fun decryptBlocks(key: ByteArray, iv: ByteArray, data: ByteArray): ByteArray {
        require(key.size == 32) { "密钥长度无效" }
        require(iv.size == BLOCK_SIZE) { "初始向量长度无效" }
        require(data.isNotEmpty() && data.size % BLOCK_SIZE == 0) { "密文长度无效" }
        val cipher = Cipher.getInstance("AES/CBC/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        return cipher.doFinal(data)
    }

    private fun unpad(data: ByteArray): ByteArray {
        require(data.isNotEmpty() && data.size % BLOCK_SIZE == 0) { "填充数据长度无效" }
        val size = data.last().toInt() and 0xff
        require(size in 1..BLOCK_SIZE) { "填充长度无效" }
        repeat(size) { index ->
            require((data[data.size - 1 - index].toInt() and 0xff) == size) { "填充内容无效" }
        }
        return data.copyOfRange(0, data.size - size)
    }

    private fun gunzip(data: ByteArray): ByteArray {
        val output = ByteArrayOutputStream()
        GZIPInputStream(ByteArrayInputStream(data)).use { input ->
            input.copyTo(output)
        }
        return output.toByteArray()
    }
}
