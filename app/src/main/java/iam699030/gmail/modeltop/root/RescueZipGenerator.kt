package iam699030.gmail.modeltop.root

import android.content.Context
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Generates a flashable TWRP / OrangeFox recovery ZIP that:
 *  - Disables all ModelTop RRO overlays
 *  - Removes the LSPosed module activation for ModelTop
 * Use this as a last-resort rescue if a patch causes a bootloop.
 */
class RescueZipGenerator(private val context: Context) {

    data class GenerateResult(
        val success: Boolean,
        val zipPath: String? = null,
        val error: String? = null
    )

    suspend fun generate(patchedPackages: List<String>): GenerateResult =
        withContext(Dispatchers.IO) {
            runCatching {
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val fileName = "ModelTop_Rescue_$timestamp.zip"
                val outDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "ModelTop"
                ).also { it.mkdirs() }
                val zipFile = File(outDir, fileName)

                ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                    // META-INF/com/google/android/update-binary  (the flashable script)
                    addEntry(zos, "META-INF/com/google/android/update-binary",
                        buildUpdateBinary(patchedPackages))
                    // META-INF/com/google/android/updater-script  (optional, for display)
                    addEntry(zos, "META-INF/com/google/android/updater-script",
                        "# ModelTop Rescue — disables all ModelTop patches\n")
                    // A README for the user
                    addEntry(zos, "README.txt", buildReadme(patchedPackages))
                }

                GenerateResult(success = true, zipPath = zipFile.absolutePath)
            }.getOrElse { e ->
                GenerateResult(success = false, error = e.message)
            }
        }

    private fun addEntry(zos: ZipOutputStream, entryName: String, content: String) {
        zos.putNextEntry(ZipEntry(entryName))
        zos.write(content.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
    }

    private fun buildUpdateBinary(packages: List<String>): String {
        val sb = StringBuilder()
        sb.appendLine("#!/sbin/sh")
        sb.appendLine("# ModelTop Rescue ZIP — auto-generated")
        sb.appendLine("# Flash in TWRP/OrangeFox to disable all ModelTop modifications")
        sb.appendLine()
        sb.appendLine("SKIPUNZIP=1")
        sb.appendLine()
        sb.appendLine("ui_print \"ModelTop Rescue — starting...\"")
        sb.appendLine()

        // Disable all RRO overlays
        sb.appendLine("ui_print \"Disabling RRO overlays...\"")
        packages.forEach { pkg ->
            sb.appendLine("cmd overlay disable --user current iam699030.gmail.modeltop.overlay.*_$pkg 2>/dev/null || true")
            sb.appendLine("rm -rf /data/overlays/iam699030.gmail.modeltop.overlay.* 2>/dev/null || true")
        }

        // Remove ModelTop LSPosed activation
        sb.appendLine()
        sb.appendLine("ui_print \"Removing LSPosed module activation...\"")
        sb.appendLine("rm -f /data/adb/lspd/config/enabled_modules/iam699030.gmail.modeltop 2>/dev/null || true")
        sb.appendLine("rm -f /data/misc/lspd/config/enabled_modules/iam699030.gmail.modeltop 2>/dev/null || true")

        // Clear patch data directory
        sb.appendLine()
        sb.appendLine("ui_print \"Clearing patch data...\"")
        sb.appendLine("rm -rf /data/adb/modeltop/patches 2>/dev/null || true")
        sb.appendLine("mkdir -p /data/adb/modeltop/patches")

        sb.appendLine()
        sb.appendLine("ui_print \"Done. Reboot your device.\"")
        return sb.toString()
    }

    private fun buildReadme(packages: List<String>) = buildString {
        appendLine("ModelTop Rescue ZIP")
        appendLine("===================")
        appendLine("Generated: ${Date()}")
        appendLine()
        appendLine("This ZIP will disable all ModelTop patches when flashed in recovery.")
        appendLine()
        appendLine("Affected packages:")
        packages.forEach { appendLine("  - $it") }
        appendLine()
        appendLine("Instructions:")
        appendLine("1. Boot into TWRP or OrangeFox recovery")
        appendLine("2. Flash this ZIP")
        appendLine("3. Wipe Dalvik/ART cache (recommended)")
        appendLine("4. Reboot system")
    }
}
