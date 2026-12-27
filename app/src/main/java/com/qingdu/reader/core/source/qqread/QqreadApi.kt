package com.qingdu.reader.core.source.qqread

import com.qingdu.reader.core.source.ChapterContentEmptyException
import com.qingdu.reader.core.source.weread.WereadBackendConfig
import com.qingdu.reader.core.source.weread.WereadRequestSigner
import com.qingdu.reader.core.source.weread.WereadTransport
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private val QQREAD_GENERIC_CATEGORIES = setOf("出版", "小说", "非小说")

internal fun parseQqreadSearchResponse(response: JSONObject, requestedPage: Int): QqreadSearchPage {
    val code = response.optInt("code", -1)
    if (response.has("code") && code != 0) {
        val message = response.optString("msg").trim()
        throw IOException(message.ifBlank { "QQ 阅读搜索失败（code $code）" })
    }
    val data = response.optJSONObject("data") ?: throw IOException("QQ 阅读搜索响应为空")
    if (data.has("statusCode") && data.optInt("statusCode", -1) != 200) {
        val message = response.optString("msg").trim()
        throw IOException(message.ifBlank { "QQ 阅读搜索响应异常" })
    }
    val array = data.optJSONArray("books") ?: JSONArray()
    val books = ArrayList<QqreadBook>(array.length())
    val ids = HashSet<String>()
    for (index in 0 until array.length()) {
        val item = array.optJSONObject(index) ?: continue
        val id = item.optString("id").trim()
        val title = item.optString("title").trim()
        if (!Regex("\\d{1,20}").matches(id) || title.isEmpty() || !ids.add(id)) continue
        books += QqreadBook(
            id = id,
            title = title,
            author = item.optString("author").trim(),
            status = if (item.optBoolean("finished")) "完结" else "连载中",
            category = parseQqreadSearchCategory(item),
            wordCount = item.optLong("totalWords").coerceAtLeast(0),
            chapterCount = item.optLong("totalChapters").coerceAtLeast(0),
            score = item.optDouble("score", 0.0).takeIf { it > 0 }?.toString().orEmpty(),
            coverUrl = normalizeQqreadCoverUrl(item.optString("cover"))
        )
    }
    val actualPage = data.optInt("pageIndex", requestedPage).takeIf { it > 0 } ?: requestedPage
    val pageSize = data.optInt("pageSize", maxOf(array.length(), 1)).coerceAtLeast(1)
    val totalCount = data.optInt("total", books.size).coerceAtLeast(0)
    val totalPages = data.optInt("pages", 0).takeIf { it > 0 }
        ?: if (totalCount > 0) 1 + (totalCount - 1) / pageSize else 0
    return QqreadSearchPage(
        books = books,
        page = actualPage,
        hasMore = books.isNotEmpty() && actualPage < totalPages,
        totalCount = totalCount
    )
}

private fun parseQqreadSearchCategory(item: JSONObject): String {
    val names = ArrayList<String>()
    val categories = item.optJSONArray("categories")
    if (categories != null) {
        for (index in 0 until categories.length()) {
            val name = categories.optJSONObject(index)?.optString("name")?.trim().orEmpty()
            if (name.isNotEmpty()) names += name
        }
    }
    return names.firstOrNull { it !in QQREAD_GENERIC_CATEGORIES }
        ?: names.firstOrNull()
        ?: item.optString("categoryName").trim().ifBlank { item.optString("category").trim() }
}

private fun normalizeQqreadCoverUrl(value: String): String {
    val url = value.trim()
    return if (url.startsWith("http://", ignoreCase = true)) "https://${url.substring(7)}" else url
}

internal data class QqreadWebStats(
    val score: String = "",
    val readerText: String = ""
)

