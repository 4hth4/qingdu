package com.qingdu.reader.ui.profile

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qingdu.reader.core.data.DownloadStatus
import com.qingdu.reader.core.log.CrashLog
import com.qingdu.reader.core.log.CrashLogger
import com.qingdu.reader.core.model.AppThemeMode
import com.qingdu.reader.core.source.BookSource
import com.qingdu.reader.ui.AppViewModel
import com.qingdu.reader.ui.reader.ReaderSettingsContent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(viewModel: AppViewModel, onOpenDownloads: () -> Unit) {
    val books by viewModel.books.collectAsStateWithLifecycle()
    val shelfBooks by viewModel.shelfBooks.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val annotations by viewModel.annotations.collectAsStateWithLifecycle()
    val settings by viewModel.readerSettings.collectAsStateWithLifecycle()
    val theme by viewModel.appTheme.collectAsStateWithLifecycle()
    val downloadTasks by viewModel.downloadTasks.collectAsStateWithLifecycle()
    val networkBooks = remember(books) { books.filter { BookSource.fromFormat(it.format) != null } }
    val completedTasks = downloadTasks.values.count { it.status == DownloadStatus.COMPLETED }
    val downloadedIds = remember(networkBooks, completedTasks) {
        networkBooks.filter { viewModel.isBookDownloaded(it) }.map { it.id }.toSet()
    }
    val runningDownloads = downloadTasks.values.count { it.status == DownloadStatus.DOWNLOADING }
    var readingSettings by remember { mutableStateOf(false) }
    var themeDialog by remember { mutableStateOf(false) }
    var aboutDialog by remember { mutableStateOf(false) }
    var crashSheet by remember { mutableStateOf(false) }
    val crashLogs by viewModel.crashLogs.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var pendingExport by remember { mutableStateOf<(() -> Unit)?>(null) }
    val storagePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) pendingExport?.invoke() else viewModel.notify("未获得存储权限，无法写入系统下载目录", true)
        pendingExport = null
    }
    val crashLogHint = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
    ) {
        "需存储权限才能写入下载目录"
    } else {
        "自动写入 下载/${CrashLogger.DOWNLOAD_FOLDER}"
    }
    // Android 10 起写公共下载目录走 MediaStore，无需权限；更低版本需申请存储权限。
    val exportToDownloads: (() -> Unit) -> Unit = { action ->
        val needPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        if (needPermission) {
            pendingExport = action
            storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            action()
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 128.dp)) {
        Text("我的", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 32.sp, modifier = Modifier.padding(top = 12.dp))
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth().padding(top = 24.dp)) {
            Row(Modifier.padding(22.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(58.dp)) {
                    Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.AutoStories, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(28.dp)) }
                }
                Column(Modifier.weight(1f).padding(start = 16.dp)) {
                    Text("自在阅读者", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    Text("无需账号 · 不被打扰", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 5.dp))
                }
                Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)) {
                    Text("纯离线", fontSize = 10.sp, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                }
            }
        }
        Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 20.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                ProfileStat(shelfBooks.size.toString(), "藏书")
                ProfileStat(shelfBooks.count { it.finished }.toString(), "读完")
                ProfileStat((annotations.size + bookmarks.size).toString(), "印记")
                val seconds = shelfBooks.sumOf { it.readingSeconds }
                ProfileStat(if (seconds >= 3600) "${seconds / 3600}h" else "${seconds / 60}m", "阅读时长")
            }
        }
        Text("偏好设置", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 19.sp, modifier = Modifier.padding(top = 28.dp, bottom = 10.dp))
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
            Column {
                SettingsRow(Icons.Outlined.TextFields, "阅读偏好", "${settings.fontSize} sp · ${settings.pageMode.label}翻页 · ${settings.readingTheme.label}底色") { readingSettings = true }
                SettingsDivider()
                SettingsRow(Icons.Outlined.DarkMode, "外观模式", theme.label) { themeDialog = true }
            }
        }
        Text("数据与应用", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 19.sp, modifier = Modifier.padding(top = 26.dp, bottom = 10.dp))
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
            Column {
                SettingsRow(
                    Icons.Outlined.FileDownload,
                    "我的下载",
                    when {
                        networkBooks.isEmpty() -> "还没有可下载的网络书籍"
                        runningDownloads > 0 -> "$runningDownloads 本正在下载"
                        downloadedIds.isNotEmpty() -> "已下载 ${downloadedIds.size} 本"
                        else -> "共 ${networkBooks.size} 本网络书籍"
                    }
                ) { onOpenDownloads() }
                SettingsDivider()
                SettingsRow(
                    Icons.Outlined.BugReport,
                    "崩溃日志",
                    if (crashLogs.isEmpty()) "未捕获到崩溃 · $crashLogHint"
                    else "已记录 ${crashLogs.size} 条 · $crashLogHint"
                ) {
                    viewModel.refreshCrashLogs()
                    crashSheet = true
                }
                SettingsDivider()
                SettingsRow(Icons.Outlined.Info, "关于倾读", "版本 1.0.0") { aboutDialog = true }
            }
        }
        Text("读自己的书，留自己的时间。", textAlign = androidx.compose.ui.text.style.TextAlign.Center, fontFamily = FontFamily.Serif, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, modifier = Modifier.fillMaxWidth().padding(top = 28.dp))
    }

    if (readingSettings) {
        ModalBottomSheet(onDismissRequest = { readingSettings = false }) {
            ReaderSettingsContent(settings = settings, onChange = { new -> viewModel.updateReaderSettings { new } })
        }
    }
    if (crashSheet) {
        ModalBottomSheet(onDismissRequest = { crashSheet = false }) {
            CrashLogContent(
                logs = crashLogs,
                onExport = { log -> exportToDownloads { viewModel.exportCrashLog(log) } },
                onExportAll = { exportToDownloads { viewModel.exportAllCrashLogs() } },
                onClear = { viewModel.clearCrashLogs() }
            )
        }
    }
    if (themeDialog) {
        AlertDialog(
            onDismissRequest = { themeDialog = false }, title = { Text("外观模式") },
            text = {
                Column {
                    AppThemeMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .selectable(
                                    selected = theme == mode,
                                    role = Role.RadioButton,
                                    onClick = { viewModel.setTheme(mode) }
                                )
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = theme == mode, onClick = null)
                            Text(mode.label, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { themeDialog = false }) { Text("完成") } }
        )
    }
    if (aboutDialog) {
        AlertDialog(
            onDismissRequest = { aboutDialog = false }, title = { Text("倾读 1.0.0") },
            text = { Text("一款支持本地与在线阅读的原生 Android 应用。\n\n支持番茄小说、七猫小说、微信读书、TXT / EPUB、四种翻页方式、自定义排版、夜间模式、书签与批注。适配手机、折叠屏与平板。") },
            confirmButton = { TextButton(onClick = { aboutDialog = false }) { Text("关闭") } }
        )
    }
}

