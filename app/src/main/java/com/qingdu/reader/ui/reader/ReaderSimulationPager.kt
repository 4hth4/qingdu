package com.qingdu.reader.ui.reader

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.PI
import kotlin.math.sin

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ReaderSimulationPager(
    state: PagerState,
    paperColor: Color,
    modifier: Modifier = Modifier,
    userScrollEnabled: Boolean = true,
    pageContent: @Composable (Int) -> Unit
) {
    HorizontalPager(
        state = state,
        modifier = modifier.clipToBounds(),
        userScrollEnabled = userScrollEnabled,
        pageSpacing = 0.dp
    ) { pageIndex ->
        val pageOffset = ((state.currentPage - pageIndex) + state.currentPageOffsetFraction).coerceIn(-1f, 1f)
        val stacked = pageOffset > -1f && pageOffset < 1f
        Box(
            Modifier
                .fillMaxSize()
                .zIndex(if (pageOffset > 0f && pageOffset < 1f) 1f else 0f)
                .graphicsLayer {
                    translationX = if (stacked) pageOffset * size.width else 0f
                }
                .simulationCurl(pageOffset, paperColor)
        ) {
            pageContent(pageIndex)
        }
    }
}

private fun Modifier.simulationCurl(pageOffset: Float, paperColor: Color): Modifier = drawWithContent {
    val progress = pageOffset.coerceIn(0f, 1f)
    if (progress <= 0.0001f || progress >= 0.9999f || size.width <= 0f || size.height <= 0f) {
        drawContent()
        return@drawWithContent
    }

    val width = size.width
    val height = size.height
    val wave = sin(progress * PI).toFloat()
    val curlX = width * (1f - progress)
    val bend = width * 0.16f * wave
    val topX = (curlX + bend * 0.35f).coerceIn(0f, width)
    val bottomX = (curlX - bend * 0.22f).coerceIn(0f, width)
    val firstControlX = curlX - bend * 0.85f
    val secondControlX = curlX + bend * 0.7f
    val frontPath = Path().apply {
        moveTo(0f, 0f)
        lineTo(topX, 0f)
        cubicTo(firstControlX, height * 0.28f, secondControlX, height * 0.68f, bottomX, height)
        lineTo(0f, height)
        close()
    }

    clipPath(frontPath) {
        this@drawWithContent.drawContent()
        val shadeWidth = width * 0.2f * wave
        if (shadeWidth > 0f) {
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.2f * wave)),
                    startX = (curlX - shadeWidth).coerceAtLeast(0f),
                    endX = curlX.coerceAtLeast(1f)
                )
            )
        }
    }

    val foldWidth = width * (0.025f + 0.14f * wave) * (1f - progress * 0.45f)
    val backTopX = (topX + foldWidth * 0.55f).coerceIn(0f, width)
    val backBottomX = (bottomX + foldWidth).coerceIn(0f, width)
    val backPath = Path().apply {
        moveTo(topX, 0f)
        cubicTo(firstControlX, height * 0.28f, secondControlX, height * 0.68f, bottomX, height)
        lineTo(backBottomX, height)
        cubicTo(
            secondControlX + foldWidth * 0.8f,
            height * 0.68f,
            firstControlX + foldWidth * 0.45f,
            height * 0.28f,
            backTopX,
            0f
        )
        close()
    }
    val foldAlpha = (wave * 1.8f).coerceIn(0f, 1f)
    val shadowStart = (curlX + foldWidth * 0.4f).coerceIn(0f, width)
    val shadowWidth = width * 0.16f * wave
    val shadowEnd = (shadowStart + shadowWidth).coerceAtMost(width)
    if (shadowEnd > shadowStart) {
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(Color.Black.copy(alpha = 0.24f * foldAlpha), Color.Transparent),
                startX = shadowStart,
                endX = shadowEnd
            ),
            topLeft = Offset(shadowStart, 0f),
            size = Size(shadowEnd - shadowStart, height)
        )
    }
    drawPath(backPath, paperColor.copy(alpha = paperColor.alpha * foldAlpha))
    drawPath(
        path = backPath,
        brush = Brush.horizontalGradient(
            colors = listOf(
                Color.Black.copy(alpha = 0.34f * foldAlpha),
                Color.White.copy(alpha = 0.26f * foldAlpha),
                paperColor.copy(alpha = 0.1f * foldAlpha),
                Color.Black.copy(alpha = 0.16f * foldAlpha)
            ),
            startX = (curlX - bend * 0.2f).coerceAtLeast(0f),
            endX = (curlX + foldWidth + bend * 0.2f).coerceAtMost(width).coerceAtLeast(curlX + 1f)
        )
    )
}