internal fun parseQqreadBookDetail(
    data: JSONObject,
    requestedId: String,
    webStats: QqreadWebStats? = null
): QqreadBookDetail {
    if ((data.has("retCode") && data.optInt("retCode", -1) != 0) || data.optString("title").isBlank()) {
        throw IOException("书籍不存在或已下架")
    }
    val tags = LinkedHashSet<String>()
    listOf("copyright", "categoryInfoV4SlaveName").forEach { key ->
        val value = data.optString(key).trim()
        if (value.isNotEmpty()) tags += value
    }
    val score = sequenceOf(webStats?.score, data.optString("score"))
        .map { it?.trim().orEmpty() }
        .firstOrNull { it.toDoubleOrNull()?.let { value -> value > 0 } == true }
        .orEmpty()
    return QqreadBookDetail(
        id = data.optString("bid").trim().ifBlank { requestedId },
        title = data.optString("title").trim(),
        author = data.optString("author").trim().ifBlank { "未知作者" },
        authorAvatar = data.optString("authoricon").trim(),
        status = if (data.optInt("isfinished") == 1) "完结" else "连载中",
        category = data.optString("categoryName")
            .ifBlank { data.optString("categoryInfoV4SlaveName") }
            .trim(),
        tags = tags.toList(),
        wordCount = data.optLong("wordscount").coerceAtLeast(0),
        chapterCount = data.optLong("totalChapters").coerceAtLeast(0),
        score = score,
        readerText = webStats?.readerText.orEmpty(),
        abstract = data.optString("intro").replace("\r\n", "\n").replace('\r', '\n').trim(),
        lastChapterTitle = data.optString("lastupdatechaptername").trim(),
        lastChapterUpdateTime = normalizeQqreadUpdateTime(data.optLong("updateDate")),
        coverUrl = data.optString("coverUrl").trim()
    )
}

internal fun normalizeQqreadUpdateTime(value: Long): Long =
    if (value > 10_000_000_000L) value / 1000 else value

internal fun parseQqreadWebStats(html: String): QqreadWebStats {
    val scoreSection = qqreadRatingSection(html, "score")
    val score = qqreadSpanText(scoreSection, "rating-count")
        .takeIf { it.toDoubleOrNull()?.let { value -> value > 0 && value <= 10 } == true }
        .orEmpty()
    val fansSection = qqreadRatingSection(html, "fans")
    val fansCount = qqreadSpanText(fansSection, "rating-count")
    val fansUnit = qqreadSpanText(fansSection, "rating-unit")
    val fansLabel = qqreadSpanText(fansSection, "rating-label")
    val readerText = if (fansCount.isNotEmpty() && fansLabel.contains("书友")) fansCount + fansUnit else ""
    return QqreadWebStats(score = score, readerText = readerText)
}

private fun qqreadRatingSection(html: String, name: String): String {
    val marker = "rating-item--$name"
    val start = html.indexOf(marker, ignoreCase = true)
    if (start < 0) return ""
    val end = html.indexOf("rating-item--", start + marker.length, ignoreCase = true)
    return html.substring(start, if (end >= 0) end else minOf(html.length, start + 4096))
}

