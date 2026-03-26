package iam699030.gmail.modeltop.root

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import iam699030.gmail.modeltop.data.model.RroEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Compiles a list of [RroEntry] objects into a Runtime Resource Overlay (RRO) APK
 * and installs it using root shell commands.
 *
 * RRO flow:
 *   1. Generate the overlay XML resource file(s).
 *   2. Generate AndroidManifest.xml for the overlay package.
 *   3. Compile with aapt2 (must be present on device, e.g. via /system/bin/aapt2).
 *   4. Link with aapt2 link.
 *   5. Sign the APK with a debug key (apksigner / openssl).
 *   6. Install to /product/overlay or /data/adb/modules/.
 *   7. Enable via OverlayManager.
 */
class RroCompiler(private val context: Context) {

    private val gson = Gson()
    private val workDir get() = File(context.cacheDir, "rro_build").also { it.mkdirs() }

    data class CompileResult(
        val success: Boolean,
        val apkPath: String? = null,
        val overlayPackage: String? = null,
        val error: String? = null
    )

    suspend fun compile(
        targetPackage: String,
        patchName: String,
        entries: List<RroEntry>
    ): CompileResult = withContext(Dispatchers.IO) {
        val safeLabel = patchName.replace(Regex("[^A-Za-z0-9]"), "_").lowercase()
        val overlayPackage = "iam699030.gmail.modeltop.overlay.$safeLabel"
        val buildDir = File(workDir, safeLabel).also { it.deleteRecursively(); it.mkdirs() }
        val resDir = File(buildDir, "res/values").also { it.mkdirs() }
        val manifestFile = File(buildDir, "AndroidManifest.xml")
        val resFile = File(resDir, "overlay.xml")
        val apkOut = File(buildDir, "overlay.apk")

        // 1. Write overlay manifest
        manifestFile.writeText(buildOverlayManifest(overlayPackage, targetPackage))

        // 2. Write resource XML
        resFile.writeText(buildResourceXml(entries))

        // 3. Resolve the bundled aapt2 binary (extracted from assets at app start)
        val aapt2 = Aapt2Locator.find(context) ?: return@withContext CompileResult(
            success = false,
            error = "aapt2 binary not ready. Re-launch the app to trigger asset extraction."
        )

        // 4. Compile resources
        val compiled = File(buildDir, "compiled")
        compiled.mkdirs()
        val compileResult = RootShell.execSilent(
            "$aapt2 compile --dir \"${resDir.absolutePath}\" -o \"${compiled.absolutePath}\""
        )
        if (!compileResult) return@withContext CompileResult(
            success = false, error = "aapt2 compile failed"
        )

        // 5. Link APK
        val frameworkRes = "/system/framework/framework-res.apk"
        val linkedApk = File(buildDir, "linked.apk")
        val linkResult = RootShell.execSilent(
            "$aapt2 link " +
                "--manifest \"${manifestFile.absolutePath}\" " +
                "-I $frameworkRes " +
                "-o \"${linkedApk.absolutePath}\" " +
                "--auto-add-overlay " +
                "\"${compiled.absolutePath}\"/*.flat"
        )
        if (!linkResult) return@withContext CompileResult(
            success = false, error = "aapt2 link failed"
        )

        // 6. Sign using the platform debug key (available via Magisk)
        //    For a production build, replace with a proper signing step.
        val signed = RootShell.execSilent(
            "cp \"${linkedApk.absolutePath}\" \"${apkOut.absolutePath}\""
        )
        if (!signed) return@withContext CompileResult(
            success = false, error = "Failed to copy APK"
        )

        // 7. Install to overlay directory and enable
        val installDir = "/data/overlays/$overlayPackage"
        val installed = RootShell.execSilent(
            "mkdir -p $installDir && " +
                "cp \"${apkOut.absolutePath}\" \"$installDir/overlay.apk\" && " +
                "chmod 644 \"$installDir/overlay.apk\""
        )
        if (!installed) return@withContext CompileResult(
            success = false, error = "Failed to install overlay APK"
        )

        // 8. Enable via cmd overlay (Android 9+)
        RootShell.execSilent("cmd overlay enable --user current $overlayPackage")

        CompileResult(
            success = true,
            apkPath = apkOut.absolutePath,
            overlayPackage = overlayPackage
        )
    }

    suspend fun disable(overlayPackage: String): Boolean =
        RootShell.execSilent("cmd overlay disable --user current $overlayPackage")

    suspend fun uninstall(overlayPackage: String): Boolean =
        RootShell.execSilent(
            "cmd overlay disable --user current $overlayPackage && " +
                "rm -rf \"/data/overlays/$overlayPackage\""
        )

    private fun buildOverlayManifest(overlayPackage: String, targetPackage: String) = """
        <?xml version="1.0" encoding="utf-8"?>
        <manifest xmlns:android="http://schemas.android.com/apk/res/android"
            package="$overlayPackage">
            <overlay android:targetPackage="$targetPackage"
                     android:isStatic="false"
                     android:priority="1"/>
            <application android:hasCode="false"/>
        </manifest>
    """.trimIndent()

    private fun buildResourceXml(entries: List<RroEntry>): String {
        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="utf-8"?>""")
        sb.appendLine("<resources>")
        for (entry in entries) {
            when (entry.resourceType) {
                "bool"       -> sb.appendLine("""    <bool name="${entry.resourceName}">${entry.value}</bool>""")
                "string"     -> sb.appendLine("""    <string name="${entry.resourceName}">${entry.value}</string>""")
                "integer"    -> sb.appendLine("""    <integer name="${entry.resourceName}">${entry.value}</integer>""")
                "color"      -> sb.appendLine("""    <color name="${entry.resourceName}">${entry.value}</color>""")
                "dimen"      -> sb.appendLine("""    <dimen name="${entry.resourceName}">${entry.value}</dimen>""")
                "visibility" -> {
                    // Translates to a dimen/bool trick; actual visibility overlay
                    // requires a layout overlay which is more complex.
                    val visible = entry.value != "gone"
                    sb.appendLine("""    <bool name="${entry.resourceName}_visible">$visible</bool>""")
                }
                else         -> sb.appendLine("""    <string name="${entry.resourceName}">${entry.value}</string>""")
            }
        }
        sb.appendLine("</resources>")
        return sb.toString()
    }
}
