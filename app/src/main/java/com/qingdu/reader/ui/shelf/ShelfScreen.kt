package com.qingdu.reader.ui.shelf

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qingdu.reader.core.data.BookEntity
import com.qingdu.reader.core.source.BookSource
import com.qingdu.reader.ui.AppViewModel
import com.qingdu.reader.ui.components.BookCover
import com.qingdu.reader.ui.components.LoadingInline
import com.qingdu.reader.ui.components.QingLogo
import com.qingdu.reader.ui.components.SectionTitle
import com.qingdu.reader.ui.components.TonalIconButton
import com.qingdu.reader.ui.theme.Forest
import kotlin.math.absoluteValue

private enum class ShelfFilter(val label: String) { ALL("全部"), READING("最近阅读"), FINISHED("已读完") }

@Composable
fun ShelfScreen(
    viewModel: AppViewModel,
    onOpenBook: (BookEntity) -> Unit,
    onOpenDetail: (BookEntity) -> Unit,
    onOpenSearch: () -> Unit
) {
    val books by viewModel.shelfBooks.collectAsStateWithLifecycle()
    val importing by viewModel.importing.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf(ShelfFilter.ALL) }
    val listMode by viewModel.shelfListMode.collectAsStateWithLifecycle()
    var deleting by remember { mutableStateOf<BookEntity?>(null) }
    var renaming by remember { mutableStateOf<BookEntity?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let(viewModel::importBook)
    }
    val import = {
        if (!importing) picker.launch(arrayOf("text/plain", "application/epub+zip", "application/octet-stream"))
    }
    val visibleBooks = books.filter { book ->
        when (filter) {
            ShelfFilter.ALL -> true
            ShelfFilter.READING -> book.lastReadAt > 0 && !book.finished
            ShelfFilter.FINISHED -> book.finished
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = when { maxWidth >= 900.dp -> 4; maxWidth >= 600.dp -> 3; else -> 2 }
        val shelfSummary = if (books.isEmpty()) "留白之处，等你放入第一本好书" else "${books.size} 本书 · 累计阅读 ${viewModel.formatDuration(books.sumOf { it.readingSeconds })}"
        val shelfPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 128.dp)
        val toggleLayout: () -> Unit = { viewModel.setShelfListMode(!listMode) }
        if (listMode) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().statusBarsPadding(),
                contentPadding = shelfPadding,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "shelf_top_bar") {
                    ShelfTopBar(importing = importing, onOpenSearch = onOpenSearch, onImport = import)
                }
                item(key = "shelf_headline") {
                    ShelfHeadline(summary = shelfSummary)
                }
                if (books.isEmpty()) {
                    item(key = "shelf_first_book") { FirstBookCard(onImport = import, importing = importing) }
                } else {
                    item(key = "shelf_carousel") {
                        ContinueReadingCarousel(books = books, onOpenBook = onOpenBook)
                    }
                    item(key = "shelf_section") {
                        ShelfSection(filter = filter, onFilterChange = { filter = it }, listMode = true, readingCount = books.count { !it.finished }, onToggleListMode = toggleLayout)
                    }
                    if (visibleBooks.isEmpty()) {
                        item(key = "shelf_empty_hint") { ShelfEmptyHint() }
                    } else {
                        visibleBooks.forEach { book ->
                            item(key = book.id) {
                                BookListCard(book, { onOpenBook(book) }, { onOpenDetail(book) }, { deleting = book }, { renaming = book }, { viewModel.togglePin(book) })
                            }
                        }
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                modifier = Modifier.fillMaxSize().statusBarsPadding(),
                contentPadding = shelfPadding,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                item(key = "shelf_top_bar", span = { GridItemSpan(maxLineSpan) }) {
                    ShelfTopBar(importing = importing, onOpenSearch = onOpenSearch, onImport = import)
                }
                item(key = "shelf_headline", span = { GridItemSpan(maxLineSpan) }) {
                    ShelfHeadline(summary = shelfSummary)
                }
                if (books.isEmpty()) {
                    item(key = "shelf_first_book", span = { GridItemSpan(maxLineSpan) }) { FirstBookCard(onImport = import, importing = importing) }
                } else {
                    item(key = "shelf_carousel", span = { GridItemSpan(maxLineSpan) }) {
                        ContinueReadingCarousel(books = books, onOpenBook = onOpenBook)
                    }
                    item(key = "shelf_section", span = { GridItemSpan(maxLineSpan) }) {
                        ShelfSection(filter = filter, onFilterChange = { filter = it }, listMode = false, readingCount = books.count { !it.finished }, onToggleListMode = toggleLayout)
                    }
                    if (visibleBooks.isEmpty()) {
                        item(key = "shelf_empty_hint", span = { GridItemSpan(maxLineSpan) }) { ShelfEmptyHint() }
                    } else {
                        items(visibleBooks, key = { it.id }) { book ->
                            BookGridCard(book, { onOpenBook(book) }, { onOpenDetail(book) }, { deleting = book }, { renaming = book }, { viewModel.togglePin(book) })
                        }
                    }
                }
            }
        }
    }

    deleting?.let { book ->
        val keepsDownload = remember(book) { viewModel.hasDownload(book) }
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("从书架移除？") },
            text = {
                Text(
                    when {
                        keepsDownload -> "《${book.title}》已下载的章节会保留，可在「我的 · 下载」继续离线阅读，阅读进度、书签和批注也一并保留。"
                        BookSource.fromFormat(book.format) != null -> "将同时删除《${book.title}》的阅读进度、书签和批注，此操作无法撤销。"
                        else -> "将同时删除《${book.title}》的本地文件、阅读进度、书签和批注，此操作无法撤销。"
                    }
                )
            },
            confirmButton = { TextButton(onClick = { viewModel.deleteBook(book); deleting = null }) { Text("移除", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("取消") } }
        )
    }
    renaming?.let { book ->
        var title by remember(book.id) { mutableStateOf(book.title) }
        var author by remember(book.id) { mutableStateOf(book.author) }
        AlertDialog(
            onDismissRequest = { renaming = null }, title = { Text("编辑书籍信息") },
            text = { Column { OutlinedTextField(title, { title = it }, label = { Text("书名") }, singleLine = true); Spacer(Modifier.height(10.dp)); OutlinedTextField(author, { author = it }, label = { Text("作者") }, singleLine = true) } },
            confirmButton = { TextButton(onClick = { viewModel.renameBook(book, title, author); renaming = null }) { Text("保存") } },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("取消") } }
        )
    }
}

