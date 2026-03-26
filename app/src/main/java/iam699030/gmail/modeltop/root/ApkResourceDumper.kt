package iam699030.gmail.modeltop.root

import android.content.Context
import android.util.Log
import iam699030.gmail.modeltop.data.model.ApkDumpResult
import iam699030.gmail.modeltop.data.model.ApkResourceRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Lists public resources inside one or more APK files using the bundled [aapt2] binary,
 * including the default-configuration value for each resource entry.
 *
 * aapt2 output format (relevant lines only)
 * ─────────────────────────────────────────
 *   resource 0x7f010000 color/primaryColor
 *     (default) #FF6200EE
 *   resource 0x7f040001 string/app_name
 *     (default) "Settings"
 *   resource 0x7f020001 bool/show_ads
 *     (default) (boolean) true
 *   resource 0x7f030001 integer/max_items
 *     (default) (integer) 42
 *   resource 0x7f050001 drawable/ic_menu
 *     (default) (file) res/drawable/ic_menu.xml flags=0x0
 *
 * For each "resource 0x…" line we look ahead up to [DEFAULT_LOOKAHEAD] lines for a
 * "(default)" line and extract a human-readable value from it.
 *
 * Namespaced formats are also handled:
 *   resource 0x01040009 android:string/ok
 *   resource 0x7f010000 com.android.settings:color/primary
 *
 * Execution notes
 * ───────────────
 * • Commands run via [RootShell.execCapture] (libsu root shell, NO `sh -c` wrapper) to
 *   preserve the Magisk/KernelSU SELinux context required to read /system paths.
 * • Output is filtered and parsed in Kotlin — no grep pipe — to avoid subshell buffering
 *   issues on large APKs (Settings.apk can emit 100 k+ lines).
 * • aapt2 non-zero exit is tolerated; partial output is always processed.
 */
object ApkResourceDumper {

    private const val TAG = "ApkResourceDumper"

    /** Lines after a "resource" line to scan for "(default)" for non-string types. */
    private const val DEFAULT_LOOKAHEAD = 6

    /** Lines to scan for string resources (must accommodate all locale configs). */
    private const val STRING_LOOKAHEAD = 80

    private val RESOURCE_LINE =
        Regex("""^\s*resource\s+0x[0-9a-fA-F]+\s+(?:[\w.]+:)?(\w+)/(\S+)""")

    // Matches any  "(qualifier) value"  line.
    private val CONFIG_VALUE_RE = Regex("""^\s*\(([^)]*)\)\s+(.+)$""")

    // Sentinel strings that mark the start of a new block — stop lookahead at these.
    private val BLOCK_STARTERS = setOf("resource ", "type ", "Package ", "spec ")

    // ── Locale detection & normalisation ─────────────────────────────────────────────────

    // Matches BCP47 `b+lang(+script)?(+region)?` or legacy `lang(-rRegion)?` qualifiers.
    private val LOCALE_QUALIFIER_RE =
        Regex("""^(?:b\+[a-z]{2,8}(?:\+[A-Za-z0-9]+)*|[a-z]{2,3}(?:-r[A-Z]{2,3})?)$""")

    private val NON_LOCALE_QUALIFIERS = setOf(
        "ldpi", "mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi", "anydpi", "nodpi",
        "port", "land", "square", "small", "normal", "large", "xlarge",
        "night", "notnight", "car", "desk", "television", "appliance", "watch",
        "ldltr", "ldrtl", "notouch", "stylus", "finger",
        "keysexposed", "keyshidden", "keyssoft",
        "nonav", "dpad", "trackball", "wheel",
        "long", "notlong", "round", "notround",
        "widecg", "nowidecg", "highdr", "lowdr", "vrheadset"
    )

    private fun isLocaleQualifier(q: String): Boolean {
        if (q.isEmpty() || q == "default") return false
        if (q in NON_LOCALE_QUALIFIERS) return false
        // Version qualifiers: v21, v28 …
        if (q.startsWith("v") && q.drop(1).all { it.isDigit() }) return false
        // Screen dimension qualifiers: sw600dp, w320dp, h480dp …
        if ((q.startsWith("sw") || q.startsWith('w') || q.startsWith('h')) && q.any { it.isDigit() }) return false
        return LOCALE_QUALIFIER_RE.matches(q)
    }

