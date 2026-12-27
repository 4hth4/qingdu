package com.qingdu.reader.core.source.weread

import android.app.Application
import com.qingdu.reader.core.source.OnlineDownloadStore

class WereadDownloadStore(application: Application) : OnlineDownloadStore(application, "weread-downloads-v3") {
    private val legacyStore = OnlineDownloadStore(application, "weread-downloads-v2")

    override fun isCompleted(bookId: String) = super.isCompleted(bookId) || legacyStore.isCompleted(bookId)

    override fun isRequested(bookId: String) = super.isRequested(bookId) || legacyStore.isRequested(bookId)

    fun readLegacyCatalog(bookId: String) = legacyStore.readCatalog(bookId)

    fun readLegacyChapter(bookId: String, chapterId: String) = legacyStore.readChapter(bookId, chapterId)
}
