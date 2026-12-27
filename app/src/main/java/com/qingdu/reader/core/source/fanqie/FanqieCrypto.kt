@file:OptIn(ExperimentalUnsignedTypes::class)

package com.qingdu.reader.core.source.fanqie

import android.util.Base64
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

internal object FanqieCrypto {
    val random = SecureRandom()

    fun md5(bytes: ByteArray): ByteArray = MessageDigest.getInstance("MD5").digest(bytes)

    fun hex(bytes: ByteArray): String = buildString(bytes.size * 2) {
        bytes.forEach { append("%02x".format(it.toInt() and 0xff)) }
    }

    fun hexToBytes(value: String): ByteArray = ByteArray(value.length / 2) {
        value.substring(it * 2, it * 2 + 2).toInt(16).toByte()
    }

    fun randomBytes(size: Int): ByteArray = ByteArray(size).also(random::nextBytes)

    fun aesEncrypt(key: ByteArray, iv: ByteArray, plain: ByteArray, padding: Boolean): ByteArray =
        cipher(Cipher.ENCRYPT_MODE, key, iv, if (padding) "AES/CBC/PKCS5Padding" else "AES/CBC/NoPadding").doFinal(plain)

    fun aesDecrypt(key: ByteArray, iv: ByteArray, encrypted: ByteArray): ByteArray =
        cipher(Cipher.DECRYPT_MODE, key, iv, "AES/CBC/PKCS5Padding").doFinal(encrypted)

    private fun cipher(mode: Int, key: ByteArray, iv: ByteArray, transformation: String): Cipher =
        Cipher.getInstance(transformation).apply { init(mode, SecretKeySpec(key, "AES"), IvParameterSpec(iv)) }

    fun sm3(bytes: ByteArray): ByteArray {
        val initial = intArrayOf(
            0x7380166f, 0x4914b2b9, 0x172442d7, 0xda8a0600L.toInt(),
            0xa96f30bcL.toInt(), 0x163138aa, 0xe38dee4dL.toInt(), 0xb0fb0e4eL.toInt()
        )
        val bitLength = bytes.size.toLong() * 8
        val total = (bytes.size + 72) and -64
        val message = ByteArray(total)
        bytes.copyInto(message)
        message[bytes.size] = 0x80.toByte()
        for (i in 0 until 8) message[total - 1 - i] = ((bitLength ushr (i * 8)) and 0xff).toByte()
        val vector = initial.copyOf()
        val words = IntArray(68)
        val derived = IntArray(64)
        for (offset in message.indices step 64) {
            for (j in 0 until 16) {
                val p = offset + j * 4
                words[j] = ((message[p].toInt() and 0xff) shl 24) or
                    ((message[p + 1].toInt() and 0xff) shl 16) or
                    ((message[p + 2].toInt() and 0xff) shl 8) or
                    (message[p + 3].toInt() and 0xff)
            }
            for (j in 16 until 68) {
                val x = words[j - 16] xor words[j - 9] xor words[j - 3].rotateLeft(15)
                words[j] = x xor x.rotateLeft(15) xor x.rotateLeft(23) xor words[j - 13].rotateLeft(7) xor words[j - 6]
            }
            for (j in 0 until 64) derived[j] = words[j] xor words[j + 4]
            var a = vector[0]
            var b = vector[1]
            var c = vector[2]
            var d = vector[3]
            var e = vector[4]
            var f = vector[5]
            var g = vector[6]
            var h = vector[7]
            for (j in 0 until 64) {
                val t = if (j < 16) 0x79cc4519 else 0x7a879d8a
                val a12 = a.rotateLeft(12)
                val ss1 = (a12 + e + t.rotateLeft(j and 31)).rotateLeft(7)
                val ss2 = ss1 xor a12
                val ff = if (j < 16) a xor b xor c else (a and b) or (a and c) or (b and c)
                val gg = if (j < 16) e xor f xor g else (e and f) or (e.inv() and g)
                val tt1 = ff + d + ss2 + derived[j]
                val tt2 = gg + h + ss1 + words[j]
                d = c
                c = b.rotateLeft(9)
                b = a
                a = tt1
                h = g
                g = f.rotateLeft(19)
                f = e
                e = tt2 xor tt2.rotateLeft(9) xor tt2.rotateLeft(17)
            }
            vector[0] = vector[0] xor a
            vector[1] = vector[1] xor b
            vector[2] = vector[2] xor c
            vector[3] = vector[3] xor d
            vector[4] = vector[4] xor e
            vector[5] = vector[5] xor f
            vector[6] = vector[6] xor g
            vector[7] = vector[7] xor h
        }
        return ByteArray(32) { index ->
            (vector[index / 4] ushr (24 - (index % 4) * 8)).toByte()
        }
    }
}