    /**
     * Normalises aapt2 locale qualifier to Android resource-folder style.
     *   `b+he`         → `he`
     *   `b+he+IL`      → `he-rIL`
     *   `b+zh+Hans`    → `zh-Hans`
     *   `b+zh+Hans+CN` → `zh-rCN`
     *   `en-rUS`       → `en-rUS`  (already normalised)
     */
    private fun normalizeLocale(qualifier: String): String {
        if (!qualifier.startsWith("b+")) return qualifier
        val parts = qualifier.drop(2).split("+")
        if (parts.isEmpty()) return qualifier
        if (parts.size == 1) return parts[0]
        val lang = parts[0]
        // Find 2-letter UPPERCASE region code
        val region = parts.drop(1).firstOrNull { it.length == 2 && it.all { c -> c.isUpperCase() } }
        return if (region != null) "$lang-r$region" else "$lang-${parts[1]}"
    }

    /**
     * Parses any "(qualifier) value" line and returns the stripped qualifier + value.
     * Returns null when the line doesn't match the pattern or the value is blank.
     */
    private fun parseConfigValue(trimmed: String): Pair<String, String>? {
        val m = CONFIG_VALUE_RE.find(trimmed) ?: return null
        val qualifier = m.groupValues[1].trim()
        var value = m.groupValues[2].trim()
        // Strip type annotations: (boolean), (integer), (color), (file) …
        if (value.startsWith("(")) value = value.substringAfter(")").trim()
        value = value.substringBefore(" flags=").trim()
        value = value.substringBefore(" type=").trim()
        if (value.length >= 2 && value.startsWith('"') && value.endsWith('"'))
            value = value.substring(1, value.length - 1)
        return if (value.isEmpty()) null else qualifier to value
    }

    // ── Value parsing ─────────────────────────────────────────────────────────────────────

    /**
     * Parses the value out of a "(default) …" line produced by aapt2.
     *
     * Strips:
     *  • leading "(default)"
     *  • type-annotation parenthetical: (boolean), (integer), (color), (file), (reference) …
     *  • surrounding double-quotes for string values
     *  • trailing " flags=0x…" for file/drawable entries
     */
    @Volatile private var _parseSampleCount = 0
    private fun parseDefaultValue(rawLine: String): String? {
        val trimmed = rawLine.trim()
        // termux aapt2 v2.19 uses "()" for the default (empty) config.
        // Standard SDK aapt2 uses "(default)". Support both.
        var v = when {
            trimmed.startsWith("(default)") -> trimmed.removePrefix("(default)").trim()
            trimmed.startsWith("()") -> trimmed.removePrefix("()").trim()
            else -> return null
        }
        // Strip type annotations: (boolean), (integer), (color), (file), (reference), (dimen) …
        if (v.startsWith("(")) {
            v = v.substringAfter(")").trim()
        }
        // Strip trailing metadata that aapt2 appends after the value.
        v = v.substringBefore(" flags=").trim()
        v = v.substringBefore(" type=").trim()
        // Strip surrounding quotes on string values.
        if (v.length >= 2 && v.startsWith('"') && v.endsWith('"')) {
            v = v.substring(1, v.length - 1)
        }
        val result = v.takeIf { it.isNotEmpty() }
        // #region agent log — sample first 8 parse calls
        if (_parseSampleCount < 8) {
            _parseSampleCount++
            iam699030.gmail.modeltop.DebugLogger.log(
                "ApkResourceDumper:parseDefaultValue", "sample",
                mapOf("raw" to rawLine.trim(), "parsed" to (result ?: "NULL")), "H-E"
            )
        }
        // #endregion
        return result
    }

    // ── Main entry point ──────────────────────────────────────────────────────────────────

