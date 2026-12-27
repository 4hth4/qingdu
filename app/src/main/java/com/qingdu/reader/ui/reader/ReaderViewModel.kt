package com.qingdu.reader.ui.reader

import android.app.Application
import android.os.SystemClock
import android.util.LruCache
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Density
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.qingdu.reader.QingReaderApplication
import com.qingdu.reader.core.data.AnnotationEntity
import com.qingdu.reader.core.data.BookEntity
import com.qingdu.reader.core.data.BookmarkEntity
import com.qingdu.reader.core.data.DownloadStatus
import com.qingdu.reader.core.data.DownloadTask
import com.qingdu.reader.core.model.BookContent
import com.qingdu.reader.core.model.ChapterAnchor
import com.qingdu.reader.core.model.ChapterMarks
import com.qingdu.reader.core.model.ReaderSettings
import com.qingdu.reader.core.source.BookSource
import com.qingdu.reader.core.source.ChapterContentEmptyException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class ReaderUiState(
    val isLoading: Boolean = true,
    val chapterLoading: Boolean = false,
    val error: String? = null,
    val chapterError: String? = null,
    val book: BookEntity? = null,
    val content: BookContent? = null,
    val settings: ReaderSettings = ReaderSettings(),
    val chapterIndex: Int = 0,
    val pageIndex: Int = 0,
    val pageCount: Int = 0,
    val pendingAnchor: ChapterAnchor? = null,
    val bookmarks: List<BookmarkEntity> = emptyList(),
    val annotations: List<AnnotationEntity> = emptyList(),
    val downloadTask: DownloadTask? = null,
    val downloadCompleted: Boolean = false,
    val message: String? = null
) {
    val isBookmarked: Boolean get() = bookmarks.any { it.chapterIndex == chapterIndex && it.pageIndex == pageIndex }
    val isNetworkBook: Boolean get() = BookSource.fromFormat(book?.format.orEmpty()) != null
    val downloading: Boolean get() = downloadTask?.status == DownloadStatus.DOWNLOADING
}

