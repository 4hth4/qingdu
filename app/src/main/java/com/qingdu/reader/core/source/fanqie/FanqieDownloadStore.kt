package com.qingdu.reader.core.source.fanqie

import android.app.Application
import com.qingdu.reader.core.source.OnlineDownloadStore

class FanqieDownloadStore(application: Application) : OnlineDownloadStore(application, "fanqie-downloads") {
    override fun readChapter(bookId: String, chapterId: String): String? =
        super.readChapter(bookId, chapterId)?.let(FanqieText::decodeEntities)
}
