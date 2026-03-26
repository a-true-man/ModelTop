package iam699030.gmail.modeltop.root

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.topjohnwu.superuser.Shell
import iam699030.gmail.modeltop.data.model.DependencyStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * SharedPreferences key used inside every per-package prefs file.
 * The module reads this key via XSharedPreferences.
 */
private const val KEY_PATCH_JSON       = "json"
private const val KEY_PATCH_ACTIVE     = "active"
private const val KEY_PATCH_UPDATED_AT = "updated_at"

/** Builds the SharedPreferences file name for a given target package. */
internal fun patchPrefsName(packageName: String) = "patch_$packageName"

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class RootManager(private val context: Context) {

    companion object {
        /**
         * Root-only directories used by the rescue ZIP generator and dependency checker.
         * These are NOT read by the Xposed module; patch data is exchanged via SharedPreferences.
         */
        const val MODELTOP_DATA_DIR = "/data/adb/modeltop"
        const val STATUS_DIR        = "$MODELTOP_DATA_DIR/status"

        private val KEY_GEMINI_API = stringPreferencesKey("gemini_api_key")

        // Known LSPosed installation locations
        private val LSPOSED_PATHS = listOf(
            "/data/adb/lspd",
            "/data/adb/modules/zygisk_lsposed",
            "/data/adb/modules/riru_lsposed",
            "/data/misc/lspd"
        )
    }

    /** Configure libsu before first use; call once in Application.onCreate(). */
    fun init() {
        Shell.enableVerboseLogging = false
        Shell.setDefaultBuilder(
            Shell.Builder.create()
                .setFlags(Shell.FLAG_REDIRECT_STDERR)
                .setTimeout(10)
        )
    }

    suspend fun checkDependencies(): DependencyStatus = withContext(Dispatchers.IO) {
        val rootAvailable = RootShell.isAvailable()

        var rootVariant: String? = null
        var rootVersion: String? = null
        var lsposedInstalled = false
        var lsposedVersion: String? = null
        var moduleActive = false

        if (rootAvailable) {
            // Detect root variant
            val magiskVersion = RootShell.exec("magisk -v 2>/dev/null || echo ''")
                .firstOrNull()?.trim()
            val kernelSuCheck = RootShell.execSilent("ksud --version 2>/dev/null")

            when {
                !magiskVersion.isNullOrBlank() -> {
                    rootVariant = "Magisk"
                    rootVersion = magiskVersion
                }
                kernelSuCheck -> {
                    rootVariant = "KernelSU"
                    rootVersion = RootShell.exec("ksud --version").firstOrNull()?.trim()
                }
                else -> rootVariant = "Unknown SU"
            }

            // Detect LSPosed
            for (path in LSPOSED_PATHS) {
                if (RootShell.pathExists(path)) {
                    lsposedInstalled = true
                    // Try to read version from the module props
                    val versionLine = runCatching {
                        RootShell.exec("cat $path/module.prop 2>/dev/null | grep version= | head -1")
                            .firstOrNull()?.removePrefix("version=")?.trim()
                    }.getOrNull()
                    lsposedVersion = versionLine
                    break
                }
            }

            // Check if this module is activated in LSPosed
            moduleActive = RootShell.pathExists(
                "/data/adb/lspd/config/enabled_modules/iam699030.gmail.modeltop"
            ) || RootShell.pathExists(
                "/data/misc/lspd/config/enabled_modules/iam699030.gmail.modeltop"
            )

            // Ensure the status directory exists (used by rescue ZIP, not the module)
            RootShell.mkdir(STATUS_DIR)
        }

        DependencyStatus(
            hasRoot = rootAvailable,
            rootVariant = rootVariant,
            rootVersion = rootVersion,
            hasLSPosed = lsposedInstalled,
            lsposedVersion = lsposedVersion,
            isModuleActive = moduleActive
        )
    }

    // ── Gemini API Key (stored in DataStore) ──────────────────────────────────

    val geminiApiKeyFlow: Flow<String> = context.dataStore.data.map { it[KEY_GEMINI_API] ?: "" }

    suspend fun saveGeminiApiKey(key: String) {
        context.dataStore.edit { it[KEY_GEMINI_API] = key }
    }

    suspend fun getGeminiApiKey(): String = geminiApiKeyFlow.first()

    // ── Patch data exchange with the Xposed module ────────────────────────────
    //
    // The Xposed module runs inside the TARGET APP's process, which has no root
    // access and cannot read /data/adb/. Patches are therefore stored in this
    // app's own SharedPreferences directory:
    //
    //   /data/data/iam699030.gmail.modeltop/shared_prefs/patch_<packageName>.xml
    //
    // The module reads them via XSharedPreferences("iam699030.gmail.modeltop",
    // "patch_<packageName>"), which LSPosed grants read access to for registered
    // modules — no root required from within the target process.

    /**
     * Persists [patchJson] into the module-readable SharedPreferences for [packageName].
     * The Xposed module will pick this up on the next process start for that package
     * (i.e. next app launch or reboot).
     *
     * Returns `true` on success. Never throws.
     */
    suspend fun syncPatchToModule(packageName: String, patchJson: String): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                context.getSharedPreferences(patchPrefsName(packageName), Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_PATCH_JSON, patchJson)
                    .putBoolean(KEY_PATCH_ACTIVE, true)
                    .putLong(KEY_PATCH_UPDATED_AT, System.currentTimeMillis())
                    .commit()   // synchronous write — ensures file is flushed before return
            }.getOrDefault(false)
        }

    /**
     * Marks the patch for [packageName] as inactive and clears its JSON so the
     * module will skip it on next load.
     */
    suspend fun removePatchFromModule(packageName: String): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                context.getSharedPreferences(patchPrefsName(packageName), Context.MODE_PRIVATE)
                    .edit()
                    .clear()
                    .commit()
            }.getOrDefault(false)
        }

    /**
     * Toggles the [active] flag without touching the JSON.
     * Allows the manager to disable/re-enable a patch without losing its content.
     */
    suspend fun setPatchActive(packageName: String, active: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                context.getSharedPreferences(patchPrefsName(packageName), Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_PATCH_ACTIVE, active)
                    .commit()
            }.getOrDefault(false)
        }
}
