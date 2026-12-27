package com.qingdu.reader.core.log

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.os.Process
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.core.content.pm.PackageInfoCompat
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.system.exitProcess

/** 一条崩溃记录，持久化在应用私有目录，可随时导出到系统下载目录。 */
data class CrashLog(val file: File) {
    val timeLabel: String get() = formatTime(file.lastModified())
    val sizeLabel: String get() = if (file.length() >= 1024) "${file.length() / 1024} KB" else "${file.length()} B"
    val reason: String
        get() = runCatching {
            file.useLines { lines -> lines.firstOrNull { it.startsWith("异常:") } }
        }.getOrNull().orEmpty()
            .removePrefix("异常:").trim()
            .ifBlank { "未知异常" }
}

/**
 * 全局未捕获异常捕获器。
 *
 * 崩溃发生时先把完整报告写入应用私有目录（一定成功），
 * 再尝试写入系统下载目录 `Download/倾读崩溃日志/`：
 * Android 10+ 走 MediaStore，无需任何权限；Android 9 及以下需要存储权限，无权限时只保留私有副本。
 */
object CrashLogger {
    const val DOWNLOAD_FOLDER = "倾读崩溃日志"

    private const val INTERNAL_DIR = "crash_logs"
    private const val MAX_KEPT_LOGS = 20
    private const val MIME_TYPE = "text/plain"

    private var installed = false
    private var appContext: Context? = null

    fun install(context: Context) {
        if (installed) return
        installed = true
        appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { capture(thread, throwable) }
            if (previous != null) {
                previous.uncaughtException(thread, throwable)
            } else {
                Process.killProcess(Process.myPid())
                exitProcess(10)
            }
        }
    }

    fun list(context: Context): List<CrashLog> {
        val dir = File(context.filesDir, INTERNAL_DIR)
        return dir.listFiles { file -> file.isFile && file.name.endsWith(".log") }
            .orEmpty()
            .sortedByDescending { it.lastModified() }
            .map { CrashLog(it) }
    }

    fun exportToDownloads(context: Context, log: CrashLog): String? {
        val content = runCatching { log.file.readText() }.getOrNull() ?: return null
        return saveToDownloads(context, log.file.name, content)
    }

    fun clear(context: Context) {
        File(context.filesDir, INTERNAL_DIR).listFiles()?.forEach { it.delete() }
    }

    private fun capture(thread: Thread, throwable: Throwable) {
        val context = appContext ?: return
        val now = System.currentTimeMillis()
        val name = "crash-${formatTime(now, "yyyyMMdd-HHmmss-SSS")}.log"
        val report = buildReport(context, thread, throwable, now)
        val dir = File(context.filesDir, INTERNAL_DIR)
        runCatching {
            dir.mkdirs()
            File(dir, name).writeText(report)
        }
        runCatching { trim(dir) }
        runCatching { saveToDownloads(context, name, report) }
    }

    private fun buildReport(context: Context, thread: Thread, throwable: Throwable, time: Long): String {
        val version = runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            val code = PackageInfoCompat.getLongVersionCode(info)
            "${info.versionName} ($code)"
        }.getOrDefault("unknown")
        val stack = StringWriter().let { writer ->
            PrintWriter(writer).use { throwable.printStackTrace(it) }
            writer.toString()
        }
        return buildString {
            appendLine("倾读崩溃报告")
            appendLine("────────────────────────────")
            appendLine("时间: ${formatTime(time, "yyyy-MM-dd HH:mm:ss")}")
            appendLine("应用: ${context.packageName} · $version")
            appendLine("设备: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("系统: Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.SUPPORTED_ABIS.firstOrNull().orEmpty()}")
            appendLine("线程: ${thread.name}")
            appendLine("异常: ${throwable.javaClass.name}: ${throwable.message.orEmpty()}")
            appendLine("────────────────────────────")
            append(stack)
        }
    }

    private fun trim(dir: File) {
        dir.listFiles()
            ?.sortedByDescending { it.lastModified() }
            ?.drop(MAX_KEPT_LOGS)
            ?.forEach { it.delete() }
    }

    private fun saveToDownloads(context: Context, name: String, content: String): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveViaMediaStore(context, name, content)
        } else {
            saveToPublicDownloads(context, name, content)
        }

    private fun saveViaMediaStore(context: Context, name: String, content: String): String? = runCatching {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, MIME_TYPE)
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$DOWNLOAD_FOLDER")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        val stream = resolver.openOutputStream(uri)
        if (stream == null) {
            resolver.delete(uri, null, null)
            return null
        }
        stream.use { it.write(content.toByteArray()) }
        resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
        "${Environment.DIRECTORY_DOWNLOADS}/$DOWNLOAD_FOLDER/$name"
    }.getOrNull()

    private fun saveToPublicDownloads(context: Context, name: String, content: String): String? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            return null
        }
        return runCatching {
            @Suppress("DEPRECATION")
            val root = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val dir = File(root, DOWNLOAD_FOLDER).apply { mkdirs() }
            val file = File(dir, name)
            file.writeText(content)
            MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf(MIME_TYPE), null)
            "${Environment.DIRECTORY_DOWNLOADS}/$DOWNLOAD_FOLDER/$name"
        }.getOrNull()
    }
}

private fun formatTime(time: Long, pattern: String = "yyyy-MM-dd HH:mm:ss"): String =
    SimpleDateFormat(pattern, Locale.getDefault()).format(Date(time))
