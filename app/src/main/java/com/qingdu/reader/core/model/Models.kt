package com.qingdu.reader.core.model

import androidx.compose.ui.graphics.Color

enum class PageMode(val label: String) {
    SIMULATION("仿真"), COVER("覆盖"), SLIDE("滑动"), SCROLL("滚动")
}

enum class ReadingTheme(val label: String, val background: Color, val foreground: Color) {
    PAPER("纸张", Color(0xFFF5F0E6), Color(0xFF3B3731)),
    WHITE("纯净", Color(0xFFFAFAF8), Color(0xFF292B2A)),
    EYE("护眼", Color(0xFFE4EBDD), Color(0xFF354036)),
    DARK("夜间", Color(0xFF171A19), Color(0xFFB9BCB7))
}

enum class AppThemeMode(val label: String) { SYSTEM("跟随系统"), LIGHT("浅色"), DARK("深色") }

data class ReaderSettings(
    val fontSize: Int = ReaderTypography.DEFAULT_FONT_SIZE,
    val spacingMode: Int = ReaderTypography.DEFAULT_SPACING_MODE,
    val horizontalMargin: Int = 22,
    val serif: Boolean = false,
    val pageMode: PageMode = PageMode.SIMULATION,
    val readingTheme: ReadingTheme = ReadingTheme.PAPER,
    val brightness: Float = -1f,
    val keepScreenOn: Boolean = false
)

data class ChapterAnchor(val title: String, val anchor: String, val level: Int = 2)
data class Chapter(val title: String, val text: String, val id: String = "", val anchors: List<ChapterAnchor> = emptyList())
data class BookContent(val title: String, val chapters: List<Chapter>, val author: String = "")

data class ImportMessage(val text: String, val isError: Boolean = false)