class ReaderViewModel(
    application: Application,
    private val bookId: String,
    private val targetChapter: Int,
    private val targetPage: Int
) : AndroidViewModel(application) {
    private val container = (application as QingReaderApplication).container
    private val repository = container.books
    private val downloads = container.downloads
    private val _state = MutableStateFlow(ReaderUiState())
    val state = _state.asStateFlow()
    private val pageCache = LruCache<PaginationKey, List<ReaderPage>>(8)
    private var currentExcerpt = ""
    private var saveJob: Job? = null
    private var chapterJob: Job? = null
    private var activeSince = 0L
    private var pendingSeconds = 0L

    init {
        viewModelScope.launch {
            container.settings.readerSettings.collect { settings -> _state.update { it.copy(settings = settings) } }
        }
        viewModelScope.launch {
            repository.readerBookmarks(bookId).collect { items -> _state.update { it.copy(bookmarks = items) } }
        }
        viewModelScope.launch {
            repository.readerAnnotations(bookId).collect { items -> _state.update { it.copy(annotations = items) } }
        }
        viewModelScope.launch {
            downloads.tasks.collect { tasks ->
                val task = tasks[bookId]
                _state.update { current ->
                    current.copy(
                        downloadTask = task,
                        downloadCompleted = task?.status == DownloadStatus.COMPLETED || current.downloadCompleted
                    )
                }
            }
        }
        viewModelScope.launch { loadBook() }
    }

    private suspend fun loadBook() {
        try {
            val book = repository.getBook(bookId) ?: error("这本书已不在书架中")
            var content = withContext(Dispatchers.IO) { repository.loadContent(book) }
            val downloaded = withContext(Dispatchers.IO) { downloads.isCompleted(book) }
            val requestedChapter = (if (targetChapter >= 0) targetChapter else book.currentChapter).coerceIn(0, content.chapters.lastIndex)
            val page = if (targetPage >= 0) targetPage else book.currentPage
            val (chapter, text) = try {
                loadReadableChapter(book, content, requestedChapter)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        isLoading = false,
                        book = book,
                        content = content,
                        chapterIndex = requestedChapter,
                        pageIndex = page.coerceAtLeast(0),
                        downloadCompleted = downloaded,
                        chapterError = error.message ?: "章节加载失败，请重试"
                    )
                }
                return
            }
            if (repository.isNetwork(book)) {
                val chapters = content.chapters.toMutableList()
                chapters[chapter] = chapters[chapter].copy(text = text)
                content = content.copy(chapters = chapters)
            }
            _state.update {
                it.copy(
                    isLoading = false,
                    book = book,
                    content = content,
                    chapterIndex = chapter,
                    pageIndex = page.coerceAtLeast(0),
                    downloadCompleted = downloaded
                )
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            _state.update { it.copy(isLoading = false, error = error.message ?: "书籍加载失败") }
        }
    }

    private suspend fun loadReadableChapter(book: BookEntity, content: BookContent, startIndex: Int): Pair<Int, String> {
        var index = startIndex
        while (index in content.chapters.indices) {
            try {
                val text = withContext(Dispatchers.IO) { repository.loadChapter(book, content.chapters[index]) }
                if (text == ChapterMarks.EMPTY) throw ChapterContentEmptyException("章节正文为空")
                return index to text
            } catch (error: ChapterContentEmptyException) {
                index += 1
            }
        }
        throw ChapterContentEmptyException("后续章节暂无正文")
    }

    fun pagesForCurrent(width: Int, height: Int, density: Density, textMeasurer: TextMeasurer): List<ReaderPage> {
        val current = _state.value
        val chapter = current.content?.chapters?.getOrNull(current.chapterIndex) ?: return emptyList()
        val scaledDensity = density.density * density.fontScale
        val key = PaginationKey(current.chapterIndex, chapter.text.hashCode(), width, height, current.settings.fontSize, current.settings.spacingMode, current.settings.serif, scaledDensity)
        pageCache.get(key)?.let { return it }
        return ReaderPaginator.paginate(chapter, width, height, density, textMeasurer, current.settings).also { pageCache.put(key, it) }
    }

    fun setPageCount(count: Int) {
        val index = _state.value.pageIndex.coerceIn(0, (count - 1).coerceAtLeast(0))
        _state.update { it.copy(pageCount = count, pageIndex = index) }
    }

    fun onPageChanged(page: Int, excerpt: String) {
        currentExcerpt = excerpt.trim()
        if (_state.value.pageIndex != page) {
            _state.update { it.copy(pageIndex = page.coerceAtLeast(0)) }
            scheduleSave()
        }
    }

    fun goToChapter(index: Int, page: Int = 0, anchor: ChapterAnchor? = null) {
        val current = _state.value
        val content = current.content ?: return
        val book = current.book ?: return
        if (index !in content.chapters.indices) return
        val chapter = content.chapters[index]
        val needsLoad = repository.isNetwork(book) && chapter.text.isBlank()
        chapterJob?.cancel()
        _state.update {
            it.copy(
                chapterIndex = index,
                pageIndex = page,
                pageCount = if (current.chapterIndex == index && !needsLoad) current.pageCount else 0,
                pendingAnchor = anchor,
                chapterLoading = needsLoad,
                chapterError = null
            )
        }
        currentExcerpt = ""
        if (needsLoad) {
            chapterJob = viewModelScope.launch {
                try {
                    val (loadedIndex, text) = loadReadableChapter(book, content, index)
                    _state.update { latest ->
                        val latestContent = latest.content ?: return@update latest
                        if (loadedIndex !in latestContent.chapters.indices) return@update latest
                        val chapters = latestContent.chapters.toMutableList()
                        chapters[loadedIndex] = chapters[loadedIndex].copy(text = text)
                        val waitingHere = latest.chapterIndex == index
                        latest.copy(
                            content = latestContent.copy(chapters = chapters),
                            chapterIndex = if (waitingHere) loadedIndex else latest.chapterIndex,
                            pendingAnchor = if (waitingHere && loadedIndex != index) null else latest.pendingAnchor,
                            chapterLoading = if (waitingHere || latest.chapterIndex == loadedIndex) false else latest.chapterLoading
                        )
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    _state.update {
                        if (it.chapterIndex == index) {
                            it.copy(chapterLoading = false, chapterError = error.message ?: "章节加载失败，请重试")
                        } else it
                    }
                }
            }
        }
        scheduleSave()
    }

    fun finishAnchorJump(found: Boolean) {
        _state.update {
            it.copy(pendingAnchor = null, message = if (found) it.message else "未找到小节标题，请重新加载章节")
        }
    }

    fun retryChapter() = goToChapter(_state.value.chapterIndex, _state.value.pageIndex, _state.value.pendingAnchor)
    fun jumpTo(chapter: Int, page: Int) = goToChapter(chapter, page)

    fun toggleBookmark() {
        val current = _state.value
        val book = current.book ?: return
        val content = current.content ?: return
        val title = content.chapters.getOrNull(current.chapterIndex)?.title ?: return
        viewModelScope.launch {
            val added = repository.toggleBookmark(book, current.chapterIndex, current.pageIndex, title, currentExcerpt.ifBlank { title })
            _state.update { it.copy(message = if (added) "书签已加入这一页" else "已取消本页书签") }
        }
    }

    fun addAnnotation(quote: String, note: String, color: Int) {
        val current = _state.value
        val book = current.book ?: return
        val chapter = current.content?.chapters?.getOrNull(current.chapterIndex) ?: return
        viewModelScope.launch {
            repository.saveAnnotation(AnnotationEntity(UUID.randomUUID().toString(), book.id, book.title, current.chapterIndex, current.pageIndex, chapter.title, quote.take(1_200), note.trim(), color))
            _state.update { it.copy(message = if (note.isBlank()) "划线已保存" else "批注已保存") }
        }
    }

    fun removeBookmark(id: String) = viewModelScope.launch { repository.removeBookmark(id) }
    fun removeAnnotation(id: String) = viewModelScope.launch { repository.removeAnnotation(id) }

    fun downloadBook() {
        val current = _state.value
        val book = current.book ?: return
        if (!repository.isNetwork(book) || current.downloadCompleted || current.downloading) return
        downloads.start(book)
        _state.update { it.copy(message = "已开始下载，可在「我的 · 下载」查看进度") }
    }

    fun updateSettings(transform: (ReaderSettings) -> ReaderSettings) {
        viewModelScope.launch { container.settings.updateReader(transform) }
    }

    fun setActive(active: Boolean) {
        if (active) {
            activeSince = SystemClock.elapsedRealtime()
        } else {
            if (activeSince > 0) pendingSeconds += ((SystemClock.elapsedRealtime() - activeSince) / 1000).coerceIn(0, 120)
            activeSince = 0
            saveNow()
        }
    }

    fun saveNow() {
        saveJob?.cancel()
        saveJob = viewModelScope.launch { persist() }
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = viewModelScope.launch { delay(800); persist() }
    }

    private suspend fun persist() {
        val current = _state.value
        if (current.book == null || current.content == null || current.pageCount <= 0) return
        val chapterPart = (current.pageIndex + 1f) / current.pageCount.coerceAtLeast(1)
        val progress = (current.chapterIndex + chapterPart) / current.content.chapters.size
        val seconds = pendingSeconds
        pendingSeconds = 0
        runCatching { repository.updateProgress(bookId, progress, current.chapterIndex, current.pageIndex, current.pageCount, seconds) }
            .onFailure { pendingSeconds += seconds }
    }

    fun consumeMessage() = _state.update { it.copy(message = null) }

    private data class PaginationKey(
        val chapter: Int, val contentHash: Int, val width: Int, val height: Int,
        val fontSize: Int, val spacingMode: Int, val serif: Boolean, val scaledDensity: Float
    )

    companion object {
        fun factory(bookId: String, chapter: Int = -1, page: Int = -1) = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as Application
                ReaderViewModel(app, bookId, chapter, page)
            }
        }
    }
}