    /**
     * Scans [apkPaths] (base APK + any splits) and returns all discovered resource entries
     * grouped by type, sorted alphabetically.  Each [ApkResourceRef] carries the parsed
     * default-configuration value when available.
     *
     * When the same resource key appears in multiple APK files (e.g. base + split), the
     * value from the first file that provides one is kept.
     */
    suspend fun dumpGrouped(
        context: Context,
        apkPaths: List<String>
    ): Result<Map<String, List<ApkResourceRef>>> = withContext(Dispatchers.IO) {

        _parseSampleCount = 0   // reset per-call so every scan gets fresh samples
        val aapt2 = Aapt2Locator.find(context)
        // #region agent log
        iam699030.gmail.modeltop.DebugLogger.log(
            "ApkResourceDumper:dumpGrouped", "aapt2 path resolved",
            mapOf("aapt2" to (aapt2 ?: "NULL"), "apkCount" to apkPaths.size), "H-A"
        )
        // #endregion
        if (aapt2 == null) return@withContext Result.failure(IllegalStateException("NO_AAPT2"))

        // #region agent log — H-C1: test whether the aapt2 binary actually executes
        val (versionOk, versionLines) = RootShell.execCaptureWithStatus("$aapt2 version 2>&1")
        iam699030.gmail.modeltop.DebugLogger.log(
            "ApkResourceDumper:versionCheck", "aapt2 binary smoke-test",
            mapOf(
                "exitOk"      to versionOk,
                "output"      to versionLines.take(3).joinToString(" || "),
                "fileSizeKb"  to (java.io.File(aapt2).length() / 1024L)
            ), "H-C"
        )
        // #endregion

        // key = (type, name), value = defaultValue (null if not yet seen)
        val refMap = LinkedHashMap<Pair<String, String>, String?>()

        for (apkPath in apkPaths) {
            val escapedPath = apkPath.replace("'", "'\\''")
            // termux aapt2 (v2.19) shows values BY DEFAULT — "--values" is not supported
            // and causes the command to fail with "unknown option".
            // "--no-values" is the flag that SUPPRESSES them; we simply omit it.
            // 2>&1 captures stderr so errors appear in output (our regex ignores non-matching lines).
            val cmd = "$aapt2 dump resources '$escapedPath' 2>&1"
            val (cmdOk, lines) = RootShell.execCaptureWithStatus(cmd)

            // #region agent log
            val resourceLineCount = lines.count { it.contains("resource 0x") }
            val defaultLineCount  = lines.count { it.trimStart().let { t -> t.startsWith("(default)") || t.startsWith("()") } }
            val first10 = lines.take(10).joinToString(" || ")
            iam699030.gmail.modeltop.DebugLogger.log(
                "ApkResourceDumper:dumpGrouped", "aapt2 output stats",
                mapOf(
                    "apk"           to apkPath.substringAfterLast('/'),
                    "cmdExitOk"     to cmdOk,
                    "totalLines"    to lines.size,
                    "resourceLines" to resourceLineCount,
                    "defaultLines"  to defaultLineCount,
                    "first10Lines"  to first10
                ), if (lines.isEmpty()) "H-C" else if (defaultLineCount == 0) "H-D" else "H-D"
            )
            // #endregion

            if (lines.isEmpty()) {
                Log.w(TAG, "No output from aapt2 for: $apkPath")
                continue
            }

            // #region agent log — H-D/E: capture raw lines around the first 3 resource entries
            var rawSampleCount = 0
            lines.forEachIndexed { idx, ln ->
                if (rawSampleCount < 3 && ln.contains("resource 0x")) {
                    rawSampleCount++
                    val context = lines.subList(
                        maxOf(0, idx),
                        minOf(lines.size, idx + 6)
                    ).joinToString(" |NL| ")
                    iam699030.gmail.modeltop.DebugLogger.log(
                        "ApkResourceDumper:rawContext", "lines around resource #$rawSampleCount",
                        mapOf("context" to context), "H-D"
                    )
                }
            }
            // #endregion

            var matched = 0
            var i = 0
            while (i < lines.size) {
                val line = lines[i]

                if (line.contains("resource 0x")) {
                    val m = RESOURCE_LINE.find(line)
                    if (m != null) {
                        val type = m.groupValues[1].lowercase()
                        val name = m.groupValues[2].trimEnd(':')

                        if (type.isNotEmpty() && name.isNotEmpty()) {
                            val key = type to name

                            // Look ahead for the (default) value line.
                            var defaultValue: String? = null
                            var j = i + 1
                            while (j < lines.size && j <= i + DEFAULT_LOOKAHEAD) {
                                val next = lines[j].trim()
                                when {
                                    // "(default)" = SDK aapt2,  "()" = termux aapt2 v2.19 default config
                                    next.startsWith("(default)") || next.startsWith("()") -> {
                                        defaultValue = parseDefaultValue(next)
                                        break
                                    }
                                    // Hit a new block — stop scanning.
                                    BLOCK_STARTERS.any { next.startsWith(it) } -> break
                                }
                                j++
                            }

                            // First APK that provides a non-null value wins; existing null
                            // entries are updated if a later APK supplies the value.
                            val existing = refMap[key]
                            if (existing == null) {
                                refMap[key] = defaultValue
                            }
                            matched++
                        }
                    }
                }
                i++
            }
            Log.d(TAG, "Parsed $matched entries from: $apkPath (${lines.size} total lines)")
        }

        val grouped = refMap.entries
            .map { (key, value) -> ApkResourceRef(key.first, key.second, value) }
            .groupBy { it.type }
            .mapValues { (_, list) -> list.sortedBy { it.name } }
            .toSortedMap()

        Log.i(TAG, "Total unique resources: ${refMap.size} across ${apkPaths.size} APK(s)")
        // #region agent log
        val withValue    = refMap.values.count { it != null }
        val withoutValue = refMap.values.count { it == null }
        iam699030.gmail.modeltop.DebugLogger.log(
            "ApkResourceDumper:dumpGrouped", "parse complete",
            mapOf(
                "totalRefs"    to refMap.size,
                "withValue"    to withValue,
                "withoutValue" to withoutValue,
                "types"        to grouped.keys.joinToString()
            ), "H-E"
        )
        // #endregion
        Result.success(grouped)
    }

