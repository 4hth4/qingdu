package com.qingdu.reader.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingdu.reader.core.data.AnnotationEntity
import com.qingdu.reader.core.data.BookmarkEntity
import com.qingdu.reader.core.model.ChapterAnchor
import com.qingdu.reader.core.model.ReaderSettings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReaderSheets(
    sheet: ReaderSheet,
    ui: ReaderUiState,
    onDismiss: () -> Unit,
    onChapter: (Int, ChapterAnchor?) -> Unit,
    onJump: (Int, Int) -> Unit,
    onSettings: ((ReaderSettings) -> ReaderSettings) -> Unit,
    onDeleteBookmark: (String) -> Unit,
    onDeleteAnnotation: (String) -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        when (sheet) {
            ReaderSheet.SETTINGS -> ReaderSettingsContent(ui.settings, { new -> onSettings { new } })
            ReaderSheet.CHAPTERS -> ChapterList(ui, onChapter)
            ReaderSheet.NOTES -> ReaderNotes(ui, onJump, onDeleteBookmark, onDeleteAnnotation)
        }
    }
}

@Composable
private fun ChapterList(ui: ReaderUiState, onChapter: (Int, ChapterAnchor?) -> Unit) {
    val chapters = ui.content?.chapters.orEmpty()
    val entries = remember(chapters) {
        buildList {
            chapters.forEachIndexed { index, chapter ->
                add(ChapterListEntry(index, null))
                chapter.anchors.forEach { add(ChapterListEntry(index, it)) }
            }
        }
    }
    val selectedIndex = entries.indexOfFirst { it.chapterIndex == ui.chapterIndex }.coerceAtLeast(0)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (selectedIndex - 3).coerceAtLeast(0))
    val sectionCount = entries.size - chapters.size
    Column(Modifier.padding(horizontal = 20.dp)) {
        Text("目录", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 24.sp)
        Text("共 ${chapters.size} 章" + if (sectionCount > 0) " · $sectionCount 小节" else "", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))
        LazyColumn(state = listState, modifier = Modifier.heightIn(max = 560.dp)) {
            items(entries.size) { index ->
                val entry = entries[index]
                val chapter = chapters[entry.chapterIndex]
                val selected = entry.chapterIndex == ui.chapterIndex && entry.anchor == null
                Surface(
                    onClick = { onChapter(entry.chapterIndex, entry.anchor) },
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        entry.anchor?.title ?: chapterDisplayTitle(chapter.title),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.fillMaxWidth().padding(
                            start = (14 + ((entry.anchor?.level ?: 1) - 1).coerceIn(0, 4) * 18).dp,
                            end = 14.dp, top = 15.dp, bottom = 15.dp
                        )
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

private data class ChapterListEntry(val chapterIndex: Int, val anchor: ChapterAnchor?)

private val CHAPTER_ORDINAL_PREFIX = Regex("^第\\s*[0-9０-９零〇一二三四五六七八九十百千万两]{1,12}\\s*[章节回部集篇]\\s*[、,，:：.．·\\-—]?[\\s　]*")

private fun chapterDisplayTitle(title: String): String {
    val trimmed = title.trim()
    val match = CHAPTER_ORDINAL_PREFIX.find(trimmed) ?: return trimmed
    return trimmed.substring(match.range.last + 1).trim().ifBlank { trimmed }
}

@Composable
private fun ReaderNotes(ui: ReaderUiState, onJump: (Int, Int) -> Unit, onDeleteBookmark: (String) -> Unit, onDeleteAnnotation: (String) -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    Column(Modifier.padding(horizontal = 20.dp)) {
        Text("阅读印记", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 24.sp)
        TabRow(selectedTabIndex = tab, containerColor = Color.Transparent, modifier = Modifier.padding(top = 10.dp)) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("书签 ${ui.bookmarks.size}") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("批注 ${ui.annotations.size}") })
        }
        LazyColumn(Modifier.heightIn(min = 180.dp, max = 500.dp).padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (tab == 0) {
                items(ui.bookmarks, key = { it.id }) { bookmark -> ReaderBookmarkRow(bookmark, { onJump(bookmark.chapterIndex, bookmark.pageIndex) }, { onDeleteBookmark(bookmark.id) }) }
                if (ui.bookmarks.isEmpty()) item { SheetEmpty("还没有书签", "阅读时轻点书签图标，就能留住这一页") }
            } else {
                items(ui.annotations, key = { it.id }) { annotation -> ReaderAnnotationRow(annotation, { onJump(annotation.chapterIndex, annotation.pageIndex) }, { onDeleteAnnotation(annotation.id) }) }
                if (ui.annotations.isEmpty()) item { SheetEmpty("还没有批注", "长按正文段落，即可划线或写下想法") }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ReaderBookmarkRow(bookmark: BookmarkEntity, onClick: () -> Unit, onDelete: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primaryContainer) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.BookmarkBorder, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(bookmark.chapterTitle, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("第 ${bookmark.pageIndex + 1} 页 · ${bookmark.excerpt}", maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onDelete) { Icon(Icons.Outlined.DeleteOutline, "删除书签") }
        }
    }
}

@Composable
private fun ReaderAnnotationRow(annotation: AnnotationEntity, onClick: () -> Unit, onDelete: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(Color(annotation.color)))
                Text(annotation.chapterTitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f).padding(start = 7.dp), maxLines = 1)
                IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) { Icon(Icons.Outlined.DeleteOutline, "删除批注", Modifier.size(18.dp)) }
            }
            Text(annotation.quote, maxLines = 3, overflow = TextOverflow.Ellipsis, fontFamily = FontFamily.Serif, lineHeight = 21.sp, fontSize = 14.sp)
            if (annotation.note.isNotBlank()) Text(annotation.note, color = MaterialTheme.colorScheme.primary, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
private fun SheetEmpty(title: String, description: String) {
    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, fontWeight = FontWeight.SemiBold)
        Text(description, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AnnotationEditor(quote: String, onDismiss: () -> Unit, onSave: (String, Int) -> Unit) {
    var note by remember { mutableStateOf("") }
    val colors = remember { listOf(Color(0xFFE7C75F), Color(0xFFA8C9A1), Color(0xFFE4A48C), Color(0xFFAEBEDD)) }
    var selected by remember { mutableIntStateOf(0) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 24.dp)) {
            Text("留下这一刻的想法", fontFamily = FontFamily.Serif, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth().padding(top = 18.dp)) {
                Text(quote, maxLines = 4, overflow = TextOverflow.Ellipsis, fontFamily = FontFamily.Serif, lineHeight = 22.sp, modifier = Modifier.padding(15.dp))
            }
            Row(Modifier.padding(vertical = 18.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                colors.forEachIndexed { index, color ->
                    Box(
                        Modifier.size(if (selected == index) 34.dp else 28.dp).clip(CircleShape).background(color)
                            .clickable { selected = index }.then(if (selected == index) Modifier.background(Color.Transparent) else Modifier),
                        contentAlignment = Alignment.Center
                    ) { if (selected == index) Text("✓", color = Color.White, fontWeight = FontWeight.Bold) }
                }
            }
            OutlinedTextField(
                value = note, onValueChange = { note = it }, modifier = Modifier.fillMaxWidth(),
                minLines = 3, maxLines = 5, placeholder = { Text("写下批注（也可只保留划线）") }, shape = RoundedCornerShape(14.dp)
            )
            Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("取消") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = { onSave(note, colors[selected].toArgb()) }, shape = RoundedCornerShape(12.dp)) { Text("保存批注") }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
