package com.qingdu.reader.core.source.weread

import com.qingdu.reader.core.model.ChapterAnchor
import com.qingdu.reader.core.source.ChapterContentEmptyException
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class WereadApi {
    fun search(keyword: String, page: Int = 1): WereadSearchPage {
        val query = keyword.trim()
        require(query.isNotEmpty()) { "请输入书名或作者" }
        require(page > 0) { "页码无效" }
        val offset = (page - 1) * PAGE_SIZE
        val url = "$SEARCH_HOST/web/search/global?keyword=${encode(query)}&maxIdx=$offset"
        val response = execute(url, browserHeaders(), null)
        val array = response.optJSONArray("books") ?: return WereadSearchPage(emptyList(), page, false, 0)
        val books = ArrayList<WereadBook>(array.length())
        val ids = HashSet<String>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val info = item.optJSONObject("bookInfo") ?: item
            val id = info.optString("bookId").trim()
            val title = info.optString("title").trim()
            if (id.isBlank() || title.isBlank() || !ids.add(id)) continue
            books += WereadBook(
                id = id,
                title = title,
                author = info.optString("author").trim().ifBlank { UNKNOWN_AUTHOR },
                status = if (info.optInt("finished") == 1) "完结" else "连载中",
                category = info.optString("publisher").trim(),
                wordCount = info.optLong("totalWords"),
                chapterCount = info.optLong("chapterSize"),
                score = scoreText(info.optInt("newRating")),
                coverUrl = coverUrl(info.optString("cover"))
            )
        }
        val hasMore = response.optInt("hasMore") == 1 && books.isNotEmpty()
        return WereadSearchPage(books, page, hasMore, response.optInt("totalCount"))
    }

    fun searchSuggest(keyword: String): List<String> {
        val query = keyword.trim()
        if (query.isEmpty()) return emptyList()
        return runCatching { search(query, 1).books.map { it.title } }
            .getOrDefault(emptyList())
            .distinct()
            .filter { !it.equals(query, true) }
            .take(SUGGEST_LIMIT)
    }

    fun getBookDetail(bookId: String): WereadBookDetail {
        val data = backendJson("/api/v1/books/$bookId").optJSONObject("data")
            ?: throw IOException("书籍详情响应为空")
        val tags = ArrayList<String>()
        data.optJSONArray("tags")?.let { array ->
            for (index in 0 until array.length()) {
                val value = array.optString(index).trim()
                if (value.isNotEmpty()) tags += value
            }
        }
        return WereadBookDetail(
            id = data.optString("id").ifBlank { bookId },
            title = data.optString("title"),
            author = data.optString("author").ifBlank { UNKNOWN_AUTHOR },
            authorAvatar = data.optString("authorAvatar"),
            status = data.optString("status"),
            category = data.optString("category"),
            tags = tags,
            wordCount = data.optLong("wordCount"),
            chapterCount = data.optLong("chapterCount"),
            score = data.optString("score"),
            readerText = data.optString("readerText"),
            abstract = data.optString("abstract").ifBlank { data.optString("intro") },
            lastChapterTitle = data.optString("lastChapterTitle"),
            lastChapterUpdateTime = data.optLong("lastChapterUpdateTime"),
            coverUrl = coverUrl(data.optString("coverUrl"))
        )
    }

    fun getCatalog(bookId: String): List<WereadChapter> {
        val data = backendJson("/api/v1/books/$bookId/chapters").optJSONObject("data")
            ?: throw IOException("目录响应为空")
        val array = data.optJSONArray("chapters") ?: return emptyList()
        val chapters = ArrayList<WereadChapter>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val id = item.optString("id").trim()
            if (id.isEmpty()) continue
            val anchors = ArrayList<ChapterAnchor>()
            val rawAnchors = item.optJSONArray("anchors")
            if (rawAnchors != null) {
                for (anchorIndex in 0 until rawAnchors.length()) {
                    val entry = rawAnchors.optJSONObject(anchorIndex) ?: continue
                    val title = entry.optString("title").trim()
                    val anchor = entry.optString("anchor").trim()
                    if (title.isNotEmpty() && anchor.isNotEmpty()) {
                        anchors += ChapterAnchor(title, anchor, entry.optInt("level", 2).coerceAtLeast(2))
                    }
                }
            }
            chapters += WereadChapter(
                id = id,
                title = item.optString("title").ifBlank { "第 ${index + 1} 章" },
                index = item.optInt("index", index + 1),
                wordCount = item.optLong("wordCount"),
                paid = item.optBoolean("paid"),
                anchors = anchors
            )
        }
        return chapters
    }

    fun readChapter(bookId: String, chapterId: String): WereadChapterContent {
        val data = backendJson("/api/v1/books/$bookId/chapters/$chapterId").optJSONObject("data")
            ?: throw IOException("章节正文响应为空")
        val chapter = data.optJSONArray("chapters")?.optJSONObject(0)
            ?: throw IOException("章节正文为空，请稍后重试")
        val text = chapter.optString("content")
        if (text.isBlank()) throw ChapterContentEmptyException("章节正文为空，请稍后重试")
        return WereadChapterContent(
            id = chapter.optString("chapterUid").ifBlank { chapterId },
            title = chapter.optString("title"),
            text = text
        )
    }

    fun readChapterBatch(bookId: String, chapterIds: List<String>): Map<String, WereadChapterContent> {
        if (chapterIds.isEmpty()) return emptyMap()
        val result = HashMap<String, WereadChapterContent>()
        for (chunk in chapterIds.distinct().chunked(BACKEND_BATCH_SIZE)) {
            val body = JSONObject().put("chapterUids", JSONArray(chunk)).toString()
            val data = backendJson("/api/v1/books/$bookId/chapters", body).optJSONObject("data") ?: continue
            val chapters = data.optJSONArray("chapters") ?: continue
            for (index in 0 until chapters.length()) {
                val item = chapters.optJSONObject(index) ?: continue
                val text = item.optString("content")
                if (text.isBlank()) continue
                val id = item.optString("chapterUid")
                result[id] = WereadChapterContent(id, item.optString("title"), text)
            }
        }
        return result
    }

    private fun backendJson(path: String, body: String? = null): JSONObject {
        val base = WereadBackendConfig.BASE_URL.trim().trimEnd('/')
        if (base.isEmpty()) throw IOException("微信读书后端尚未配置")
        if (!base.startsWith("https://", true)) {
            throw IOException("微信读书后端必须使用 HTTPS")
        }
        val apiKey = WereadBackendConfig.API_KEY
        if (apiKey.isBlank()) throw IOException("微信读书后端 API Key 尚未配置")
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
            connection.connectTimeout = CONNECT_TIMEOUT
            connection.readTimeout = READ_TIMEOUT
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

    private fun browserHeaders(): Map<String, String> = mapOf(
        "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36",
        "Accept" to "application/json",
        "Referer" to "https://weread.qq.com/"
    )

    private fun scoreText(value: Int): String = if (value > 0) "%.1f".format(value / 100.0) else ""

    private fun coverUrl(value: String): String = when {
        value.startsWith("//") -> "https:$value"
        else -> value
    }

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())

    private companion object {
        const val SEARCH_HOST = "https://weread.qq.com"
        const val PAGE_SIZE = 20
        const val BACKEND_BATCH_SIZE = 5
        const val SUGGEST_LIMIT = 8
        const val CONNECT_TIMEOUT = 15_000
        const val READ_TIMEOUT = 35_000
        const val UNKNOWN_AUTHOR = "未知作者"
    }
}
