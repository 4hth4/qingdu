package com.qingdu.reader.core.source.fanqie

import com.qingdu.reader.core.source.OnlineBook
import com.qingdu.reader.core.source.OnlineBookDetail
import com.qingdu.reader.core.source.OnlineChapter

data class FanqieBook(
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

data class FanqieSearchPage(
    val books: List<FanqieBook>,
    val passback: String,
    val hasMore: Boolean
)

data class FanqieBookDetail(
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

data class FanqieChapter(
    override val id: String,
    override val title: String
) : OnlineChapter

data class FanqieChapterContent(
    val id: String,
    val title: String,
    val text: String
)
