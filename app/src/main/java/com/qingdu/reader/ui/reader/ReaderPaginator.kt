package com.qingdu.reader.ui.reader

import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingdu.reader.core.model.Chapter
import com.qingdu.reader.core.model.ChapterAnchor
import com.qingdu.reader.core.model.ChapterMarks
import com.qingdu.reader.core.model.ReaderSettings
import com.qingdu.reader.core.model.ReaderTypography
import kotlin.math.min
import kotlin.math.roundToInt

enum class ReaderBlockKind { TITLE, TEXT, AUTHOR_NOTE, IMAGE }

data class ReaderBlock(
    val text: String,
    val kind: ReaderBlockKind = ReaderBlockKind.TEXT,
    val mediaWidth: Int = 0,
    val mediaHeight: Int = 0
)

/**
 * 一页的排版结果。[blocks] 是按显示顺序排列的段落片段：
 * 一篇正文的段落被完整保留，段落跨页时会在页尾与下一页页首各留一个片段。
 */
data class ReaderPage(val index: Int, val blocks: List<ReaderBlock>) {
    val text: String get() = blocks.filter { it.kind != ReaderBlockKind.IMAGE }.joinToString("\n") { it.text }
}

object ReaderPaginator {
    const val AUTHOR_NOTE_LABEL = ChapterMarks.AUTHOR_NOTE_LABEL

    private const val PARAGRAPH_INDENT = "\u3000\u3000"

    private const val IMAGE_WIDTH_RATIO = 0.66f
    private const val IMAGE_MAX_PAGE_RATIO = 0.55f

    const val NOTE_FONT_DELTA = -2

    fun paginate(chapter: Chapter, width: Int, height: Int, density: Density, textMeasurer: TextMeasurer, settings: ReaderSettings): List<ReaderPage> {
        if (width <= 0 || height <= 0 || chapter.text.isBlank()) return emptyList()
        val pages = mutableListOf<ReaderPage>()
        var blocks = mutableListOf<ReaderBlock>()
        var usedHeight = 0f

        fun flush() {
            if (blocks.isNotEmpty()) {
                pages += ReaderPage(pages.size, blocks)
                blocks = mutableListOf()
                usedHeight = 0f
            }
        }

        fun spacing(): Float {
            if (blocks.isEmpty()) return 0f
            return with(density) { ReaderTypography.blockGapDp(settings.fontSize, settings.spacingMode).dp.toPx() }
        }

        fun measure(text: String, kind: ReaderBlockKind): TextLayoutResult = textMeasurer.measure(
            text = text,
            style = textStyle(kind, settings),
            constraints = Constraints(maxWidth = width)
        )

        fun place(block: ReaderBlock) {
            var remaining = block.text
            while (remaining.isNotEmpty()) {
                val layout = measure(remaining, block.kind)
                val spacing = spacing()
                val available = height - usedHeight - spacing
                var maxLines = fittingLines(layout, available)
                if (maxLines <= 0) {
                    if (blocks.isNotEmpty()) {
                        flush()
                        continue
                    }
                    maxLines = 1
                }
                val endLine = min(layout.lineCount, maxLines)
                val end = if (endLine == layout.lineCount) remaining.length else layout.getLineStart(endLine)
                val text = remaining.substring(0, end).trimEnd('\n')
                if (text.isNotBlank()) {
                    val textHeight = if (text.length == remaining.length) layout.size.height.toFloat() else measure(text, block.kind).size.height.toFloat()
                    blocks += ReaderBlock(text, block.kind)
                    usedHeight += spacing + textHeight
                }
                remaining = remaining.substring(end)
            }
        }

        fun placeImage(block: ReaderBlock) {
            val boxHeightPx = imageHeightPx(width, height, block.mediaWidth, block.mediaHeight)
            var spacing = spacing()
            if (blocks.isNotEmpty() && height - usedHeight - spacing < boxHeightPx) {
                flush()
                spacing = 0f
            }
            blocks += block
            usedHeight += spacing + boxHeightPx
        }

        chapterBlocks(chapter).forEach { block ->
            when (block.kind) {
                ReaderBlockKind.IMAGE -> placeImage(block)
                else -> place(block)
            }
        }
        flush()
        return pages
    }

    fun imageHeightPx(width: Int, height: Int, mediaWidth: Int = 0, mediaHeight: Int = 0): Float {
        val ratio = if (mediaWidth > 0 && mediaHeight > 0) mediaHeight.toFloat() / mediaWidth else IMAGE_WIDTH_RATIO
        return min(width * ratio, height * IMAGE_MAX_PAGE_RATIO).coerceAtLeast(1f)
    }

    fun chapterBlocks(chapter: Chapter): List<ReaderBlock> {
        val title = chapter.title.trim()
        val body = paragraphs(chapter.text)
        if (title.isEmpty()) return body
        val first = body.firstOrNull()
        val duplicated = first != null && first.kind == ReaderBlockKind.TEXT && compact(first.text) == compact(title)
        val rest = if (duplicated) body.drop(1) else body
        return ArrayList<ReaderBlock>(rest.size + 1).apply {
            add(ReaderBlock(title, ReaderBlockKind.TITLE))
            addAll(rest)
        }
    }

