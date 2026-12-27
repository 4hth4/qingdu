package com.qingdu.reader.core.source

import android.app.Application
import com.qingdu.reader.core.model.ChapterAnchor
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

open class OnlineDownloadStore(application: Application, directoryName: String) {
    private val root = File(application.filesDir, directoryName)

    open fun isCompleted(bookId: String): Boolean {
        if (!File(directory(bookId), COMPLETED_FILE).isFile) return false
        val catalog = readCatalog(bookId) ?: return false
        val names = directory(bookId).list()?.toHashSet() ?: return false
        return catalog.isNotEmpty() && catalog.all { names.contains(fileName(it.id)) }
    }

    open fun isRequested(bookId: String): Boolean = File(directory(bookId), REQUESTED_FILE).isFile

    fun markRequested(bookId: String) {
        runCatching {
            directory(bookId).mkdirs()
            File(directory(bookId), REQUESTED_FILE).writeText("1")
        }
    }

    fun markCompleted(bookId: String, chapters: Int) {
        runCatching {
            directory(bookId).mkdirs()
            File(directory(bookId), COMPLETED_FILE).writeText(chapters.toString())
        }
    }

    fun readCatalog(bookId: String): List<OnlineChapter>? {
        val file = File(directory(bookId), CATALOG_FILE)
        if (!file.isFile) return null
        return runCatching {
            file.readLines().mapNotNull { line ->
                val fields = line.split('\t', limit = 3)
                if (fields.size < 2 || fields[0].isBlank()) return@mapNotNull null
                val anchors = ArrayList<ChapterAnchor>()
                val array = fields.getOrNull(2)?.let { JSONArray(it) }
                if (array != null) {
                    for (index in 0 until array.length()) {
                        val item = array.optJSONObject(index) ?: continue
                        val title = item.optString("title").trim()
                        val anchor = item.optString("anchor").trim()
                        if (title.isNotEmpty() && anchor.isNotEmpty()) {
                            anchors += ChapterAnchor(title, anchor, item.optInt("level", 2).coerceAtLeast(2))
                        }
                    }
                }
                StoredChapter(fields[0], fields[1], anchors)
            }
        }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    fun writeCatalog(bookId: String, chapters: List<OnlineChapter>) {
        runCatching {
            directory(bookId).mkdirs()
            File(directory(bookId), CATALOG_FILE).writeText(
                chapters.joinToString("\n") { chapter ->
                    val title = chapter.title.replace('\t', ' ').replace('\r', ' ').replace('\n', ' ')
                    val anchors = JSONArray()
                    chapter.anchors.forEach { anchor ->
                        anchors.put(JSONObject().put("title", anchor.title).put("anchor", anchor.anchor).put("level", anchor.level))
                    }
                    "${chapter.id}\t$title" + if (anchors.length() > 0) "\t$anchors" else ""
                }
            )
        }
    }

    fun hasChapter(bookId: String, chapterId: String): Boolean = chapterFile(bookId, chapterId).let { it.isFile && it.length() > 0 }

    open fun readChapter(bookId: String, chapterId: String): String? {
        val file = chapterFile(bookId, chapterId)
        if (!file.isFile) return null
        return runCatching { file.readText() }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    fun writeChapter(bookId: String, chapterId: String, text: String): Boolean {
        if (text.isBlank()) return false
        return runCatching {
            val dir = directory(bookId).apply { mkdirs() }
            val target = File(dir, fileName(chapterId))
            val temporary = File(dir, "${target.name}.tmp")
            temporary.writeText(text)
            if (!temporary.renameTo(target)) {
                temporary.copyTo(target, overwrite = true)
                temporary.delete()
            }
            target.isFile && target.length() > 0
        }.getOrDefault(false)
    }

    fun clear(bookId: String) {
        runCatching { directory(bookId).deleteRecursively() }
    }

    private fun chapterFile(bookId: String, chapterId: String) = File(directory(bookId), fileName(chapterId))

    private fun directory(bookId: String) = File(root, fileName(bookId))

    private fun fileName(value: String): String {
        val name = value.replace(UNSAFE_CHARS, "_")
        return name.ifBlank { value.hashCode().toString() }
    }

    private data class StoredChapter(
        override val id: String,
        override val title: String,
        override val anchors: List<ChapterAnchor> = emptyList()
    ) : OnlineChapter

    private companion object {
        const val CATALOG_FILE = "catalog.txt"
        const val COMPLETED_FILE = "completed.txt"
        const val REQUESTED_FILE = "requested.txt"
        val UNSAFE_CHARS = Regex("[^A-Za-z0-9_.-]")
    }
}
