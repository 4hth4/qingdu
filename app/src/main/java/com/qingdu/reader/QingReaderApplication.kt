package com.qingdu.reader

import android.app.Application
import com.qingdu.reader.core.data.BookContentRepository
import com.qingdu.reader.core.data.BookRepository
import com.qingdu.reader.core.data.DownloadManager
import com.qingdu.reader.core.data.QingDatabase
import com.qingdu.reader.core.data.SettingsRepository
import com.qingdu.reader.core.log.CrashLogger
import com.qingdu.reader.core.source.fanqie.FanqieApi
import com.qingdu.reader.core.source.fanqie.FanqieDownloadStore
import com.qingdu.reader.core.source.qimao.QimaoApi
import com.qingdu.reader.core.source.qimao.QimaoDownloadStore
import com.qingdu.reader.core.source.qqread.QqreadApi
import com.qingdu.reader.core.source.qqread.QqreadDownloadStore
import com.qingdu.reader.core.source.weread.WereadApi
import com.qingdu.reader.core.source.weread.WereadDownloadStore

class AppContainer(application: Application) {
    val database = QingDatabase.get(application)
    val settings = SettingsRepository(application)
    val content = BookContentRepository(application)
    val fanqie = FanqieApi(application)
    val qimao = QimaoApi(application)
    val weread = WereadApi()
    val qqread = QqreadApi()
    val fanqieDownloads = FanqieDownloadStore(application)
    val qimaoDownloads = QimaoDownloadStore(application)
    val wereadDownloads = WereadDownloadStore(application)
    val qqreadDownloads = QqreadDownloadStore(application)
    val books = BookRepository(application, database.bookDao(), content, fanqie, qimao, weread, qqread, fanqieDownloads, qimaoDownloads, wereadDownloads, qqreadDownloads)
    val downloads = DownloadManager(books, fanqieDownloads, qimaoDownloads, wereadDownloads, qqreadDownloads)
}

class QingReaderApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        CrashLogger.install(this)
        container = AppContainer(this)
    }
}