@Composable
private fun ShelfTopBar(importing: Boolean, onOpenSearch: () -> Unit, onImport: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        QingLogo(Modifier.weight(1f))
        if (importing) LoadingInline(Modifier.padding(end = 14.dp))
        TonalIconButton(onClick = onOpenSearch) {
            Icon(Icons.Outlined.Search, "搜索")
        }
        Spacer(Modifier.width(8.dp))
        TonalIconButton(onClick = onImport) {
            Icon(Icons.Outlined.Add, "导入书籍", tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun ShelfHeadline(summary: String) {
    Column(Modifier.padding(top = 12.dp, bottom = 2.dp)) {
        Text("我的书架", fontSize = 32.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
        Text(
            summary,
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp)
        )
    }
}

@Composable
private fun ShelfSection(
    filter: ShelfFilter,
    onFilterChange: (ShelfFilter) -> Unit,
    listMode: Boolean,
    readingCount: Int,
    onToggleListMode: () -> Unit
) {
    Column {
        SectionTitle("藏书", "$readingCount 本在读")
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            ShelfFilter.entries.forEach { entry ->
                FilterChip(
                    selected = filter == entry, onClick = { onFilterChange(entry) },
                    label = { Text(entry.label) }, modifier = Modifier.padding(end = 8.dp),
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primary, selectedLabelColor = MaterialTheme.colorScheme.onPrimary),
                    border = FilterChipDefaults.filterChipBorder(enabled = true, selected = filter == entry, borderColor = MaterialTheme.colorScheme.outline)
                )
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onToggleListMode) {
                Icon(if (listMode) Icons.Outlined.GridView else Icons.Outlined.ViewAgenda, "切换布局", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ShelfEmptyHint() {
    Text("没有找到符合条件的书籍", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth().padding(36.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
}

@Composable
private fun FirstBookCard(onImport: () -> Unit, importing: Boolean) {
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 28.dp, vertical = 34.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(shape = CircleShape, color = Forest, modifier = Modifier.size(70.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.AutoStories, null, tint = Color.White, modifier = Modifier.size(32.dp)) }
            }
            Spacer(Modifier.height(22.dp))
            Text("从一本书开始", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 23.sp)
            Spacer(Modifier.height(8.dp))
            Text("导入你自己的 TXT 或 EPUB 文件\n所有内容仅保存在这台设备上", textAlign = androidx.compose.ui.text.style.TextAlign.Center, fontSize = 13.sp, lineHeight = 21.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(24.dp))
            Button(onClick = onImport, enabled = !importing, shape = RoundedCornerShape(14.dp), contentPadding = PaddingValues(horizontal = 24.dp, vertical = 13.dp)) {
                if (importing) LoadingInline() else Icon(Icons.Outlined.Add, null)
                Spacer(Modifier.width(8.dp)); Text(if (importing) "正在解析…" else "选择本地书籍")
            }
            Spacer(Modifier.height(12.dp))
            Text("支持 UTF-8 / GBK 编码 · 最大 100 MB", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ContinueReadingCarousel(books: List<BookEntity>, onOpenBook: (BookEntity) -> Unit) {
    val pagerState = rememberPagerState { books.size }
    Column(Modifier.fillMaxWidth()) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth(),
            key = { books[it].id }
        ) { page ->
            val book = books[page]
            val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).coerceIn(-1f, 1f)
            ContinueReadingCard(
                book = book,
                onClick = { onOpenBook(book) },
                modifier = Modifier.graphicsLayer {
                    val distance = pageOffset.absoluteValue
                    scaleX = 1f - distance * 0.06f
                    scaleY = scaleX
                    alpha = 1f - distance * 0.35f
                }
            )
        }
        if (books.size > 1) {
            Row(
                Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("左右滑动切换", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                Text(
                    "${pagerState.currentPage.coerceIn(books.indices) + 1} / ${books.size}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ContinueReadingCard(book: BookEntity, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(onClick = onClick, shape = RoundedCornerShape(24.dp), color = Forest, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            BookCover(book = book.copy(coverStyle = book.coverStyle), modifier = Modifier.width(92.dp), corner = 9.dp)
            Spacer(Modifier.width(20.dp))
            Column(Modifier.weight(1f)) {
                Text(if (book.lastReadAt > 0) "继续阅读" else "开始阅读", fontSize = 11.sp, letterSpacing = 1.4.sp, color = Color.White.copy(alpha = 0.66f))
                Spacer(Modifier.height(8.dp))
                Text(book.title, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 21.sp, lineHeight = 28.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, color = Color.White)
                Text(book.author, fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f), modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (book.lastReadAt > 0) "读至 ${(book.progress * 100).toInt()}%" else "尚未阅读", fontSize = 12.sp, color = Color.White.copy(alpha = 0.8f))
                    Spacer(Modifier.width(12.dp))
                    Surface(shape = CircleShape, color = Color.White) {
                        Row(Modifier.padding(horizontal = 13.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (book.lastReadAt > 0) "接着读" else "开始读", fontSize = 12.sp, color = Forest, fontWeight = FontWeight.SemiBold)
                            Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, tint = Forest, modifier = Modifier.size(15.dp).padding(start = 4.dp))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookGridCard(book: BookEntity, onOpen: () -> Unit, onView: () -> Unit, onDelete: () -> Unit, onRename: () -> Unit, onPin: () -> Unit) {
    var coverMenu by remember { mutableStateOf(false) }
    var actionMenu by remember { mutableStateOf(false) }
    Column {
        Box {
            BookCover(book, Modifier.fillMaxWidth().combinedClickable(onClick = onOpen, onLongClick = { coverMenu = true }), corner = 13.dp)
            if (book.pinned) Surface(Modifier.align(Alignment.TopEnd).padding(8.dp), shape = CircleShape, color = Color.White.copy(alpha = 0.9f)) {
                Icon(Icons.Filled.Bookmark, "已置顶", tint = Forest, modifier = Modifier.padding(5.dp).size(15.dp))
            }
            BookMenu(expanded = coverMenu, onDismiss = { coverMenu = false }, book = book, onView = onView, onDelete = onDelete, onRename = onRename, onPin = onPin)
        }
        Row(Modifier.fillMaxWidth().padding(top = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(book.title, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Box {
                IconButton(onClick = { actionMenu = true }, modifier = Modifier.size(24.dp)) { Icon(Icons.Outlined.MoreVert, "更多", modifier = Modifier.size(18.dp)) }
                BookMenu(expanded = actionMenu, onDismiss = { actionMenu = false }, book = book, onView = onView, onDelete = onDelete, onRename = onRename, onPin = onPin)
            }
        }
        Text(if (book.lastReadAt == 0L) "尚未开始" else "已读 ${(book.progress * 100).toInt()}%", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 3.dp))
    }
}

@Composable
private fun BookListCard(book: BookEntity, onOpen: () -> Unit, onView: () -> Unit, onDelete: () -> Unit, onRename: () -> Unit, onPin: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Surface(onClick = onOpen, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            BookCover(book, Modifier.width(58.dp), corner = 7.dp, elevated = false)
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(book.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${book.author} · ${BookSource.fromFormat(book.format)?.label?.removeSuffix("小说") ?: book.format}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 5.dp))
                Text(if (book.lastReadAt == 0L) "尚未开始阅读" else "已读 ${(book.progress * 100).toInt()}%", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            }
            Box { IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "更多") }; BookMenu(menu, { menu = false }, book, onView, onDelete, onRename, onPin) }
        }
    }
}

@Composable
private fun BookMenu(expanded: Boolean, onDismiss: () -> Unit, book: BookEntity, onView: () -> Unit, onDelete: () -> Unit, onRename: () -> Unit, onPin: () -> Unit) {
    val network = BookSource.fromFormat(book.format) != null
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(text = { Text(if (book.pinned) "取消置顶" else "置顶书籍") }, onClick = { onPin(); onDismiss() }, leadingIcon = { Icon(Icons.Filled.Bookmark, null) })
        if (network) {
            DropdownMenuItem(text = { Text("查看详情") }, onClick = { onView(); onDismiss() }, leadingIcon = { Icon(Icons.Outlined.Info, null) })
        } else {
            DropdownMenuItem(text = { Text("编辑信息") }, onClick = { onRename(); onDismiss() }, leadingIcon = { Icon(Icons.Outlined.Edit, null) })
        }
        DropdownMenuItem(text = { Text("从书架移除") }, onClick = { onDelete(); onDismiss() }, leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null) })
    }
}
