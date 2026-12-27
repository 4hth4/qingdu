package com.qingdu.reader.ui.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qingdu.reader.core.data.AnnotationEntity
import com.qingdu.reader.core.data.BookmarkEntity
import com.qingdu.reader.ui.AppViewModel
import com.qingdu.reader.ui.components.EmptyState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun NotesScreen(viewModel: AppViewModel, onOpen: (String, Int, Int) -> Unit) {
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val annotations by viewModel.annotations.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 128.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(Modifier.padding(top = 12.dp)) {
                Text("阅读印记", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 32.sp)
                Text("那些触动你的文字，都有了归处", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NoteStat("书签", bookmarks.size.toString(), "标记待重读的页面", Modifier.weight(1f))
                NoteStat("批注", annotations.size.toString(), "记录阅读时的想法", Modifier.weight(1f))
            }
        }
        item {
            TabRow(selectedTabIndex = tab, containerColor = Color.Transparent, modifier = Modifier.padding(top = 10.dp)) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("全部批注") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("我的书签") })
            }
        }
        if (tab == 0) {
            items(annotations, key = { it.id }) { item ->
                AnnotationCard(item, { onOpen(item.bookId, item.chapterIndex, item.pageIndex) }, { viewModel.removeAnnotation(item.id) })
            }
            if (annotations.isEmpty()) item { EmptyState("还没有批注", "打开一本书，长按喜欢的段落\n即可划线或写下此刻的想法") }
        } else {
            items(bookmarks, key = { it.id }) { item ->
                BookmarkCard(item, { onOpen(item.bookId, item.chapterIndex, item.pageIndex) }, { viewModel.removeBookmark(item.id) })
            }
            if (bookmarks.isEmpty()) item { EmptyState("还没有书签", "阅读时轻点上方书签图标\n随时回到珍藏的那一页") }
        }
    }
}

@Composable
private fun NoteStat(label: String, count: String, description: String, modifier: Modifier) {
    Surface(modifier = modifier, shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(17.dp)) {
            Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(count, fontFamily = FontFamily.Serif, fontSize = 29.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
            Text(description, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AnnotationCard(item: AnnotationEntity, onClick: () -> Unit, onDelete: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(Color(item.color)))
                Text("《${item.bookTitle}》", fontWeight = FontWeight.SemiBold, fontSize = 12.sp, modifier = Modifier.weight(1f).padding(start = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) { Icon(Icons.Outlined.DeleteOutline, "删除批注", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            Spacer(Modifier.height(12.dp))
            Text(item.quote, fontFamily = FontFamily.Serif, fontSize = 15.sp, lineHeight = 24.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
            if (item.note.isNotBlank()) {
                Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                    Text(item.note, fontSize = 13.sp, lineHeight = 20.sp, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(12.dp))
                }
            }
            Text("${item.chapterTitle} · ${formatTime(item.createdAt)}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp))
        }
    }
}

@Composable
private fun BookmarkCard(item: BookmarkEntity, onClick: () -> Unit, onDelete: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.primaryContainer) {
        Row(Modifier.padding(17.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(42.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.BookmarkBorder, null, tint = MaterialTheme.colorScheme.onPrimary) }
            }
            Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
                Text(item.bookTitle, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(item.chapterTitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp), maxLines = 1)
                Text("第 ${item.pageIndex + 1} 页 · ${formatTime(item.createdAt)}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            }
            IconButton(onClick = onDelete) { Icon(Icons.Outlined.DeleteOutline, "删除书签") }
        }
    }
}

private fun formatTime(timestamp: Long): String = SimpleDateFormat("M月d日 HH:mm", Locale.getDefault()).format(Date(timestamp))
