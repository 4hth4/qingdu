package com.qingdu.reader.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qingdu.reader.core.data.BookEntity
import com.qingdu.reader.core.source.BookSource
import com.qingdu.reader.core.source.OnlineBook
import com.qingdu.reader.ui.AppViewModel
import com.qingdu.reader.ui.OnlineSuggestState
import com.qingdu.reader.ui.components.BookCover
import com.qingdu.reader.ui.components.EmptyState

private enum class SearchScope(val label: String, val source: BookSource?) {
    FANQIE("番茄小说", BookSource.FANQIE),
    QIMAO("七猫小说", BookSource.QIMAO),
    WEREAD("微信读书", BookSource.WEREAD),
    QQREAD("QQ阅读", BookSource.QQREAD),
    LOCAL("我的书架", null)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(viewModel: AppViewModel, onBack: () -> Unit, onOpenBook: (BookEntity) -> Unit) {
    val books by viewModel.shelfBooks.collectAsStateWithLifecycle()
    val history by viewModel.searchHistory.collectAsStateWithLifecycle()
    val fanqieOnline by viewModel.fanqieSearch.collectAsStateWithLifecycle()
    val qimaoOnline by viewModel.qimaoSearch.collectAsStateWithLifecycle()
    val wereadOnline by viewModel.wereadSearch.collectAsStateWithLifecycle()
    val qqreadOnline by viewModel.qqreadSearch.collectAsStateWithLifecycle()
    val fanqieSuggest by viewModel.fanqieSuggest.collectAsStateWithLifecycle()
    val qimaoSuggest by viewModel.qimaoSuggest.collectAsStateWithLifecycle()
    val wereadSuggest by viewModel.wereadSuggest.collectAsStateWithLifecycle()
    val qqreadSuggest by viewModel.qqreadSuggest.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var submittedQuery by rememberSaveable { mutableStateOf("") }
    var scope by rememberSaveable { mutableStateOf(SearchScope.FANQIE) }
    val onlineSource = scope.source ?: BookSource.FANQIE
    val online = when (onlineSource) {
        BookSource.FANQIE -> fanqieOnline
        BookSource.QIMAO -> qimaoOnline
        BookSource.WEREAD -> wereadOnline
        BookSource.QQREAD -> qqreadOnline
    }
    val suggest = when (onlineSource) {
        BookSource.FANQIE -> fanqieSuggest
        BookSource.QIMAO -> qimaoSuggest
        BookSource.WEREAD -> wereadSuggest
        BookSource.QQREAD -> qqreadSuggest
    }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboard?.show()
    }

    LaunchedEffect(query, scope, submittedQuery) {
        val source = scope.source
        if (source != null && query.isNotBlank() && query.trim() != submittedQuery) {
            viewModel.suggestOnline(source, query)
        } else {
            viewModel.clearOnlineSuggestions()
        }
    }

    val localResults = remember(query, books) {
        if (query.isBlank()) emptyList()
        else books.filter { it.title.contains(query, true) || it.author.contains(query, true) }
    }

