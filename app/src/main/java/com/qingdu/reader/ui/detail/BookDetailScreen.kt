package com.qingdu.reader.ui.detail

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.StarHalf
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qingdu.reader.core.data.BookEntity
import com.qingdu.reader.core.data.RemoteCoverLoader
import com.qingdu.reader.core.source.BookSource
import com.qingdu.reader.core.source.OnlineBookDetail
import com.qingdu.reader.ui.AppViewModel
import com.qingdu.reader.ui.components.BookCover
import com.qingdu.reader.ui.components.EmptyState
import com.qingdu.reader.ui.theme.Coral
import java.time.Instant
import java.time.ZoneId

@Composable
fun BookDetailScreen(
    bookId: String,
    viewModel: AppViewModel,
    onBack: () -> Unit,
    onRead: (BookEntity) -> Unit
) {
    val books by viewModel.books.collectAsStateWithLifecycle()
    val state by viewModel.bookDetail.collectAsStateWithLifecycle()
    val book = books.firstOrNull { it.id == bookId }
    val bookSource = remember(bookId) { BookSource.fromBookId(bookId) ?: BookSource.FANQIE }
    val sourceId = remember(bookId) { bookSource.sourceId(bookId) }
    val detail = state.detail.takeIf { state.bookId == bookId }
    val loading = state.isLoading && state.bookId == bookId
    val error = state.error.takeIf { state.bookId == bookId }

    LaunchedEffect(bookId) { viewModel.loadBookDetail(bookId) }

    val displayBook = remember(book, detail, bookSource) {
        when {
            detail != null -> BookEntity(
                id = bookId,
                title = detail.title,
                author = detail.author,
                format = bookSource.format,
                filePath = detail.id,
                coverStyle = book?.coverStyle ?: 0,
                coverUrl = detail.coverUrl
            )
            book != null -> book
            else -> BookEntity(id = bookId, title = "", format = bookSource.format, filePath = sourceId)
        }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(
            modifier = Modifier.align(Alignment.TopCenter).fillMaxHeight().widthIn(max = 760.dp).fillMaxWidth(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 0.dp, bottom = 116.dp)
        ) {
            item { DetailTopBar(onBack = onBack, sourceLabel = bookSource.label) }
            when {
                detail != null -> {
                    item { DetailHeader(displayBook, detail) }
                    item { DetailStats(detail, bookSource.label) }
                    item { DetailAbstract(detail, bookSource.label) }
                    item { DetailCatalog(detail, bookSource.label) }
                }
                error != null -> item {
                    Column(
                        Modifier.fillMaxWidth().padding(top = 96.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        EmptyState("详情加载失败", error)
                        TextButton(onClick = { viewModel.loadBookDetail(bookId) }) { Text("重新加载") }
                    }
                }
                else -> item {
                    Box(Modifier.fillMaxWidth().height(320.dp), contentAlignment = Alignment.Center) {
                        if (loading) CircularProgressIndicator(Modifier.size(30.dp), strokeWidth = 2.dp)
                    }
                }
            }
        }
        if (book != null) {
            Surface(
                modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 14.dp
            ) {
                Row(
                    Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (book.lastReadAt > 0) "已读 ${(book.progress * 100).toInt()}%" else "尚未开始阅读",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            when {
                                book.lastReadAt > 0 && book.currentChapter > 0 -> "读至第 ${book.currentChapter + 1} 章"
                                detail != null && detail.chapterCount > 0 -> "共 ${detail.chapterCount} 章"
                                else -> bookSource.label
                            },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 3.dp)
                        )
                    }
                    Button(
                        onClick = { onRead(book) },
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 26.dp, vertical = 13.dp)
                    ) {
                        Icon(Icons.Outlined.AutoStories, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (book.lastReadAt > 0) "继续阅读" else "开始阅读", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailTopBar(onBack: () -> Unit, sourceLabel: String) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回") }
        Text("书籍详情", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
            Text(
                sourceLabel,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun DetailHeader(book: BookEntity, detail: OnlineBookDetail) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        BookCover(book, Modifier.width(116.dp), corner = 12.dp)
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(
                detail.title,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                lineHeight = 29.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(10.dp))
            Text(
                listOf(detail.status, formatWordCount(detail.wordCount))
                    .filter { it.isNotBlank() }
                    .joinToString(" · "),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                AuthorAvatar(detail.authorAvatar, detail.author)
                Spacer(Modifier.width(8.dp))
                Text(detail.author, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (detail.category.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(detail.category, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun DetailStats(detail: OnlineBookDetail, sourceLabel: String) {
    val score = detail.score.toFloatOrNull() ?: 0f
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().padding(top = 24.dp)
    ) {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        if (score > 0f) detail.score else "暂无",
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    if (score > 0f) {
                        Text(
                            "分",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 3.dp, bottom = 4.dp)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                StarRow(score)
                Spacer(Modifier.height(4.dp))
                Text("${sourceLabel.removeSuffix("小说")}读者评分", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box(Modifier.width(1.dp).height(50.dp).background(MaterialTheme.colorScheme.outline))
            Column(Modifier.weight(1f).padding(start = 18.dp)) {
                val readerValue = detail.readerText.removeSuffix("人在读")
                Text(
                    readerValue.ifBlank { "—" },
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    when {
                        sourceLabel == BookSource.QQREAD.label && readerValue.isNotBlank() -> "书友"
                        detail.readerText.endsWith("人评分") -> "读者评价"
                        else -> "正在阅读"
                    },
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun StarRow(score: Float) {
    val value = (score / 2f).coerceIn(0f, 5f)
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (index in 1..5) {
            val icon = when {
                value >= index -> Icons.Filled.Star
                value >= index - 0.5f -> Icons.AutoMirrored.Filled.StarHalf
                else -> Icons.Outlined.StarOutline
            }
            Icon(icon, null, tint = Coral, modifier = Modifier.size(15.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailAbstract(detail: OnlineBookDetail, sourceLabel: String) {
    var expanded by remember(detail.id, sourceLabel) { mutableStateOf(false) }
    val tags = remember(detail, sourceLabel) {
        buildList {
            add(if (sourceLabel == BookSource.FANQIE.label) "番茄原创" else sourceLabel)
            add(detail.category)
            addAll(detail.tags)
        }.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(6)
    }
    Column(Modifier.padding(top = 26.dp)) {
        Text("简介", fontSize = 18.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            tags.forEach { tag ->
                Surface(shape = RoundedCornerShape(7.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Text(
                        tag,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        if (detail.abstract.isBlank()) {
            Text("暂无简介", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Text(
                detail.abstract,
                fontSize = 14.sp,
                lineHeight = 24.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f),
                maxLines = if (expanded) Int.MAX_VALUE else 4,
                overflow = TextOverflow.Ellipsis
            )
            if (detail.abstract.length > 80) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(
                        onClick = { expanded = !expanded },
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp)
                    ) {
                        Text(
                            if (expanded) "收起" else "展开",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailCatalog(detail: OnlineBookDetail, sourceLabel: String) {
    Column(Modifier.padding(top = 26.dp)) {
        Text("目录", fontSize = 18.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (detail.chapterCount > 0) "共 ${detail.chapterCount} 章" else "目录",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        detail.status,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (detail.lastChapterTitle.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = RoundedCornerShape(5.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                            Text(
                                "最新",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            detail.lastChapterTitle,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                val updated = formatDate(detail.lastChapterUpdateTime)
                if (updated.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text("$updated 更新", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(
            "内容由${sourceLabel}提供",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
    }
}

@Composable
private fun AuthorAvatar(url: String, name: String) {
    val bitmap by produceState<Bitmap?>(
        initialValue = url.takeIf { it.isNotBlank() }?.let(RemoteCoverLoader::cached),
        url
    ) {
        if (value == null && url.isNotBlank()) value = RemoteCoverLoader.load(url)
    }
    Box(
        Modifier.size(26.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center
    ) {
        val image = bitmap
        if (image != null) {
            Image(image.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Text(name.take(1), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
        }
    }
}

private fun formatWordCount(count: Long): String = when {
    count >= 100_000_000 -> "${count / 100_000_000}亿字"
    count >= 10_000 -> "${count / 10_000}万字"
    count > 0 -> "${count}字"
    else -> ""
}

private fun formatDate(seconds: Long): String {
    if (seconds <= 0) return ""
    return runCatching {
        Instant.ofEpochSecond(seconds).atZone(ZoneId.systemDefault()).toLocalDate().toString()
    }.getOrDefault("")
}
