package com.qingdu.reader.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingdu.reader.core.data.BookEntity
import com.qingdu.reader.core.data.RemoteCoverLoader
import com.qingdu.reader.ui.theme.Coral
import com.qingdu.reader.ui.theme.Forest

private val coverPalettes = listOf(
    listOf(Color(0xFFCAD6C3), Color(0xFF789381)),
    listOf(Color(0xFFE5C4A8), Color(0xFFB97658)),
    listOf(Color(0xFFCAD4DF), Color(0xFF667D98)),
    listOf(Color(0xFFE3D6B8), Color(0xFF9D8858)),
    listOf(Color(0xFFD7C8D9), Color(0xFF8A708F)),
    listOf(Color(0xFFCBD5D0), Color(0xFF486B65))
)

@Composable
fun LogoMark(modifier: Modifier = Modifier, color: Color = Forest) {
    Canvas(modifier.size(34.dp)) {
        val unit = size.minDimension / 34f
        drawLine(color, Offset(5f * unit, 8f * unit), Offset(15.5f * unit, 10.5f * unit), 3.2f * unit, StrokeCap.Round)
        drawLine(color, Offset(15.5f * unit, 10.5f * unit), Offset(15.5f * unit, 28f * unit), 3.2f * unit, StrokeCap.Round)
        drawLine(color, Offset(29f * unit, 8f * unit), Offset(18.5f * unit, 10.5f * unit), 3.2f * unit, StrokeCap.Round)
        drawLine(color, Offset(18.5f * unit, 10.5f * unit), Offset(18.5f * unit, 28f * unit), 3.2f * unit, StrokeCap.Round)
        drawLine(color, Offset(5f * unit, 8f * unit), Offset(5f * unit, 25f * unit), 3.2f * unit, StrokeCap.Round)
        drawLine(color, Offset(29f * unit, 8f * unit), Offset(29f * unit, 25f * unit), 3.2f * unit, StrokeCap.Round)
        drawLine(Coral, Offset(25f * unit, 4f * unit), Offset(28f * unit, 1.5f * unit), 2.4f * unit, StrokeCap.Round)
    }
}

@Composable
fun QingLogo(modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        LogoMark(color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(8.dp))
        Text("倾读", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = MaterialTheme.colorScheme.onBackground)
    }
}

@Composable
fun BookCover(book: BookEntity, modifier: Modifier = Modifier, corner: Dp = 12.dp, elevated: Boolean = true) {
    val palette = coverPalettes[book.coverStyle.mod(coverPalettes.size)]
    val coverUrl = book.coverUrl?.takeIf { it.isNotBlank() }
    val bitmap by produceState<Bitmap?>(initialValue = coverUrl?.let(RemoteCoverLoader::cached), coverUrl) {
        if (value == null && coverUrl != null) value = RemoteCoverLoader.load(coverUrl)
    }
    var coverModifier = modifier.aspectRatio(0.70f)
    if (elevated) coverModifier = coverModifier.shadow(10.dp, RoundedCornerShape(corner), ambientColor = Color(0x33000000))
    Box(
        coverModifier.clip(RoundedCornerShape(corner)).background(Brush.linearGradient(listOf(palette[0], palette[1]), start = Offset.Zero, end = Offset.Infinite))
    ) {
        GeneratedBookCover(book)
        bitmap?.let { cover ->
            Image(
                bitmap = cover.asImageBitmap(),
                contentDescription = "《${book.title}》封面",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
    }
}

@Composable
private fun GeneratedBookCover(book: BookEntity) {
    val displayTitle = book.title.trim().ifBlank { "未命名" }
    val titleSize = when {
        displayTitle.length <= 5 -> 21.sp
        displayTitle.length <= 9 -> 18.sp
        else -> 15.sp
    }
    Canvas(Modifier.fillMaxSize()) {
        drawCircle(Color.White.copy(alpha = 0.12f), radius = size.width * 0.55f, center = Offset(size.width * 1.05f, size.height * 0.08f))
        drawCircle(Color.White.copy(alpha = 0.10f), radius = size.width * 0.32f, center = Offset(size.width * 0.02f, size.height * 0.94f), style = Stroke(1.2f))
        drawLine(Color.White.copy(alpha = 0.28f), Offset(size.width * 0.12f, size.height * 0.12f), Offset(size.width * 0.33f, size.height * 0.12f), 1.5f)
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 13.dp, vertical = 14.dp)) {
        Text("QINGDU · READING", fontSize = 6.5.sp, letterSpacing = 1.1.sp, color = Color.White.copy(alpha = 0.82f), maxLines = 1)
        Spacer(Modifier.weight(0.45f))
        Text(displayTitle, color = Color.White, fontSize = titleSize, lineHeight = titleSize * 1.35, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, maxLines = 4, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(8.dp))
        Box(Modifier.width(18.dp).height(2.dp).background(Color.White.copy(alpha = 0.65f)))
        Spacer(Modifier.weight(0.35f))
        Text(book.author, color = Color.White.copy(alpha = 0.88f), fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Box(Modifier.fillMaxHeight().width(3.dp).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.13f), Color.White.copy(alpha = 0.12f), Color.Black.copy(alpha = 0.12f)))))
}

@Composable
fun SectionTitle(title: String, subtitle: String? = null, action: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, color = MaterialTheme.colorScheme.onBackground)
            subtitle?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 3.dp)) }
        }
        action?.invoke()
    }
}

@Composable
fun ReadingProgressRing(progress: Float, modifier: Modifier = Modifier, color: Color = Forest, track: Color = Color.White.copy(alpha = 0.18f)) {
    val animated by animateFloatAsState(targetValue = progress.coerceIn(0f, 1f), label = "reading_progress")
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            drawArc(track, -90f, 360f, false, style = Stroke(size.minDimension * 0.07f, cap = StrokeCap.Round))
            drawArc(color, -90f, 360f * animated, false, style = Stroke(size.minDimension * 0.07f, cap = StrokeCap.Round))
        }
        Text("${(progress * 100).toInt()}%", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = color)
    }
}

@Composable
fun EmptyState(title: String, description: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(76.dp)) {
            Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.AutoStories, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp)) }
        }
        Spacer(Modifier.height(18.dp))
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(7.dp))
        Text(description, fontSize = 13.sp, lineHeight = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun LoadingInline(modifier: Modifier = Modifier) {
    CircularProgressIndicator(modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
}

@Composable
fun TonalIconButton(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(onClick = onClick, modifier = modifier.size(42.dp), shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainer) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}