private fun qqreadSpanText(html: String, className: String): String {
    if (html.isEmpty()) return ""
    val pattern = Regex(
        """<span\b[^>]*class\s*=\s*["'][^"']*\b${Regex.escape(className)}\b[^"']*["'][^>]*>([^<]*)</span>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    return pattern.find(html)?.groupValues?.get(1)?.trim().orEmpty()
}

private val CATALOG_LINE = Regex(
    "^([^,]+),(.*),(\\d+),-?\\d+,\\d+,-?\\d+,[0-9A-Fa-f]+,\\d+,\\d+,\\d+,[^,]*,\\d+,-?\\d+,\\d+,\\d+$"
)

internal fun parseQqreadCatalog(catalog: ByteArray): List<QqreadChapter> {
    val chapters = ArrayList<QqreadChapter>()
    for (line in catalog.toString(Charsets.UTF_8).lineSequence()) {
        val match = CATALOG_LINE.matchEntire(line) ?: continue
        val id = match.groupValues[1].trim()
        if (!Regex("\\d{1,10}").matches(id)) continue
        val title = match.groupValues[2].trim().ifBlank { "第 ${chapters.size + 1} 章" }
        chapters += QqreadChapter(
            id = id,
            title = title,
            index = chapters.size + 1,
            wordCount = match.groupValues[3].toLongOrNull() ?: 0L,
            paid = false
        )
    }
    return chapters
}

internal fun readQqreadTarEntry(archive: ByteArray, targetName: String): ByteArray? {
    var offset = 0
    while (offset + 512 <= archive.size) {
        val header = archive.copyOfRange(offset, offset + 512)
        if (header.all { it == 0.toByte() }) return null
        val name = header.copyOfRange(0, 100)
            .toString(Charsets.UTF_8)
            .substringBefore('\u0000')
            .removePrefix("./")
        val sizeText = header.copyOfRange(124, 136)
            .toString(Charsets.US_ASCII)
            .trim('\u0000', ' ')
        val size = sizeText.toIntOrNull(8) ?: return null
        val dataStart = offset + 512
        if (size < 0 || size > archive.size || dataStart > archive.size) return null
        val paddedSize = ((size + 511) / 512) * 512
        if (dataStart + paddedSize > archive.size) return null
        val type = header[156].toInt()
        if (name == targetName && (type == 0 || type == 48 || type == 32)) {
            return archive.copyOfRange(dataStart, dataStart + size)
        }
        offset = dataStart + paddedSize
    }
    return null
}

internal fun parseQqreadChapterContent(chapter: JSONObject, fallbackId: String): QqreadChapterContent {
    val encrypted = chapter.optString("encrypted")
    val text = if (encrypted.isNotBlank()) {
        QqreadFockDecoder.decrypt(
            encrypted = encrypted,
            pool = chapter.optString("pool"),
            fuid = chapter.optString("fuid"),
            additionalKey = chapter.optString("additionalKey")
        )
    } else {
        chapter.optString("text").ifBlank { chapter.optString("content") }
    }
    if (text.isBlank()) throw ChapterContentEmptyException("章节正文为空，请稍后重试")
    return QqreadChapterContent(
        id = chapter.optString("id").ifBlank { fallbackId },
        title = chapter.optString("title"),
        text = text
    )
}

class QqreadApi {
    fun search(keyword: String, page: Int = 1): QqreadSearchPage {
        val query = keyword.trim()
        require(query.isNotEmpty()) { "请输入书名或作者" }
        require(query.length <= 80) { "搜索关键词过长" }
        require(page in 1..100) { "页码无效" }
        val url = URL("$SEARCH_HOST/api/search?keywords=${encode(query)}&pageIndex=$page&pageSize=$SEARCH_PAGE_SIZE")
        return parseQqreadSearchResponse(upstreamJson(url, "搜索"), page)
    }

    fun searchSuggest(keyword: String): List<String> {
        val query = keyword.trim()
        if (query.isEmpty()) return emptyList()
        return runCatching { search(query).books.map { it.title } }
            .getOrDefault(emptyList())
            .distinct()
            .filterNot { it.equals(query, true) }
            .take(8)
    }

    fun getBookDetail(bookId: String): QqreadBookDetail {
        val id = bookId.trim()
        require(Regex("\\d{1,20}").matches(id)) { "书籍 ID 无效" }
        val url = URL("$COMMON_HOST/book/queryBookInfo?bid=$id&lutime=0&lucc=0&luv=0&types=0")
        val data = upstreamJson(url, "书籍详情")
        val detail = parseQqreadBookDetail(data, id)
        val webStats = runCatching {
            val webUrl = URL("$WEB_HOST/book-detail/$id")
            val html = upstreamBytes(
                webUrl,
                "书籍评分",
                userAgent = WEB_USER_AGENT,
                accept = "text/html,application/xhtml+xml"
            ).toString(Charsets.UTF_8)
            parseQqreadWebStats(html)
        }.getOrNull() ?: return detail
        return detail.copy(
            score = webStats.score.ifBlank { detail.score },
            readerText = webStats.readerText
        )
    }

    fun getCatalog(bookId: String): List<QqreadChapter> {
        val id = bookId.trim()
        require(Regex("\\d{1,20}").matches(id)) { "书籍 ID 无效" }
        val url = URL("$CHAPTER_HOST/ChapBatAuthWithPD?bookId=$id&type=0&tafauth=1&useindex=1&scids=0")
        val archive = upstreamBytes(url, "目录", MAX_CATALOG_RESPONSE_BYTES)
        val catalog = readQqreadTarEntry(archive, "${id}_ALL_o")
            ?: throw IOException("目录不存在或已下架")
        val chapters = parseQqreadCatalog(catalog)
        if (chapters.isEmpty()) throw IOException("这本书暂时没有可用章节")
        return chapters
    }

    fun readChapter(bookId: String, chapterId: String): QqreadChapterContent {
        val data = backendJson("/api/v1/qqread/books/$bookId/chapters/$chapterId").optJSONObject("data")
            ?: throw IOException("章节正文响应为空")
        val chapter = data.optJSONArray("chapters")?.optJSONObject(0)
            ?: throw IOException("章节正文为空，请稍后重试")
        return parseQqreadChapterContent(chapter, chapterId)
    }

    fun readChapterBatch(bookId: String, chapterIds: List<String>): Map<String, QqreadChapterContent> {
        if (chapterIds.isEmpty()) return emptyMap()
        val result = HashMap<String, QqreadChapterContent>()
        for (chunk in chapterIds.distinct().chunked(5)) {
            val body = JSONObject().put("chapterIds", JSONArray(chunk)).toString()
            val data = backendJson("/api/v1/qqread/books/$bookId/chapters", body).optJSONObject("data") ?: continue
            val chapters = data.optJSONArray("chapters") ?: continue
            for (index in 0 until chapters.length()) {
                val item = chapters.optJSONObject(index) ?: continue
                val id = item.optString("id").trim()
                if (id.isEmpty()) continue
                val content = runCatching { parseQqreadChapterContent(item, id) }.getOrNull() ?: continue
                result[id] = content
            }
        }
        return result
    }

    private fun upstreamBytes(
        url: URL,
        operation: String,
        maxBytes: Int = MAX_UPSTREAM_RESPONSE_BYTES,
        userAgent: String = "okhttp/3.12.0",
        accept: String = "application/json, application/octet-stream"
    ): ByteArray {
        val connection = url.openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 45_000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("Accept", accept)
            connection.setRequestProperty("User-Agent", userAgent)
            connection.setRequestProperty("Referer", "https://reader.qq.com/")
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val raw = stream?.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > maxBytes) throw IOException("QQ 阅读返回的数据过大")
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            } ?: ByteArray(0)
            if (status !in 200..299) {
                val text = raw.toString(Charsets.UTF_8)
                val upstreamMessage = runCatching { JSONObject(text).optString("message") }.getOrDefault("")
                throw IOException(upstreamMessage.ifBlank { "QQ 阅读$operation 暂时不可用（HTTP $status）" })
            }
            raw
        } finally {
            connection.disconnect()
        }
    }

    private fun upstreamJson(url: URL, operation: String): JSONObject {
        val text = upstreamBytes(url, operation).toString(Charsets.UTF_8)
        return runCatching { JSONObject(text) }.getOrElse { throw IOException("QQ 阅读$operation 响应格式无效") }
    }

    private fun backendJson(path: String, body: String? = null): JSONObject {
        val base = WereadBackendConfig.BASE_URL.trim().trimEnd('/')
        if (base.isEmpty()) throw IOException("倾读后端尚未配置")
        if (!base.startsWith("https://", true)) throw IOException("倾读后端必须使用 HTTPS")
        val apiKey = WereadBackendConfig.API_KEY
        if (apiKey.isBlank()) throw IOException("倾读后端 API Key 尚未配置")
        val transportKey = WereadTransport.deriveKey(apiKey)
        val headers = linkedMapOf(
            "Accept" to "application/json",
            "Authorization" to "Bearer $apiKey"
        )
        val payload = body?.let {
            headers["Content-Type"] = "application/octet-stream"
            WereadTransport.seal(it, transportKey)
        }
        headers.putAll(WereadRequestSigner.createHeaders(base + path, if (body == null) "GET" else "POST", payload, apiKey))
        return execute(base + path, headers, payload, transportKey)
    }

    private fun execute(url: String, headers: Map<String, String>, body: ByteArray?, transportKey: ByteArray? = null): JSONObject {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 90_000
            connection.instanceFollowRedirects = true
            connection.requestMethod = if (body == null) "GET" else "POST"
            headers.forEach { (key, value) -> connection.setRequestProperty(key, value) }
            if (body != null) {
                connection.doOutput = true
                connection.outputStream.use { it.write(body) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val raw = stream?.use { it.readBytes() } ?: ByteArray(0)
            val text = if (WereadTransport.isEnvelope(raw)) {
                WereadTransport.open(raw, transportKey ?: throw IOException("缺少解密密钥"))
            } else {
                raw.toString(Charsets.UTF_8)
            }
            if (status !in 200..299) {
                val message = runCatching {
                    JSONObject(text).optJSONObject("error")?.optString("message").orEmpty()
                }.getOrDefault("")
                throw IOException(message.ifBlank { "后端服务返回 HTTP $status" })
            }
            if (text.isBlank()) throw IOException("后端服务返回空响应")
            return JSONObject(text)
        } finally {
            connection.disconnect()
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())

    private companion object {
        const val COMMON_HOST = "https://commontgw.reader.qq.com"
        const val WEB_HOST = "https://book.qq.com"
        const val WEB_USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/120.0.0.0 Safari/537.36"
        const val SEARCH_HOST = "https://ubook.reader.qq.com"
        const val SEARCH_PAGE_SIZE = 20
        const val CHAPTER_HOST = "https://newminerva-tgw.reader.qq.com"
        const val MAX_UPSTREAM_RESPONSE_BYTES = 2 * 1024 * 1024
        const val MAX_CATALOG_RESPONSE_BYTES = 16 * 1024 * 1024
    }
}
