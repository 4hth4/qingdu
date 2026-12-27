package com.qingdu.reader.core.source.qimao

import com.qingdu.reader.core.source.OnlineBook
import com.qingdu.reader.core.source.OnlineBookDetail
import com.qingdu.reader.core.source.OnlineChapter

data class QimaoBook(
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

data class QimaoSearchPage(
    val books: List<QimaoBook>,
    val page: Int,
    val hasMore: Boolean
)

data class QimaoBookDetail(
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

data class QimaoChapter(
    override val id: String,
    override val title: String,
    val sort: Int = 0
) : OnlineChapter

data class QimaoChapterContent(
    val id: String,
    val title: String,
    val text: String
)