@Composable
private fun ProfileStat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 23.sp)
        Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun SettingsRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Surface(onClick = onClick, color = androidx.compose.ui.graphics.Color.Transparent) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
                Text(title, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 3.dp))
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(Modifier.padding(start = 50.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
}

@Composable
private fun CrashLogContent(
    logs: List<CrashLog>,
    onExport: (CrashLog) -> Unit,
    onExportAll: () -> Unit,
    onClear: () -> Unit
) {
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("崩溃日志", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                Text(
                    "崩溃产生时自动写入 下载/${CrashLogger.DOWNLOAD_FOLDER}，也可手动另存一份",
                    fontSize = 11.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            if (logs.isNotEmpty()) TextButton(onClick = onClear) { Text("清空", color = MaterialTheme.colorScheme.error) }
        }
        if (logs.isEmpty()) {
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth().padding(top = 18.dp)) {
                Text("暂时没有崩溃记录，说明一切正常。", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(18.dp))
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(logs, key = { it.file.name }) { log -> CrashLogRow(log) { onExport(log) } }
            }
            Button(onClick = onExportAll, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                Text("全部保存到下载目录")
            }
        }
    }
}

@Composable
private fun CrashLogRow(log: CrashLog, onExport: () -> Unit) {
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 15.dp, top = 12.dp, bottom = 12.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(log.timeLabel, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text(
                    log.reason, fontSize = 11.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp)
                )
                Text("${log.sizeLabel} · ${log.file.name}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            TextButton(onClick = onExport) { Text("保存") }
        }
    }
}


