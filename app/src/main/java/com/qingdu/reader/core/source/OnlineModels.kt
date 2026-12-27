package com.qingdu.reader.core.source

import com.qingdu.reader.core.model.ChapterAnchor
import java.io.IOException

class ChapterContentEmptyException(message: String) : IOException(message)

interface OnlineBook {
    val id: String
    val title: String
    val author: String
    val status: String
    val category: String
    val wordCount: Long
    val chapterCount: Long
    val score: String
    val coverUrl: String
}

interface OnlineBookDetail {
    val id: String
    val title: String
    val author: String
    val authorAvatar: String
    val status: String
    val category: String
    val tags: List<String>
    val wordCount: Long
    val chapterCount: Long
    val score: String
    val readerText: String
    val abstract: String
    val lastChapterTitle: String
    val lastChapterUpdateTime: Long
    val coverUrl: String
}

interface OnlineChapter {
    val id: String
    val title: String
    val anchors: List<ChapterAnchor> get() = emptyList()
}
