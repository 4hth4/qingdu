package com.qingdu.reader.core.source.fanqie

import com.qingdu.reader.core.model.ChapterMarks

internal object FanqieText {
    const val AUTHOR_SPEAK_LABEL = ChapterMarks.AUTHOR_NOTE_LABEL
    const val IMAGE_MARKER = ChapterMarks.IMAGE

    private val ENTITY = Regex("&(?:#([0-9]{1,7})|#[xX]([0-9A-Fa-f]{1,6})|([A-Za-z][A-Za-z0-9]{1,31}));")
    private val TAG = Regex("<[^>]+>")
    private val BLOCK_BREAK = Regex("(?i)<\\s*(br|/p|/div|/h[1-6]|/li)[^>]*>")
    private val IMAGE_TAG = Regex("<img\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val DATA_SRC = Regex("data-src\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
    private val SRC = Regex("(?<![-A-Za-z0-9_])src\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
    private val IMG_WIDTH = Regex("img-width\\s*=\\s*[\"'](\\d{1,6})[\"']", RegexOption.IGNORE_CASE)
    private val IMG_HEIGHT = Regex("img-height\\s*=\\s*[\"'](\\d{1,6})[\"']", RegexOption.IGNORE_CASE)

    private val NAMED = mapOf(
        "nbsp" to " ",
        "amp" to "&",
        "lt" to "<",
        "gt" to ">",
        "quot" to "\"",
        "apos" to "'",
        "ldquo" to "\u201C",
        "rdquo" to "\u201D",
        "lsquo" to "\u2018",
        "rsquo" to "\u2019",
        "hellip" to "\u2026",
        "mdash" to "\u2014",
        "ndash" to "\u2013"
    )

    fun decodeEntities(value: String): String {
        if (value.indexOf('&') < 0) return value
        var text = value
        repeat(MAX_PASSES) {
            val decoded = ENTITY.replace(text) { decodeEntity(it) }
            if (decoded == text) return text
            text = decoded
            if (text.indexOf('&') < 0) return text
        }
        return text
    }

    fun stripHtml(value: String): String = decodeEntities(
        IMAGE_TAG.replace(value) { imageMarker(it.value) }
            .replace(BLOCK_BREAK, "\n")
            .replace(TAG, "")
    )
        .lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .joinToString("\n")

    fun appendAuthorSpeak(text: String, rawNote: String): String {
        val note = stripHtml(rawNote)
        if (note.isBlank()) return text
        val block = AUTHOR_SPEAK_LABEL + "\n" + note
        return if (text.isBlank()) block else text + "\n" + block
    }

    private fun imageMarker(tag: String): String {
        val raw = ((DATA_SRC.find(tag) ?: SRC.find(tag))?.groupValues?.get(1) ?: return "").trim()
        if (raw.isEmpty()) return ""
        val url = if (raw.startsWith("//")) "https:$raw" else raw
        if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) return ""
        val width = IMG_WIDTH.find(tag)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val height = IMG_HEIGHT.find(tag)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        return "\n" + IMAGE_MARKER + width + ChapterMarks.FIELD_SEP + height + ChapterMarks.FIELD_SEP + url + "\n"
    }

    private fun decodeEntity(match: MatchResult): String {
        val decimal = match.groupValues[1]
        if (decimal.isNotEmpty()) return codePoint(decimal.toIntOrNull()) ?: match.value
        val hex = match.groupValues[2]
        if (hex.isNotEmpty()) return codePoint(hex.toIntOrNull(16)) ?: match.value
        return NAMED[match.groupValues[3].lowercase()] ?: match.value
    }

    private fun codePoint(code: Int?): String? {
        if (code == null || code <= 0 || code > MAX_CODE_POINT) return null
        return runCatching { String(Character.toChars(code)) }.getOrNull()
    }

    private const val MAX_PASSES = 2
    private const val MAX_CODE_POINT = 0x10FFFF
}
