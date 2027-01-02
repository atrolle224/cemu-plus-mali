package info.cemu.cemu.common.customdrivers

import android.content.Context
import android.os.Build
import info.cemu.cemu.common.io.decodeJsonFromFile
import info.cemu.cemu.common.io.unzip
import info.cemu.cemu.nativeinterface.NativeEmulation
import kotlinx.serialization.json.Json
import java.io.File
import java.util.zip.ZipInputStream

private const val BUNDLED_DRIVER_ASSET = "bundledDrivers/panvk-kbase.zip"
private const val BUNDLED_DRIVER_DIR_NAME = "bundled-panvk-kbase"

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

// Installs the bundled PanVK package into the custom driver list; it is never selected here.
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
}
