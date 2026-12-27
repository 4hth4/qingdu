package com.qingdu.reader.ui.downloads

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qingdu.reader.core.data.BookEntity
import com.qingdu.reader.core.data.DownloadStatus
import com.qingdu.reader.core.data.DownloadTask
import com.qingdu.reader.core.source.BookSource
import com.qingdu.reader.ui.AppViewModel
import com.qingdu.reader.ui.components.BookCover

@Composable
fun DownloadsScreen(viewModel: AppViewModel, onBack: () -> Unit, onOpenBook: (BookEntity) -> Unit) {
    val books by viewModel.books.collectAsStateWithLifecycle()
    val tasks by viewModel.downloadTasks.collectAsStateWithLifecycle()
    val exportingBookId by viewModel.exportingBookId.collectAsStateWithLifecycle()
    var pendingExport by remember { mutableStateOf<BookEntity?>(null) }
    var removing by remember { mutableStateOf<BookEntity?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val book = pendingExport
        pendingExport = null
        if (uri != null && book != null) viewModel.exportDownloadedBook(book, uri)
    }
    val networkBooks = remember(books, tasks) {
        books.filter {
            BookSource.fromFormat(it.format) != null &&
                (tasks.containsKey(it.id) || viewModel.isBookRequested(it) || viewModel.isBookDownloaded(it))
        }
    }
    val completedTasks = tasks.values.count { it.status == DownloadStatus.COMPLETED }
    val downloadedIds = remember(networkBooks, completedTasks) {
        networkBooks.filter { viewModel.isBookDownloaded(it) }.map { it.id }.toSet()
    }
    val runningCount = tasks.values.count { it.status == DownloadStatus.DOWNLOADING }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(
            modifier = Modifier.align(Alignment.TopCenter).fillMaxHeight().widthIn(max = 760.dp).fillMaxWidth(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 0.dp, bottom = 32.dp)
        ) {
            item { DownloadsTopBar(runningCount, onBack) }
            item {
                Column(Modifier.padding(top = 10.dp, bottom = 16.dp)) {
                    Text("离线阅读", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 28.sp)
                    Text(
                        "下载网络书籍后可离线阅读，进度保存在本机",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }
            if (networkBooks.isEmpty()) {
                item { DownloadsEmpty() }
            } else {
                items(networkBooks, key = { it.id }) { book ->
                    DownloadRow(
                        book = book,
                        task = tasks[book.id],
                        downloaded = book.id in downloadedIds,
                        exporting = book.id == exportingBookId,
                        exportEnabled = exportingBookId == null,
                        onOpen = { onOpenBook(book) },
                        onStart = { viewModel.startDownload(book) },
                        onCancel = { viewModel.cancelDownload(book.id) },
                        onExport = {
                            pendingExport = book
                            exportLauncher.launch(exportFileName(book.title))
                        },
                        onRemoveDownload = { removing = book }
                    )
                }
            }
            item { Spacer(Modifier.navigationBarsPadding().height(24.dp)) }
        }
    }
    removing?.let { book ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("删除下载？") },
            text = {
                Text(
                    if (book.shelved) "将删除《${book.title}》已下载的章节，书籍仍保留在书架。"
                    else "将删除《${book.title}》已下载的章节，这本书也不在书架上，删除后阅读进度、书签和批注会一并清除。"
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.removeDownload(book); removing = null }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("取消") } }
        )
    }
}

@Composable
private fun DownloadsTopBar(runningCount: Int, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回") }
        Text("我的下载", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        if (runningCount > 0) {
            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                Text(
                    "$runningCount 本下载中",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun DownloadsEmpty() {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Outlined.FileDownload, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
            Text("还没有下载任务", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
            Text(
                "打开番茄或七猫小说，在阅读页菜单中点击「下载」即可离线阅读全本。",
                fontSize = 12.sp,
                lineHeight = 19.sp,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}

@Composable
private fun DownloadRow(
    book: BookEntity,
    task: DownloadTask?,
    downloaded: Boolean,
    exporting: Boolean,
    exportEnabled: Boolean,
    onOpen: () -> Unit,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    onExport: () -> Unit,
    onRemoveDownload: () -> Unit
) {
    val running = task?.status == DownloadStatus.DOWNLOADING
    val failed = task?.status == DownloadStatus.FAILED
    val total = task?.total ?: 0
    val done = task?.done ?: 0
    Surface(
        onClick = onOpen,
        enabled = downloaded,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            BookCover(book, Modifier.width(46.dp), corner = 6.dp, elevated = false)
            Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
                Text(book.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    book.author,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp)
                )
                Text(
                    when {
                        running -> if (total > 0) "正在下载 $done/$total 章" else "正在获取目录…"
                        downloaded -> "已下载完成，可离线阅读"
                        failed -> task?.message ?: "下载失败，可重试"
                        else -> "尚未下载"
                    },
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    color = if (failed && !downloaded) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 5.dp)
                )
                if (!book.shelved) {
                    Text(
                        "已移出书架，下载仍保留",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                if (running) {
                    LinearProgressIndicator(
                        progress = { if (total > 0) done.toFloat() / total else 0f },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(3.dp).clip(CircleShape),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }
            when {
                running -> TextButton(onClick = onCancel) { Text("取消") }
                downloaded -> TextButton(onClick = onExport, enabled = exportEnabled && !exporting) {
                    Text(if (exporting) "导出中" else "导出")
                }
                else -> TextButton(onClick = onStart) { Text(if (failed) "重试" else "下载") }
            }
            if (!running) {
                IconButton(onClick = onRemoveDownload, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Outlined.DeleteOutline,
                        "删除下载",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

private fun exportFileName(title: String): String {
    val name = title.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
        .trim()
        .trimEnd('.')
        .take(80)
        .ifBlank { "书籍" }
    return "$name.txt"
}
