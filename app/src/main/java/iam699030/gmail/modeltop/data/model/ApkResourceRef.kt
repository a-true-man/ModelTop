package iam699030.gmail.modeltop.data.model

/**
 * A single public resource entry discovered in a target APK (via `aapt2 dump resources`).
 * [type]         — Android resource type, e.g. `color`, `string`, `drawable`.
 * [name]         — Entry name without type prefix.
 * [defaultValue] — The default-configuration value parsed from the dump, or null if absent.
 *                  Examples: `#FF6200EE`, `true`, `42`, `"Settings"`.
 */
data class ApkResourceRef(
    val type: String,
    val name: String,
    val defaultValue: String? = null
)

/**
 * Combined result of a single aapt2 dump pass.
 *
 * [grouped]      — All resource entries grouped by type (default config only).
 * [stringLocales]— String resources keyed by locale qualifier (e.g. `"default"`, `"he"`,
 *                  `"fr"`, `"zh-rCN"`).  Each inner map is resourceName → value.
 *                  The `"default"` key is always present; other keys are only included when
 *                  the APK ships locale-specific strings.
 */
data class ApkDumpResult(
    val grouped: Map<String, List<ApkResourceRef>>,
    val stringLocales: Map<String, Map<String, String>>
)