    val submit: (String) -> Unit = { text ->
        val trimmed = text.trim()
        query = trimmed
        submittedQuery = trimmed
        if (trimmed.isNotEmpty()) {
            viewModel.addSearchHistory(trimmed)
            scope.source?.let { viewModel.searchOnline(it, trimmed) }
        }
        keyboard?.hide()
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回") }
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.weight(1f)) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                when (scope) {
                                    SearchScope.FANQIE -> "搜索番茄小说书名或作者"
                                    SearchScope.QIMAO -> "搜索七猫小说书名或作者"
                                    SearchScope.WEREAD -> "搜索微信读书书名或作者"
                                    SearchScope.QQREAD -> "搜索 QQ 阅读书名或作者"
                                    SearchScope.LOCAL -> "搜索书架书名或作者"
                                },
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                            singleLine = true,
                            textStyle = TextStyle(fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.secondary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { submit(query) })
                        )
                    }
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = ""; submittedQuery = "" }, modifier = Modifier.size(20.dp)) {
                            Icon(Icons.Outlined.Close, "清除", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
            TextButton(onClick = { submit(query) }) {
                Text("搜索", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
            }
        }

        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SearchScope.entries.forEach { item ->
                FilterChip(
                    selected = scope == item,
                    onClick = {
                        scope = item
                        val nextState = when (item.source) {
                            BookSource.FANQIE -> fanqieOnline
                            BookSource.QIMAO -> qimaoOnline
                            BookSource.WEREAD -> wereadOnline
                            BookSource.QQREAD -> qqreadOnline
                            null -> null
                        }
                        submittedQuery = if (nextState != null && nextState.query == query.trim()) query.trim() else ""
                    },
                    label = { Text(item.label) }
                )
            }
        }

        if (query.isBlank()) {
            if (history.isEmpty()) {
                EmptyState("暂无搜索历史", "输入书名或作者搜索，记录会保存在这里", Modifier.padding(top = 72.dp))
            } else {
                Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("搜索历史", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        IconButton(onClick = viewModel::clearSearchHistory) {
                            Icon(Icons.Outlined.DeleteOutline, "清空搜索历史", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        history.forEach { item ->
                            Surface(onClick = { submit(item) }, shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                                Text(
                                    item,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp).widthIn(max = 240.dp)
                                )
                            }
                        }
                    }
                }
            }
        } else if (scope == SearchScope.LOCAL) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item { Text("找到 ${localResults.size} 本书", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                if (localResults.isEmpty()) {
                    item { EmptyState("未找到相关书籍", "换个关键词试试，支持按书名或作者搜索") }
                } else {
                    items(localResults, key = { it.id }) { book -> LocalSearchResultCard(book) { onOpenBook(book) } }
                }
            }
        } else if (query.trim() != submittedQuery) {
            OnlineSuggestionList(onlineSource.label, suggest) { submit(it) }
        } else if (online.isLoading && online.query == submittedQuery) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(32.dp), strokeWidth = 2.dp)
            }
        } else if (online.error != null && online.query == submittedQuery) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                EmptyState("搜索失败", online.error ?: "请检查网络后重试")
                TextButton(onClick = { viewModel.searchOnline(onlineSource, submittedQuery) }) { Text("重新搜索") }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item { Text("${onlineSource.label} · 找到 ${online.results.size} 本书", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                if (online.results.isEmpty()) {
                    item { EmptyState("未找到相关书籍", "换个书名或作者试试") }
                } else {
                    items(online.results, key = { it.id }) { book ->
                        OnlineSearchResultCard(book, onlineSource, online.openingBookId == book.id) {
                            viewModel.openOnlineBook(onlineSource, book, onOpenBook)
                        }
                    }
                    if (online.hasMore) {
                        item(key = "${onlineSource.format}_load_more") {
                            LaunchedEffect(online.results.size, online.page, onlineSource) { viewModel.loadMoreOnline(onlineSource) }
                            Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                                when {
                                    online.isLoadingMore -> CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                    online.moreError != null -> TextButton(onClick = { viewModel.loadMoreOnline(onlineSource) }) {
                                        Text(online.moreError ?: "加载更多失败，点击重试", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                                    }
                                    else -> Text("加载更多", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnlineSuggestionList(sourceLabel: String, suggest: OnlineSuggestState, onSelect: (String) -> Unit) {
    when {
        suggest.words.isNotEmpty() -> LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp)
        ) {
            item {
                Text(
                    "搜索建议",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
            items(suggest.words, key = { it }) { word ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { onSelect(word) }.padding(horizontal = 2.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(word, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
                }
            }
        }
        suggest.isLoading -> Box(
            modifier = Modifier.fillMaxSize().padding(top = 32.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
        }
        else -> EmptyState("搜索$sourceLabel", "输入书名或作者后点击搜索", Modifier.padding(top = 48.dp))
    }
}

@Composable
private fun LocalSearchResultCard(book: BookEntity, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            BookCover(book, Modifier.width(56.dp), corner = 7.dp, elevated = false)
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(book.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(book.author, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                Text(if (book.lastReadAt == 0L) "尚未开始阅读" else "已读 ${(book.progress * 100).toInt()}%", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            }
            Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun OnlineSearchResultCard(book: OnlineBook, bookSource: BookSource, opening: Boolean, onClick: () -> Unit) {
    val displayBook = remember(book, bookSource) {
        BookEntity(
            id = bookSource.bookId(book.id),
            title = book.title,
            author = book.author,
            format = bookSource.format,
            filePath = book.id,
            coverStyle = book.title.hashCode().and(Int.MAX_VALUE) % 6,
            coverUrl = book.coverUrl
        )
    }
    Surface(onClick = onClick, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            BookCover(displayBook, Modifier.width(56.dp), corner = 7.dp, elevated = false)
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(book.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(book.author, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                val details = buildList {
                    add(book.status)
                    if (book.category.isNotBlank()) add(book.category)
                    if (book.chapterCount > 0) add("${book.chapterCount} 章")
                    if (book.wordCount > 0) add(if (book.wordCount >= 10_000) "${book.wordCount / 10_000} 万字" else "${book.wordCount} 字")
                }
                Text(details.joinToString(" · "), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
            }
            if (opening) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
        }
    }
}
