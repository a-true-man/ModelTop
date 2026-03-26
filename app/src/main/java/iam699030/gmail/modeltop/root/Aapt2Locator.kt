package iam699030.gmail.modeltop.root

import android.content.Context

/**
 * Single source of truth for the on-device aapt2 binary path.
 *
 * Priority order:
 *   1. The binary extracted from app assets to [Context.filesDir] by [AssetExtractor]
 *      (always preferred – guaranteed to be the version bundled with this build).
 *   2. Nothing – returns null and callers must surface an error.
 *
 * Legacy system-path probing (/system/bin/aapt2 etc.) has been removed because:
 *   - Most consumer ROMs do not ship aapt2 on-device.
 *   - The bundled binary ensures a known, compatible version is always available.
 *
 * Call [AssetExtractor.resolveAapt2] once at app start to populate the cache before
 * this locator is first used.
 */
object Aapt2Locator {

    /**
     * Returns the absolute path to the usable aapt2 binary, or `null` when the asset
     * has not yet been extracted (i.e. [AssetExtractor.resolveAapt2] was never called).
     */
    fun get(): String? = AssetExtractor.aapt2Path

    /**
     * Suspending variant: extracts the asset if not already done, then returns the path.
     * Prefer this in coroutine contexts where a [Context] is available.
     */
    suspend fun find(context: Context): String? = AssetExtractor.resolveAapt2(context)
}
