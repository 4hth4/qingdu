package com.qingdu.reader.core.model

import kotlin.math.abs

object ReaderTypography {
    val FONT_SIZES = intArrayOf(13, 15, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 32, 36, 40, 44)
    const val DEFAULT_FONT_SIZE = 24
    const val DEFAULT_SPACING_MODE = 1
    const val MIN_SPACING_MODE = 0
    const val MAX_SPACING_MODE = 2

    fun lineHeightDp(fontSize: Int, spacingMode: Int): Float = when (spacingMode.coerceIn(MIN_SPACING_MODE, MAX_SPACING_MODE)) {
        0 -> when {
            fontSize <= 16 -> 26f
            fontSize <= 19 -> 30f
            fontSize <= 23 -> 32f
            else -> 38f
        }
        2 -> when {
            fontSize <= 16 -> 32f
            fontSize <= 19 -> 36f
            fontSize <= 23 -> 40f
            else -> 46f
        }
        else -> when {
            fontSize <= 16 -> 28f
            fontSize <= 19 -> 32f
            fontSize <= 23 -> 36f
            else -> 42f
        }
    }

    fun blockGapDp(fontSize: Int, spacingMode: Int): Float = when (spacingMode.coerceIn(MIN_SPACING_MODE, MAX_SPACING_MODE)) {
        0 -> when {
            fontSize <= 16 -> 10f
            fontSize <= 19 -> 12f
            fontSize <= 23 -> 12f
            else -> 14f
        }
        2 -> when {
            fontSize <= 16 -> 16f
            fontSize <= 19 -> 18f
            fontSize <= 23 -> 20f
            else -> 22f
        }
        else -> when {
            fontSize <= 16 -> 12f
            fontSize <= 19 -> 14f
            fontSize <= 23 -> 16f
            else -> 18f
        }
    }

    fun titleFontSize(fontSize: Int): Int = fontSize + when {
        fontSize < 20 -> 4
        fontSize < 25 -> 3
        fontSize < 31 -> 2
        else -> 1
    }

    fun nearestFontSize(value: Int): Int = FONT_SIZES.minByOrNull { abs(it - value) } ?: DEFAULT_FONT_SIZE
}
