package iam699030.gmail.modeltop.data.repository

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import iam699030.gmail.modeltop.data.model.ApkDumpResult
import iam699030.gmail.modeltop.data.model.ApkResourceRef
import iam699030.gmail.modeltop.data.model.DeviceInfo
import iam699030.gmail.modeltop.data.model.InstalledApp
import kotlinx.coroutines.Dispatchers
import iam699030.gmail.modeltop.root.ApkResourceDumper
import kotlinx.coroutines.withContext
import java.io.File

/** Controls which packages are included in the app list. */
enum class AppListFilter {
    /** Only packages installed by the user (FLAG_SYSTEM == 0). */
    USER_ONLY,
    /**
     * Packages that are part of the system image (FLAG_SYSTEM != 0),
     * including all system-process APKs (SystemUI, Settings, GMS, etc.)
     * as long as they have a real APK on disk.
     */
    SYSTEM_ONLY,
    /** Every installed package, user and system alike. */
    ALL
}

class AppRepository(private val context: Context) {

    private val pm: PackageManager get() = context.packageManager

    /**
     * Returns installed apps according to [filter].
     *
     * System apps with no valid APK on disk (pure framework stubs) are always excluded
     * because they cannot be patched and would clutter the list.
     */
    suspend fun getInstalledApps(filter: AppListFilter = AppListFilter.USER_ONLY): List<InstalledApp> =
        withContext(Dispatchers.IO) {
            val packages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledPackages(
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_META_DATA.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledPackages(PackageManager.GET_META_DATA)
            }

            packages
                .filter { info ->
                    val appInfo = info.applicationInfo ?: return@filter false
                    val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    // Exclude system stubs that have no real APK
                    val hasApk = !appInfo.sourceDir.isNullOrEmpty() &&
                        File(appInfo.sourceDir!!).exists()
                    when (filter) {
                        AppListFilter.USER_ONLY   -> !isSystem && hasApk
                        AppListFilter.SYSTEM_ONLY ->  isSystem && hasApk
                        AppListFilter.ALL         ->              hasApk
                    }
                }
                .map { info ->
                    InstalledApp(
                        packageName  = info.packageName,
                        appName      = info.applicationInfo?.let { pm.getApplicationLabel(it).toString() }
                            ?: info.packageName,
                        versionName  = info.versionName ?: "?",
                        versionCode  = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
                            info.longVersionCode
                        else @Suppress("DEPRECATION") info.versionCode.toLong(),
                        icon = runCatching { pm.getApplicationIcon(info.packageName) }.getOrNull()
                    )
                }
                .sortedWith(
                    // Put user apps first, then sort alphabetically within each group
                    compareBy(
                        { (it.icon == null) },   // apps with icons first
                        { it.appName.lowercase() }
                    )
                )
        }

    /** Returns a map of packageName → versionCode for every installed package. */
    suspend fun getVersionMap(): Map<String, Long> = withContext(Dispatchers.IO) {
        @Suppress("DEPRECATION")
        pm.getInstalledPackages(0).associate { info ->
            info.packageName to (
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
                    info.longVersionCode
                else @Suppress("DEPRECATION") info.versionCode.toLong()
            )
        }
    }

    /**
     * Returns all APK paths for a package reported by [PackageManager]: base APK + any splits.
     *
     * We intentionally do NOT call [File.exists] here: system APKs reside under /system/,
     * /product/, /vendor/ etc., and SELinux may deny stat() from a regular app process even
     * though the file is perfectly readable by a root shell.  PackageManager paths are
     * authoritative — if PM returns a path, aapt2 (running as root) can open it.
     *
     * [splitSourceDirs] is genuinely null for most system apps (they ship as one large APK).
     * The explicit `?.let` prevents NPE without relying on Kotlin's smart-cast of a Java field.
     */
    suspend fun getAllApkPaths(packageName: String): List<String> = withContext(Dispatchers.IO) {
        runCatching {
            val ai = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            buildList {
                ai.sourceDir?.let { add(it) }
                // splitSourceDirs is a nullable Java array — explicit ?.let avoids NPE
                ai.splitSourceDirs?.let { splits ->
                    splits.forEach { split -> if (split != null) add(split) }
                }
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Lists resources in the target APK (base + all splits) grouped by type.
     * Uses the bundled aapt2 binary extracted at app start.
     */
    suspend fun dumpApkResourcesGrouped(packageName: String): Result<Map<String, List<ApkResourceRef>>> {
        val paths = getAllApkPaths(packageName)
        if (paths.isEmpty()) return Result.failure(IllegalStateException("NO_APK_PATH"))
        return ApkResourceDumper.dumpGrouped(context, paths)
    }

    /**
     * Full APK scan that returns both the grouped resource table AND all locale-specific
     * string values in a single aapt2 pass.  Prefer this over [dumpApkResourcesGrouped]
     * when the RRO editor is open so that locale tabs can be populated automatically.
     */
    suspend fun dumpApkResources(packageName: String): Result<ApkDumpResult> {
        val paths = getAllApkPaths(packageName)
        iam699030.gmail.modeltop.DebugLogger.log(
            "AppRepository:dumpApkResources", "APK paths resolved",
            mapOf("package" to packageName, "pathCount" to paths.size, "paths" to paths.joinToString(";")), "H-B"
        )
        if (paths.isEmpty()) return Result.failure(IllegalStateException("NO_APK_PATH"))
        return ApkResourceDumper.dumpAll(context, paths)
    }

    fun getDeviceInfo(): DeviceInfo {
        val kernelVersion = runCatching {
            File("/proc/version").readText().substringBefore("(").trim()
        }.getOrDefault("Unknown")

        return DeviceInfo(
            manufacturer     = Build.MANUFACTURER.replaceFirstChar { it.uppercase() },
            model            = Build.MODEL,
            androidVersion   = Build.VERSION.RELEASE,
            apiLevel         = Build.VERSION.SDK_INT,
            kernelVersion    = kernelVersion,
            buildFingerprint = Build.FINGERPRINT
        )
    }
}
