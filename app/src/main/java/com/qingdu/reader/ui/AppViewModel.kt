package com.qingdu.reader.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.qingdu.reader.QingReaderApplication
import com.qingdu.reader.core.data.AnnotationEntity
import com.qingdu.reader.core.data.BookEntity
import com.qingdu.reader.core.log.CrashLog
import com.qingdu.reader.core.log.CrashLogger
import com.qingdu.reader.core.model.AppThemeMode
import com.qingdu.reader.core.model.ImportMessage
import com.qingdu.reader.core.source.BookSource
import com.qingdu.reader.core.source.OnlineBook
import com.qingdu.reader.core.source.OnlineBookDetail
import com.qingdu.reader.core.source.qimao.QimaoBook
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class OnlineSearchState(
    val query: String = "",
    val results: List<OnlineBook> = emptyList(),
    val page: Int = 0,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val error: String? = null,
    val moreError: String? = null,
    val openingBookId: String? = null
)

data class OnlineSuggestState(
    val query: String = "",
    val words: List<String> = emptyList(),
    val isLoading: Boolean = false
)

data class OnlineDetailState(
    val bookId: String = "",
    val detail: OnlineBookDetail? = null,
    val isLoading: Boolean = false,
    val error: String? = null
)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as QingReaderApplication
    private val repository = app.container.books
    private val settings = app.container.settings
    private val fanqie = app.container.fanqie
    private val qimao = app.container.qimao
    private val weread = app.container.weread
    private val qqread = app.container.qqread
    private val downloads = app.container.downloads
    private var searchJob: Job? = null
    private var suggestJob: Job? = null
    private var openJob: Job? = null
    private var detailJob: Job? = null
    private var fanqiePassback: String? = null
    private var qimaoNextPage = 1
    private var wereadNextPage = 1
    private var qqreadNextPage = 1

    val books = repository.books.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val shelfBooks = repository.shelfBooks.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val bookmarks = repository.bookmarks.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val annotations = repository.annotations.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val readerSettings = settings.readerSettings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), com.qingdu.reader.core.model.ReaderSettings())
    val appTheme = settings.appTheme.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppThemeMode.SYSTEM)
    val searchHistory = settings.searchHistory.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val shelfListMode = settings.shelfListMode.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    val downloadTasks = downloads.tasks

    private val _importing = MutableStateFlow(false)
    val importing = _importing.asStateFlow()
    private val _exportingBookId = MutableStateFlow<String?>(null)
    val exportingBookId = _exportingBookId.asStateFlow()
    private val _message = MutableStateFlow<ImportMessage?>(null)
    val message = _message.asStateFlow()
    private val _fanqieSearch = MutableStateFlow(OnlineSearchState())
    val fanqieSearch = _fanqieSearch.asStateFlow()
    private val _qimaoSearch = MutableStateFlow(OnlineSearchState())
    val qimaoSearch = _qimaoSearch.asStateFlow()
    private val _wereadSearch = MutableStateFlow(OnlineSearchState())
    val wereadSearch = _wereadSearch.asStateFlow()
    private val _qqreadSearch = MutableStateFlow(OnlineSearchState())
    val qqreadSearch = _qqreadSearch.asStateFlow()
    private val _fanqieSuggest = MutableStateFlow(OnlineSuggestState())
    val fanqieSuggest = _fanqieSuggest.asStateFlow()
    private val _qimaoSuggest = MutableStateFlow(OnlineSuggestState())
    val qimaoSuggest = _qimaoSuggest.asStateFlow()
    private val _wereadSuggest = MutableStateFlow(OnlineSuggestState())
    val wereadSuggest = _wereadSuggest.asStateFlow()
    private val _qqreadSuggest = MutableStateFlow(OnlineSuggestState())
    val qqreadSuggest = _qqreadSuggest.asStateFlow()
    private val _bookDetail = MutableStateFlow(OnlineDetailState())
    val bookDetail = _bookDetail.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val recent = repository.shelfBooks.first().filter { it.lastReadAt > 0 && !repository.isNetwork(it) }.maxByOrNull { it.lastReadAt }
            if (recent != null) runCatching { repository.loadContent(recent) }
        }
    }

    fun importBook(uri: Uri) {
        if (_importing.value) return
        viewModelScope.launch {
            _importing.value = true
            runCatching { repository.importBook(uri) }
                .onSuccess { _message.value = ImportMessage("《${it.title}》已加入书架") }
                .onFailure { _message.value = ImportMessage(it.message ?: "导入失败，请重试", true) }
            _importing.value = false
        }
    }

    private fun searchState(bookSource: BookSource) = when (bookSource) {
        BookSource.FANQIE -> _fanqieSearch
        BookSource.QIMAO -> _qimaoSearch
        BookSource.WEREAD -> _wereadSearch
        BookSource.QQREAD -> _qqreadSearch
    }

    private fun suggestState(bookSource: BookSource) = when (bookSource) {
        BookSource.FANQIE -> _fanqieSuggest
        BookSource.QIMAO -> _qimaoSuggest
        BookSource.WEREAD -> _wereadSuggest
        BookSource.QQREAD -> _qqreadSuggest
    }

    private fun enrichQimaoAuthors(query: String, books: List<QimaoBook>) {
        if (books.none { it.author.isBlank() || it.author == "未知作者" }) return
        viewModelScope.launch {
            val enriched = withContext(Dispatchers.IO) {
                runCatching { qimao.enrichAuthors(books) }.getOrDefault(books)
            }
            val current = _qimaoSearch.value
            if (current.query != query) return@launch
            val byId = enriched.associateBy { it.id }
            _qimaoSearch.value = current.copy(results = current.results.map { byId[it.id] ?: it })
        }
    }

    fun searchOnline(bookSource: BookSource, keyword: String) {
        val query = keyword.trim()
        if (query.isEmpty()) return
        searchJob?.cancel()
        when (bookSource) {
            BookSource.FANQIE -> fanqiePassback = null
            BookSource.QIMAO -> qimaoNextPage = 1
            BookSource.WEREAD -> wereadNextPage = 1
            BookSource.QQREAD -> qqreadNextPage = 1
        }
        val state = searchState(bookSource)
        state.value = OnlineSearchState(query = query, isLoading = true)
        searchJob = viewModelScope.launch {
            try {
                when (bookSource) {
                    BookSource.FANQIE -> {
                        val page = withContext(Dispatchers.IO) { fanqie.search(query) }
                        fanqiePassback = page.passback
                        state.value = OnlineSearchState(query = query, results = page.books, page = 1, hasMore = page.hasMore)
                    }
                    BookSource.QIMAO -> {
                        val page = withContext(Dispatchers.IO) { qimao.search(query) }
                        qimaoNextPage = page.page + 1
                        state.value = OnlineSearchState(query = query, results = page.books, page = page.page, hasMore = page.hasMore)
                        enrichQimaoAuthors(query, page.books)
                    }
                    BookSource.WEREAD -> {
                        val page = withContext(Dispatchers.IO) { weread.search(query) }
                        wereadNextPage = page.page + 1
                        state.value = OnlineSearchState(query = query, results = page.books, page = page.page, hasMore = page.hasMore)
                    }
                    BookSource.QQREAD -> {
                        val page = withContext(Dispatchers.IO) { qqread.search(query) }
                        qqreadNextPage = page.page + 1
                        state.value = OnlineSearchState(query = query, results = page.books, page = page.page, hasMore = page.hasMore)
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                state.value = OnlineSearchState(query = query, error = error.message ?: "搜索失败，请检查网络后重试")
            }
        }
    }

    fun suggestOnline(bookSource: BookSource, keyword: String) {
        val query = keyword.trim()
        if (query.isEmpty()) {
            clearOnlineSuggestions()
            return
        }
        val state = suggestState(bookSource)
        val current = state.value
        if (current.query == query && (current.isLoading || current.words.isNotEmpty())) return
        suggestJob?.cancel()
        state.value = OnlineSuggestState(query = query, isLoading = true)
        suggestJob = viewModelScope.launch {
            delay(300)
            try {
                val words = withContext(Dispatchers.IO) {
                    when (bookSource) {
                        BookSource.FANQIE -> fanqie.searchSuggest(query)
                        BookSource.QIMAO -> qimao.searchSuggest(query)
                        BookSource.WEREAD -> weread.searchSuggest(query)
                        BookSource.QQREAD -> qqread.searchSuggest(query)
                    }
                }
                if (state.value.query != query) return@launch
                state.value = OnlineSuggestState(query = query, words = words)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (state.value.query != query) return@launch
                state.value = OnlineSuggestState(query = query)
            }
        }
    }

    fun clearOnlineSuggestions() {
        suggestJob?.cancel()
        _fanqieSuggest.value = OnlineSuggestState()
        _qimaoSuggest.value = OnlineSuggestState()
        _wereadSuggest.value = OnlineSuggestState()
        _qqreadSuggest.value = OnlineSuggestState()
    }

    fun loadMoreOnline(bookSource: BookSource) {
        val state = searchState(bookSource)
        val current = state.value
        if (current.isLoading || current.isLoadingMore || !current.hasMore) return
        val passback = if (bookSource == BookSource.FANQIE) fanqiePassback ?: return else null
        val requestedPage = if (bookSource == BookSource.WEREAD) wereadNextPage else if (bookSource == BookSource.QQREAD) qqreadNextPage else qimaoNextPage
        val query = current.query
        state.value = current.copy(isLoadingMore = true, moreError = null)
        searchJob = viewModelScope.launch {
            try {
                when (bookSource) {
                    BookSource.FANQIE -> {
                        val page = withContext(Dispatchers.IO) { fanqie.search(query, passback) }
                        val latest = state.value
                        if (latest.query != query) return@launch
                        val merged = (latest.results + page.books).distinctBy { it.id }
                        fanqiePassback = page.passback
                        state.value = latest.copy(
                            results = merged,
                            page = latest.page + 1,
                            isLoadingMore = false,
                            hasMore = page.hasMore && page.passback != passback && merged.size > latest.results.size,
                            moreError = null
                        )
                    }
                    BookSource.QIMAO -> {
                        val page = withContext(Dispatchers.IO) { qimao.search(query, requestedPage) }
                        val latest = state.value
                        if (latest.query != query) return@launch
                        val merged = (latest.results + page.books).distinctBy { it.id }
                        qimaoNextPage = page.page + 1
                        state.value = latest.copy(
                            results = merged,
                            page = page.page,
                            isLoadingMore = false,
                            hasMore = page.hasMore,
                            moreError = null
                        )
                        enrichQimaoAuthors(query, page.books)
                    }
                    BookSource.WEREAD -> {
                        val page = withContext(Dispatchers.IO) { weread.search(query, requestedPage) }
                        val latest = state.value
                        if (latest.query != query) return@launch
                        val merged = (latest.results + page.books).distinctBy { it.id }
                        wereadNextPage = page.page + 1
                        state.value = latest.copy(
                            results = merged,
                            page = page.page,
                            isLoadingMore = false,
                            hasMore = page.hasMore && merged.size > latest.results.size,
                            moreError = null
                        )
                    }
                    BookSource.QQREAD -> {
                        val page = withContext(Dispatchers.IO) { qqread.search(query, requestedPage) }
                        val latest = state.value
                        if (latest.query != query) return@launch
                        val merged = (latest.results + page.books).distinctBy { it.id }
                        qqreadNextPage = page.page + 1
                        state.value = latest.copy(
                            results = merged,
                            page = page.page,
                            isLoadingMore = false,
                            hasMore = page.hasMore && merged.size > latest.results.size,
                            moreError = null
                        )
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                val latest = state.value
                if (latest.query != query) return@launch
                state.value = latest.copy(isLoadingMore = false, moreError = error.message ?: "加载更多失败，请重试")
            }
        }
    }

    fun openOnlineBook(bookSource: BookSource, onlineBook: OnlineBook, onOpen: (BookEntity) -> Unit) {
        openJob?.cancel()
        val state = searchState(bookSource)
        state.value = state.value.copy(openingBookId = onlineBook.id)
        openJob = viewModelScope.launch {
            try {
                val book = repository.addOnlineBook(bookSource, onlineBook)
                state.value = state.value.copy(openingBookId = null)
                onOpen(book)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                state.value = state.value.copy(openingBookId = null)
                _message.value = ImportMessage(error.message ?: "书籍打开失败，请重试", true)
            }
        }
    }

    fun consumeMessage() { _message.value = null }

    fun loadBookDetail(bookId: String) {
        val bookSource = BookSource.fromBookId(bookId)
        if (bookSource == null) {
            _bookDetail.value = OnlineDetailState(bookId = bookId, error = "不支持的书籍来源")
            return
        }
        val current = _bookDetail.value
        if (current.bookId == bookId && (current.isLoading || current.detail != null)) return
        detailJob?.cancel()
        _bookDetail.value = OnlineDetailState(bookId = bookId, isLoading = true)
        val sourceId = bookSource.sourceId(bookId)
        detailJob = viewModelScope.launch {
            try {
                val detail: OnlineBookDetail = withContext(Dispatchers.IO) {
                    when (bookSource) {
                        BookSource.FANQIE -> fanqie.getBookDetail(sourceId)
                        BookSource.QIMAO -> qimao.getBookDetail(sourceId)
                        BookSource.WEREAD -> weread.getBookDetail(sourceId)
                        BookSource.QQREAD -> qqread.getBookDetail(sourceId)
                    }
                }
                _bookDetail.value = OnlineDetailState(bookId = bookId, detail = detail)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _bookDetail.value = OnlineDetailState(bookId = bookId, error = error.message ?: "书籍详情加载失败，请检查网络后重试")
            }
        }
    }

    fun clearBookDetail() {
        detailJob?.cancel()
        _bookDetail.value = OnlineDetailState()
    }

    fun deleteBook(book: BookEntity) = viewModelScope.launch {
        val keepDownload = repository.removeBook(book)
        _message.value = if (keepDownload) {
            ImportMessage("已从书架移除《${book.title}》，下载已保留在「我的 · 下载」")
        } else {
            ImportMessage("已从书架移除《${book.title}》")
        }
    }

    fun hasDownload(book: BookEntity) = repository.hasDownload(book)

    fun removeDownload(book: BookEntity) = viewModelScope.launch {
        downloads.cancel(book.id)
        repository.removeDownload(book)
        _message.value = ImportMessage("已删除《${book.title}》的下载")
    }

    fun renameBook(book: BookEntity, title: String, author: String) = viewModelScope.launch {
        repository.renameBook(book, title, author)
    }

    fun togglePin(book: BookEntity) = viewModelScope.launch { repository.setPinned(book, !book.pinned) }
    fun startDownload(book: BookEntity) = downloads.start(book)
    fun cancelDownload(bookId: String) = downloads.cancel(bookId)
    fun isBookDownloaded(book: BookEntity) = downloads.isCompleted(book)
    fun isBookRequested(book: BookEntity) = downloads.isRequested(book)
    fun exportDownloadedBook(book: BookEntity, uri: Uri) {
        if (_exportingBookId.value != null) return
        viewModelScope.launch {
            _exportingBookId.value = book.id
            try {
                repository.exportDownloadedBook(book, uri)
                _message.value = ImportMessage("《${book.title}》已导出为 TXT")
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _message.value = ImportMessage("《${book.title}》导出失败：${error.message ?: "请重试"}", true)
            } finally {
                _exportingBookId.value = null
            }
        }
    }
    fun removeBookmark(id: String) = viewModelScope.launch { repository.removeBookmark(id) }
    fun removeAnnotation(id: String) = viewModelScope.launch { repository.removeAnnotation(id) }
    fun setTheme(mode: AppThemeMode) = viewModelScope.launch { settings.setAppTheme(mode) }
    fun setShelfListMode(listMode: Boolean) = viewModelScope.launch { settings.setShelfListMode(listMode) }
    fun addSearchHistory(query: String) = viewModelScope.launch { settings.addSearchHistory(query) }
    fun removeSearchHistory(query: String) = viewModelScope.launch { settings.removeSearchHistory(query) }
    fun clearSearchHistory() = viewModelScope.launch { settings.clearSearchHistory() }
    fun updateReaderSettings(transform: (com.qingdu.reader.core.model.ReaderSettings) -> com.qingdu.reader.core.model.ReaderSettings) = viewModelScope.launch {
        settings.updateReader(transform)
    }

    private val _crashLogs = MutableStateFlow(CrashLogger.list(app))
    val crashLogs = _crashLogs.asStateFlow()

    fun refreshCrashLogs() { _crashLogs.value = CrashLogger.list(app) }

    fun exportCrashLog(log: CrashLog) = viewModelScope.launch {
        val path = withContext(Dispatchers.IO) { CrashLogger.exportToDownloads(app, log) }
        _message.value = if (path != null) {
            ImportMessage("崩溃日志已保存到 $path")
        } else {
            ImportMessage("保存失败，无法写入系统下载目录", true)
        }
    }

    fun exportAllCrashLogs() = viewModelScope.launch {
        val logs = CrashLogger.list(app)
        if (logs.isEmpty()) {
            _message.value = ImportMessage("还没有崩溃日志")
            return@launch
        }
        val saved = withContext(Dispatchers.IO) { logs.count { CrashLogger.exportToDownloads(app, it) != null } }
        _message.value = if (saved == logs.size) {
            ImportMessage("$saved 条崩溃日志已保存到 下载/${CrashLogger.DOWNLOAD_FOLDER}")
        } else {
            ImportMessage("已保存 $saved / ${logs.size} 条，其余写入失败", true)
        }
    }

    fun clearCrashLogs() = viewModelScope.launch {
        withContext(Dispatchers.IO) { CrashLogger.clear(app) }
        _crashLogs.value = emptyList()
        _message.value = ImportMessage("崩溃日志已清空")
    }

    fun notify(text: String, isError: Boolean = false) {
        _message.value = ImportMessage(text, isError)
    }

    fun formatDuration(seconds: Long): String = when {
        seconds < 60 -> "不足 1 分钟"
        seconds < 3600 -> "${seconds / 60} 分钟"
        else -> "${seconds / 3600} 小时 ${(seconds % 3600) / 60} 分钟"
    }
}
