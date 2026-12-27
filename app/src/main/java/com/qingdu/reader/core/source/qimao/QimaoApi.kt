package com.qingdu.reader.core.source.qimao

import android.app.Application
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Callable
import java.util.concurrent.Executors

class QimaoApi(application: Application) {
    private val epubCacheDirectory = File(application.cacheDir, "qimao-epub")

    fun search(keyword: String, page: Int = 1): QimaoSearchPage {
        val query = keyword.trim()
        require(query.isNotEmpty()) { "请输入书名或作者" }
        require(page > 0) { "页码无效" }
        val response = request(
            HOST_BC,
            "/api/v1/search/book-comprehensive",
            linkedMapOf("wd" to query, "type" to "0", "page" to page.toString())
        )
        checkSuccess(response, "搜索失败")
        val data = response.optJSONObject("data") ?: return QimaoSearchPage(emptyList(), page, false)
        val array = data.optJSONArray("books") ?: return QimaoSearchPage(emptyList(), page, false)
        val books = ArrayList<QimaoBook>(array.length())
        val ids = HashSet<String>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            if (item.optString("audio_type") == "1") continue
            val readerType = item.optString("reader_type")
            if (readerType.isNotBlank() && readerType != "0" && readerType != "3") continue
            val book = parseBook(item)
            if (book.id.isNotBlank() && book.title.isNotBlank() && ids.add(book.id)) books += book
        }
        val totalPages = data.optString("total_page").toIntOrNull() ?: 0
        val hasMore = if (totalPages > 0) page < totalPages else array.length() >= SEARCH_PAGE_SIZE
        return QimaoSearchPage(books, page, hasMore)
    }

    fun searchSuggest(keyword: String): List<String> {
        val query = keyword.trim()
        if (query.isEmpty()) return emptyList()
        val response = request(
            HOST_BC,
            "/api/v4/search/think",
            linkedMapOf(
                "wd" to query,
                "tab" to "1",
                "gender" to "1",
                "read_preference" to "1"
            )
        )
        checkSuccess(response, "搜索建议获取失败")
        val data = response.optJSONObject("data") ?: return emptyList()
        val words = LinkedHashSet<String>()
        for (section in SUGGEST_SECTIONS) {
            val array = data.optJSONObject(section)?.optJSONArray("list") ?: continue
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val word = item.optString("original_title").ifBlank { item.optString("title") }
                    .let(QimaoCrypto::plainText)
                if (word.isBlank() || word.equals(query, true)) continue
                words += word
                if (words.size >= SUGGEST_LIMIT) return words.toList()
            }
        }
        return words.toList()
    }

    fun getBookDetail(bookId: String): QimaoBookDetail {
        val response = request(HOST_BC, "/api/v1/reader/detail", linkedMapOf("id" to bookId))
        checkSuccess(response, "书籍详情获取失败")
        val data = response.optJSONObject("data") ?: throw IOException("书籍详情响应为空")
        return parseDetail(bookId, data)
    }

    fun enrichAuthors(books: List<QimaoBook>): List<QimaoBook> {
        val targets = books.filter { it.author.isBlank() || it.author == UNKNOWN_AUTHOR }
        if (targets.isEmpty()) return books
        val executor = Executors.newFixedThreadPool(minOf(AUTHOR_CONCURRENCY, targets.size))
        return try {
            val enriched = executor.invokeAll(
                targets.map { book -> Callable { fillAuthor(book) } }
            ).mapNotNull { future -> runCatching { future.get() }.getOrNull() }
            val byId = enriched.associateBy { it.id }
            books.map { byId[it.id] ?: it }
        } finally {
            executor.shutdownNow()
        }
    }

    private fun fillAuthor(book: QimaoBook): QimaoBook {
        val detail = runCatching { getBookDetail(book.id) }.getOrNull() ?: return book
        val author = detail.author.trim()
        if (author.isBlank() || author == UNKNOWN_AUTHOR) return book
        return book.copy(
            author = author,
            status = book.status.ifBlank { detail.status },
            category = book.category.ifBlank { detail.category },
            wordCount = book.wordCount.takeIf { it > 0 } ?: detail.wordCount,
            chapterCount = book.chapterCount.takeIf { it > 0 } ?: detail.chapterCount,
            score = book.score.ifBlank { detail.score },
            coverUrl = book.coverUrl.ifBlank { detail.coverUrl }
        )
    }

    fun getCatalog(bookId: String): List<QimaoChapter> {
        val response = request(
            HOST_KS,
            "/api/v1/chapter/chapter-list",
            linkedMapOf("chapter_ver" to "0", "id" to bookId)
        )
        checkSuccess(response, "目录获取失败")
        val array = response.optJSONObject("data")?.optJSONArray("chapter_lists") ?: return emptyList()
        val chapters = ArrayList<QimaoChapter>(array.length())
        val ids = HashSet<String>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val id = item.optString("id").trim()
            if (id.isBlank() || !ids.add(id)) continue
            chapters += QimaoChapter(
                id = id,
                title = QimaoCrypto.plainText(item.optString("title")).ifBlank { "第 ${index + 1} 章" },
                sort = item.optString("chapter_sort").toIntOrNull() ?: index
            )
        }
        return chapters.sortedBy { it.sort }
    }

    fun readChapter(bookId: String, chapterId: String): QimaoChapterContent {
        val response = request(
            HOST_KS,
            "/api/v1/chapter/content",
            linkedMapOf("id" to bookId, "chapterId" to chapterId)
        )
        checkSuccess(response, "章节正文获取失败")
        val data = response.optJSONObject("data") ?: throw IOException("章节正文响应为空")
        val encrypted = data.optString("content")
        if (encrypted.isBlank()) throw IOException("章节正文为空，请稍后重试")
        val text = QimaoCrypto.decryptContent(encrypted, epubCacheDirectory)
        if (text.isBlank()) throw IOException("章节正文为空，请稍后重试")
        return QimaoChapterContent(
            id = data.optString("id").ifBlank { chapterId },
            title = QimaoCrypto.plainText(data.optString("title")),
            text = text
        )
    }

    private fun request(host: String, path: String, parameters: Map<String, String>): JSONObject {
        val signedParameters = LinkedHashMap(parameters)
        signedParameters["sign"] = QimaoCrypto.sign(parameters)
        val query = signedParameters.entries.joinToString("&") {
            "${encode(it.key)}=${encode(it.value)}"
        }
        var failure: Exception? = null
        for (attempt in 0..3) {
            try {
                return execute("$host$path?$query")
            } catch (error: HttpException) {
                if (error.status in 400..499) throw error
                failure = error
            } catch (error: Exception) {
                failure = error
            }
            if (attempt < 3) Thread.sleep(300L * (attempt + 1))
        }
        throw IOException(failure?.message ?: "七猫服务暂时不可用", failure)
    }

    private fun execute(url: String): JSONObject {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 20_000
            connection.requestMethod = "GET"
            connection.setRequestProperty("User-Agent", "okhttp/3.12.0")
            connection.setRequestProperty("Accept", "application/json")
            val headers = sortedMapOf(
                "AUTHORIZATION" to "",
                "app-version" to APP_VERSION,
                "application-id" to "com.kmxs.reader",
                "channel" to "unknown",
                "net-env" to "1",
                "platform" to "android",
                "qm-params" to "",
                "reg" to "0"
            )
            val signature = QimaoCrypto.sign(headers)
            headers.forEach { (key, value) -> connection.setRequestProperty(key, value) }
            connection.setRequestProperty("sign", signature)
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) throw HttpException(status, "七猫服务返回 HTTP $status")
            if (text.isBlank()) throw IOException("七猫服务返回空响应")
            val response = JSONObject(text)
            if (response.has("v")) return JSONObject(QimaoCrypto.decryptResponse(response.optString("v")))
            return response
        } finally {
            connection.disconnect()
        }
    }

    private fun parseBook(item: JSONObject): QimaoBook {
        val subtitle = item.optString("sub_title").split('・', '·', '•').map { it.trim() }.filter { it.isNotEmpty() }
        return QimaoBook(
            id = item.optString("id").ifBlank { item.optString("book_id") },
            title = item.optString("original_title").ifBlank { item.optString("title") }.let(QimaoCrypto::plainText),
            author = sequenceOf("author", "author_name", "writer")
                .map { item.optString(it).trim() }
                .firstOrNull { it.isNotEmpty() }
                ?: UNKNOWN_AUTHOR,
            status = subtitle.firstOrNull().orEmpty(),
            category = subtitle.drop(1).joinToString(" · "),
            wordCount = parseWordCount(item),
            chapterCount = firstLong(item, "chapters", "chapter_num", "chapter_count"),
            score = item.optString("score"),
            coverUrl = item.optString("image_link").ifBlank { item.optString("cover_url") }
        )
    }

    private fun parseDetail(bookId: String, source: JSONObject): QimaoBookDetail {
        val item = source.optJSONObject("book") ?: source
        val attribute = item.optJSONObject("attribute")
        val authorInfo = item.optJSONObject("author_info") ?: item.optJSONObject("authorInfo")
        val tags = ArrayList<String>()
        item.optJSONArray("book_tag_list")?.let { array ->
            for (index in 0 until array.length()) {
                val tag = array.optJSONObject(index) ?: continue
                val value = sequenceOf("title", "name", "tag_name", "tag")
                    .map { tag.optString(it).trim() }
                    .firstOrNull { it.isNotEmpty() }
                if (!value.isNullOrBlank()) tags += QimaoCrypto.plainText(value)
            }
        }
        item.optJSONArray("operation_tag_list")?.let { array ->
            for (index in 0 until array.length()) {
                val value = array.optString(index).trim()
                if (value.isNotEmpty()) tags += QimaoCrypto.plainText(value)
            }
        }
        val category = listOf(item.optString("category1_name"), item.optString("category2_name"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(" · ")
        val updated = firstLong(item, "update_time", "last_chapter_update_time").let {
            if (it > 10_000_000_000L) it / 1000 else it
        }
        val scoreInfo = extraInfoText(attribute, { info ->
            info.optString("type") == "1" ||
                info.optString("unit") == "分" ||
                info.optString("sub_title").contains("评价")
        })
        val readingInfo = extraInfoText(attribute, { info ->
            info.optString("sub_title").contains("正在阅读")
        }, includeUnit = true)
        return QimaoBookDetail(
            id = item.optString("id").ifBlank { bookId },
            title = item.optString("title").ifBlank { item.optString("book_name") }.let(QimaoCrypto::plainText),
            author = sequenceOf("author", "author_name", "writer")
                .map { item.optString(it).trim() }
                .firstOrNull { it.isNotEmpty() }
                ?: UNKNOWN_AUTHOR,
            authorAvatar = authorInfo?.optString("image_url").orEmpty(),
            status = when (item.optString("is_over")) {
                "1" -> "完结"
                "0" -> "连载中"
                else -> item.optString("status")
            },
            category = category,
            tags = tags.distinct().take(8),
            wordCount = parseWordCount(item),
            chapterCount = firstLong(item, "chapters", "chapter_num", "chapter_count"),
            score = scoreInfo.ifBlank { attribute?.optString("score").orEmpty() }.ifBlank { item.optString("score") },
            readerText = readingInfo.ifBlank { readingText(attribute?.optJSONArray("reading_info_list")) },
            abstract = item.optString("intro").trim(),
            lastChapterTitle = QimaoCrypto.plainText(item.optString("latest_chapter_title")),
            lastChapterUpdateTime = updated,
            coverUrl = item.optString("image_link")
                .ifBlank { item.optString("big_image_link") }
                .ifBlank { item.optString("thumb_image_link") }
        )
    }

    private fun extraInfoText(
        attribute: JSONObject?,
        predicate: (JSONObject) -> Boolean,
        includeUnit: Boolean = false
    ): String {
        val array = attribute?.optJSONArray("extra_info_list") ?: return ""
        for (index in 0 until array.length()) {
            val info = array.optJSONObject(index) ?: continue
            if (!predicate(info)) continue
            val value = info.optString("value").trim()
            if (value.isEmpty()) continue
            return if (includeUnit) value + info.optString("unit").trim() else value
        }
        return ""
    }

    private fun parseWordCount(item: JSONObject): Long {
        val numeric = firstLong(item, "words_num", "words", "word_count", "word_number")
        if (numeric > 0) return numeric
        val text = item.optString("words_num").ifBlank { item.optString("category_over_words") }
        val match = WORD_COUNT_PATTERN.find(text) ?: return 0
        val value = match.groupValues[1].toDoubleOrNull() ?: return 0
        val multiplier = when (match.groupValues[2]) {
            "亿" -> 100_000_000.0
            "万" -> 10_000.0
            else -> 1.0
        }
        return (value * multiplier).toLong()
    }

    private fun readingText(array: JSONArray?): String {
        if (array == null) return ""
        val values = ArrayList<String>(array.length())
        for (index in 0 until array.length()) {
            val value = array.optString(index).trim()
            if (value.isNotEmpty()) values += value
        }
        return values.firstOrNull().orEmpty()
    }

    private fun firstLong(item: JSONObject, vararg keys: String): Long {
        keys.forEach { key ->
            val value = item.optString(key).trim().toLongOrNull()
            if (value != null) return value
        }
        return 0
    }

    private fun checkSuccess(response: JSONObject, fallback: String) {
        val errors = response.optJSONObject("errors") ?: return
        if (errors.optInt("code", -1) == 0) return
        val message = errors.optString("details")
            .ifBlank { errors.optString("title") }
            .ifBlank { errors.optString("popup_title") }
            .ifBlank { fallback }
        throw IOException(message)
    }

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())

    private class HttpException(val status: Int, message: String) : IOException(message)

    private companion object {
        const val HOST_BC = "https://api-bc.wtzw.com"
        const val HOST_KS = "https://api-ks.wtzw.com"
        const val APP_VERSION = "81160"
        const val SEARCH_PAGE_SIZE = 10
        const val SUGGEST_LIMIT = 10
        const val AUTHOR_CONCURRENCY = 4
        val SUGGEST_SECTIONS = listOf("search_associate", "associate_similar")
        const val UNKNOWN_AUTHOR = "未知作者"
        val WORD_COUNT_PATTERN = Regex("([0-9]+(?:\\.[0-9]+)?)\\s*(亿|万)?字")
    }
}
