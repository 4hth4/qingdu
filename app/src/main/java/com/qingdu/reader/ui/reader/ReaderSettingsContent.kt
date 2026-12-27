package com.qingdu.reader.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingdu.reader.core.model.PageMode
import com.qingdu.reader.core.model.ReaderSettings
import com.qingdu.reader.core.model.ReaderTypography
import com.qingdu.reader.core.model.ReadingTheme
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun ReaderSettingsContent(settings: ReaderSettings, onChange: (ReaderSettings) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp)) {
        Text("阅读偏好", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 24.sp)
        Text("每一处细节，都按你的习惯来", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp, bottom = 22.dp))
        SettingLabel("页面底色")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            ReadingTheme.entries.forEach { theme ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onChange(settings.copy(readingTheme = theme)) }) {
                    Box(
                        Modifier.size(52.dp).clip(CircleShape).background(theme.background)
                            .border(if (settings.readingTheme == theme) 2.dp else 1.dp, if (settings.readingTheme == theme) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("文", color = theme.foreground, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
                        if (settings.readingTheme == theme) Icon(Icons.Outlined.Check, null, tint = theme.foreground, modifier = Modifier.align(Alignment.BottomEnd).size(16.dp))
                    }
                    Text(theme.label, fontSize = 11.sp, modifier = Modifier.padding(top = 7.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 20.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
        val sizes = ReaderTypography.FONT_SIZES
        val sizeIndex = sizes.indices.minByOrNull { abs(sizes[it] - settings.fontSize) } ?: 0
        SettingLabel("字号 · ${sizes[sizeIndex]}")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("A", fontSize = 14.sp)
            Slider(
                value = sizeIndex.toFloat(),
                onValueChange = { onChange(settings.copy(fontSize = sizes[it.roundToInt().coerceIn(0, sizes.lastIndex)])) },
                valueRange = 0f..sizes.lastIndex.toFloat(),
                steps = sizes.size - 2,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp)
            )
            Text("A", fontSize = 23.sp, fontFamily = FontFamily.Serif)
        }
        SettingLabel("行距")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0 to "紧凑", 1 to "标准", 2 to "宽松").forEach { (mode, label) ->
                FilterChip(selected = settings.spacingMode == mode, onClick = { onChange(settings.copy(spacingMode = mode)) }, label = { Text(label) })
            }
        }
        Spacer(Modifier.height(18.dp))
        SettingLabel("正文字体")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = settings.serif, onClick = { onChange(settings.copy(serif = true)) }, label = { Text("系统宋体", fontFamily = FontFamily.Serif) })
            FilterChip(selected = !settings.serif, onClick = { onChange(settings.copy(serif = false)) }, label = { Text("系统黑体", fontFamily = FontFamily.SansSerif) })
        }
        Spacer(Modifier.height(18.dp))
        SettingLabel("页边距 · ${settings.horizontalMargin} dp")
        Slider(value = settings.horizontalMargin.toFloat(), onValueChange = { onChange(settings.copy(horizontalMargin = it.toInt().coerceIn(12, 36))) }, valueRange = 12f..36f)
        SettingLabel("翻页方式")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PageMode.entries.forEach { mode ->
                FilterChip(selected = settings.pageMode == mode, onClick = { onChange(settings.copy(pageMode = mode)) }, label = { Text(mode.label, fontSize = 12.sp) }, modifier = Modifier.weight(1f))
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 20.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text("跟随系统亮度", fontWeight = FontWeight.Medium); Text("关闭后可单独调整阅读亮度", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Switch(checked = settings.brightness < 0, onCheckedChange = { onChange(settings.copy(brightness = if (it) -1f else 0.6f)) })
        }
        if (settings.brightness >= 0) Slider(value = settings.brightness, onValueChange = { onChange(settings.copy(brightness = it.coerceIn(0.03f, 1f))) }, valueRange = 0.03f..1f)
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text("阅读时保持屏幕常亮", fontWeight = FontWeight.Medium); Text("离开阅读页后自动恢复", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Switch(checked = settings.keepScreenOn, onCheckedChange = { onChange(settings.copy(keepScreenOn = it)) })
        }
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun SettingLabel(text: String) {
    Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 10.dp))
}