private fun Int.rotateLeft(distance: Int): Int = Integer.rotateLeft(this, distance)

private fun rotateRight64(value: ULong, distance: Int): ULong {
    val shift = distance and 63
    if (shift == 0) return value
    return (value shr shift) or (value shl (64 - shift))
}

private fun rotateLeft64(value: ULong, distance: Int): ULong = rotateRight64(value, 64 - distance)

private fun readULongLe(bytes: ByteArray, offset: Int): ULong {
    var value = 0uL
    for (i in 7 downTo 0) value = (value shl 8) or (bytes[offset + i].toULong() and 0xffuL)
    return value
}

private fun writeULongLe(value: ULong): ByteArray {
    var remaining = value
    return ByteArray(8) {
        (remaining and 0xffuL).toByte().also { remaining = remaining shr 8 }
    }
}

internal object LadonSigner {
    fun sign(timestamp: Long, aid: String, random: ByteArray = FanqieCrypto.randomBytes(4)): String {
        val digest = FanqieCrypto.md5(random + "1967".toByteArray())
        val key = FanqieCrypto.hex(digest).toByteArray()
        val plain = "$timestamp-1611921764-$aid".toByteArray().pad16()
        val words = ULongArray(4) { readULongLe(key, it * 8) }
        val schedule = ULongArray(34)
        val left = ULongArray(36)
        schedule[0] = words[0]
        left[0] = words[1]
        left[1] = words[2]
        left[2] = words[3]
        for (i in 0 until 33) {
            val li = (rotateRight64(left[i], 8) + schedule[i]) xor i.toULong()
            val ki = rotateLeft64(schedule[i], 3) xor li
            left[i + 3] = li
            schedule[i + 1] = ki
        }
        val encrypted = ByteArray(plain.size)
        for (offset in plain.indices step 16) {
            var x = readULongLe(plain, offset + 8)
            var y = readULongLe(plain, offset)
            for (roundKey in schedule) {
                x = (rotateRight64(x, 8) + y) xor roundKey
                y = rotateLeft64(y, 3) xor x
            }
            writeULongLe(y).copyInto(encrypted, offset)
            writeULongLe(x).copyInto(encrypted, offset + 8)
        }
        return Base64.encodeToString(random + encrypted, Base64.NO_WRAP)
    }
}

private fun ByteArray.pad16(): ByteArray {
    val padding = 16 - size % 16
    return ByteArray(size + padding) { if (it < size) this[it] else padding.toByte() }
}

internal object ArgusSigner {
    private const val CHANNEL = "NX551J"
    private const val PLATFORM = "v04.04.05-ov-android"
    private const val APP_ID = "1611921764"
    private val seed8 = FanqieCrypto.hexToBytes("f2f7fcfff2f7fcff")
    private val head9 = FanqieCrypto.hexToBytes("a66ead9f7701d00c18")
    private val defaultKey = FanqieCrypto.md5(FanqieCrypto.hexToBytes("ac1adaae95a7af94a5114ab3b3a97dd8"))
    private val defaultIv = FanqieCrypto.md5(FanqieCrypto.hexToBytes("0050aa0a39314c40528caec95256c28c"))
    private val trailer = FanqieCrypto.hexToBytes("f2616f0d0d0d0d0d0d0d0d0d0d0d0d0d")
    private val schedule = ULongArray(72).also { values ->
        val seed = FanqieCrypto.hexToBytes("fc78e0a9657a0c748ce51559903ccf03510e51d3cff232d71343e88a321c5304")
        for (i in 0 until 4) values[i] = readULongLe(seed, i * 8)
        val x28 = 0x3dc94c3a046d678buL
        var x9 = 0x04531c328ae84313uL
        for (i in 0 until 68) {
            val shift = if (i + 4 < 0x42) i else i - 0x3e
            val bit = (x28 shr shift) and 1uL
            val selected = (ULong.MAX_VALUE - 3uL) + bit
            val s = values[i + 1] xor rotateRight64(x9, 3)
            val out = values[i] xor rotateRight64(s, 1) xor s xor selected
            values[i + 4] = out
            x9 = out
        }
    }

