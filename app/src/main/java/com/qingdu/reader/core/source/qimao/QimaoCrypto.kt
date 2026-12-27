package com.qingdu.reader.core.source.qimao

import android.util.Base64
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

internal object QimaoCrypto {
    fun sign(values: Map<String, String>): String {
        val canonical = values.toSortedMap().entries.joinToString("") { "${it.key}=${it.value}" }
        return MessageDigest.getInstance("MD5")
            .digest((canonical + SIGN_KEY).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    fun decryptContent(encoded: String, cacheDirectory: File): String {
        val bytes = Base64.decode(encoded, Base64.DEFAULT)
        require(bytes.size >= 32 && (bytes.size - 16) % 16 == 0) { "章节正文格式无效" }
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(CONTENT_KEY.toByteArray(Charsets.US_ASCII), "AES"),
            IvParameterSpec(bytes.copyOfRange(0, 16))
        )
        val plain = cipher.doFinal(bytes, 16, bytes.size - 16)
        if (isZip(plain)) return epubToText(plain, cacheDirectory)
        return htmlToText(String(plain, Charsets.UTF_8))
    }

    private fun isZip(bytes: ByteArray): Boolean =
        bytes.size >= 4 &&
            bytes[0] == 0x50.toByte() &&
            bytes[1] == 0x4b.toByte() &&
            bytes[2] == 0x03.toByte() &&
            bytes[3] == 0x04.toByte()

    private fun epubToText(bytes: ByteArray, cacheDirectory: File): String {
        cacheDirectory.mkdirs()
        val temp = File.createTempFile("qimao-chapter-", ".epub", cacheDirectory)
        try {
            temp.writeBytes(bytes)
            ZipFile(temp).use { zip ->
                val sections = StringBuilder()
                var total = 0
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (entry.isDirectory || !HTML_ENTRY.containsMatchIn(entry.name)) continue
                    val raw = zip.getInputStream(entry).readBytes()
                    total += raw.size
                    require(total <= MAX_EPUB_BYTES) { "章节内容过大" }
                    val html = String(raw, Charsets.UTF_8)
                    val text = htmlToText(BODY_HEADING.replace(html) { it.groupValues[1] })
                        .ifBlank { htmlToText(html) }
                    if (text.isNotBlank()) {
                        if (sections.isNotEmpty()) sections.append("\n\n")
                        sections.append(text)
                    }
                }
                return sections.toString().trim()
            }
        } finally {
            temp.delete()
        }
    }


    fun decryptResponse(encoded: String): String {
        val transformed = buildString(encoded.length) {
            encoded.forEach { append(RESPONSE_DECODE_MAP[it] ?: it) }
        }
        return String(Base64.decode(transformed, Base64.DEFAULT), Charsets.UTF_8)
    }

    fun plainText(value: String): String = value
        .replace(Regex("<[^>]+>"), "")
        .replace("&nbsp;", " ")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&amp;", "&")
        .trim()

    private fun htmlToText(value: String): String {
        var text = value
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</p>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</h[1-6]>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</li>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&nbsp;", " ")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&amp;", "&")
        text = NUMERIC_ENTITY.replace(text) { match ->
            val radix = if (match.groupValues[1].equals("x", true)) 16 else 10
            val digits = match.groupValues[2]
            runCatching { String(Character.toChars(digits.toInt(radix))) }.getOrDefault(match.value)
        }
        return text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }

    private val NUMERIC_ENTITY = Regex("&#([xX]?)([0-9A-Fa-f]+);")
    private val HTML_ENTRY = Regex("(?i)\\.(x?html?|htm)$")
    private val BODY_HEADING = Regex("(?is)(<body[^>]*>)\\s*<h[1-6][^>]*>.*?</h[1-6]>")
    private const val MAX_EPUB_BYTES = 8 * 1024 * 1024

    private val RESPONSE_DECODE_MAP = mapOf(
        '5' to '+', 'N' to '/', 'h' to '0', 'E' to '1', 'i' to '2', 'l' to '3', 'D' to '4', 'n' to '5',
        'z' to '6', '0' to '7', '1' to '8', 'J' to '9', 'C' to 'A', '6' to 'B', '7' to 'C', 'q' to 'D',
        'S' to 'E', 'm' to 'F', 'T' to 'G', '8' to 'H', '9' to 'I', '-' to 'J', 'F' to 'K', 'k' to 'L',
        'G' to 'M', 'K' to 'N', 'o' to 'O', 'r' to 'P', '4' to 'Q', 's' to 'R', 't' to 'S', 'u' to 'T',
        'H' to 'U', 'v' to 'V', 'B' to 'W', 'w' to 'X', 'x' to 'Y', 'O' to 'Z', 'I' to 'a', 'L' to 'b',
        'c' to 'c', 'd' to 'd', 'M' to 'e', 'e' to 'f', 'A' to 'g', 'f' to 'h', 'g' to 'i', 'P' to 'j',
        'Q' to 'k', 'R' to 'l', 'b' to 'm', 'y' to 'n', 'U' to 'o', '2' to 'p', 'p' to 'q', '3' to 'r',
        'V' to 's', 'j' to 't', 'W' to 'u', 'X' to 'v', '_' to 'w', 'Y' to 'x', 'Z' to 'y', 'a' to 'z'
    )

    private const val SIGN_KEY = "d3dGiJc651gSQ8w1"
    private const val CONTENT_KEY = "242ccb8230d709e1"
}
