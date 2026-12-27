package com.qingdu.reader.core.source

enum class BookSource(val format: String, val prefix: String, val label: String) {
    FANQIE("FANQIE", "fanqie_", "番茄小说"),
    QIMAO("QIMAO", "qimao_", "七猫小说"),
    WEREAD("WEREAD", "weread_", "微信读书"),
    QQREAD("QQREAD", "qqread_", "QQ阅读");

    fun bookId(sourceId: String): String = prefix + sourceId

    fun sourceId(bookId: String): String = bookId.removePrefix(prefix)

    companion object {
        fun fromFormat(format: String): BookSource? = entries.firstOrNull { it.format.equals(format, true) }

        fun fromBookId(bookId: String): BookSource? = entries.firstOrNull { bookId.startsWith(it.prefix) }
    }
}