    fun sign(
        query: String,
        deviceId: String,
        aid: String,
        versionName: String,
        timestamp: Long,
        body: String?,
        nonce: ULong = FanqieCrypto.random.nextInt().toULong() and 0x7fffffffuL
    ): String {
        val bodyBytes = body?.takeIf { it.isNotEmpty() }?.toByteArray()
        val bodyDigest = if (bodyBytes == null) ByteArray(16) else FanqieCrypto.md5(bodyBytes)
        val sub15 = encodeRecords(
            Record(1, value = 1uL), Record(2, value = 1uL), Record(3, value = 1uL), Record(7, value = 0xc792ecccuL)
        )
        val sub23 = encodeRecords(
            Record(1, bytes = CHANNEL.toByteArray()), Record(2, value = 0x2004uL), Record(4, value = 0x80e0d800uL)
        )
        val proto = encodeRecords(
            Record(1, value = 0x40401252uL),
            Record(2, value = 2uL),
            Record(3, value = nonce),
            Record(4, bytes = aid.toByteArray()),
            Record(5, bytes = deviceId.toByteArray()),
            Record(6, bytes = APP_ID.toByteArray()),
            Record(7, bytes = versionName.toByteArray()),
            Record(8, bytes = PLATFORM.toByteArray()),
            Record(9, value = 0x08080a40uL),
            Record(10, bytes = ByteArray(8)),
            Record(11, value = 0uL),
            Record(12, value = (timestamp.toULong() * 2uL) and 0xffffffffuL),
            Record(13, bytes = FanqieCrypto.sm3(bodyDigest).copyOf(6)),
            Record(14, bytes = FanqieCrypto.sm3(query.toByteArray()).copyOf(6)),
            Record(15, bytes = sub15),
            Record(16, bytes = ByteArray(0)),
            Record(20, bytes = "none".toByteArray()),
            Record(21, value = 0x2e2uL),
            Record(23, bytes = sub23),
            Record(25, value = 2uL)
        ).pad16()
        val blockCount = proto.size / 16
        val mixed = ByteArray(blockCount * 16)
        for (i in 0 until blockCount) mixBlock(proto, mixed, i * 16)
        val buffer = ByteArray(8 + mixed.size)
        seed8.copyInto(buffer)
        mixed.copyInto(buffer, 8)
        for (i in 8 until buffer.size) buffer[i] = (buffer[i].toInt() xor buffer[i and 7].toInt()).toByte()
        val reversed = buffer.reversedArray()
        val plain = ByteArray((9 + reversed.size) / 16 * 16)
        head9.copyInto(plain)
        reversed.copyInto(plain, 9, 0, plain.size - 9)
        val first = FanqieCrypto.aesEncrypt(defaultKey, defaultIv, plain, false)
        val second = FanqieCrypto.aesEncrypt(defaultKey, first.copyOfRange(first.size - 16, first.size), trailer, false)
        return Base64.encodeToString(byteArrayOf(0xf2.toByte(), 0x81.toByte()) + first + second, Base64.NO_WRAP)
    }

    private fun mixBlock(block: ByteArray, output: ByteArray, offset: Int) {
        var x23 = readULongLe(block, offset)
        var x22 = readULongLe(block, offset + 8)
        for (j in 0 until 72) {
            val t = x23 xor rotateRight64(x22, 62) xor schedule[j] xor (rotateLeft64(x22, 1) and rotateLeft64(x22, 8))
            x23 = x22
            x22 = t
        }
        writeULongLe(x23).copyInto(output, offset)
        writeULongLe(x22).copyInto(output, offset + 8)
    }

    private class Record(val field: Int, val value: ULong? = null, val bytes: ByteArray? = null)

    private fun encodeRecords(vararg records: Record): ByteArray {
        val output = ByteArrayOutputStream()
        records.forEach { record ->
            if (record.bytes != null) {
                writeVarint(output, ((record.field shl 3) or 2).toULong())
                writeVarint(output, record.bytes.size.toULong())
                output.write(record.bytes)
            } else {
                writeVarint(output, (record.field shl 3).toULong())
                writeVarint(output, record.value ?: 0uL)
            }
        }
        return output.toByteArray()
    }

    private fun writeVarint(output: ByteArrayOutputStream, input: ULong) {
        var value = input and 0xffffffffuL
        while (value >= 0x80uL) {
            output.write(((value and 0x7fuL) or 0x80uL).toInt())
            value = value shr 7
        }
        output.write(value.toInt())
    }
}