    // ── Combined dump (grouped resources + all string locales in ONE aapt2 pass) ──────────

    /**
     * Scans [apkPaths] and returns an [ApkDumpResult] containing:
     *  • [ApkDumpResult.grouped]      — all resource entries grouped by type (default config).
     *  • [ApkDumpResult.stringLocales]— for each locale the APK ships, a name→value map.
     *    `"default"` is always present; additional keys (e.g. `"he"`, `"fr"`, `"zh-rCN"`)
     *    are added for every locale-specific `string` resource found.
     *
     * The method runs aapt2 only ONCE per APK, so it is no slower than [dumpGrouped] for
     * non-string resources while also populating the locale table for strings.
     */
    suspend fun dumpAll(
        context: Context,
        apkPaths: List<String>
    ): Result<ApkDumpResult> = withContext(Dispatchers.IO) {

        _parseSampleCount = 0
        val aapt2 = Aapt2Locator.find(context)
        if (aapt2 == null) return@withContext Result.failure(IllegalStateException("NO_AAPT2"))

        // key = (type, name), value = defaultValue
        val refMap = LinkedHashMap<Pair<String, String>, String?>()
        // locale -> (resourceName -> value)
        val localeMap = LinkedHashMap<String, LinkedHashMap<String, String>>()
        localeMap["default"] = LinkedHashMap()

        for (apkPath in apkPaths) {
            val escapedPath = apkPath.replace("'", "'\\''")
            val (_, lines) = RootShell.execCaptureWithStatus("$aapt2 dump resources '$escapedPath' 2>&1")
            if (lines.isEmpty()) {
                Log.w(TAG, "dumpAll: no output from aapt2 for $apkPath")
                continue
            }

            var i = 0
            while (i < lines.size) {
                val line = lines[i]
                if (!line.contains("resource 0x")) { i++; continue }

                val m = RESOURCE_LINE.find(line)
                if (m == null) { i++; continue }
                val type = m.groupValues[1].lowercase()
                val name = m.groupValues[2].trimEnd(':')
                if (type.isEmpty() || name.isEmpty()) { i++; continue }

                val isString = type == "string"
                val lookahead = if (isString) STRING_LOOKAHEAD else DEFAULT_LOOKAHEAD
                val key = type to name

                var defaultValue: String? = null
                var j = i + 1
                val limit = minOf(lines.size, i + 1 + lookahead)
                while (j < limit) {
                    val next = lines[j].trim()
                    if (next.isEmpty()) { j++; continue }
                    if (BLOCK_STARTERS.any { next.startsWith(it) }) break

                    val parsed = parseConfigValue(next)
                    if (parsed == null) { j++; continue }
                    val (qualifier, value) = parsed

                    when {
                        qualifier.isEmpty() || qualifier == "default" -> {
                            // "(default)" or "()" — default config value
                            if (defaultValue == null) defaultValue = value
                            if (isString) localeMap["default"]!!.putIfAbsent(name, value)
                        }
                        isString && isLocaleQualifier(qualifier) -> {
                            val localeKey = normalizeLocale(qualifier)
                            localeMap.getOrPut(localeKey) { LinkedHashMap() }.putIfAbsent(name, value)
                        }
                        // Non-locale qualifier for non-string types — ignore
                    }
                    j++
                }

                // First APK providing a non-null default value wins
                if (!refMap.containsKey(key)) refMap[key] = defaultValue
                else if (refMap[key] == null && defaultValue != null) refMap[key] = defaultValue

                i = j  // skip ahead past scanned lines
            }
        }

        val grouped = refMap.entries
            .map { (key, value) -> ApkResourceRef(key.first, key.second, value) }
            .groupBy { it.type }
            .mapValues { (_, list) -> list.sortedBy { it.name } }
            .toSortedMap()

        val stringLocales: Map<String, Map<String, String>> =
            localeMap.mapValues { it.value.toMap() }

        Log.i(TAG, "dumpAll: ${refMap.size} refs, ${localeMap.size} locales, ${apkPaths.size} APK(s)")
        Result.success(ApkDumpResult(grouped = grouped, stringLocales = stringLocales))
    }
}
