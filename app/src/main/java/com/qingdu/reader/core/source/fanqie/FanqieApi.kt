package com.qingdu.reader.core.source.fanqie

import android.app.Application
import android.util.Base64
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class FanqieApi(application: Application) {
    private val preferences = application.getSharedPreferences("fanqie_source", 0)
    private val deviceId = loadDeviceId()
    private val aid = "1967"
    private val versionName = "7.4.5.32"
    private val versionCode = "74532"
    private val staticKey = byteArrayOf(
        0xac.toByte(), 0x25, 0xc6.toByte(), 0x7d, 0xdd.toByte(), 0x8f.toByte(), 0x38, 0xc1.toByte(),
        0xb3.toByte(), 0x7a, 0x23, 0x48, 0x82.toByte(), 0x8e.toByte(), 0x22, 0x2e
    )
    @Volatile
    private var keyCache: ContentKey? = null

    // reader.full 高频（约 100 次）后服务端回 200 空体限流，冷却约 60s；
    // 冷却期内不发正文请求，闸门开启后由并发槽放行。
    @Volatile
    private var contentCooldownUntil = 0L

    fun search(keyword: String, passback: String? = null, count: Int = 20): FanqieSearchPage {
        val parameters = mutableListOf(
            "query" to keyword,
            "search_source" to "1",
            "tab_type" to "3",
            "offset" to "0",
            "count" to count.toString(),
            "bookshelf_search_plan" to "4"
        )
        if (!passback.isNullOrBlank()) parameters += "passback" to passback
        val response = request("/reading/bookapi/search/tab/v", parameters, fullProfile = true)
        checkSuccess(response, "搜索失败")
        val tabs = response.optJSONArray("search_tabs") ?: return FanqieSearchPage(emptyList(), "", false)
        val tab = findSearchTab(tabs) ?: return FanqieSearchPage(emptyList(), "", false)
        val cells = tab.optJSONArray("data") ?: return FanqieSearchPage(emptyList(), "", false)
        val result = ArrayList<FanqieBook>()
        val ids = HashSet<String>()
        for (i in 0 until cells.length()) {
            val cell = cells.optJSONObject(i) ?: continue
            val raw = cell.opt("book_data")
            val item = when (raw) {
                is org.json.JSONArray -> raw.optJSONObject(0)
                is JSONObject -> raw
                else -> if (cell.optString("book_id").isNotBlank()) cell else null
            } ?: continue
            if (item.optString("book_id").isBlank() && cell.optString("book_id").isNotBlank()) {
                item.put("book_id", cell.opt("book_id"))
            }
            val book = parseBook(item)
            if (book.id.isNotBlank() && book.title.isNotBlank() && ids.add(book.id)) result += book
        }
        val nextPassback = tab.optString("passback")
        val hasMore = tab.optBoolean("has_more") && nextPassback.isNotBlank() && nextPassback != passback
        return FanqieSearchPage(result, nextPassback, hasMore)
    }

    fun searchSuggest(keyword: String): List<String> {
        val trimmed = keyword.trim()
        if (trimmed.isEmpty()) return emptyList()
        val response = request("/reading/bookapi/search/suggest/v", listOf("q" to trimmed))
        checkSuccess(response, "搜索建议获取失败")
        val data = response.optJSONObject("data") ?: return emptyList()
        val words = LinkedHashSet<String>()
        data.optJSONArray("query_result")?.let { array ->
            for (i in 0 until array.length()) {
                val word = array.optString(i).trim()
                if (word.isNotEmpty()) words += word
            }
        }
        data.optJSONArray("query_result_v2")?.let { array ->
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val word = item.optString("name").trim()
                if (word.isNotEmpty()) words += word
            }
        }
        return words.filter { !it.equals(trimmed, true) }.take(10)
    }

    private fun findSearchTab(tabs: org.json.JSONArray): JSONObject? {
        var fallback: JSONObject? = null
        for (i in 0 until tabs.length()) {
            val candidate = tabs.optJSONObject(i) ?: continue
            if ((candidate.optJSONArray("data")?.length() ?: 0) == 0) continue
            if (candidate.optInt("tab_type") == 3) return candidate
            if (fallback == null) fallback = candidate
        }
        return fallback
    }

    fun getBookInfo(bookId: String): FanqieBook? {
        val response = request("/reading/bookapi/multi-detail/v", listOf("book_id" to bookId))
        checkSuccess(response, "书籍详情获取失败")
        val data = response.optJSONArray("data")
        return data?.optJSONObject(0)?.let(::parseBook)
    }

    fun getBookDetail(bookId: String): FanqieBookDetail {
        val response = request("/reading/bookapi/detail/v/", listOf("book_id" to bookId))
        checkSuccess(response, "书籍详情获取失败")
        val data = response.optJSONObject("data") ?: throw IOException("书籍详情响应为空")
        return parseDetail(data)
    }

    fun getCatalog(bookId: String): List<FanqieChapter> {
        val response = request(
            "/reading/bookapi/directory/all_items/v/",
            listOf("book_id" to bookId, "book_type" to "0")
        )
        checkSuccess(response, "目录获取失败")
        val data = response.optJSONObject("data") ?: return emptyList()
        val legacy = data.optJSONArray("catalog_data")
        if (legacy != null) {
            val chapters = parseCatalog(legacy, "catalog_title")
            if (chapters.isNotEmpty()) return chapters
        }
        val items = data.optJSONArray("item_data_list") ?: return emptyList()
        return parseCatalog(items, "title")
    }

    private fun parseCatalog(array: org.json.JSONArray, titleField: String): List<FanqieChapter> {
        val chapters = ArrayList<FanqieChapter>(array.length())
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val id = item.optString("item_id")
            val title = FanqieText.decodeEntities(item.optString(titleField)).trim()
            if (id.isNotBlank()) chapters += FanqieChapter(id, title.ifBlank { "第 ${i + 1} 章" })
        }
        return chapters
    }

    fun readChapter(bookId: String, chapterId: String): FanqieChapterContent {
        var refreshAttempted = false
        var rateRetried = false
        while (true) {
            try {
                awaitContentGate()
                val contentKey = contentKey(refreshAttempted)
                fetchChapter(bookId, chapterId, contentKey)?.let { return it }
                if (refreshAttempted) throw IOException("章节正文为空，请稍后重试")
                refreshAttempted = true
            } catch (error: FanqieRateLimitedException) {
                // 限流已由闸门登记冷却，等待后换钥重试一次
                if (rateRetried) throw IOException("番茄正文接口限流中，请稍后再试", error)
                rateRetried = true
                refreshAttempted = true
            } catch (error: IOException) {
                if (refreshAttempted) throw error
                refreshAttempted = true
            }
            Thread.sleep(RETRY_SPACING_MILLIS)
        }
    }

    private fun fetchChapter(bookId: String, chapterId: String, contentKey: ContentKey): FanqieChapterContent? {
        val response = request(
            "/reading/reader/full/v/",
            listOf("item_id" to chapterId, "book_id" to bookId, "key_version" to contentKey.version),
            contentStyle = true,
            contentCall = true
        )
        val data = response.optJSONObject("data")
        val encrypted = data?.optString("content").orEmpty()
        if (response.optInt("code", -1) != 0 || data == null || encrypted.isBlank()) return null
        val html = decryptWithPrefix(contentKey.key, encrypted)
        val text = FanqieText.appendAuthorSpeak(xhtmlToText(String(html, Charsets.UTF_8)), data.optString("author_speak"))
        if (text.isBlank()) return null
        return FanqieChapterContent(
            data.optString("item_id").ifBlank { chapterId },
            data.optString("title"),
            text
        )
    }

    fun readChapterBatch(bookId: String, chapterIds: List<String>): Map<String, FanqieChapterContent> {
        if (chapterIds.isEmpty()) return emptyMap()
        var refreshAttempted = false
        var rateRetried = false
        while (true) {
            try {
                awaitContentGate()
                val contentKey = contentKey(refreshAttempted)
                runChapterBatch(bookId, chapterIds, contentKey)?.let { return it }
                if (refreshAttempted) return emptyMap()
                refreshAttempted = true
            } catch (error: FanqieRateLimitedException) {
                // 限流冷却由闸门兜底；重试仍限流则交回上层逐章兜底
                if (rateRetried) return emptyMap()
                rateRetried = true
                refreshAttempted = true
            } catch (error: IOException) {
                if (refreshAttempted) return emptyMap()
                refreshAttempted = true
            }
            Thread.sleep(RETRY_SPACING_MILLIS)
        }
    }

    private fun runChapterBatch(bookId: String, chapterIds: List<String>, contentKey: ContentKey): Map<String, FanqieChapterContent>? {
        val response = request(
            "/reading/reader/batch_full/v",
            listOf(
                "item_ids" to chapterIds.joinToString(","),
                "update_version_code" to "0",
                "version_code" to CONTENT_VERSION_CODE,
                "aid" to aid,
                "key_register_ts" to (contentKey.createdAt / 1000).toString(),
                "device_platform" to "android",
                "iid" to "0",
                "book_id" to bookId,
                "req_type" to "1",
                "device_id" to deviceId
            ),
            includeBase = false,
            contentStyle = true,
            contentCall = true
        )
        if (response.optInt("code", -1) != 0) return null
        val data = response.optJSONObject("data") ?: return null
        val results = HashMap<String, FanqieChapterContent>()
        for (chapterId in chapterIds) {
            val item = data.optJSONObject(chapterId) ?: continue
            if (item.optInt("crypt_status", -1) != 0) continue
            val encrypted = item.optString("content")
            if (encrypted.isBlank()) continue
            val text = runCatching {
                FanqieText.appendAuthorSpeak(
                    xhtmlToText(String(decryptWithPrefix(contentKey.key, encrypted), Charsets.UTF_8)),
                    item.optString("author_speak")
                )
            }.getOrNull() ?: continue
            if (text.isNotBlank()) {
                results[chapterId] = FanqieChapterContent(chapterId, item.optString("title"), text)
            }
        }
        return results
    }

    @Synchronized
    private fun contentKey(force: Boolean): ContentKey {
        val cached = keyCache
        if (!force && cached != null && System.currentTimeMillis() - cached.createdAt < 20 * 60 * 1000) return cached
        val body = registerKeyBody()
        val response = request(
            "/reading/crypt/registerkey",
            listOf(
                "device_id" to deviceId,
                "iid" to "0",
                "device_type" to "MI 9",
                "aid" to aid,
                "app_name" to "novelapp",
                "channel" to "0",
                "device_platform" to "android",
                "os" to "android",
                "ssmix" to "a",
                "version_code" to CONTENT_VERSION_CODE,
                "version_name" to CONTENT_VERSION_NAME,
                "_rticket" to System.currentTimeMillis().toString()
            ),
            includeBase = false,
            body = body,
            contentStyle = true
        )
        checkSuccess(response, "正文密钥获取失败")
        val data = response.optJSONObject("data") ?: throw IOException("正文密钥响应为空")
        val encoded = data.optString("key")
        if (encoded.isBlank()) throw IOException("正文密钥响应为空")
        val key = decryptWithPrefix(staticKey, encoded).copyOf(16)
        val version = data.opt("keyver")?.toString().orEmpty()
        if (version.isBlank() || version == "null") throw IOException("正文密钥版本为空")
        return ContentKey(key, version, System.currentTimeMillis()).also { keyCache = it }
    }

    private fun registerKeyBody(): String {
        val number = deviceId.toULong()
        val plain = ByteArray(16)
        for (i in 0 until 8) plain[i] = ((number shr (i * 8)) and 0xffuL).toByte()
        val iv = FanqieCrypto.randomBytes(16)
        val encrypted = FanqieCrypto.aesEncrypt(staticKey, iv, plain, true)
        return JSONObject()
            .put("content", Base64.encodeToString(iv + encrypted, Base64.NO_WRAP))
            .put("keyver", 1)
            .toString()
    }

    private fun decryptWithPrefix(key: ByteArray, encoded: String): ByteArray {
        val blob = Base64.decode(encoded, Base64.DEFAULT)
        if (blob.size < 32) throw IOException("加密内容格式错误")
        return FanqieCrypto.aesDecrypt(key, blob.copyOf(16), blob.copyOfRange(16, blob.size))
    }

    @Synchronized
    private fun armContentCooldown() {
        contentCooldownUntil = maxOf(contentCooldownUntil, System.currentTimeMillis() + RATE_LIMIT_COOLDOWN_MILLIS)
    }

    private fun awaitContentGate() {
        while (true) {
            val remaining = synchronized(this) { contentCooldownUntil - System.currentTimeMillis() }
            if (remaining <= 0) return
            Thread.sleep(minOf(remaining, GATE_POLL_MILLIS))
        }
    }

    private fun request(
        path: String,
        parameters: List<Pair<String, String>>,
        fullProfile: Boolean = false,
        includeBase: Boolean = true,
        body: String? = null,
        contentStyle: Boolean = false,
        contentCall: Boolean = false
    ): JSONObject {
        val allParameters = if (includeBase) baseParameters(fullProfile, contentStyle) + parameters else parameters
        val query = allParameters.joinToString("&") { "${it.first}=${encode(it.second)}" }
        val url = "$HOST$path?$query"
        val timestamp = System.currentTimeMillis() / 1000
        val now = System.currentTimeMillis()
        val signVersionName = if (contentStyle) CONTENT_VERSION_NAME else versionName
        var failure: Exception? = null
        for (attempt in 0..3) {
            try {
                return execute(url, query, timestamp, now, body, signVersionName, contentCall)
            } catch (error: HttpException) {
                if (error.status in 400..499) throw error
                failure = error
            } catch (error: FanqieRateLimitedException) {
                throw error // 限流冷却期重试无意义，交给调用方的冷却闸门
            } catch (error: Exception) {
                failure = error
            }
            if (attempt < 3) Thread.sleep(300L * (attempt + 1))
        }
        throw IOException(failure?.message ?: "番茄服务暂时不可用", failure)
    }

    private fun execute(
        url: String,
        query: String,
        timestamp: Long,
        ticket: Long,
        body: String?,
        signVersionName: String,
        contentCall: Boolean
    ): JSONObject {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 15_000
            connection.requestMethod = if (body == null) "GET" else "POST"
            connection.setRequestProperty("User-Agent", "com.dragon.read")
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("x-khronos", timestamp.toString())
            connection.setRequestProperty("x-ss-req-ticket", ticket.toString())
            connection.setRequestProperty("x-ladon", LadonSigner.sign(timestamp, aid))
            connection.setRequestProperty("x-argus", ArgusSigner.sign(query, deviceId, aid, signVersionName, timestamp, body))
            if (body != null) {
                val bytes = body.toByteArray()
                connection.doOutput = true
                connection.setFixedLengthStreamingMode(bytes.size)
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("x-ss-stub", FanqieCrypto.hex(FanqieCrypto.md5(bytes)))
                connection.outputStream.use { it.write(bytes) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) throw HttpException(status, "番茄服务返回 HTTP $status")
            if (text.isBlank()) {
                if (contentCall) {
                    // 正文接口 200 空体 = 服务端限流，登记冷却后由闸门统一放行
                    armContentCooldown()
                    throw FanqieRateLimitedException("正文接口触发限流，冷却 ${RATE_LIMIT_COOLDOWN_MILLIS / 1000}s")
                }
                throw IOException("番茄服务返回空响应")
            }
            return JSONObject(text)
        } finally {
            connection.disconnect()
        }
    }

    private fun baseParameters(fullProfile: Boolean, contentStyle: Boolean = false): List<Pair<String, String>> {
        if (!fullProfile) {
            val versionCode = if (contentStyle) CONTENT_VERSION_CODE else versionCode
            val versionName = if (contentStyle) CONTENT_VERSION_NAME else versionName
            return listOf(
                "iid" to "0",
                "device_id" to deviceId,
                "aid" to aid,
                "app_name" to "novelapp",
                "version_code" to versionCode,
                "version_name" to versionName,
                "device_platform" to "android",
                "os" to "android",
                "ssmix" to "a",
                "_rticket" to System.currentTimeMillis().toString()
            )
        }
        return listOf(
            "ac" to "wifi",
            "aid" to aid,
            "app_name" to "novelapp",
            "channel" to "43536163a",
            "compliance_status" to "0",
            "device_brand" to "REDMI",
            "device_id" to deviceId,
            "device_platform" to "android",
            "device_type" to "25060RK16C",
            "dpi" to "480",
            "dragon_device_type" to "pad",
            "host_abi" to "armeabi-v7a",
            "iid" to "0",
            "is_android_pad_screen" to "0",
            "language" to "zh",
            "need_personal_recommend" to "1",
            "os" to "android",
            "os_api" to "28",
            "os_version" to "9",
            "player_so_load" to "1",
            "resolution" to "1080*1920",
            "rom_version" to "PQ3A.190605.07021632 release-keys",
            "ssmix" to "a",
            "version_code" to versionCode,
            "version_name" to versionName,
            "manifest_version_code" to versionCode,
            "update_version_code" to versionCode,
            "_rticket" to System.currentTimeMillis().toString()
        )
    }

    private fun parseBook(item: JSONObject): FanqieBook {
        val status = if (item.optString("creation_status") == "1") "连载中" else "完结"
        val coverUrl = item.optString("thumb_url")
            .ifBlank { item.optString("expand_thumb_url") }
            .ifBlank { item.optString("detail_page_thumb_url") }
        return FanqieBook(
            item.optString("book_id"),
            item.optString("book_name").trim(),
            item.optString("author").trim().ifBlank { "未知作者" },
            status,
            item.optString("category").ifBlank { item.optString("category_v2") },
            item.optLong("word_number"),
            item.optLong("serial_count"),
            item.optString("score"),
            coverUrl
        )
    }

    private fun parseDetail(item: JSONObject): FanqieBookDetail {
        val coverUrl = item.optString("thumb_url")
            .ifBlank { item.optString("expand_thumb_url") }
            .ifBlank { item.optString("detail_page_thumb_url") }
        val tags = item.optString("tags")
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        return FanqieBookDetail(
            id = item.optString("book_id"),
            title = item.optString("book_name").trim(),
            author = item.optString("author").trim().ifBlank { "未知作者" },
            authorAvatar = item.optJSONObject("author_info")?.optString("user_avatar").orEmpty(),
            status = if (item.optString("creation_status") == "1") "连载中" else "完结",
            category = item.optString("category").trim(),
            tags = tags,
            wordCount = item.optLong("word_number"),
            chapterCount = item.optLong("serial_count"),
            score = item.optString("score"),
            readerText = item.optString("sub_info").ifBlank { item.optString("read_cnt_text") },
            abstract = item.optString("abstract").trim(),
            lastChapterTitle = item.optString("last_chapter_title").trim(),
            lastChapterUpdateTime = item.optLong("last_chapter_update_time"),
            coverUrl = coverUrl
        )
    }

    private fun checkSuccess(response: JSONObject, fallback: String) {
        if (response.optInt("code", -1) != 0) {
            val message = response.optString("message").ifBlank { fallback }
            throw IOException(message)
        }
    }

    private fun loadDeviceId(): String {
        val saved = preferences.getString("device_id", null)
        if (saved?.toULongOrNull() != null) return saved
        val randomPart = FanqieCrypto.random.nextLong().toULong() and Long.MAX_VALUE.toULong()
        val generated = (1_000_000_000_000_000_000uL + randomPart % 8_000_000_000_000_000_000uL).toString()
        preferences.edit().putString("device_id", generated).apply()
        return generated
    }

    private fun encode(value: String): String = buildString {
        var index = 0
        while (index < value.length) {
            val point = value.codePointAt(index)
            val text = String(Character.toChars(point))
            if (point < 128 && (point.toChar().isLetterOrDigit() || point.toChar() in "-_.!~*'()")) {
                append(text)
            } else {
                text.toByteArray().forEach { byte -> append('%'); append("%02X".format(byte.toInt() and 0xff)) }
            }
            index += Character.charCount(point)
        }
    }.replace("%20", "+")

    private fun xhtmlToText(value: String): String = FanqieText.stripHtml(value)

    private data class ContentKey(val key: ByteArray, val version: String, val createdAt: Long)
    private class HttpException(val status: Int, message: String) : IOException(message)
    private class FanqieRateLimitedException(message: String) : IOException(message)

    private companion object {
        const val HOST = "https://api5-normal.fqnovel.com"
        const val CONTENT_VERSION_CODE = "57700"
        const val CONTENT_VERSION_NAME = "6.6.6"
        const val RATE_LIMIT_COOLDOWN_MILLIS = 60_000L
        const val RETRY_SPACING_MILLIS = 1_200L
        const val GATE_POLL_MILLIS = 500L
    }
}
