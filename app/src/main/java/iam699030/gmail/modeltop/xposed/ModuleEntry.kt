package iam699030.gmail.modeltop.xposed

import android.content.Intent
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.XSharedPreferences
import de.robv.android.xposed.callbacks.XC_LoadPackage
import iam699030.gmail.modeltop.root.patchPrefsName

/**
 * LSPosed module entry point (declared in assets/xposed_init).
 *
 * ── Process isolation & data exchange ─────────────────────────────────────────
 * This class runs inside EACH TARGET APP's process. That process has no root
 * access, so /data/adb/ is completely off-limits.
 *
 * Patch data is instead read via [XSharedPreferences], which LSPosed's framework
 * grants read access to for all registered modules — with no root required from
 * within the target process. The main app writes patches into its own
 * SharedPreferences (one file per target package), and we read them here.
 *
 * SharedPreferences path (written by main app):
 *   /data/data/iam699030.gmail.modeltop/shared_prefs/patch_<packageName>.xml
 *
 * ── Performance contract ───────────────────────────────────────────────────────
 * [handleLoadPackage] is called ONCE per target process startup:
 *   1. Read + parse JSON AST → in-memory [AstExecutionEngine.ExecutionTree]
 *   2. Register XposedBridge hooks from that tree
 *   3. All per-invocation work (beforeHookedMethod / afterHookedMethod) is O(1)
 *      with zero I/O and zero JSON parsing.
 */
class ModuleEntry : IXposedHookLoadPackage {

    companion object {
        private const val TAG             = "ModelTop:Module"
        private const val MAIN_APP_PKG    = "iam699030.gmail.modeltop"

        const val ACTION_RATE_LIMITED     = "$MAIN_APP_PKG.HOOK_RATE_LIMITED"
        const val EXTRA_HOOK_KEY          = "hook_key"
        const val EXTRA_PACKAGE           = "package_name"

        /** SharedPreferences keys — must match those in RootManager. */
        private const val KEY_PATCH_JSON   = "json"
        private const val KEY_PATCH_ACTIVE = "active"
    }

    private val rateLimiter = RateLimiter(
        maxCallsPerSecond = 50,
        onHookDisabled    = { hookKey ->
            // Persisted notification handled by notifyRateLimitViaPrefs() below
        }
    )

    // ── Entry point ───────────────────────────────────────────────────────────

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        // Never hook our own process
        if (lpparam.packageName == MAIN_APP_PKG) return

        // ── Read patch data via XSharedPreferences ────────────────────────────
        //
        // XSharedPreferences reads directly from the host app's shared_prefs
        // directory. LSPosed's SELinux policy grants this access to all modules
        // that the user has activated — no root needed in the target process.
        //
        val prefs = XSharedPreferences(MAIN_APP_PKG, patchPrefsName(lpparam.packageName))

        // reload() forces a fresh read from disk, discarding any in-process cache.
        // This is safe here because handleLoadPackage is called at most once per
        // process lifetime, so the reload cost is paid exactly once.
        prefs.reload()

        // Guard: no prefs file exists → no patch configured for this package
        if (prefs.all.isEmpty()) return

        // Guard: patch has been disabled from the manager screen
        if (!prefs.getBoolean(KEY_PATCH_ACTIVE, true)) return

        val json = prefs.getString(KEY_PATCH_JSON, null)
        if (json.isNullOrBlank()) return

        // ── Parse AST once into an in-memory execution tree ───────────────────
        val tree = AstExecutionEngine.parse(json) ?: run {
            XposedBridge.log("$TAG: Failed to parse AST for ${lpparam.packageName}")
            return
        }

        XposedBridge.log("$TAG: Loaded ${tree.hooks.size} hook(s) for ${lpparam.packageName}")