    /** 小节与正文共用章节 ID，通过完整标题段落定位，避免命中正文中的同名引用。 */
    fun pageForAnchor(chapter: Chapter, anchor: ChapterAnchor, pages: List<ReaderPage>): Int? {
        val blocks = chapterBlocks(chapter)
        val blockIndex = anchorBlockIndex(blocks, anchor)
        if (blockIndex < 0) return null
        val offset = blocks.take(blockIndex).filter { it.kind != ReaderBlockKind.IMAGE }.sumOf { compact(it.text).length }
        var pageEnd = 0
        pages.forEachIndexed { index, page ->
            pageEnd += compact(page.text).length
            if (offset < pageEnd) return index
        }
        return null
    }

    fun scrollOffsetForAnchor(
        chapter: Chapter, anchor: ChapterAnchor, width: Int, height: Int,
        density: Density, textMeasurer: TextMeasurer, settings: ReaderSettings
    ): Int? {
        val blocks = chapterBlocks(chapter)
        val blockIndex = anchorBlockIndex(blocks, anchor)
        if (blockIndex < 0) return null
        val gap = with(density) { ReaderTypography.blockGapDp(settings.fontSize, settings.spacingMode).dp.toPx() }
        var offset = 0f
        blocks.forEachIndexed { index, block ->
            if (index > 0) offset += gap
            if (index == blockIndex) return offset.roundToInt()
            offset += if (block.kind == ReaderBlockKind.IMAGE) {
                imageHeightPx(width, height, block.mediaWidth, block.mediaHeight)
            } else {
                textMeasurer.measure(block.text, style = textStyle(block.kind, settings), constraints = Constraints(maxWidth = width)).size.height
                    .toFloat()
            }
        }
        return null
    }

    private fun anchorBlockIndex(blocks: List<ReaderBlock>, anchor: ChapterAnchor): Int {
        val title = compact(anchor.title)
        return blocks.indexOfFirst { it.kind != ReaderBlockKind.IMAGE && compact(it.text) == title }
    }

    /** 按自然段拆分正文，每段首行缩进两字，空行不再参与排版。 */
    fun paragraphs(raw: String): List<ReaderBlock> {
        val result = ArrayList<ReaderBlock>(raw.length / 80 + 1)
        raw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            when {
                trimmed.isEmpty() -> Unit
                trimmed.startsWith(ChapterMarks.IMAGE) -> {
                    val payload = trimmed.removePrefix(ChapterMarks.IMAGE)
                    val fields = payload.split(ChapterMarks.FIELD_SEP)
                    val url = if (fields.size >= 3) fields[2].trim() else payload.trim()
                    if (url.isNotEmpty()) {
                        val width = fields.getOrNull(0)?.toIntOrNull() ?: 0
                        val height = fields.getOrNull(1)?.toIntOrNull() ?: 0
                        result += ReaderBlock(url, ReaderBlockKind.IMAGE, width, height)
                    }
                }
                trimmed == AUTHOR_NOTE_LABEL -> result += ReaderBlock(trimmed, ReaderBlockKind.AUTHOR_NOTE)
                else -> result += ReaderBlock(PARAGRAPH_INDENT + trimmed, ReaderBlockKind.TEXT)
            }
        }
        return result
    }

    private fun compact(value: String): String = value.filterNot { it.isWhitespace() }

    fun textStyle(kind: ReaderBlockKind, settings: ReaderSettings): TextStyle {
        val fontSize = when (kind) {
            ReaderBlockKind.TITLE -> ReaderTypography.titleFontSize(settings.fontSize)
            ReaderBlockKind.AUTHOR_NOTE -> (settings.fontSize + NOTE_FONT_DELTA).coerceAtLeast(10)
            ReaderBlockKind.TEXT, ReaderBlockKind.IMAGE -> settings.fontSize
        }.toFloat()
        return TextStyle(
            fontSize = fontSize.sp,
            lineHeight = ReaderTypography.lineHeightDp(settings.fontSize, settings.spacingMode).sp,
            fontFamily = if (settings.serif) FontFamily.Serif else FontFamily.SansSerif,
            fontWeight = if (kind == ReaderBlockKind.TITLE) FontWeight.Bold else FontWeight.Normal,
            textAlign = TextAlign.Justify
        )
    }

    private fun fittingLines(layout: TextLayoutResult, available: Float): Int {
        var low = 0
        var high = layout.lineCount
        while (low < high) {
            val candidate = (low + high + 1) / 2
            val candidateHeight = layout.getLineBottom(candidate - 1) - layout.getLineTop(0)
            if (candidateHeight <= available) low = candidate else high = candidate - 1
        }
        return low
    }
}
