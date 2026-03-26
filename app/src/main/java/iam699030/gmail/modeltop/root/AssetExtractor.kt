package iam699030.gmail.modeltop.root

import android.content.Context
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Extracts the correct [aapt2] binary from bundled assets to the app's private [filesDir].
 *
 * Asset naming convention inside `assets/tools/`:
 *   aapt2-<abi>      — compiled for Android < 12 (pre-S, API ≤ 30)
 *   aapt2-<abi>-s    — compiled for Android 12+ (W^X-compliant, API ≥ 31)
 *
 * Supported ABIs:
 *   arm64-v8a   (most modern phones)
 *   armeabi-v7a (older 32-bit ARM)
 *   x86_64      (emulators / Chromebooks)
 *   x86         (legacy emulators / i686)
 *
 * Call [resolveAapt2] once at app start (e.g. in Application.onCreate) so the binary is
 * ready before any compile or resource-dump operation is triggered by the user.
 */
object AssetExtractor {

    private const val TOOLS_DIR = "tools"

    /**
     * Android 12 (API 31) introduced W^X (write XOR execute) memory protection.
     * Binaries must be compiled differently to run on 12+ vs older releases.
     */
    private val isAndroid12Plus get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    /**
     * Maps Android ABI strings to the asset name segment.
     * Checked in priority order: prefer 64-bit, fall back to 32-bit.
     */
    private val ABI_PREFERENCE = listOf(
        "arm64-v8a",
        "x86_64",
        "armeabi-v7a",
        "x86"
    )

    /**
     * Selects the asset file name that best matches this device's CPU.
     * Returns null if none of the supported ABIs are present on this device.
     */
    private fun selectAssetName(): String? {
        val deviceAbis = Build.SUPPORTED_ABIS.toSet()
        val chosenAbi = ABI_PREFERENCE.firstOrNull { it in deviceAbis } ?: return null
        val suffix = if (isAndroid12Plus) "-s" else ""
        return "aapt2-$chosenAbi$suffix"
    }

    /**
     * Copies `assets/tools/<assetName>` → `<filesDir>/aapt2` and marks it executable.
     *
     * Re-copies only when the destination is missing or differs in size (cheap check).
     * Returns the absolute path on success, or null on failure.
     */
    suspend fun ensureAapt2(context: Context): String? = withContext(Dispatchers.IO) {
        val assetName = selectAssetName() ?: run {
            android.util.Log.w("AssetExtractor", "No supported ABI found on this device: ${Build.SUPPORTED_ABIS.joinToString()}")
            return@withContext null
        }
        val assetPath = "$TOOLS_DIR/$assetName"
        val dest = File(context.filesDir, "aapt2")

        runCatching {
            val assetMgr = context.assets
            assetMgr.open(assetPath).use { input ->
                val assetSize = input.available().toLong()
                if (!dest.exists() || dest.length() != assetSize) {
                    dest.outputStream().use { out -> input.copyTo(out) }
                }
            }
            dest.setExecutable(true, false)
            android.util.Log.d("AssetExtractor", "aapt2 ready at ${dest.absolutePath} [asset=$assetName]")
            dest.absolutePath
        }.getOrElse { e ->
            android.util.Log.e("AssetExtractor", "Failed to extract aapt2 (asset=$assetName)", e)
            null
        }
    }

    /** Cached absolute path once successfully extracted. */
    @Volatile
    var aapt2Path: String? = null
        private set

    /**
     * Convenience wrapper: extracts the correct aapt2 binary if not already done,
     * caches the result, and returns the path. Safe to call multiple times.
     */
    suspend fun resolveAapt2(context: Context): String? {
        aapt2Path?.let {
            // #region agent log
            iam699030.gmail.modeltop.DebugLogger.log("AssetExtractor:resolveAapt2", "aapt2 already cached", mapOf("path" to it), "H-A")
            // #endregion
            return it
        }
        return ensureAapt2(context).also {
            // #region agent log
            iam699030.gmail.modeltop.DebugLogger.log(
                "AssetExtractor:resolveAapt2", "extraction result",
                mapOf(
                    "path" to (it ?: "NULL"),
                    "abi" to android.os.Build.SUPPORTED_ABIS.take(3).joinToString(),
                    "sdk" to android.os.Build.VERSION.SDK_INT,
                    "android12plus" to (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S),
                    "destExists" to (it?.let { p -> java.io.File(p).exists() } ?: false),
                    "destExec" to (it?.let { p -> java.io.File(p).canExecute() } ?: false)
                ), "H-A"
            )
            // #endregion
            aapt2Path = it
        }
    }
}