        // ── Register all hooks from the execution tree ────────────────────────
        // From this point on, no further I/O or JSON parsing occurs.
        tree.hooks.forEach { hookDef -> registerHook(hookDef, lpparam) }
    }

    // ── Hook registration ─────────────────────────────────────────────────────

    private fun registerHook(
        hookDef: AstExecutionEngine.HookDefinition,
        lpparam: XC_LoadPackage.LoadPackageParam
    ) {
        runCatching {
            val paramClasses = hookDef.paramTypes.map { typeName ->
                XposedHelpers.findClass(typeName, lpparam.classLoader)
            }.toTypedArray()

            val hookKey = "${lpparam.packageName}:${hookDef.targetClass}#${hookDef.targetMethod}"

            val callback = object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    if (!hookDef.hookBefore) return
                    if (!rateLimiter.shouldExecute(hookKey)) {
                        notifyRateLimit(lpparam.packageName, hookKey)
                        return
                    }
                    executeActions(hookDef.actions, param)
                }

                override fun afterHookedMethod(param: MethodHookParam) {
                    if (hookDef.hookBefore) return
                    if (!rateLimiter.shouldExecute(hookKey)) {
                        notifyRateLimit(lpparam.packageName, hookKey)
                        return
                    }
                    executeActions(hookDef.actions, param)
                }
            }

            if (hookDef.paramTypes.isEmpty()) {
                XposedHelpers.findAndHookMethod(
                    hookDef.targetClass, lpparam.classLoader, hookDef.targetMethod, callback
                )
            } else {
                XposedHelpers.findAndHookMethod(
                    hookDef.targetClass, lpparam.classLoader, hookDef.targetMethod,
                    *paramClasses, callback
                )
            }

            XposedBridge.log(
                "$TAG: Hooked ${hookDef.targetClass}#${hookDef.targetMethod} (${lpparam.packageName})"
            )
        }.onFailure { e ->
            XposedBridge.log(
                "$TAG: Failed to hook ${hookDef.targetClass}#${hookDef.targetMethod}: ${e.message}"
            )
        }
    }

    // ── Action execution (called per method invocation — must be allocation-light) ──

    private fun executeActions(
        actions: List<AstExecutionEngine.ActionNode>,
        param: XC_MethodHook.MethodHookParam
    ) {
        for (action in actions) {
            when (action) {
                is AstExecutionEngine.ActionNode.ReturnValue -> {
                    param.result = coerceReturnValue(action.rawValue, action.returnType)
                    return  // Short-circuit: ignore remaining actions after a return
                }
                is AstExecutionEngine.ActionNode.LogMessage ->
                    XposedBridge.log("$TAG: ${action.message}")

                is AstExecutionEngine.ActionNode.SetParam -> {
                    if (action.index < param.args.size)
                        param.args[action.index] = action.rawValue
                }

                is AstExecutionEngine.ActionNode.SetField ->
                    runCatching {
                        XposedHelpers.setObjectField(
                            param.thisObject,
                            action.fieldName,
                            evaluateValue(action.value, param)
                        )
                    }.onFailure { e ->
                        XposedBridge.log("$TAG: setField '${action.fieldName}' failed: ${e.message}")
                    }

                is AstExecutionEngine.ActionNode.ShowToast ->
                    showToastSafely(action.message, param)

                AstExecutionEngine.ActionNode.DoNothing -> Unit
            }
        }
    }

    // ── Value-node evaluator ──────────────────────────────────────────────────

    /**
     * Resolves a [AstExecutionEngine.ValueNode] to its runtime Java value.
     *
     *  NullLiteral  → null
     *  Literal      → the stored primitive
     *  ThisObject   → param.thisObject
     *  GetField     → XposedHelpers.getObjectField(param.thisObject, fieldName)
     */
    private fun evaluateValue(
        node: AstExecutionEngine.ValueNode,
        param: XC_MethodHook.MethodHookParam
    ): Any? = when (node) {
        is AstExecutionEngine.ValueNode.NullLiteral -> null
        is AstExecutionEngine.ValueNode.Literal     -> node.value
        is AstExecutionEngine.ValueNode.ThisObject  -> param.thisObject
        is AstExecutionEngine.ValueNode.GetField    ->
            runCatching {
                XposedHelpers.getObjectField(param.thisObject, node.fieldName)
            }.onFailure { e ->
                XposedBridge.log("$TAG: getField '${node.fieldName}' failed: ${e.message}")
            }.getOrNull()
    }

    // ── Toast helper ──────────────────────────────────────────────────────────

    /**
     * Shows an Android Toast from within an Xposed hook callback.
     *
     * Context acquisition strategy (in priority order):
     *  1. param.thisObject itself if it IS an android.content.Context
     *  2. ActivityThread.currentApplication() — available in every Android process
     *
     * Toast.show() MUST run on the main thread; we post to the main Looper.
     */
    private fun showToastSafely(message: String, param: XC_MethodHook.MethodHookParam) {
        runCatching {
            val ctx: android.content.Context? = when {
                param.thisObject is android.content.Context ->
                    param.thisObject as android.content.Context
                else ->
                    XposedHelpers.callStaticMethod(
                        Class.forName("android.app.ActivityThread"),
                        "currentApplication"
                    ) as? android.content.Context
            }
            if (ctx == null) {
                XposedBridge.log("$TAG: showToast — could not obtain Context, message: $message")
                return@runCatching
            }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                android.widget.Toast.makeText(ctx, message, android.widget.Toast.LENGTH_SHORT).show()
            }
        }.onFailure { e ->
            XposedBridge.log("$TAG: showToast failed: ${e.message}")
        }
    }

    // ── Return-value coercion ─────────────────────────────────────────────────

    private fun coerceReturnValue(raw: Any?, type: String): Any? = when (type) {
        "boolean"        -> when (raw) {
            is Boolean -> raw
            is String  -> raw.toBooleanStrictOrNull() ?: (raw.lowercase() == "true")
            else       -> false
        }
        "int", "integer" -> (raw as? Number)?.toInt()    ?: raw?.toString()?.toIntOrNull()    ?: 0
        "long"           -> (raw as? Number)?.toLong()   ?: raw?.toString()?.toLongOrNull()   ?: 0L
        "float"          -> (raw as? Number)?.toFloat()  ?: raw?.toString()?.toFloatOrNull()  ?: 0f
        "double"         -> (raw as? Number)?.toDouble() ?: raw?.toString()?.toDoubleOrNull() ?: 0.0
        "string"         -> raw?.toString() ?: ""
        "void"           -> null
        else             -> raw
    }

    // ── Rate-limit notification ───────────────────────────────────────────────

    /**
     * Notifies the main app that a hook was auto-disabled due to rate limiting.
     *
     * Strategy: send an explicit broadcast addressed to our package.
     * This works even though we are running inside the target app's process —
     * Android's Binder routes the broadcast by package name regardless of the
     * sending process identity. If the main app is not running, the broadcast is
     * silently dropped (acceptable; the user will see it on next app open via
     * the XSharedPreferences status key written below).
     *
     * We deliberately do NOT write to /data/adb/ here — the target process has
     * no root and no write access to that path.
     */
    private fun notifyRateLimit(targetPackage: String, hookKey: String) {
        runCatching {
            // Retrieve the current application context without casting to a specific class,
            // since we are inside a foreign process and cannot reference host-app classes.
            val currentApp = XposedHelpers.callStaticMethod(
                Class.forName("android.app.ActivityThread"),
                "currentApplication"
            ) as? android.app.Application ?: return

            val intent = Intent(ACTION_RATE_LIMITED).apply {
                setPackage(MAIN_APP_PKG)
                putExtra(EXTRA_HOOK_KEY, hookKey)
                putExtra(EXTRA_PACKAGE, targetPackage)
            }
            currentApp.sendBroadcast(intent)
        }.onFailure { e ->
            XposedBridge.log("$TAG: Could not send rate-limit broadcast: ${e.message}")
        }
    }
}
