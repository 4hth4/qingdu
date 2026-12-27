package com.qingdu.reader.core.source.weread

import com.qingdu.reader.core.model.ChapterAnchor
import com.qingdu.reader.core.source.OnlineBook
import com.qingdu.reader.core.source.OnlineBookDetail
import com.qingdu.reader.core.source.OnlineChapter

data class WereadBook(
    override val id: String,
    override val title: String,
    override val author: String,
    override val status: String,
    override val category: String,
    override val wordCount: Long,
    override val chapterCount: Long,
    override val score: String,
    override val coverUrl: String = ""
) : OnlineBook

data class WereadSearchPage(
    val books: List<WereadBook>,
    val page: Int,
    val hasMore: Boolean,
    val totalCount: Int
)

data class WereadBookDetail(
    override val id: String,
    override val title: String,
    override val author: String,
    override val authorAvatar: String,
    override val status: String,
    override val category: String,
    override val tags: List<String>,
    override val wordCount: Long,
    override val chapterCount: Long,
    override val score: String,
    override val readerText: String,
    override val abstract: String,
    override val lastChapterTitle: String,
    override val lastChapterUpdateTime: Long,
    override val coverUrl: String
) : OnlineBookDetail

data class WereadChapter(
    override val id: String,
    override val title: String,
    val index: Int = 0,
    val wordCount: Long = 0,
    val paid: Boolean = false,
    override val anchors: List<ChapterAnchor> = emptyList()
) : OnlineChapter

data class WereadChapterContent(
    val id: String,
    val title: String,
    val text: String
)
