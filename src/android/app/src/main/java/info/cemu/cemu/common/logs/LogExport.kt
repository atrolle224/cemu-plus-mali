package info.cemu.cemu.common.logs

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import info.cemu.cemu.common.settings.AppSettingsStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val LOG_FILE_NAME = "log.txt"

fun logExportName(time: Long): String =
    "cemu-log-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(time))

fun copyLogTo(context: Context, log: File, target: Uri): Boolean = try {
    context.contentResolver.openOutputStream(target, "wt")?.use { output ->
        log.inputStream().use { it.copyTo(output) }
        true
    } ?: false
} catch (_: Exception) {
    false
}

fun exportLogToFolder(context: Context, log: File, folderUri: Uri): Boolean {
    val folder = DocumentFile.fromTreeUri(context, folderUri) ?: return false
    if (!folder.canWrite())
        return false
    val file = folder.createFile("text/plain", logExportName(log.lastModified())) ?: return false
    return copyLogTo(context, log, file.uri)
}

// Cemu rewrites the log once emulation starts, so the previous session's log (including a
// crash) is still intact at app start.
fun autoExportPreviousLog(context: Context, log: File) {
    if (!log.isFile || log.length() == 0L)
        return
    val settings = runBlocking { AppSettingsStore.dataStore.data.first().logExportSettings }
    val folder = settings.autoExportFolderUri ?: return
    val time = log.lastModified()
    if (time == settings.lastExportedLogTime)
        return
    if (!exportLogToFolder(context, log, Uri.parse(folder)))
        return
    runBlocking {
        AppSettingsStore.dataStore.updateData {
            it.copy(logExportSettings = it.logExportSettings.copy(lastExportedLogTime = time))
        }
    }
}
