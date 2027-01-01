package info.cemu.cemu.common.customdrivers

import android.content.Context
import android.os.Build
import info.cemu.cemu.common.io.decodeJsonFromFile
import info.cemu.cemu.common.io.unzip
import info.cemu.cemu.nativeinterface.NativeEmulation
import info.cemu.cemu.nativeinterface.NativeSettings
import kotlinx.serialization.json.Json
import java.io.File
import java.util.zip.ZipInputStream

private const val BUNDLED_DRIVER_ASSET = "bundledDrivers/panvk-kbase.zip"
private const val BUNDLED_DRIVER_DIR_NAME = "bundled-panvk-kbase"

// Present once the bundled driver has been picked for the user, so choosing the system driver later sticks.
private const val AUTO_SELECTED_MARKER = ".bundled-driver-auto-selected"

private fun readBundledMetadata(context: Context): DriverMetadata? {
    context.assets.open(BUNDLED_DRIVER_ASSET).use { stream ->
        ZipInputStream(stream).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: return null
                if (entry.name == META_FILE_NAME)
                    return Json.decodeFromString<DriverMetadata>(zip.readBytes().decodeToString())
            }
        }
    }
}

fun installBundledMaliDriver(context: Context) {
    if (!File("/dev/mali0").exists() || !NativeEmulation.supportsLoadingCustomDriver())
        return

    val bundledMetadata = try {
        readBundledMetadata(context)
    } catch (_: Exception) {
        null
    } ?: return
    if (bundledMetadata.minApi > Build.VERSION.SDK_INT)
        return

    val driversDir = getCustomDriversDir().toFile()
    val driverDir = driversDir.resolve(BUNDLED_DRIVER_DIR_NAME)

    if (decodeJsonFromFile<DriverMetadata>(driverDir.resolve(META_FILE_NAME)) != bundledMetadata) {
        val tempDir = driversDir.resolve("$BUNDLED_DRIVER_DIR_NAME.tmp")
        tempDir.deleteRecursively()
        tempDir.mkdirs()
        try {
            context.assets.open(BUNDLED_DRIVER_ASSET).use { unzip(it, tempDir.path) }
        } catch (_: Exception) {
            tempDir.deleteRecursively()
            return
        }
        if (!tempDir.resolve(bundledMetadata.libraryName).isFile) {
            tempDir.deleteRecursively()
            return
        }
        driverDir.deleteRecursively()
        if (!tempDir.renameTo(driverDir)) {
            tempDir.deleteRecursively()
            return
        }
    }

    val marker = driversDir.resolve(AUTO_SELECTED_MARKER)
    if (marker.exists())
        return
    if (NativeSettings.getCustomDriverPath() == null) {
        NativeSettings.setCustomDriverPath(driverDir.path)
        NativeSettings.saveSettings()
    }
    marker.createNewFile()
}
